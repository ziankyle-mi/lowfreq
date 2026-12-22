package dev.ziankyle.lowfreq.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SecurityGuardTest {

    @Test
    fun validatesVideoIdsAndRejectsTraversal() {
        assertTrue(SecurityGuard.isValidVideoId("dQw4w9WgXcQ"))
        assertTrue(SecurityGuard.isValidVideoId("Istt2aXmWFg"))
        assertTrue(SecurityGuard.isValidVideoId("abc_123-XYZ"))

        assertFalse(SecurityGuard.isValidVideoId(""))
        assertFalse(SecurityGuard.isValidVideoId("../secret"))
        assertFalse(SecurityGuard.isValidVideoId("abc/def12345"))
        assertFalse(SecurityGuard.isValidVideoId("short"))
        assertFalse(SecurityGuard.isValidVideoId("way_too_long_video_id_12345"))
        assertFalse(SecurityGuard.isValidVideoId("id;rm -rf /"))
    }

    @Test
    fun enforcesHttpsAllowlistAndBlocksSsrf() {
        assertTrue(SecurityGuard.isAllowedRemoteUrl("https://music.youtube.com/youtubei/v1/search"))
        assertTrue(SecurityGuard.isAllowedRemoteUrl("https://rr8---sn-2aqu-hoasz.googlevideo.com/videoplayback"))
        assertTrue(SecurityGuard.isAllowedRemoteUrl("https://lrclib.net/api/get?track_name=Seigfried"))
        assertTrue(SecurityGuard.isAllowedRemoteUrl("https://lh3.googleusercontent.com/abc=w544-h544"))

        // Cleartext HTTP blocked
        assertFalse(SecurityGuard.isAllowedRemoteUrl("http://music.youtube.com/youtubei/v1/search"))
        // Private/loopback/metadata SSRF targets blocked
        assertFalse(SecurityGuard.isAllowedRemoteUrl("https://127.0.0.1/admin"))
        assertFalse(SecurityGuard.isAllowedRemoteUrl("https://169.254.169.254/latest/meta-data/"))
        assertFalse(SecurityGuard.isAllowedRemoteUrl("https://192.168.1.1/"))
        assertFalse(SecurityGuard.isAllowedRemoteUrl("https://localhost/test"))
        // Unrelated arbitrary domains blocked
        assertFalse(SecurityGuard.isAllowedRemoteUrl("https://evil-youtube.com.attacker.io/stream"))
        assertFalse(SecurityGuard.isAllowedRemoteUrl("file:///etc/passwd"))
    }

    @Test
    fun checksSafeOfflineFilePath() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "lowfreq_sec_test").apply { mkdirs() }
        try {
            val file = SecurityGuard.safeOfflineFile(tempDir, "Istt2aXmWFg", "webm")
            assertEquals("Istt2aXmWFg.webm", file.name)
            assertTrue(SecurityGuard.isWithinDirectory(tempDir, file.absolutePath))
            assertFalse(SecurityGuard.isWithinDirectory(tempDir, File(tempDir.parentFile, "escape.webm").absolutePath))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun validatesAudioMagicBytesAndRejectsHtml() {
        val webmHeader = byteArrayOf(0x1A, 0x45, 0xDF.toByte(), 0xA3.toByte(), 0x01, 0x00, 0x00, 0x00)
        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte())
        val oggHeader = "OggS\u0000\u0002\u0000\u0000".toByteArray()
        val id3AacHeader = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x00, 0x00, 0x00)
        val adtsHeader = byteArrayOf(0xFF.toByte(), 0xF1.toByte(), 0x50, 0x80.toByte(), 0x02, 0x1F, 0xFC.toByte(), 0x00)
        val htmlSpoof = "<!DOCTYPE html><html>403</html>".toByteArray()

        assertTrue(SecurityGuard.hasValidAudioMagicBytes(webmHeader))
        assertTrue(SecurityGuard.hasValidAudioMagicBytes(mp4Header))
        assertTrue(SecurityGuard.hasValidAudioMagicBytes(oggHeader))
        assertTrue(SecurityGuard.hasValidAudioMagicBytes(id3AacHeader))
        assertTrue(SecurityGuard.hasValidAudioMagicBytes(adtsHeader))
        assertFalse(SecurityGuard.hasValidAudioMagicBytes(htmlSpoof))
        assertFalse(SecurityGuard.hasValidAudioMagicBytes(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun sanitizesControlCharsAndClampsLength() {
        assertEquals("Late night drive", SecurityGuard.sanitizeText("  Late \u0000night\u0007 drive  ", 80))
        assertEquals("abcde", SecurityGuard.sanitizeText("abcdefghij", 5))
    }
}
