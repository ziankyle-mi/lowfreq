package dev.ziankyle.lowfreq.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.data.recommendation.HomeMode
import dev.ziankyle.lowfreq.core.data.recommendation.RecentRecommendation
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.model.formatDuration
import dev.ziankyle.lowfreq.ui.LowfreqUiState
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.SectionHeader
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.components.TrackRow
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: LowfreqUiState,
    activeTrackId: String?,
    onSelectMode: (HomeMode) -> Unit,
    onRefresh: () -> Unit,
    onTogglePolarity: () -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onTrackMore: (Track) -> Unit,
    contentBottomPadding: androidx.compose.ui.unit.Dp,
    listState: LazyListState = rememberLazyListState(),
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    val resumeTrack = uiState.recentTracks.firstOrNull() ?: uiState.quickPicks.firstOrNull()
    val offlineCount = uiState.downloadedTracks.count { it.isOfflineReady }
    val isRefreshing = uiState.isLoadingHome && uiState.quickPicks.isNotEmpty()
    val pullState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            tactile?.tick()
            onRefresh()
        },
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = colors.surfaceElevated,
                color = colors.inkPrimary,
            )
        },
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentBottomPadding + 20.dp),
        ) {
        item(key = "masthead") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LowfreqLogoMark(size = 26.dp)
                    Text(
                        text = "lowfreq",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.inkPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (offlineCount > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(end = 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                            )
                            Text(
                                text = "$offlineCount offline",
                                style = MonoMetaStyle,
                                color = colors.inkSecondary,
                            )
                        }
                    }

                    AnimatedContent(
                        targetState = uiState.theme.isDark,
                        transitionSpec = {
                            (fadeIn(tween(150, easing = LowfreqMotion.EaseOut)) +
                                scaleIn(initialScale = 0.82f, animationSpec = tween(160, easing = LowfreqMotion.EaseOut))) togetherWith
                                (fadeOut(tween(100)) + scaleOut(targetScale = 0.82f, animationSpec = tween(100)))
                        },
                        label = "polarityIconMorph",
                    ) { isDark ->
                        TactileIconButton(
                            icon = if (isDark) LowfreqIcons.Sun else LowfreqIcons.Moon,
                            contentDescription = if (isDark) {
                                "switch to light theme"
                            } else {
                                "switch to dark theme"
                            },
                            tint = colors.inkSecondary,
                            iconSize = 19.dp,
                            onClick = {
                                tactile?.click()
                                onTogglePolarity()
                            },
                        )
                    }
                }
            }
        }

        item(key = "modes") {
            // Minimalist plain-text mode tabs (no pills, no boxes — crisp ink + hairline underline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HomeMode.entries.forEach { mode ->
                    val isSelected = uiState.selectedMode == mode
                    val duration = if (reducedMotion) 0 else LowfreqMotion.MicroMs
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) colors.inkPrimary else colors.inkMuted,
                        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
                        label = "modeTextColor",
                    )
                    val underlineWidth by animateDpAsState(
                        targetValue = if (isSelected) 18.dp else 0.dp,
                        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
                        label = "modeUnderlineWidth",
                    )
                    val interactionSource = remember { MutableInteractionSource() }

                    Column(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { selected = isSelected }
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                role = Role.Tab,
                                onClick = {
                                    tactile?.tick()
                                    onSelectMode(mode)
                                },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            ),
                            color = labelColor,
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .width(underlineWidth)
                                .height(1.5.dp)
                                .background(colors.inkPrimary),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (resumeTrack != null) {
            item(key = "resume_card") {
                ResumeFeatureCard(
                    track = resumeTrack,
                    label = if (uiState.recentTracks.isNotEmpty()) "resume" else "featured",
                    onPlay = {
                        val queue = if (uiState.recentTracks.isNotEmpty()) {
                            uiState.recentTracks
                        } else {
                            uiState.quickPicks
                        }
                        onPlayTrack(resumeTrack, queue, "resume")
                    },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(26.dp))
            }
        }

        item(key = "quick_picks_header") {
            SectionHeader(
                title = "Quick picks",
                trailing = if (uiState.quickPicks.isNotEmpty()) {
                    "%02d tracks".format(uiState.quickPicks.size)
                } else {
                    null
                },
            )
            Spacer(Modifier.height(8.dp))
        }

        if (uiState.isLoadingHome && uiState.quickPicks.isEmpty()) {
            item(key = "loading") {
                dev.ziankyle.lowfreq.ui.components.SkeletonRows(count = 7)
            }
        } else if (uiState.homeError != null && uiState.quickPicks.isEmpty()) {
            item(key = "error") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    EmptyNotice(
                        message = uiState.homeError,
                        subtext = "tap below to retry",
                    )
                    Text(
                        text = "retry",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkInverse,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.inkPrimary)
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        } else {
            val visiblePicks = uiState.quickPicks.take(12)
            itemsIndexed(
                items = visiblePicks,
                key = { _, item -> "pick_${item.id}" },
            ) { index, track ->
                TrackRow(
                    track = track,
                    indexNumber = index + 1,
                    isActive = track.id == activeTrackId,
                    showDivider = index < visiblePicks.lastIndex,
                    onClick = { onPlayTrack(track, uiState.quickPicks, "quick picks") },
                    onMoreClick = { onTrackMore(track) },
                )
            }
        }

        if (uiState.recentRecommendations.isEmpty() && !uiState.isLoadingHome && uiState.quickPicks.isNotEmpty()) {
            item(key = "recent_recs_empty") {
                Spacer(Modifier.height(28.dp))
                SectionHeader(title = "Based on recent", trailing = null)
                EmptyNotice(
                    message = "no picks yet",
                    subtext = "play a few songs and your picks show up here",
                )
            }
        }

        if (uiState.recentRecommendations.isNotEmpty()) {
            item(key = "recent_recs_header") {
                Spacer(Modifier.height(28.dp))
                SectionHeader(
                    title = "Based on recent",
                    trailing = uiState.recentRecommendationLabel.ifBlank {
                        "%02d picks".format(uiState.recentRecommendations.size)
                    },
                )
                Spacer(Modifier.height(14.dp))
            }

            item(key = "recent_recs_row") {
                val recQueue = remember(uiState.recentRecommendations) {
                    uiState.recentRecommendations.map { it.track }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(
                        items = uiState.recentRecommendations,
                        key = { "rec_${it.track.id}" },
                    ) { rec ->
                        RecentRecommendationCard(
                            recommendation = rec,
                            isActive = rec.track.id == activeTrackId,
                            onClick = { onPlayTrack(rec.track, recQueue, "based on recent") },
                            onLongClick = {
                                tactile?.tick()
                                onTrackMore(rec.track)
                            },
                        )
                    }
                }
            }
        }

        if (uiState.recentTracks.size > 1) {
            item(key = "keep_listening_header") {
                Spacer(Modifier.height(28.dp))
                SectionHeader(
                    title = "Keep listening",
                    trailing = "${uiState.recentTracks.size} recent",
                )
                Spacer(Modifier.height(14.dp))
            }

            item(key = "keep_listening_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(uiState.recentTracks.take(10), key = { "recent_${it.id}" }) { track ->
                        KeepListeningCard(
                            track = track,
                            onClick = { onPlayTrack(track, uiState.recentTracks, "history") },
                        )
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ResumeFeatureCard(
    track: Track,
    label: String,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface)
            .clickable(onClick = onPlay)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(
            url = track.thumbnailUrl,
            contentDescription = track.title,
            cornerRadius = 12.dp,
            modifier = Modifier.size(104.dp),
        )

        Spacer(Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = label,
                    style = MonoMetaStyle,
                    color = colors.inkMuted,
                )
                if (track.isOfflineReady) {
                    Text(
                        text = "· offline",
                        style = MonoMetaStyle,
                        color = colors.accent,
                    )
                }
            }

            Spacer(Modifier.height(4.dp))

            Text(
                text = track.title,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.inkPrimary)
                    .clickable(onClick = onPlay)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = LowfreqIcons.Play,
                    contentDescription = null,
                    tint = colors.inkInverse,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "play",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.inkInverse,
                )
                if (track.durationMs > 0L) {
                    Text(
                        text = "· ${formatDuration(track.durationMs)}",
                        style = MonoMetaStyle,
                        color = colors.inkInverse.copy(alpha = 0.72f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentRecommendationCard(
    recommendation: RecentRecommendation,
    isActive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = lowfreqColors
    val track = recommendation.track
    Column(
        modifier = Modifier
            .width(148.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        ArtworkImage(
            url = track.thumbnailUrl,
            contentDescription = track.title,
            cornerRadius = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(9.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (isActive) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(colors.accent),
                )
            }
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = recommendation.reason,
            style = MonoMetaStyle,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KeepListeningCard(
    track: Track,
    onClick: () -> Unit,
) {
    val colors = lowfreqColors
    Column(
        modifier = Modifier
            .width(136.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
    ) {
        ArtworkImage(
            url = track.thumbnailUrl,
            contentDescription = track.title,
            cornerRadius = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(9.dp))
        Text(
            text = track.title,
            style = MaterialTheme.typography.titleSmall,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = track.artist,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Compact Graduated Sub-Bass Disc emblem for the masthead — scales crisply in Void & Paper themes.
 */
@Composable
private fun LowfreqLogoMark(
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.width / 56f
        val bars = listOf(
            Triple(11.84f, 6.55f, 32.32f to 1.30f),
            Triple(6.29f, 12.48f, 43.42f to 1.65f),
            Triple(3.07f, 19.05f, 49.86f to 2.25f),
            Triple(2.00f, 26.42f, 52.00f to 3.05f),
            Triple(3.55f, 34.40f, 48.90f to 3.85f),
            Triple(8.78f, 42.75f, 38.44f to 4.55f),
        )
        bars.forEach { (x, y, wh) ->
            val (w, h) = wh
            val corner = (h * 0.18f) * s
            drawRoundRect(
                color = colors.inkPrimary,
                topLeft = Offset(x * s, y * s),
                size = Size(w * s, h * s),
                cornerRadius = CornerRadius(corner, corner),
            )
        }
        drawCircle(
            color = colors.accent,
            radius = 2.85f * s,
            center = Offset(44.03f * s, 49.86f * s),
        )
    }
}
