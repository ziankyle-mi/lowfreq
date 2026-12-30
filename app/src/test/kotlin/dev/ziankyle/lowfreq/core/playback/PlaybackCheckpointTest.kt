package dev.ziankyle.lowfreq.core.playback

import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.RepeatMode
import dev.ziankyle.lowfreq.core.model.Track
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PlaybackCheckpointTest {
    private val first = Track("abcdefghijk", "First", "Artist")
    private val second = Track("lmnopqrstuv", "Second", "Artist",
        downloadStatus = DownloadStatus.COMPLETE, localPath = "/offline/track.aac",
        fileSizeBytes = 400L)

    @Test fun preservesQueuePositionAndModesWithoutStaleFiles() {
        val checkpoint = requireNotNull(PlaybackCheckpoint.from(
            PlaybackUiState(currentTrack = second, queue = listOf(first, second),
                currentIndex = 1, positionMs = 23_000L, shuffleEnabled = true,
                repeatMode = RepeatMode.ALL, sourceLabel = "archive"),
        ))
        val decoded = Json.decodeFromString<PlaybackCheckpoint>(Json.encodeToString(checkpoint))
        assertEquals(listOf(first.id, second.id), decoded.queue.map { it.id })
        assertEquals(1, decoded.index)
        assertEquals(23_000L, decoded.positionMs)
        assertTrue(decoded.shuffleEnabled)
        assertEquals("ALL", decoded.repeatMode)
        assertEquals("archive", decoded.sourceLabel)
        assertNull(decoded.queue[1].localPath)
        assertEquals(DownloadStatus.NONE, decoded.queue[1].downloadStatus)
        assertTrue(decoded.isValid())
    }

    @Test fun ignoresEmptyOrInconsistentQueue() {
        assertNull(PlaybackCheckpoint.from(PlaybackUiState()))
        assertNull(PlaybackCheckpoint.from(PlaybackUiState(
            currentTrack = second, queue = listOf(first), currentIndex = 0)))
    }
}
