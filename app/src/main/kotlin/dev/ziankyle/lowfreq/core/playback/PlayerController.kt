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
    private val queueTracks = mutableListOf<Track>()

    fun setActiveListeningMode(mode: String) {
        activeListeningMode = mode
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncStateFromPlayer()
            if (isPlaying) {
                startPositionTicker()
                prefetchNextTrack()
            } else {
                stopPositionTicker()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncStateFromPlayer()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncStateFromPlayer()
            prefetchNextTrack()
            val trackId = mediaItem?.mediaId ?: return
            val track = queueTracks.firstOrNull { it.id == trackId }
                ?: database.getTrack(trackId)
                ?: return
            scope.launch(Dispatchers.IO) {
                database.markPlayed(track, activeListeningMode)
            }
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

            c.setMediaItems(mediaItems, startIndex, 0L)
            c.prepare()
            c.play()
            syncStateFromPlayer()

            launch(Dispatchers.IO) {
                database.markPlayed(track, activeListeningMode)
            }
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
