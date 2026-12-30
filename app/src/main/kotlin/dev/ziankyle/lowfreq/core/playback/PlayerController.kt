package dev.ziankyle.lowfreq.core.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.SystemClock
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class PlayerController(
    private val context: Context,
    private val database: LowfreqDatabase,
    private val streamResolver: StreamResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private val connectionLock = Mutex()
    private val checkpointPreferences = context.getSharedPreferences("playback_checkpoint", Context.MODE_PRIVATE)
    private var lastCheckpoint: PlaybackCheckpoint? = null
    private var lastCheckpointAt = 0L
    private var restoredAwaitingPlay = false
    private var sleepJob: Job? = null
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
                if (restoredAwaitingPlay) {
                    restoredAwaitingPlay = false
                    _state.value.currentTrack?.let(::beginTrackedPlay)
                }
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

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            syncStateFromPlayer()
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
            if (restoredAwaitingPlay && controller?.isPlaying != true) return
            if (trackId == activeEventTrackId) return
            val track = queueTracks.firstOrNull { it.id == trackId }
                ?: database.getTrack(trackId)
                ?: return
            beginTrackedPlay(track)
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            syncStateFromPlayer()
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
            if (activeId != null && activeId != lastAutoRetriedId && c.playWhenReady) {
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
                    errorMessage = when (error.errorCode) {
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT -> "connection lost · check internet"
                        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "offline file missing"
                        else -> "could not play this track"
                    },
                )
            }
        }
    }

    init {
        scope.launch {
            database.changes.collect {
                val known = withContext(Dispatchers.IO) { database.getAllKnownTracksMap() }
                refreshQueueMetadataFromDb(known)
            }
        }
    }

    fun connect() {
        scope.launch { connectAndWait() }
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
            restoredAwaitingPlay = false
            lastAutoRetriedId = null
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
        if (_state.value.errorMessage != null) {
            retryPlayback()
        } else if (c.playWhenReady && c.playbackState != Player.STATE_IDLE && c.playbackState != Player.STATE_ENDED) {
            c.pause()
        } else {
            if (c.volume < 1f) c.volume = 1f
            if (c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
            c.play()
        }
    }

    fun retryPlayback() {
        val c = controller ?: return
        val id = c.currentMediaItem?.mediaId ?: return
        streamResolver.invalidate(id)
        lastAutoRetriedId = null
        _state.update { it.copy(errorMessage = null, isBuffering = true) }
        c.prepare()
        c.play()
    }

    fun setSleepTimer(minutes: Int) {
        if (minutes !in listOf(0, 15, 30, 60)) return
        sleepJob?.cancel()
        if (minutes == 0) {
            _state.update { it.copy(sleepRemainingMs = 0L) }
            return
        }
        val deadline = SystemClock.elapsedRealtime() + minutes * 60_000L
        sleepJob = scope.launch {
            while (isActive) {
                val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                _state.update { it.copy(sleepRemainingMs = remaining) }
                if (remaining == 0L) {
                    controller?.pause()
                    return@launch
                }
                delay(minOf(1000L, remaining))
            }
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
            if (index in queueTracks.indices) queueTracks.removeAt(index)
            c.removeMediaItem(index)
            syncStateFromPlayer()
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    private suspend fun connectAndWait() = connectionLock.withLock {
        if (controller != null) return@withLock
        runCatching {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val built = MediaController.Builder(context, token).buildAsync().await()
            if (built.mediaItemCount == 0) {
                val saved = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = checkpointPreferences.getString("queue", null) ?: return@runCatching null
                        Json.decodeFromString<PlaybackCheckpoint>(raw).takeIf { it.isValid() }
                    }.getOrNull()?.let { checkpoint ->
                        val known = database.getAllKnownTracksMap()
                        checkpoint.copy(queue = checkpoint.queue.map { known[it.id] ?: it })
                    }
                }
                if (saved != null) {
                    queueTracks.addAll(saved.queue)
                    restoredAwaitingPlay = true
                    built.pause()
                    built.setMediaItems(saved.queue.map { it.toMediaItem() }, saved.index, saved.positionMs)
                    built.shuffleModeEnabled = saved.shuffleEnabled
                    built.repeatMode = when (saved.repeatMode) {
                        RepeatMode.ALL.name -> Player.REPEAT_MODE_ALL
                        RepeatMode.ONE.name -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    _state.update { it.copy(sourceLabel = saved.sourceLabel) }
                }
            }
            controller = built
            built.addListener(playerListener)
            syncStateFromPlayer()
            if (built.isPlaying) startPositionTicker()
        }
        Unit
    }

    private fun refreshQueueMetadataFromDb(known: Map<String, Track>) {
        if (queueTracks.isEmpty()) return
        var changed = false
        val c = controller
        for (i in queueTracks.indices) {
            val previous = queueTracks[i]
            val fresh = known[previous.id]
            if (fresh != null && fresh != previous) {
                queueTracks[i] = fresh
                changed = true
                // Do not interrupt the audible track; regenerate future sources if a file was removed.
                if (previous.localPath != fresh.localPath && c != null &&
                    i < c.mediaItemCount && i != c.currentMediaItemIndex) {
                    c.replaceMediaItem(i, fresh.toMediaItem())
                }
            }
        }
        if (changed) syncStateFromPlayer()
    }

    private fun persistCheckpoint() {
        val checkpoint = PlaybackCheckpoint.from(_state.value)
        if (checkpoint == lastCheckpoint) return
        lastCheckpoint = checkpoint
        lastCheckpointAt = SystemClock.elapsedRealtime()
        val editor = checkpointPreferences.edit()
        if (checkpoint == null) editor.remove("queue")
        else editor.putString("queue", Json.encodeToString(checkpoint))
        editor.apply()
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
                playWhenReady = c.playWhenReady,
                isBuffering = c.playbackState == Player.STATE_BUFFERING,
                positionMs = c.currentPosition.coerceAtLeast(0L),
                durationMs = duration,
                shuffleEnabled = c.shuffleModeEnabled,
                repeatMode = repeat,
                errorMessage = if (c.playbackState == Player.STATE_READY) null else it.errorMessage,
            )
        }
        persistCheckpoint()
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
                    if (SystemClock.elapsedRealtime() - lastCheckpointAt >= 5000L) persistCheckpoint()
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
