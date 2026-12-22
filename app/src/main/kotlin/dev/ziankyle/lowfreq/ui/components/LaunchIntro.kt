package dev.ziankyle.lowfreq.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.ui.theme.InterFamily
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SilkEaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val SmoothDissolve = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/**
 * Silky-smooth 60/120fps cold-launch intro (~1.1s total) built around the Graduated Sub-Bass Disc.
 * Honors Android Reduce Motion (HIG Accessibility) by skipping straight into Home.
 */
@Composable
fun LaunchIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current

    val barProgress = remember { List(6) { Animatable(0f) } }
    val dotProgress = remember { Animatable(0f) }
    val ringProgress = remember { Animatable(0f) }
    val emblemScale = remember { Animatable(0.95f) }
    val wordmarkProgress = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            onFinished()
            return@LaunchedEffect
        }
        // Gentle optical settle of the entire mark
        launch {
            emblemScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = SilkEaseOut),
            )
        }

        // Phase 1: Overlapping bottom-to-top cascade (index 5 heaviest sub-bass -> index 0 top hairline)
        for (step in 0 until 6) {
            val barIdx = 5 - step
            launch {
                delay(40L + step * 44L)
                barProgress[barIdx].animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 360, easing = SilkEaseOut),
                )
            }
        }

        // Phase 2: Vermilion dot bloom + whisper-thin acoustic ring
        launch {
            delay(310L)
            tactile?.introSettle()
            dotProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = SilkEaseOut),
            )
        }
        launch {
            delay(330L)
            ringProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480, easing = SilkEaseOut),
            )
        }

        // Phase 3: Clean wordmark tracking settle
        launch {
            delay(380L)
            wordmarkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 340, easing = SilkEaseOut),
            )
        }

        // Phase 4: Hold a clean beat, then lens-through dissolve smoothly into Home
        delay(880L)
        exitProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = SmoothDissolve),
        )
        onFinished()
    }

    val exit = exitProgress.value
    val rootAlpha = (1f - exit).coerceIn(0f, 1f)
    val rootScale = 1f + (exit * 0.035f)
    val wp = wordmarkProgress.value

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = rootAlpha
            }
            .background(colors.ground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.graphicsLayer {
                val combinedScale = emblemScale.value * rootScale
                scaleX = combinedScale
                scaleY = combinedScale
            },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(modifier = Modifier.size(116.dp)) {
                val scale = size.width / 108f
                val bars = listOf(
                    Triple(37.84f, 32.55f, 32.32f to 1.15f),
                    Triple(32.29f, 38.48f, 43.42f to 1.50f),
                    Triple(29.07f, 45.05f, 49.86f to 2.15f),
                    Triple(28.00f, 52.42f, 52.00f to 2.95f),
                    Triple(29.55f, 60.40f, 48.90f to 3.80f),
                    Triple(34.78f, 68.75f, 38.44f to 4.50f),
                )

                bars.forEachIndexed { idx, (x, y, wh) ->
                    val p = barProgress[idx].value
                    if (p > 0.001f) {
                        val (w, h) = wh
                        val currentW = w * (0.28f + 0.72f * p)
                        val centeredX = x + (w - currentW) / 2f
                        val liftY = (1f - p) * 3.5f
                        val corner = (h * 0.18f) * scale
                        drawRoundRect(
                            color = colors.inkPrimary.copy(alpha = p),
                            topLeft = Offset(centeredX * scale, (y + liftY) * scale),
                            size = Size(currentW * scale, h * scale),
                            cornerRadius = CornerRadius(corner, corner),
                        )
                    }
                }

                val dotCenter = Offset(70.03f * scale, 75.86f * scale)
                val rp = ringProgress.value
                if (rp > 0.001f && rp < 0.999f) {
                    val ringRadius = (2.65f + rp * 8.5f) * scale
                    val ringAlpha = (1f - rp) * 0.45f
                    drawCircle(
                        color = colors.accent.copy(alpha = ringAlpha),
                        radius = ringRadius,
                        center = dotCenter,
                        style = Stroke(width = ((1.2f * (1f - rp * 0.6f)).coerceAtLeast(0.4f)) * scale),
                    )
                }

                val dp = dotProgress.value
                if (dp > 0.001f) {
                    drawCircle(
                        color = colors.accent.copy(alpha = dp),
                        radius = (2.65f * (0.35f + 0.65f * dp)) * scale,
                        center = dotCenter,
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Text(
                text = "lowfreq",
                fontFamily = InterFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                letterSpacing = (1.4f - 1.75f * wp).sp,
                color = colors.inkSecondary.copy(alpha = wp * 0.88f),
                modifier = Modifier.graphicsLayer {
                    translationY = (1f - wp) * 8f
                },
            )
        }
    }
}
