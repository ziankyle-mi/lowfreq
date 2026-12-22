package dev.ziankyle.lowfreq.core.data.stream

import dev.ziankyle.lowfreq.core.model.formatDuration
import dev.ziankyle.lowfreq.core.model.formatMonoTime
import dev.ziankyle.lowfreq.core.model.formatStorageSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamAndFormatTest {

    @Test
    fun parsesInnerTubeDurations() {
        assertEquals(151_000L, InnerTubeClient.parseDurationText("2:31"))
        assertEquals(3_661_000L, InnerTubeClient.parseDurationText("1:01:01"))
        assertNull(InnerTubeClient.parseDurationText("Live"))
        assertNull(InnerTubeClient.parseDurationText("3:xx"))
    }

    @Test
    fun upgradesThumbnailDimensions() {
        val src = "https://lh3.googleusercontent.com/abc=w60-h60-l90-rj"
        assertEquals(
            "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj",
            InnerTubeClient.upgradeThumbSize(src),
        )
    }

    @Test
    fun formatsDisplayTimesAndStorage() {
        assertEquals("2:31", formatDuration(151_000L))
        assertEquals("02:31", formatMonoTime(151_000L))
        assertEquals("0 mb", formatStorageSize(0L))
        assertEquals("10 mb", formatStorageSize(10L * 1024L * 1024L))
    }
}
