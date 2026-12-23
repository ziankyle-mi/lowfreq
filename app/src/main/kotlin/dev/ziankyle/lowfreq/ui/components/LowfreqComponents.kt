package dev.ziankyle.lowfreq.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.model.formatDuration
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.MonoIndexStyle
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun ArtworkImage(
    url: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
) {
    val colors = lowfreqColors
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(colors.surfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(colors.hairline),
            )
        }
    }
}

@Composable
fun TactileIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = lowfreqColors.inkPrimary,
    iconSize: Dp = 20.dp,
    touchSize: Dp = 48.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.92f else 1f,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "iconPress",
    )

    Box(
        modifier = modifier
            .size(touchSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = touchSize / 2),
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Refined, ultra-clean minimalist hairline scrubber — zero synth/tick bars,
 * smooth drag expansion, tactile thumb, instant seek on tap or horizontal drag.
 */
@Composable
fun CleanTrackScrubber(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val safeDuration = durationMs.coerceAtLeast(1L)
    val externalFraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(externalFraction) }
    var lastDetentBucket by remember { mutableIntStateOf(-1) }
    val displayFraction = if (isDragging) dragFraction else externalFraction

    val trackHeight by animateDpAsState(
        targetValue = if (isDragging) 4.5.dp else 2.5.dp,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "scrubberHeight",
    )
    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 6.5.dp else 4.dp,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "thumbRadius",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    tactile?.tick()
                    onSeek((fraction * safeDuration).toLong())
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        lastDetentBucket = (dragFraction * 20f).toInt()
                        tactile?.tick()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val bucket = (dragFraction * 20f).toInt()
                        if (bucket != lastDetentBucket) {
                            lastDetentBucket = bucket
                            tactile?.tick()
                        }
                    },
                    onDragEnd = {
                        isDragging = false
                        tactile?.click()
                        onSeek((dragFraction * safeDuration).toLong())
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp),
        ) {
            val cy = size.height / 2f
            val h = trackHeight.toPx()
            val radius = h / 2f
            val activeWidth = (size.width * displayFraction).coerceIn(0f, size.width)

            drawRoundRect(
                color = colors.hairline,
                topLeft = Offset(0f, cy - radius),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(radius, radius),
            )
            if (activeWidth > 0f) {
                drawRoundRect(
                    color = colors.inkPrimary,
                    topLeft = Offset(0f, cy - radius),
                    size = Size(activeWidth, h),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
            drawCircle(
                color = if (isDragging) colors.accent else colors.inkPrimary,
                radius = thumbRadius.toPx(),
                center = Offset(activeWidth, cy),
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    indexNumber: Int? = null,
    isActive: Boolean = false,
    showDivider: Boolean = true,
) {
    val colors = lowfreqColors
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.99f else 1f,
        animationSpec = tween(LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "rowPress",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (indexNumber != null) {
                Text(
                    text = "%02d".format(indexNumber),
                    style = MonoIndexStyle,
                    color = if (isActive) colors.accent else colors.inkMuted,
                    modifier = Modifier.width(26.dp),
                )
            }

            ArtworkImage(
                url = track.thumbnailUrl,
                contentDescription = track.title,
                cornerRadius = 9.dp,
                modifier = Modifier.size(48.dp),
            )

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isActive) {
                        Box(
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(colors.accent),
                        )
                    }
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isActive) colors.inkPrimary else colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(Modifier.height(3.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (track.isExplicit) {
                        Text(
                            text = "E",
                            style = MonoMetaStyle,
                            color = colors.inkMuted,
                        )
                    }
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (track.isOfflineReady) {
                        Icon(
                            imageVector = LowfreqIcons.CheckCircle,
                            contentDescription = "downloaded",
                            tint = colors.inkMuted,
                            modifier = Modifier.size(12.dp),
                        )
                    } else if (track.downloadStatus == DownloadStatus.DOWNLOADING) {
                        Text(
                            text = "${track.downloadProgress}%",
                            style = MonoMetaStyle,
                            color = colors.accent,
                        )
                    }
                }
            }

            Spacer(Modifier.width(10.dp))

            if (track.durationMs > 0L) {
                Text(
                    text = formatDuration(track.durationMs),
                    style = MonoMetaStyle,
                    color = colors.inkMuted,
                )
            }

            TactileIconButton(
                icon = LowfreqIcons.More,
                contentDescription = "track options",
                tint = colors.inkSecondary,
                iconSize = 18.dp,
                touchSize = 48.dp,
                onClick = onMoreClick,
            )
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                thickness = 0.75.dp,
                color = colors.hairline.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
fun SectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.inkPrimary,
            modifier = Modifier.semantics { heading() },
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = MonoMetaStyle,
                color = colors.inkMuted,
            )
        }
    }
}

/**
 * Material 3 Android Snackbar with polite TalkBack live-region announcement and
 * optional 48dp undo action for reversible operations (forgiveness).
 */
@Composable
fun AndroidSnackbar(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(shape)
            .background(colors.surfaceElevated.copy(alpha = 0.98f))
            .border(0.75.dp, colors.hairline, shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 16.dp, end = if (actionLabel != null) 6.dp else 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(colors.accent),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (actionLabel != null && onAction != null) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) {
                        tactile?.confirm()
                        onAction()
                    }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accent,
                )
            }
        }
    }
}

@Composable
fun EmptyNotice(
    message: String,
    subtext: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = colors.inkPrimary,
        )
        if (!subtext.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtext,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
            )
        }
    }
}


@Composable
fun SkeletonRows(count: Int = 6, modifier: Modifier = Modifier) {
    val colors = lowfreqColors
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(900, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "skeletonAlpha",
    )
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        repeat(count) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).background(colors.surface.copy(alpha = alpha)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(0.55f).height(12.dp).clip(RoundedCornerShape(4.dp)).background(colors.surface.copy(alpha = alpha)))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.35f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(colors.surface.copy(alpha = alpha)))
                }
            }
        }
    }
}