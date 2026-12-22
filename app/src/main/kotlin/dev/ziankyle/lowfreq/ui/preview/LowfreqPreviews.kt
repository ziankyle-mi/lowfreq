package dev.ziankyle.lowfreq.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.data.lyrics.LrcParser
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.Playlist
import dev.ziankyle.lowfreq.core.model.RepeatMode
import dev.ziankyle.lowfreq.core.model.ThemePolarity
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.ui.LowfreqUiState
import dev.ziankyle.lowfreq.ui.home.HomeScreen
import dev.ziankyle.lowfreq.ui.library.LibraryScreen
import dev.ziankyle.lowfreq.ui.player.NowPlayingOverlay
import dev.ziankyle.lowfreq.ui.search.SearchScreen
import dev.ziankyle.lowfreq.ui.theme.LowfreqTheme
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

private val sampleTracks = listOf(
    Track(
        id = "trk_01",
        title = "1995",
        artist = "Freddie Gibbs, The Alchemist",
        album = "Alfredo",
        durationMs = 151_000L,
        isExplicit = true,
        isLiked = true,
        downloadStatus = DownloadStatus.COMPLETE,
        downloadProgress = 100,
        localPath = "/local/1995.webm",
        fileSizeBytes = 4_200_000L,
    ),
    Track(
        id = "trk_02",
        title = "Seigfried",
        artist = "Frank Ocean",
        album = "Blonde",
        durationMs = 335_000L,
        isLiked = true,
        downloadStatus = DownloadStatus.COMPLETE,
        downloadProgress = 100,
        localPath = "/local/seigfried.webm",
        fileSizeBytes = 6_800_000L,
    ),
    Track(
        id = "trk_03",
        title = "Midnight Train",
        artist = "Earl Sweatshirt",
        album = "Some Rap Songs",
        durationMs = 198_000L,
        isExplicit = true,
        downloadStatus = DownloadStatus.DOWNLOADING,
        downloadProgress = 64,
    ),
    Track(
        id = "trk_04",
        title = "Figaro",
        artist = "Madvillain",
        album = "Madvillainy",
        durationMs = 145_000L,
        isExplicit = true,
    ),
    Track(
        id = "trk_05",
        title = "Stone In Focus",
        artist = "Aphex Twin",
        album = "Selected Ambient Works II",
        durationMs = 611_000L,
        isLiked = true,
    ),
)

private val samplePlaylists = listOf(
    Playlist(id = 1L, name = "Late night drive", trackCount = 24),
    Playlist(id = 2L, name = "Gym rotation", trackCount = 19),
    Playlist(id = 3L, name = "Study / quiet", trackCount = 31),
)

private val sampleUiState = LowfreqUiState(
    polarity = ThemePolarity.VOID,
    selectedMood = "all",
    quickPicks = sampleTracks,
    recentTracks = sampleTracks,
    isLoadingHome = false,
    likedTracks = sampleTracks.filter { it.isLiked },
    downloadedTracks = sampleTracks.filter { it.downloadStatus != DownloadStatus.NONE },
    totalOfflineBytes = 410L * 1024L * 1024L,
    playlists = samplePlaylists,
    searchHistory = listOf("frank ocean blonde", "madvillainy", "aphex twin"),
)

private val samplePlayback = PlaybackUiState(
    currentTrack = sampleTracks[1],
    queue = sampleTracks,
    currentIndex = 1,
    isPlaying = true,
    positionMs = 102_000L,
    durationMs = 335_000L,
    shuffleEnabled = false,
    repeatMode = RepeatMode.ALL,
    sourceLabel = "quick picks",
)

private val sampleLyrics = LyricsData(
    trackId = "trk_02",
    syncedLines = LrcParser.parse(
        """
        [01:30.00] The markings on your surface
        [01:36.00] Flawed crystals hang from your ears
        [01:42.00] I couldn't gauge your fears
        [01:49.00] I can't relate to my peers
        [01:55.00] I'd rather live outside
        """.trimIndent(),
    ),
)

@Preview(
    name = "Home — Void",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
)
@Composable
fun HomeScreenVoidPreview() {
    LowfreqTheme(polarity = ThemePolarity.VOID) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lowfreqColors.ground),
        ) {
            HomeScreen(
                uiState = sampleUiState,
                activeTrackId = "trk_02",
                onSelectMood = {},
                onRefresh = {},
                onTogglePolarity = {},
                onPlayTrack = { _, _, _ -> },
                onTrackMore = {},
                contentBottomPadding = 80.dp,
            )
        }
    }
}

@Preview(
    name = "Now Playing — Void",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
)
@Composable
fun NowPlayingVoidPreview() {
    LowfreqTheme(polarity = ThemePolarity.VOID) {
        NowPlayingOverlay(
            playback = samplePlayback,
            lyrics = sampleLyrics,
            isLoadingLyrics = false,
            onCollapse = {},
            onTogglePlayPause = {},
            onSkipNext = {},
            onSkipPrevious = {},
            onSeek = {},
            onToggleShuffle = {},
            onCycleRepeat = {},
            onToggleLike = {},
            onDownload = {},
            onDeleteDownload = {},
            onJumpToQueue = {},
            onRemoveFromQueue = {},
            onAddToPlaylist = {},
        )
    }
}

@Preview(
    name = "Now Playing — Archival Paper",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
)
@Composable
fun NowPlayingPaperPreview() {
    LowfreqTheme(polarity = ThemePolarity.PAPER) {
        NowPlayingOverlay(
            playback = samplePlayback,
            lyrics = sampleLyrics,
            isLoadingLyrics = false,
            onCollapse = {},
            onTogglePlayPause = {},
            onSkipNext = {},
            onSkipPrevious = {},
            onSeek = {},
            onToggleShuffle = {},
            onCycleRepeat = {},
            onToggleLike = {},
            onDownload = {},
            onDeleteDownload = {},
            onJumpToQueue = {},
            onRemoveFromQueue = {},
            onAddToPlaylist = {},
        )
    }
}

@Preview(
    name = "Archive — Void",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
)
@Composable
fun LibraryScreenVoidPreview() {
    LowfreqTheme(polarity = ThemePolarity.VOID) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lowfreqColors.ground),
        ) {
            LibraryScreen(
                uiState = sampleUiState,
                activeTrackId = "trk_02",
                onCreatePlaylist = {},
                onOpenPlaylist = {},
                onPlayTrack = { _, _, _ -> },
                onTrackMore = {},
                contentBottomPadding = 80.dp,
            )
        }
    }
}

@Preview(
    name = "Search — Void",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
)
@Composable
fun SearchScreenVoidPreview() {
    LowfreqTheme(polarity = ThemePolarity.VOID) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(lowfreqColors.ground),
        ) {
            SearchScreen(
                uiState = sampleUiState.copy(
                    searchQuery = "frank ocean",
                    searchResults = sampleTracks.take(3),
                ),
                activeTrackId = "trk_02",
                onQueryChange = {},
                onSubmitSearch = {},
                onDeleteHistory = {},
                onPlayTrack = { _, _, _ -> },
                onTrackMore = {},
                contentBottomPadding = 80.dp,
            )
        }
    }
}
