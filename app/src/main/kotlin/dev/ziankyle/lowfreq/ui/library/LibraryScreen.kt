package dev.ziankyle.lowfreq.ui.library

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.Playlist
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.model.formatStorageSize
import dev.ziankyle.lowfreq.ui.LowfreqUiState
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TrackRow
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.MonoIndexStyle
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

private val ARCHIVE_TABS = listOf("playlists", "liked", "offline")

@Composable
fun LibraryScreen(
    uiState: LowfreqUiState,
    activeTrackId: String?,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onTrackMore: (Track) -> Unit,
    contentBottomPadding: Dp,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val readyCount = uiState.downloadedTracks.count { it.isOfflineReady }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "archive",
                style = MaterialTheme.typography.displaySmall,
                color = colors.inkPrimary,
                modifier = Modifier.semantics { heading() },
            )

            val newInteraction = remember { MutableInteractionSource() }
            val newPressed by newInteraction.collectIsPressedAsState()
            val newAlpha by animateFloatAsState(
                targetValue = if (newPressed) 0.55f else 1f,
                animationSpec = tween(if (reducedMotion) 0 else LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
                label = "newPressAlpha",
            )

            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .graphicsLayer { alpha = newAlpha }
                    .clickable(
                        interactionSource = newInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            tactile?.tick()
                            onCreatePlaylist()
                        },
                    )
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = LowfreqIcons.Plus,
                    contentDescription = null,
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "new",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = colors.inkPrimary,
                )
            }
        }

        // Minimalist plain-text archive tabs (no pills, no boxes — crisp ink + hairline underline)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ARCHIVE_TABS.forEachIndexed { idx, label ->
                val isSelected = selectedTab == idx
                val duration = if (reducedMotion) 0 else LowfreqMotion.MicroMs
                val labelColor by animateColorAsState(
                    targetValue = if (isSelected) colors.inkPrimary else colors.inkMuted,
                    animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
                    label = "archiveTabText",
                )
                val underlineWidth by animateDpAsState(
                    targetValue = if (isSelected) 18.dp else 0.dp,
                    animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
                    label = "archiveTabUnderline",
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
                                if (selectedTab != idx) {
                                    tactile?.tick()
                                    selectedTab = idx
                                }
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = label,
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

        Spacer(Modifier.height(8.dp))

        // Subtle storage strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "offline storage",
                style = MonoMetaStyle,
                color = colors.inkSecondary,
            )
            Text(
                text = "$readyCount tracks · ${formatStorageSize(uiState.totalOfflineBytes)}",
                style = MonoMetaStyle,
                color = colors.inkPrimary,
            )
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentBottomPadding + 20.dp),
        ) {
            when (selectedTab) {
                0 -> {
                    item(key = "sys_liked") {
                        SystemCollectionRow(
                            index = 0,
                            icon = LowfreqIcons.HeartOutline,
                            title = "Liked songs",
                            count = uiState.likedTracks.size,
                            onClick = { selectedTab = 1 },
                        )
                    }
                    item(key = "sys_offline") {
                        SystemCollectionRow(
                            index = 1,
                            icon = LowfreqIcons.Download,
                            title = "Offline cache",
                            count = readyCount,
                            onClick = { selectedTab = 2 },
                        )
                    }
                    if (uiState.playlists.isEmpty()) {
                        item(key = "no_playlists") {
                            EmptyNotice(
                                message = "no custom playlists yet",
                                subtext = "tap + new to sort your tracks",
                            )
                        }
                    } else {
                        itemsIndexed(uiState.playlists, key = { _, p -> "pl_${p.id}" }) { idx, pl ->
                            PlaylistRow(
                                index = idx + 2,
                                playlist = pl,
                                showDivider = idx < uiState.playlists.lastIndex,
                                onClick = { onOpenPlaylist(pl.id) },
                            )
                        }
                    }
                }

                1 -> {
                    if (uiState.likedTracks.isEmpty()) {
                        item(key = "no_liked") {
                            EmptyNotice(
                                message = "no liked tracks yet",
                                subtext = "heart any song to keep it here",
                            )
                        }
                    } else {
                        itemsIndexed(uiState.likedTracks, key = { _, t -> "lk_${t.id}" }) { idx, track ->
                            TrackRow(
                                track = track,
                                indexNumber = idx + 1,
                                isActive = track.id == activeTrackId,
                                showDivider = idx < uiState.likedTracks.lastIndex,
                                onClick = { onPlayTrack(track, uiState.likedTracks, "liked") },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }

                2 -> {
                    if (uiState.downloadedTracks.isEmpty()) {
                        item(key = "no_dl") {
                            EmptyNotice(
                                message = "no offline tracks yet",
                                subtext = "download songs to listen with no internet",
                            )
                        }
                    } else {
                        itemsIndexed(uiState.downloadedTracks, key = { _, t -> "dl_${t.id}" }) { idx, track ->
                            TrackRow(
                                track = track,
                                indexNumber = idx + 1,
                                isActive = track.id == activeTrackId,
                                showDivider = idx < uiState.downloadedTracks.lastIndex,
                                onClick = { onPlayTrack(track, uiState.downloadedTracks, "offline") },
                                onMoreClick = { onTrackMore(track) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemCollectionRow(
    index: Int,
    icon: ImageVector,
    title: String,
    count: Int,
    onClick: () -> Unit,
) {
    val colors = lowfreqColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "%02d".format(index),
                style = MonoIndexStyle,
                color = colors.inkMuted,
                modifier = Modifier.width(26.dp),
            )
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = count.toString(),
                style = MonoMetaStyle,
                color = colors.inkMuted,
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 20.dp),
            thickness = 0.75.dp,
            color = colors.hairline.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun PlaylistRow(
    index: Int,
    playlist: Playlist,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    val colors = lowfreqColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "%02d".format(index),
                style = MonoIndexStyle,
                color = colors.inkMuted,
                modifier = Modifier.width(26.dp),
            )
            ArtworkImage(
                url = playlist.coverUrl,
                contentDescription = playlist.name,
                cornerRadius = 10.dp,
                modifier = Modifier.size(46.dp),
            )
            Spacer(Modifier.width(14.dp))
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = colors.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = playlist.trackCount.toString(),
                style = MonoMetaStyle,
                color = colors.inkMuted,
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
