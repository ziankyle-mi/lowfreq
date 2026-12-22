package dev.ziankyle.lowfreq.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.model.ThemePolarity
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

private val MOODS = listOf("all", "relax", "commute", "workout", "late")

@Composable
fun HomeScreen(
    uiState: LowfreqUiState,
    activeTrackId: String?,
    onSelectMood: (String) -> Unit,
    onRefresh: () -> Unit,
    onTogglePolarity: () -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onTrackMore: (Track) -> Unit,
    contentBottomPadding: androidx.compose.ui.unit.Dp,
) {
    val colors = lowfreqColors
    val resumeTrack = uiState.recentTracks.firstOrNull() ?: uiState.quickPicks.firstOrNull()
    val offlineCount = uiState.downloadedTracks.count { it.isOfflineReady }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
        contentPadding = PaddingValues(bottom = contentBottomPadding + 20.dp),
    ) {
        item(key = "masthead") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "lowfreq",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.inkPrimary,
                )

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

                    TactileIconButton(
                        icon = LowfreqIcons.SunMoon,
                        contentDescription = if (uiState.polarity == ThemePolarity.VOID) {
                            "switch to archival paper theme"
                        } else {
                            "switch to void dark theme"
                        },
                        tint = colors.inkSecondary,
                        iconSize = 19.dp,
                        onClick = onTogglePolarity,
                    )
                }
            }
        }

        item(key = "moods") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                MOODS.forEach { mood ->
                    val selected = uiState.selectedMood == mood
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectMood(mood) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = mood,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (selected) colors.inkPrimary else colors.inkSecondary,
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(2.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) colors.inkPrimary else colors.ground,
                                ),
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
                EmptyNotice(
                    message = "loading feed...",
                    subtext = "pulling audio streams",
                )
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
