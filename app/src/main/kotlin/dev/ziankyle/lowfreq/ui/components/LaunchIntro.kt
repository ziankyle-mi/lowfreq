package dev.ziankyle.lowfreq.ui.components

import androidx.compose.animation.core.Animatable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ziankyle.lowfreq.ui.theme.InterFamily
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Quiet, fast launch intro (~900ms) animating the Graduated Sub-Bass Disc logo
 * bottom-to-top (heavy sub-bass bar up to fine top hairline) + vermilion hardware dot settle,
 * then dissolving smoothly into the app.
 */
@Composable
fun LaunchIntroOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val barProgress = remember { List(6) { Animatable(0f) } }
    val dotProgress = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val containerAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Stagger bottom-to-top (index 5 = heaviest sub-bass bar -> index 0 = top hairline)
        for (step in 0 until 6) {
            val barIdx = 5 - step
            launch {
                delay(step * 48L)
                barProgress[barIdx].animateTo(
                    targetValue = 1f,
                    animationSpec = tween(240, easing = LowfreqMotion.EaseOut),
                )
            }
        }
        launch {
            delay(260L)
            dotProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(220, easing = LowfreqMotion.EaseOut),
            )
        }
        launch {
            delay(280L)
            wordmarkAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(240, easing = LowfreqMotion.EaseOut),
            )
        }
        delay(760L)
        containerAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(240, easing = LowfreqMotion.EaseOut),
        )
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = containerAlpha.value }
            .background(colors.ground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(modifier = Modifier.size(104.dp)) {
                val scale = size.width / 108f
                // Exact Graduated Sub-Bass Disc geometry matching ic_launcher_foreground.xml
                val bars = listOf(
                    Triple(37.84f, 32.55f, 32.32f to 1.10f),
                    Triple(32.29f, 38.48f, 43.42f to 1.45f),
                    Triple(29.07f, 45.05f, 49.86f to 2.10f),
                    Triple(28.00f, 52.42f, 52.00f to 2.95f),
                    Triple(29.55f, 60.40f, 48.90f to 3.80f),
                    Triple(34.78f, 68.75f, 38.44f to 4.50f),
                )

                bars.forEachIndexed { idx, (x, y, wh) ->
                    val p = barProgress[idx].value
                    if (p > 0.001f) {
                        val (w, h) = wh
                        val currentW = w * p
                        val centeredX = x + (w - currentW) / 2f
                        val liftY = (1f - p) * 2.5f
                        drawRect(
                            color = colors.inkPrimary.copy(alpha = p),
                            topLeft = Offset(centeredX * scale, (y + liftY) * scale),
                            size = Size(currentW * scale, h * scale),
                        )
                    }
                }

                val dp = dotProgress.value
                if (dp > 0.001f) {
                    drawCircle(
                        color = colors.accent.copy(alpha = dp),
                        radius = (2.65f * (0.4f + 0.6f * dp)) * scale,
                        center = Offset(70.03f * scale, 75.86f * scale),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "lowfreq",
                fontFamily = InterFamily,
                fontSize = 15.sp,
                letterSpacing = (-0.3).sp,
                color = colors.inkSecondary.copy(alpha = wordmarkAlpha.value),
            )
        }
    }
}
