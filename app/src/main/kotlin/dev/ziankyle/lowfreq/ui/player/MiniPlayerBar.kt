package dev.ziankyle.lowfreq.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import kotlinx.coroutines.launch

/**
 * Floating rounded mini-player with whisper-thin progress hairline, smooth play/pause morph,
 * and damped horizontal swipe-to-skip (swipe left = next, swipe right = previous).
 */
@Composable
fun MiniPlayerBar(
    playback: PlaybackUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val track = playback.currentTrack ?: return
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val dragOffset = remember { Animatable(0f) }

    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val miniShape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .graphicsLayer { translationX = dragOffset.value * 0.38f }
            .clip(miniShape)
            .background(colors.surfaceElevated.copy(alpha = 0.95f))
            .border(
                width = 0.75.dp,
                color = colors.hairline.copy(alpha = 0.85f),
                shape = miniShape,
            )
            .pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch {
                            val next = (dragOffset.value + dragAmount).coerceIn(-160f, 160f)
                            dragOffset.snapTo(next)
                        }
                    },
                    onDragEnd = {
                        val delta = dragOffset.value
                        if (delta <= -72f) {
                            tactile?.click()
                            onSkipNext()
                        } else if (delta >= 72f) {
                            tactile?.click()
                            onSkipPrevious()
                        }
                        scope.launch {
                            dragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
                            )
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
                            )
                        }
                    },
                )
            }
            .clickable(onClick = onExpand),
    ) {
        // Whisper-thin clean progress hairline (zero synth ticks)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(colors.hairline),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress)
                    .height(2.dp)
                    .background(colors.inkPrimary),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtworkImage(
                url = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 9.dp,
                modifier = Modifier.size(42.dp),
            )

            Spacer(Modifier.width(12.dp))

            AnimatedContent(
                targetState = track.title to when {
                    playback.errorMessage != null -> "playback failed · tap play to retry"
                    playback.isBuffering -> "loading..."
                    else -> track.artist
                },
                transitionSpec = {
                    fadeIn(tween(180, easing = LowfreqMotion.EaseOut)) togetherWith
                        fadeOut(tween(120, easing = LowfreqMotion.EaseOut))
                },
                modifier = Modifier.weight(1f),
                label = "miniTrackMeta",
            ) { (title, subtitle) ->
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AnimatedContent(
                targetState = playback.transportPlaying,
                transitionSpec = {
                    (fadeIn(tween(120, easing = LowfreqMotion.EaseOut)) +
                        scaleIn(initialScale = 0.84f, animationSpec = tween(140, easing = LowfreqMotion.EaseOut))) togetherWith
                        (fadeOut(tween(90)) + scaleOut(targetScale = 0.84f, animationSpec = tween(90)))
                },
                label = "miniPlayIcon",
            ) { playing ->
                TactileIconButton(
                    icon = if (playing) LowfreqIcons.Pause else LowfreqIcons.Play,
                    contentDescription = if (playing) "pause" else "play",
                    iconSize = 20.dp,
                    touchSize = 48.dp,
                    onClick = onTogglePlayPause,
                )
            }

            TactileIconButton(
                icon = LowfreqIcons.SkipNext,
                contentDescription = "next track",
                tint = colors.inkSecondary,
                iconSize = 18.dp,
                touchSize = 48.dp,
                onClick = onSkipNext,
            )
        }
    }
}
