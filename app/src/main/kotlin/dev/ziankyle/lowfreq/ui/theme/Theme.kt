package dev.ziankyle.lowfreq.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.ziankyle.lowfreq.core.model.ThemePolarity

val LocalLowfreqColors = staticCompositionLocalOf { VoidPalette }

object LowfreqMotion {
    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val MicroMs = 130
    const val SettleMs = 220
    const val PolarityMs = 240
}

@Composable
private fun animateToken(target: Color, label: String): Color =
    animateColorAsState(
        targetValue = target,
        animationSpec = tween(LowfreqMotion.PolarityMs, easing = LowfreqMotion.EaseOut),
        label = label,
    ).value

@Composable
fun LowfreqTheme(
    polarity: ThemePolarity = ThemePolarity.VOID,
    content: @Composable () -> Unit,
) {
    val target = when (polarity) {
        ThemePolarity.VOID -> VoidPalette
        ThemePolarity.PAPER -> PaperPalette
    }

    val colors = LowfreqColors(
        ground = animateToken(target.ground, "ground"),
        surface = animateToken(target.surface, "surface"),
        surfaceElevated = animateToken(target.surfaceElevated, "surfaceElevated"),
        surfaceSubtle = animateToken(target.surfaceSubtle, "surfaceSubtle"),
        hairline = animateToken(target.hairline, "hairline"),
        inkPrimary = animateToken(target.inkPrimary, "inkPrimary"),
        inkSecondary = animateToken(target.inkSecondary, "inkSecondary"),
        inkMuted = animateToken(target.inkMuted, "inkMuted"),
        inkInverse = animateToken(target.inkInverse, "inkInverse"),
        accent = animateToken(target.accent, "accent"),
        accentSoft = animateToken(target.accentSoft, "accentSoft"),
        isDark = target.isDark,
    )

    val m3Scheme = if (colors.isDark) {
        darkColorScheme(
            primary = colors.inkPrimary,
            onPrimary = colors.inkInverse,
            secondary = colors.inkSecondary,
            onSecondary = colors.inkInverse,
            background = colors.ground,
            onBackground = colors.inkPrimary,
            surface = colors.surface,
            onSurface = colors.inkPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.inkSecondary,
            outline = colors.hairline,
            error = colors.accent,
        )
    } else {
        lightColorScheme(
            primary = colors.inkPrimary,
            onPrimary = colors.inkInverse,
            secondary = colors.inkSecondary,
            onSecondary = colors.inkInverse,
            background = colors.ground,
            onBackground = colors.inkPrimary,
            surface = colors.surface,
            onSurface = colors.inkPrimary,
            surfaceVariant = colors.surfaceElevated,
            onSurfaceVariant = colors.inkSecondary,
            outline = colors.hairline,
            error = colors.accent,
        )
    }

    CompositionLocalProvider(LocalLowfreqColors provides colors) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = LowfreqTypography,
            content = content,
        )
    }
}

val lowfreqColors: LowfreqColors
    @Composable get() = LocalLowfreqColors.current
