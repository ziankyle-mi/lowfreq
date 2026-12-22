package dev.ziankyle.lowfreq.core.security

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.File

/**
 * Defense-in-depth validation and allowlisting for lowfreq:
 * - Strict videoId format to prevent path traversal & URI injection
 * - Canonical storage boundary check for offline downloads
 * - HTTPS-only allowlisted remote host checks (anti-SSRF / anti-cleartext)
 * - Magic-byte inspection for downloaded WebM/Opus & MP4/M4A audio files
 * - Safe text sanitization & length caps for user inputs
 */
object SecurityGuard {

    private val VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{8,16}$")
    private val ALLOWED_EXACT_HOSTS = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "lrclib.net",
        "i.ytimg.com",
        "yt3.ggpht.com",
        "lh3.googleusercontent.com",
    )
    private val ALLOWED_SUFFIX_HOSTS = listOf(
        ".googlevideo.com",
        ".youtube.com",
        ".ytimg.com",
        ".ggpht.com",
        ".googleusercontent.com",
    )

    const val MAX_AUDIO_DOWNLOAD_BYTES: Long = 120L * 1024L * 1024L
    const val MAX_PLAYLIST_NAME_LEN: Int = 80
    const val MAX_SEARCH_QUERY_LEN: Int = 120

    fun isValidVideoId(videoId: String): Boolean =
        VIDEO_ID_REGEX.matches(videoId)

    fun isAllowedRemoteUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.toHttpUrlOrNull() ?: return false
        if (parsed.scheme != "https") return false
        val host = parsed.host.lowercase()
        if (isPrivateOrLoopbackHost(host)) return false
        if (host in ALLOWED_EXACT_HOSTS) return true
        return ALLOWED_SUFFIX_HOSTS.any { host.endsWith(it) && host.length > it.length }
    }

    fun isPrivateOrLoopbackHost(host: String): Boolean {
        val h = host.lowercase().trim('[', ']')
        if (h == "localhost" || h.endsWith(".local") || h == "::1" || h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd")) {
            return true
        }
        val parts = h.split('.')
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            val a = parts[0].toInt()
            val b = parts[1].toInt()
            return a == 10 ||
                a == 127 ||
                a == 0 ||
                (a == 169 && b == 254) ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168)
        }
        return false
    }

    fun safeOfflineFile(downloadsDir: File, videoId: String, extension: String): File {
        require(isValidVideoId(videoId)) { "Invalid track identifier" }
        val safeExt = when (extension.lowercase()) {
            "aac" -> "aac"
            "webm" -> "webm"
            "m4a" -> "m4a"
            else -> throw IllegalArgumentException("Unsupported audio extension: $extension")
        }
        val baseCanonical = downloadsDir.canonicalFile
        val target = File(baseCanonical, "$videoId.$safeExt").canonicalFile
        require(target.parentFile == baseCanonical) { "Path traversal blocked" }
        return target
    }

    fun isWithinDirectory(baseDir: File, candidatePath: String): Boolean {
        return runCatching {
            val base = baseDir.canonicalFile
            val candidate = File(candidatePath).canonicalFile
            candidate.path.startsWith(base.path + File.separator)
        }.getOrDefault(false)
    }

    /**
     * Validates real audio container magic bytes so corrupted HTML error pages
     * or spoofed payloads are never saved as offline tracks.
     * - WebM/Matroska (Opus): 1A 45 DF A3
     * - MP4/M4A (ISO BMFF): 'f','t','y','p' at bytes 4..7
     * - Ogg (Opus/Vorbis): 'O','g','g','S'
     * - HLS AAC segments: ID3 tag ('I','D','3') or ADTS syncword (FF F1 / FF F9)
     * - MPEG-TS sync byte: 0x47
     */
    fun hasValidAudioMagicBytes(header: ByteArray, length: Int = header.size): Boolean {
        if (length < 8) return false
        val isEbml = header[0] == 0x1A.toByte() &&
            header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() &&
            header[3] == 0xA3.toByte()
        val isIsoBmff = header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
        val isOgg = header[0] == 'O'.code.toByte() &&
            header[1] == 'g'.code.toByte() &&
            header[2] == 'g'.code.toByte() &&
            header[3] == 'S'.code.toByte()
        val isId3 = header[0] == 'I'.code.toByte() &&
            header[1] == 'D'.code.toByte() &&
            header[2] == '3'.code.toByte()
        val isAdts = header[0] == 0xFF.toByte() &&
            ((header[1].toInt() and 0xF6) == 0xF0)
        val isMpegTs = header[0] == 0x47.toByte()
        return isEbml || isIsoBmff || isOgg || isId3 || isAdts || isMpegTs
    }

    fun sanitizeText(raw: String, maxLength: Int): String =
        raw.replace(Regex("[\\p{Cntrl}&&[^\n\t]]"), "")
            .trim()
            .take(maxLength)
}
