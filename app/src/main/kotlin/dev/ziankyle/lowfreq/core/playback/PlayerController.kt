package dev.ziankyle.lowfreq.core.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import java.io.File
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dev.ziankyle.lowfreq.core.data.db.LowfreqDatabase
import dev.ziankyle.lowfreq.core.data.stream.StreamResolver
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.RepeatMode
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PlayerController(
    private val context: Context,
    private val database: LowfreqDatabase,
    private val streamResolver: StreamResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private var prefetchJob: Job? = null
    private var lastAutoRetriedId: String? = null
    @Volatile
    private var activeListeningMode: String = "all"
    @Volatile
    private var activeEventId: Long = -1L
    @Volatile
    private var activeEventTrackId: String? = null
    @Volatile
    private var activeEventDurationMs: Long = 0L
    @Volatile
    private var activePlaySegmentStartMs: Long = 0L
    @Volatile
    private var activeAccumulatedListenMs: Long = 0L
    private val queueTracks = mutableListOf<Track>()

    fun setActiveListeningMode(mode: String) {
        activeListeningMode = mode
    }

    private fun pauseListenAccumulation() {
        val started = activePlaySegmentStartMs
        if (started > 0L) {
            activeAccumulatedListenMs += (System.currentTimeMillis() - started).coerceAtLeast(0L)
            activePlaySegmentStartMs = 0L
        }
    }

    private fun flushActivePlayEngagement(leftTrackExplicitly: Boolean) {
        pauseListenAccumulation()
        val eventId = activeEventId
        val listened = activeAccumulatedListenMs
        val duration = activeEventDurationMs
        if (eventId <= 0L) return
        val skipped = leftTrackExplicitly &&
            duration >= 60_000L &&
            listened in 1L..19_999L &&
            (listened.toDouble() / duration.toDouble()) < 0.25
        scope.launch(Dispatchers.IO) {
            database.updatePlayEventEngagement(
                eventId = eventId,
                listenMs = listened,
                durationMs = duration,
                skipped = skipped,
            )
        }
    }

    private fun beginTrackedPlay(track: Track) {
        activeEventTrackId = track.id
        activeEventDurationMs = track.durationMs
        activeAccumulatedListenMs = 0L
        activePlaySegmentStartMs = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            val id = database.markPlayed(track, activeListeningMode)
            if (activeEventTrackId == track.id) {
                activeEventId = id
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromPlayer()
            if (isPlaying) {
                if (activePlaySegmentStartMs == 0L && activeEventTrackId != null) {
                    activePlaySegmentStartMs = System.currentTimeMillis()
                }
                startPositionTicker()
                prefetchNextTrack()
            } else {
                pauseListenAccumulation()
                stopPositionTicker()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromPlayer()
            if (playbackState == Player.STATE_ENDED) {
                flushActivePlayEngagement(leftTrackExplicitly = false)
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val leftBySkip = reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
            val incomingId = mediaItem?.mediaId
            if (activeEventTrackId != null && activeEventTrackId != incomingId) {
                flushActivePlayEngagement(leftTrackExplicitly = leftBySkip)
            }
            syncStateFromPlayer()
            prefetchNextTrack()
            val trackId = incomingId ?: return
            if (trackId == activeEventTrackId) return
            val track = queueTracks.firstOrNull { it.id == trackId }
                ?: database.getTrack(trackId)
                ?: return
            beginTrackedPlay(track)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncStateFromPlayer()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncStateFromPlayer()
        }

        override fun onPlayerError(error: PlaybackException) {
            val c = controller
            val activeId = c?.currentMediaItem?.mediaId
            if (activeId != null && activeId != lastAutoRetriedId) {
                lastAutoRetriedId = activeId
                val resumePos = c.currentPosition.coerceAtLeast(0L)
                streamResolver.invalidate(activeId)
                _state.update { it.copy(isBuffering = true, errorMessage = null) }
                c.prepare()
                if (resumePos > 0L) c.seekTo(resumePos)
                c.play()
                return
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = "connection drop — tap play or seek to retry",
                )
            }
        }
    }

    init {
        scope.launch(Dispatchers.IO) {
            database.changes.collect {
                refreshQueueMetadataFromDb()
            }
        }
    }

    fun connect() {
        if (controller != null) return
        scope.launch {
            runCatching {
                val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val built = MediaController.Builder(context, token).buildAsync().await()
                controller = built
                built.addListener(playerListener)
                syncStateFromPlayer()
                if (built.isPlaying) startPositionTicker()
            }
        }
    }

    fun playTrack(
        track: Track,
        queue: List<Track> = listOf(track),
        sourceLabel: String = "quick picks",
    ) {
        scope.launch {
            if (controller == null) {
                connectAndWait()
            }
            val c = controller ?: return@launch

            val safeQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
            val startIndex = safeQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

            queueTracks.clear()
            queueTracks.addAll(safeQueue)

            val mediaItems = safeQueue.map { it.toMediaItem() }
            _state.update { it.copy(sourceLabel = sourceLabel, errorMessage = null) }

            if (activeEventTrackId != null && activeEventTrackId != track.id) {
                flushActivePlayEngagement(leftTrackExplicitly = true)
            }
            beginTrackedPlay(track)

            c.setMediaItems(mediaItems, startIndex, 0L)
            c.prepare()
            c.play()
            syncStateFromPlayer()
        }
    }

    fun playNext(track: Track) {
        scope.launch {
            if (controller == null) connectAndWait()
            val c = controller ?: return@launch
            if (c.mediaItemCount == 0) {
                playTrack(track, listOf(track), "queue")
                return@launch
            }
            val insertIndex = (c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount)
            queueTracks.add(insertIndex.coerceAtMost(queueTracks.size), track)
            c.addMediaItem(insertIndex, track.toMediaItem())
            syncStateFromPlayer()
        }
    }

    /**
     * Direct play/pause handoff — sample-accurate click-free ramping is handled in-process
     * by ClickFreeRampAudioProcessor inside PlaybackService (no choppy Binder IPC volume loops).
     */
    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) {
            c.pause()
        } else {
            if (c.volume < 1f) c.volume = 1f
            c.play()
        }
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.currentPosition > 3_000L) {
            c.seekTo(0L)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
        } else {
            c.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val target = positionMs.coerceAtLeast(0L)
        if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) {
            c.currentMediaItem?.mediaId?.let { streamResolver.invalidate(it) }
            lastAutoRetriedId = null
            c.prepare()
            c.seekTo(target)
            c.play()
        } else {
            c.seekTo(target)
        }
        _state.update { it.copy(positionMs = target, errorMessage = null) }
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
        syncStateFromPlayer()
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        syncStateFromPlayer()
    }

    fun jumpToQueueIndex(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) {
            c.seekToDefaultPosition(index)
            c.play()
        }
    }

    fun dismissTracks(matches: (Track) -> Boolean) {
        val c = controller ?: return
        for (index in queueTracks.indices.reversed()) {
            if (matches(queueTracks[index]) && index < c.mediaItemCount) {
                queueTracks.removeAt(index)
                c.removeMediaItem(index)
            }
        }
        syncStateFromPlayer()
    }

    fun removeFromQueue(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount && index != c.currentMediaItemIndex) {
            c.removeMediaItem(index)
            if (index in queueTracks.indices) queueTracks.removeAt(index)
            syncStateFromPlayer()
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private suspend fun connectAndWait() {
        if (controller != null) return
        runCatching {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val built = MediaController.Builder(context, token).buildAsync().await()
            controller = built
            built.addListener(playerListener)
        }
    }

    private fun refreshQueueMetadataFromDb() {
        if (queueTracks.isEmpty()) return
        val known = database.getAllKnownTracksMap()
        var changed = false
        for (i in queueTracks.indices) {
            val fresh = known[queueTracks[i].id]
            if (fresh != null && fresh != queueTracks[i]) {
                queueTracks[i] = fresh
                changed = true
            }
        }
        if (changed) {
            scope.launch { syncStateFromPlayer() }
        }
    }

    private fun syncStateFromPlayer() {
        val c = controller ?: return
        val index = c.currentMediaItemIndex
        val currentId = c.currentMediaItem?.mediaId
        val activeTrack = queueTracks.getOrNull(index)?.takeIf { it.id == currentId }
            ?: queueTracks.firstOrNull { it.id == currentId }
            ?: currentId?.let { database.getTrack(it) }

        val duration = c.duration.takeIf { it > 0L } ?: activeTrack?.durationMs ?: 0L
        if (duration > 0L && activeTrack?.id == activeEventTrackId && activeEventDurationMs <= 0L) {
            activeEventDurationMs = duration
        }
        val repeat = when (c.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatMode.ALL
            Player.REPEAT_MODE_ONE -> RepeatMode.ONE
            else -> RepeatMode.OFF
        }

        _state.update {
            it.copy(
                currentTrack = activeTrack,
                queue = queueTracks.toList(),
                currentIndex = index,
                isPlaying = c.isPlaying,
                isBuffering = c.playbackState == Player.STATE_BUFFERING,
                positionMs = c.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                shuffleEnabled = c.shuffleModeEnabled,
                repeatMode = repeat,
                errorMessage = if (c.playbackState == Player.STATE_READY) null else it.errorMessage,
            )
        }
    }

    private fun prefetchNextTrack() {
        val c = controller ?: return
        val nextIdx = c.nextMediaItemIndex
        if (nextIdx == androidx.media3.common.C.INDEX_UNSET) return
        val nextTrack = queueTracks.getOrNull(nextIdx) ?: return
        if (nextTrack.isOfflineReady) return

        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            delay(1_500L)
            runCatching {
                streamResolver.resolveStream(nextTrack.id, nextTrack.localPath)
            }
        }
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                val c = controller
                if (c != null && c.isPlaying) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val dur = c.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    if (pos != _state.value.positionMs || dur != _state.value.durationMs) {
                        _state.update {
                            it.copy(
                                positionMs = pos,
                                durationMs = dur,
                            )
                        }
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopPositionTicker() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun Track.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album.ifBlank { null })
            .setArtworkUri(thumbnailUrl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) })
            .build()

        val localFile = localPath?.takeIf { isOfflineReady }?.let { File(it) }
        val builder = MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(metadata)

        if (localFile != null && localFile.exists() && localFile.length() > 0L) {
            builder.setUri(Uri.fromFile(localFile))
        } else {
            builder
                .setUri(PlaybackService.trackUri(id))
                .setMimeType(MimeTypes.APPLICATION_M3U8)
        }

        return builder.build()
    }
}
