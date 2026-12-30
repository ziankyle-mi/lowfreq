package dev.ziankyle.lowfreq.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.RepeatMode
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.model.formatMonoTime
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.CleanTrackScrubber
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import kotlinx.coroutines.launch

private enum class PlayerSubView {
    ARTWORK,
    LYRICS,
    QUEUE,
}

@Composable
fun NowPlayingOverlay(
    playback: PlaybackUiState,
    lyrics: LyricsData?,
    isLoadingLyrics: Boolean,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onDownload: (Track) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onJumpToQueue: (Int) -> Unit,
    onRemoveFromQueue: (Int) -> Unit,
    onTrackMore: (Track) -> Unit,
    predictiveBackProgress: Float = 0f,
    onRetryPlayback: () -> Unit = onTogglePlayPause,
) {
    val track = playback.currentTrack ?: return
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    var subView by remember { mutableStateOf(PlayerSubView.ARTWORK) }

    // Interactive swipe-down-to-dismiss + Android Predictive Back live progress transform
    val dragY = remember { Animatable(0f) }
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 140.dp.toPx() }
    val backOffsetPx = with(density) { (predictiveBackProgress * 44f).dp.toPx() }
    val dragProgress = (dragY.value / dismissThresholdPx).coerceIn(0f, 1f)
    val combinedProgress = maxOf(dragProgress, predictiveBackProgress)
    val sheetScale = if (reducedMotion) 1f else 1f - (predictiveBackProgress * 0.085f)
    val sheetTopRadius = (combinedProgress * 28f).dp

    val dismissGestureModifier = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onVerticalDrag = { change, dragAmount ->
                if (dragAmount > 0f || dragY.value > 0f) {
                    change.consume()
                    scope.launch {
                        dragY.snapTo((dragY.value + dragAmount).coerceAtLeast(0f))
                    }
                }
            },
            onDragEnd = {
                if (dragY.value >= dismissThresholdPx) {
                    tactile?.tick()
                    onCollapse()
                } else {
                    scope.launch {
                        dragY.animateTo(
                            targetValue = 0f,
                            animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
                        )
                    }
                }
            },
            onDragCancel = {
                scope.launch {
                    dragY.animateTo(
                        targetValue = 0f,
                        animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
                    )
                }
            },
        )
    }

    // Quiet breathing artwork scale when playing vs paused (respects Reduce Motion)
    val artworkScale by animateFloatAsState(
        targetValue = if (reducedMotion || playback.isPlaying) 1.0f else 0.935f,
        animationSpec = if (reducedMotion) snap() else LowfreqMotion.StandardSpring,
        label = "artworkBreath",
    )

    // Damped heart confirmation pulse on like
    val heartPulse = remember { Animatable(1f) }
    LaunchedEffect(track.isLiked, reducedMotion) {
        if (track.isLiked && !reducedMotion) {
            heartPulse.snapTo(1.18f)
            heartPulse.animateTo(1f, LowfreqMotion.QuickSpring)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = dragY.value + backOffsetPx
                scaleX = sheetScale
                scaleY = sheetScale
            }
            .clip(RoundedCornerShape(topStart = sheetTopRadius, topEnd = sheetTopRadius))
            .background(colors.ground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Material 3 sheet drag handle (32dp x 4dp) + top bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(dismissGestureModifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 2.dp)
                    .width(32.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.hairline)
                    .semantics { contentDescription = "drag down to minimize player" },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TactileIconButton(
                    icon = LowfreqIcons.ChevronDown,
                    contentDescription = "minimize player",
                    onClick = onCollapse,
                )

                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = playback.sourceLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MonoMetaStyle,
                        color = colors.inkSecondary,
                    )
                    if (playback.sleepRemainingMs > 0L) {
                        Text(
                            "sleep · ${formatMonoTime(playback.sleepRemainingMs + 999L)}",
                            style = MonoMetaStyle, color = colors.accent,
                        )
                    }
                    if (track.isOfflineReady) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                            )
                            Text(
                                text = "offline",
                                style = MonoMetaStyle,
                                color = colors.inkMuted,
                            )
                        }
                    }
                }

                TactileIconButton(
                    icon = LowfreqIcons.More,
                    contentDescription = "song options",
                    tint = colors.inkSecondary,
                    iconSize = 19.dp,
                    onClick = { onTrackMore(track) },
                )
            }
        }

        // Main flexible center (Artwork / Lyrics / Queue)
        AnimatedContent(
            targetState = subView,
            transitionSpec = {
                fadeIn(tween(LowfreqMotion.SettleMs, easing = LowfreqMotion.EaseOut)) togetherWith
                    fadeOut(tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut))
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            label = "playerSubView",
        ) { mode ->
            when (mode) {
                PlayerSubView.ARTWORK -> {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(dismissGestureModifier)
                            .padding(horizontal = 28.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AnimatedContent(
                            targetState = track.id to track.thumbnailUrl,
                            transitionSpec = {
                                fadeIn(tween(200, easing = LowfreqMotion.EaseOut)) togetherWith
                                    fadeOut(tween(140, easing = LowfreqMotion.EaseOut))
                            },
                            label = "artworkSwap",
                        ) { (_, thumb) ->
                            ArtworkImage(
                                url = thumb,
                                contentDescription = track.title,
                                cornerRadius = 18.dp,
                                modifier = Modifier
                                    .size(minOf(maxWidth, maxHeight))
                                    .graphicsLayer {
                                        scaleX = artworkScale
                                        scaleY = artworkScale
                                    },
                            )
                        }
                    }
                }

                PlayerSubView.LYRICS -> {
                    LyricsPanel(
                        lyrics = lyrics,
                        isLoading = isLoadingLyrics,
                        positionMs = playback.positionMs,
                        onSeek = onSeek,
                    )
                }

                PlayerSubView.QUEUE -> {
                    QueuePanel(
                        queue = playback.queue,
                        currentIndex = playback.currentIndex,
                        onJump = onJumpToQueue,
                        onRemove = onRemoveFromQueue,
                    )
                }
            }
        }

        // Track title + like + download row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = buildString {
                        append(track.artist)
                        if (track.album.isNotBlank()) {
                            append(" · ")
                            append(track.album)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            TactileIconButton(
                icon = if (track.isLiked) LowfreqIcons.HeartFilled else LowfreqIcons.HeartOutline,
                contentDescription = if (track.isLiked) "unlike" else "like",
                tint = if (track.isLiked) colors.accent else colors.inkSecondary,
                iconSize = 21.dp,
                modifier = Modifier.graphicsLayer {
                    scaleX = heartPulse.value
                    scaleY = heartPulse.value
                },
                onClick = {
                    tactile?.confirm()
                    onToggleLike(track)
                },
            )

            when (track.downloadStatus) {
                DownloadStatus.COMPLETE -> {
                    TactileIconButton(
                        icon = LowfreqIcons.CheckCircle,
                        contentDescription = "remove offline download",
                        tint = colors.inkPrimary,
                        iconSize = 21.dp,
                        onClick = {
                            tactile?.remove()
                            onDeleteDownload(track.id)
                        },
                    )
                }

                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    Box(
                        modifier = Modifier.size(48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${track.downloadProgress}%",
                            style = MonoMetaStyle,
                            color = colors.accent,
                        )
                    }
                }

                else -> {
                    TactileIconButton(
                        icon = LowfreqIcons.Download,
                        contentDescription = "download offline",
                        tint = colors.inkSecondary,
                        iconSize = 20.dp,
                        onClick = {
                            tactile?.confirm()
                            onDownload(track)
                        },
                    )
                }
            }
        }

        if (playback.errorMessage != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(playback.errorMessage, style = MonoMetaStyle, color = colors.accent,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = onRetryPlayback) { Text("retry") }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Clean hairline scrubber + tabular timestamps
        Column(modifier = Modifier.padding(horizontal = 24.dp)) {
            CleanTrackScrubber(
                positionMs = playback.positionMs,
                durationMs = playback.durationMs,
                onSeek = onSeek,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formatMonoTime(playback.positionMs),
                    style = MonoMetaStyle,
                    color = colors.inkSecondary,
                )
                Text(
                    text = formatMonoTime(playback.durationMs),
                    style = MonoMetaStyle,
                    color = colors.inkMuted,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Sculpted transport controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TactileIconButton(
                icon = LowfreqIcons.Shuffle,
                contentDescription = "shuffle",
                tint = if (playback.shuffleEnabled) colors.accent else colors.inkMuted,
                iconSize = 19.dp,
                onClick = onToggleShuffle,
            )

            TactileIconButton(
                icon = LowfreqIcons.SkipPrev,
                contentDescription = "previous",
                tint = colors.inkPrimary,
                iconSize = 24.dp,
                touchSize = 50.dp,
                onClick = onSkipPrevious,
            )

            PrimaryPlayPauseButton(
                isPlaying = playback.transportPlaying,
                onClick = {
                    tactile?.click()
                    onTogglePlayPause()
                },
            )

            TactileIconButton(
                icon = LowfreqIcons.SkipNext,
                contentDescription = "next",
                tint = colors.inkPrimary,
                iconSize = 24.dp,
                touchSize = 50.dp,
                onClick = onSkipNext,
            )

            Box(contentAlignment = Alignment.Center) {
                TactileIconButton(
                    icon = LowfreqIcons.Repeat,
                    contentDescription = "repeat mode",
                    tint = if (playback.repeatMode != RepeatMode.OFF) colors.accent else colors.inkMuted,
                    iconSize = 19.dp,
                    onClick = onCycleRepeat,
                )
                if (playback.repeatMode == RepeatMode.ONE) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(colors.accent),
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Quiet bottom sub-view pills (Lyrics / Queue)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayerModeChip(
                label = if (lyrics?.hasSynced == true) "lyrics · sync" else "lyrics",
                selected = subView == PlayerSubView.LYRICS,
                onClick = {
                    subView = if (subView == PlayerSubView.LYRICS) PlayerSubView.ARTWORK else PlayerSubView.LYRICS
                },
                modifier = Modifier.weight(1f),
            )
            PlayerModeChip(
                label = "queue · ${playback.queue.size}",
                selected = subView == PlayerSubView.QUEUE,
                onClick = {
                    subView = if (subView == PlayerSubView.QUEUE) PlayerSubView.ARTWORK else PlayerSubView.QUEUE
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PrimaryPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val colors = lowfreqColors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.93f else 1f,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "playPauseScale",
    )

    Box(
        modifier = Modifier
            .size(66.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(22.dp))
            .background(colors.inkPrimary)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.inkInverse),
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (fadeIn(tween(130, easing = LowfreqMotion.EaseOut)) +
                    scaleIn(initialScale = 0.82f, animationSpec = tween(140, easing = LowfreqMotion.EaseOut))) togetherWith
                    (fadeOut(tween(90)) + scaleOut(targetScale = 0.82f, animationSpec = tween(90)))
            },
            label = "primaryPlayMorph",
        ) { playing ->
            Icon(
                imageVector = if (playing) LowfreqIcons.Pause else LowfreqIcons.Play,
                contentDescription = if (playing) "pause" else "play",
                tint = colors.inkInverse,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}

@Composable
private fun PlayerModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val bg by animateColorAsState(
        targetValue = if (selected) colors.inkPrimary else colors.surface,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected) colors.inkInverse else colors.inkSecondary,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "chipFg",
    )

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MonoMetaStyle,
            color = fg,
        )
    }
}
