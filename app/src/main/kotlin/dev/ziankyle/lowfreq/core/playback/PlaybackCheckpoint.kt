package dev.ziankyle.lowfreq.core.playback

import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.serialization.Serializable

/** Local metadata only; streaming URLs and offline file paths are never persisted here. */
@Serializable
internal data class PlaybackCheckpoint(
    val queue: List<Track>,
    val index: Int,
    val positionMs: Long,
    val sourceLabel: String,
    val shuffleEnabled: Boolean,
    val repeatMode: String,
) {
    fun isValid(): Boolean = index in queue.indices && positionMs >= 0L

    companion object {
        fun from(state: PlaybackUiState): PlaybackCheckpoint? {
            if (state.currentTrack == null || state.currentIndex !in state.queue.indices ||
                state.queue[state.currentIndex].id != state.currentTrack.id) return null
            return PlaybackCheckpoint(
                queue = state.queue.map {
                    it.copy(
                        localPath = null,
                        downloadStatus = DownloadStatus.NONE,
                        downloadProgress = 0,
                        fileSizeBytes = 0,
                    )
                },
                index = state.currentIndex,
                positionMs = state.positionMs.coerceAtLeast(0L),
                sourceLabel = state.sourceLabel,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode.name,
            )
        }
    }
}
