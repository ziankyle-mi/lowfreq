package dev.ziankyle.lowfreq.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import dev.ziankyle.lowfreq.core.model.ThemePolarity

val LocalLowfreqColors = staticCompositionLocalOf { VoidPalette }
val LocalReducedMotion = staticCompositionLocalOf { false }

object LowfreqMotion {
    val EaseOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val MicroMs = 130
    const val SettleMs = 220
    const val PolarityMs = 240

    /** Material 3 Standard physics-based spring specs (no cartoon overshoot, interruptible). */
    val StandardSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )
    val QuickSpring = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )
}

@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
}

@Composable
private fun animateToken(target: Color, reducedMotion: Boolean, label: String): Color =
    if (reducedMotion) {
        target
    } else {
        animateColorAsState(
            targetValue = target,
            animationSpec = tween(LowfreqMotion.PolarityMs, easing = LowfreqMotion.EaseOut),
            label = label,
        ).value
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LowfreqTheme(
    polarity: ThemePolarity = ThemePolarity.VOID,
    content: @Composable () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val target = when (polarity) {
        ThemePolarity.VOID -> VoidPalette
        ThemePolarity.PAPER -> PaperPalette
    }

    val colors = LowfreqColors(
        ground = animateToken(target.ground, reducedMotion, "ground"),
        surface = animateToken(target.surface, reducedMotion, "surface"),
        surfaceElevated = animateToken(target.surfaceElevated, reducedMotion, "surfaceElevated"),
        surfaceSubtle = animateToken(target.surfaceSubtle, reducedMotion, "surfaceSubtle"),
        hairline = animateToken(target.hairline, reducedMotion, "hairline"),
        inkPrimary = animateToken(target.inkPrimary, reducedMotion, "inkPrimary"),
        inkSecondary = animateToken(target.inkSecondary, reducedMotion, "inkSecondary"),
        inkMuted = animateToken(target.inkMuted, reducedMotion, "inkMuted"),
        inkInverse = animateToken(target.inkInverse, reducedMotion, "inkInverse"),
        accent = animateToken(target.accent, reducedMotion, "accent"),
        accentSoft = animateToken(target.accentSoft, reducedMotion, "accentSoft"),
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

    val rippleConfig = RippleConfiguration(
        color = colors.inkPrimary,
        rippleAlpha = RippleAlpha(
            draggedAlpha = 0.12f,
            focusedAlpha = 0.10f,
            hoveredAlpha = 0.06f,
            pressedAlpha = 0.10f,
        ),
    )

    CompositionLocalProvider(
        LocalLowfreqColors provides colors,
        LocalReducedMotion provides reducedMotion,
        LocalRippleConfiguration provides rippleConfig,
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = LowfreqTypography,
            content = content,
        )
    }
}

val lowfreqColors: LowfreqColors
    @Composable get() = LocalLowfreqColors.current
