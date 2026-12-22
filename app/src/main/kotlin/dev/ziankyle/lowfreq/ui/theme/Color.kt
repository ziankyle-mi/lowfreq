package dev.ziankyle.lowfreq.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
data class LowfreqColors(
    val ground: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceSubtle: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val inkInverse: Color,
    val accent: Color,
    val accentSoft: Color,
    val isDark: Boolean,
)

val VoidPalette = LowfreqColors(
    ground = Color(0xFF0B0B0C),
    surface = Color(0xFF131315),
    surfaceElevated = Color(0xFF19191C),
    surfaceSubtle = Color(0xFF161618),
    hairline = Color(0xFF212124),
    inkPrimary = Color(0xFFECEAE3),
    inkSecondary = Color(0xFFA09C94),
    inkMuted = Color(0xFF63605A),
    inkInverse = Color(0xFF0B0B0C),
    accent = Color(0xFFC24732),
    accentSoft = Color(0x26C24732),
    isDark = true,
)

val PaperPalette = LowfreqColors(
    ground = Color(0xFFF7F6F2),
    surface = Color(0xFFEFEDE7),
    surfaceElevated = Color(0xFFE7E4DC),
    surfaceSubtle = Color(0xFFF1EFE9),
    hairline = Color(0xFFDFDDD4),
    inkPrimary = Color(0xFF161614),
    inkSecondary = Color(0xFF66635B),
    inkMuted = Color(0xFF97938A),
    inkInverse = Color(0xFFF7F6F2),
    accent = Color(0xFFB33E2A),
    accentSoft = Color(0x1FB33E2A),
    isDark = false,
)
