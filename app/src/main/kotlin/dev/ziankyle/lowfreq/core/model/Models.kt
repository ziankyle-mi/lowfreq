package dev.ziankyle.lowfreq.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val thumbnailUrl: String = "",
    val isExplicit: Boolean = false,
    val isLiked: Boolean = false,
    val downloadStatus: DownloadStatus = DownloadStatus.NONE,
    val downloadProgress: Int = 0,
    val localPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val addedAt: Long = 0L,
    val lastPlayedAt: Long = 0L,
) {
    val isOfflineReady: Boolean
        get() = downloadStatus == DownloadStatus.COMPLETE && !localPath.isNullOrBlank()
}

@Serializable
enum class DownloadStatus {
    NONE,
    QUEUED,
    DOWNLOADING,
    COMPLETE,
    FAILED,
}

@Immutable
@Serializable
data class Playlist(
    val id: Long,
    val name: String,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val trackCount: Int = 0,
    val coverUrl: String? = null,
)

@Immutable
@Serializable
data class LyricLine(
    val timeMs: Long,
    val text: String,
)

@Immutable
@Serializable
data class LyricsData(
    val trackId: String,
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLyrics: String = "",
    val source: String = "lrclib",
) {
    val hasSynced: Boolean get() = syncedLines.isNotEmpty()
    val hasAny: Boolean get() = syncedLines.isNotEmpty() || plainLyrics.isNotBlank()
}

@Immutable
@Serializable
data class ResolvedStream(
    val url: String,
    val mimeType: String,
    val bitrateKbps: Int,
    val source: String,
    val expiresAtMs: Long,
    val userAgent: String = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
    val contentLength: Long = -1L,
)

enum class ThemePolarity {
    VOID,
    PAPER,
}

enum class AppTheme(
    val displayName: String,
    val subtitle: String,
    val kanji: String? = null,
    val isDark: Boolean,
    val isJapaneseSet: Boolean = false,
) {
    VOID(
        displayName = "void",
        subtitle = "obsidian",
        isDark = true,
    ),
    PAPER(
        displayName = "paper",
        subtitle = "archival",
        isDark = false,
    ),
    SHINONOME(
        displayName = "shinonome",
        subtitle = "daybreak",
        kanji = "東雲",
        isDark = true,
        isJapaneseSet = true,
    ),
    TOKIWA(
        displayName = "tokiwa",
        subtitle = "evergreen",
        kanji = "常磐",
        isDark = true,
        isJapaneseSet = true,
    ),
    BOTAN(
        displayName = "botan",
        subtitle = "tree peony",
        kanji = "牡丹",
        isDark = true,
        isJapaneseSet = true,
    ),
    SHIRAYUKI(
        displayName = "shirayuki",
        subtitle = "fresh snow",
        kanji = "白雪",
        isDark = false,
        isJapaneseSet = true,
    ),
    HOTARU(
        displayName = "hotaru",
        subtitle = "firefly",
        kanji = "蛍",
        isDark = true,
        isJapaneseSet = true,
    ),
    SUMIRE(
        displayName = "sumire",
        subtitle = "violet",
        kanji = "菫",
        isDark = false,
        isJapaneseSet = true,
    ),
    MOMIJI(
        displayName = "momiji",
        subtitle = "autumn maple",
        kanji = "紅葉",
        isDark = true,
        isJapaneseSet = true,
    ),
    KUROSHIO(
        displayName = "kuroshio",
        subtitle = "black current",
        kanji = "黒潮",
        isDark = true,
        isJapaneseSet = true,
    ),
    TOKI(
        displayName = "toki",
        subtitle = "crested ibis",
        kanji = "朱鷺",
        isDark = false,
        isJapaneseSet = true,
    ),
    KINTSUGI(
        displayName = "kintsugi",
        subtitle = "gold repair",
        kanji = "金継ぎ",
        isDark = true,
        isJapaneseSet = true,
    ),
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

@Immutable
data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sourceLabel: String = "quick picks",
    val errorMessage: String? = null,
    val sleepRemainingMs: Long = 0L,
    val playWhenReady: Boolean = false,
) {
    val transportPlaying: Boolean get() = isPlaying || (isBuffering && playWhenReady)
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

fun formatMonoTime(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%02d:%02d".format(minutes, seconds)
}

fun formatStorageSize(bytes: Long): String {
    if (bytes <= 0L) return "0 mb"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) {
        "%.2f gb".format(mb / 1024.0)
    } else {
        "%.0f mb".format(mb)
    }
}
