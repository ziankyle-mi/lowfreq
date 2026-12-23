package dev.ziankyle.lowfreq.ui.theme

import androidx.compose.ui.graphics.Color
import dev.ziankyle.lowfreq.core.model.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class AppThemePaletteTest {

    @Test
    fun allTenJapaneseThemesAndTwoCoreThemesAreDefined() {
        val japanese = AppTheme.entries.filter { it.isJapaneseSet }
        val core = AppTheme.entries.filter { !it.isJapaneseSet }
        assertEquals(10, japanese.size)
        assertEquals(2, core.size)
        japanese.forEach { theme ->
            assertTrue("${theme.name} must have kanji", !theme.kanji.isNullOrBlank())
        }
    }

    @Test
    fun allPalettesMeetContrastAndSpecimenInvariants() {
        AppTheme.entries.forEach { theme ->
            val palette = paletteFor(theme)
            assertEquals("${theme.name} isDark mismatch", theme.isDark, palette.isDark)
            assertEquals("${theme.name} must have 4 stops", 4, palette.specimenStops.size)
            assertEquals("${theme.name} must have 4 hex labels", 4, palette.shadeHexes.size)

            val primaryRatio = contrastRatio(palette.inkPrimary, palette.ground)
            val secondaryRatio = contrastRatio(palette.inkSecondary, palette.ground)
            val accentRatio = contrastRatio(palette.accent, palette.ground)
            val inverseOnPrimary = contrastRatio(palette.inkInverse, palette.inkPrimary)

            assertTrue(
                "${theme.name} inkPrimary contrast too low: %.2f".format(primaryRatio),
                primaryRatio >= 7.0,
            )
            assertTrue(
                "${theme.name} inkSecondary contrast too low: %.2f".format(secondaryRatio),
                secondaryRatio >= 4.5,
            )
            val accentMin = if (theme.isJapaneseSet) 4.5 else 3.8
            assertTrue(
                "${theme.name} accent contrast too low: %.2f".format(accentRatio),
                accentRatio >= accentMin,
            )
            assertTrue(
                "${theme.name} inkInverse on inkPrimary contrast too low: %.2f".format(inverseOnPrimary),
                inverseOnPrimary >= 7.0,
            )
            val stops = palette.specimenStops.map { it.first }
            assertEquals("${theme.name} stops must start at 0f", 0f, stops.first())
            assertEquals("${theme.name} stops must end at 1f", 1f, stops.last())
            assertTrue(
                "${theme.name} stops must be strictly ascending",
                stops.zipWithNext().all { (a, b) -> a < b },
            )
        }
    }

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(c: Color): Double {
        fun channel(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }
}
