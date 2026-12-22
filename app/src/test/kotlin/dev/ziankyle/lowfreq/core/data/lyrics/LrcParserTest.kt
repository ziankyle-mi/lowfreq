package dev.ziankyle.lowfreq.core.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesSyncedTimestampsAndSorts() {
        val raw = """
            [00:12.50] Second line
            [00:05.10] First line
            [01:02.005] Third line
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(3, lines.size)
        assertEquals(5_100L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(12_500L, lines[1].timeMs)
        assertEquals("Second line", lines[1].text)
        assertEquals(62_005L, lines[2].timeMs)
        assertEquals("Third line", lines[2].text)
    }

    @Test
    fun expandsMultipleTimestampsOnSingleLine() {
        val raw = "[00:10.00][01:20.50] Repeated chorus"
        val lines = LrcParser.parse(raw)
        assertEquals(2, lines.size)
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals(80_500L, lines[1].timeMs)
        assertEquals("Repeated chorus", lines[1].text)
    }

    @Test
    fun ignoresMetadataTagsAndEmptyLines() {
        val raw = """
            [ar:Frank Ocean]
            [ti:Seigfried]
            [00:15.00]
            [00:18.25] The markings on your surface
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(1, lines.size)
        assertEquals(18_250L, lines[0].timeMs)
    }

    @Test
    fun resolvesActiveIndexCorrectly() {
        val lines = LrcParser.parse(
            """
            [00:10.00] Line one
            [00:20.00] Line two
            [00:35.00] Line three
            """.trimIndent(),
        )

        assertEquals(-1, LrcParser.activeIndexAt(lines, 5_000L))
        assertEquals(0, LrcParser.activeIndexAt(lines, 10_000L))
        assertEquals(0, LrcParser.activeIndexAt(lines, 19_999L))
        assertEquals(1, LrcParser.activeIndexAt(lines, 20_000L))
        assertEquals(2, LrcParser.activeIndexAt(lines, 99_000L))
    }

    @Test
    fun returnsEmptyOnBlankInput() {
        assertTrue(LrcParser.parse("   \n  ").isEmpty())
    }
}
