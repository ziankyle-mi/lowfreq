package dev.ziankyle.lowfreq.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ziankyle.lowfreq.core.data.lyrics.LrcParser
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import kotlin.math.abs

/**
 * Cinema Spotlight synced lyrics panel: centered poetic stage, smooth optical auto-centering,
 * damped color/scale transitions, archival vermilion micro-bar, soft top/bottom ground fades,
 * and tap-any-line-to-seek.
 */
@Composable
fun LyricsPanel(
    lyrics: LyricsData?,
    isLoading: Boolean,
    positionMs: Long,
    onSeek: (Long) -> Unit,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val listState = rememberLazyListState()

    when {
        isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                dev.ziankyle.lowfreq.ui.components.SkeletonRows(count = 5)
            }
        }

        lyrics == null || !lyrics.hasAny -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyNotice(
                    message = "no lyrics found",
                    subtext = "lrclib had no match for this track",
                )
            }
        }

        lyrics.hasSynced -> {
            val activeIndex = LrcParser.activeIndexAt(lyrics.syncedLines, positionMs)

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val verticalPad = (maxHeight * 0.36f).coerceAtLeast(96.dp)

                LaunchedEffect(activeIndex) {
                    if (activeIndex >= 0) {
                        listState.animateScrollToItem(index = activeIndex, scrollOffset = 0)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 30.dp,
                        end = 30.dp,
                        top = verticalPad,
                        bottom = verticalPad,
                    ),
                    verticalArrangement = Arrangement.spacedBy(26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(lyrics.syncedLines, key = { i, line -> "${i}_${line.timeMs}" }) { idx, line ->
                        val isActive = idx == activeIndex
                        val dist = if (activeIndex >= 0) abs(idx - activeIndex) else 1
                        val targetColor = when {
                            isActive -> colors.inkPrimary
                            dist == 1 -> colors.inkSecondary.copy(alpha = 0.62f)
                            else -> colors.inkMuted.copy(alpha = 0.35f)
                        }
                        val animatedColor by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = tween(LowfreqMotion.SettleMs, easing = LowfreqMotion.EaseOut),
                            label = "lyricColor",
                        )
                        val scale by animateFloatAsState(
                            targetValue = when {
                                isActive -> 1.0f
                                dist == 1 -> 0.90f
                                else -> 0.84f
                            },
                            animationSpec = tween(LowfreqMotion.SettleMs, easing = LowfreqMotion.EaseOut),
                            label = "lyricScale",
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    tactile?.tick()
                                    onSeek(line.timeMs)
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = line.text,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                    letterSpacing = if (isActive) (-0.5).sp else (-0.1).sp,
                                ),
                                color = animatedColor,
                            )
                            if (isActive) {
                                Spacer(Modifier.height(12.dp))
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(2.dp)
                                        .clip(CircleShape)
                                        .background(colors.accent),
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(Brush.verticalGradient(listOf(colors.ground, Color.Transparent))),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, colors.ground))),
                )
            }
        }

        else -> {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 30.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = lyrics.plainLyrics,
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 18.sp,
                            lineHeight = 28.sp,
                        ),
                        color = colors.inkPrimary,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(36.dp)
                        .background(Brush.verticalGradient(listOf(colors.ground, Color.Transparent))),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, colors.ground))),
                )
            }
        }
    }
}
