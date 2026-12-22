package dev.ziankyle.lowfreq.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import dev.ziankyle.lowfreq.core.data.lyrics.LrcParser
import dev.ziankyle.lowfreq.core.model.DownloadStatus
import dev.ziankyle.lowfreq.core.model.LyricsData
import dev.ziankyle.lowfreq.core.model.PlaybackUiState
import dev.ziankyle.lowfreq.core.model.RepeatMode
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.model.formatMonoTime
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.CleanTrackScrubber
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.MonoIndexStyle
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun MiniPlayerBar(
    playback: PlaybackUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = playback.currentTrack ?: return
    val colors = lowfreqColors
    val progress = if (playback.durationMs > 0L) {
        (playback.positionMs.toFloat() / playback.durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceElevated)
            .clickable(onClick = onExpand),
    ) {
        // Whisper-thin clean linear progress hairline (no synth bars)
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

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Text(
                    text = if (playback.isBuffering) "loading..." else track.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            TactileIconButton(
                icon = if (playback.isPlaying) LowfreqIcons.Pause else LowfreqIcons.Play,
                contentDescription = if (playback.isPlaying) "pause" else "play",
                iconSize = 20.dp,
                touchSize = 40.dp,
                onClick = onTogglePlayPause,
            )

            TactileIconButton(
                icon = LowfreqIcons.SkipNext,
                contentDescription = "next track",
                tint = colors.inkSecondary,
                iconSize = 18.dp,
                touchSize = 38.dp,
                onClick = onSkipNext,
            )
        }
    }
}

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
    onAddToPlaylist: (Track) -> Unit,
) {
    val track = playback.currentTrack ?: return
    val colors = lowfreqColors
    var subView by remember { mutableStateOf(PlayerSubView.ARTWORK) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TactileIconButton(
                icon = LowfreqIcons.ChevronDown,
                contentDescription = "minimize player",
                onClick = onCollapse,
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = playback.sourceLabel,
                    style = MonoMetaStyle,
                    color = colors.inkSecondary,
                )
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
                icon = LowfreqIcons.PlaylistAdd,
                contentDescription = "add to playlist",
                tint = colors.inkSecondary,
                iconSize = 19.dp,
                onClick = { onAddToPlaylist(track) },
            )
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 28.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        ArtworkImage(
                            url = track.thumbnailUrl,
                            contentDescription = track.title,
                            cornerRadius = 18.dp,
                            modifier = Modifier.fillMaxWidth(),
                        )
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
                onClick = { onToggleLike(track) },
            )

            when (track.downloadStatus) {
                DownloadStatus.COMPLETE -> {
                    TactileIconButton(
                        icon = LowfreqIcons.CheckCircle,
                        contentDescription = "remove offline download",
                        tint = colors.inkPrimary,
                        iconSize = 21.dp,
                        onClick = { onDeleteDownload(track.id) },
                    )
                }

                DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> {
                    Box(
                        modifier = Modifier.size(44.dp),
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
                        onClick = { onDownload(track) },
                    )
                }
            }
        }

        if (playback.errorMessage != null) {
            Text(
                text = playback.errorMessage,
                style = MonoMetaStyle,
                color = colors.accent,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }

        Spacer(Modifier.height(10.dp))

        // Clean hairline scrubber + tabular timestamps (zero synth)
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

        // Sculpted non-blocky transport controls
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
                isPlaying = playback.isPlaying,
                onClick = onTogglePlayPause,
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
        targetValue = if (isPressed) 0.94f else 1f,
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
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isPlaying) LowfreqIcons.Pause else LowfreqIcons.Play,
            contentDescription = if (isPlaying) "pause" else "play",
            tint = colors.inkInverse,
            modifier = Modifier.size(26.dp),
        )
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
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.inkPrimary else colors.surface)
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MonoMetaStyle,
            color = if (selected) colors.inkInverse else colors.inkSecondary,
        )
    }
}

@Composable
private fun LyricsPanel(
    lyrics: LyricsData?,
    isLoading: Boolean,
    positionMs: Long,
    onSeek: (Long) -> Unit,
) {
    val colors = lowfreqColors
    val listState = rememberLazyListState()

    when {
        isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyNotice(message = "loading lyrics...")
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
                val viewportHeight = maxHeight
                val verticalPad = (viewportHeight * 0.36f).coerceAtLeast(96.dp)

                LaunchedEffect(activeIndex) {
                    if (activeIndex >= 0) {
                        listState.animateScrollToItem(
                            index = activeIndex,
                            scrollOffset = 0,
                        )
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
                            targetValue = if (isActive) 1.0f else if (dist == 1) 0.90f else 0.84f,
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
                                .clickable { onSeek(line.timeMs) }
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

                // Soft top & bottom fade masks so lyrics dissolve into the ground with zero hard clipping
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(52.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(colors.ground, Color.Transparent),
                            ),
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, colors.ground),
                            ),
                        ),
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

@Composable
private fun QueuePanel(
    queue: List<Track>,
    currentIndex: Int,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colors = lowfreqColors
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyNotice(message = "queue is empty")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        itemsIndexed(queue, key = { idx, t -> "q_${idx}_${t.id}" }) { idx, track ->
            val isCurrent = idx == currentIndex
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJump(idx) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "%02d".format(idx + 1),
                        style = MonoIndexStyle,
                        color = if (isCurrent) colors.accent else colors.inkMuted,
                        modifier = Modifier.width(26.dp),
                    )
                    ArtworkImage(
                        url = track.thumbnailUrl,
                        contentDescription = track.title,
                        cornerRadius = 8.dp,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!isCurrent) {
                        TactileIconButton(
                            icon = LowfreqIcons.Close,
                            contentDescription = "remove from queue",
                            tint = colors.inkMuted,
                            iconSize = 15.dp,
                            touchSize = 34.dp,
                            onClick = { onRemove(idx) },
                        )
                    }
                }
                if (idx < queue.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        thickness = 0.75.dp,
                        color = colors.hairline.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}
