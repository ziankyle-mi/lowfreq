package dev.ziankyle.lowfreq.ui.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.Playlist
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.core.model.formatDuration
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.MonoIndexStyle
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    tracks: List<Track>,
    activeTrackId: String?,
    onBack: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onShufflePlay: () -> Unit,
    onDownloadAll: () -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    contentBottomPadding: Dp,
    predictiveBackProgress: Float = 0f,
    predictiveBackSwipeFromLeft: Boolean = true,
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    val totalMs = tracks.sumOf { it.durationMs }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val backScale = if (reducedMotion) 1f else 1f - (predictiveBackProgress * 0.065f)
    val backShiftPx = with(LocalDensity.current) {
        val dir = if (predictiveBackSwipeFromLeft) 1f else -1f
        (predictiveBackProgress * 22f * dir).dp.toPx()
    }
    val backRadius = (predictiveBackProgress * 24f).dp

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = colors.surfaceElevated,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = "delete \"${playlist.name}\"?",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.inkPrimary,
                )
            },
            text = {
                Text(
                    text = "this removes the playlist only. your liked songs and offline files stay intact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.inkSecondary,
                )
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "cancel",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.inkSecondary,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        tactile?.remove()
                        onDeletePlaylist()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(
                        text = "delete",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = backScale
                scaleY = backScale
                translationX = backShiftPx
            }
            .clip(RoundedCornerShape(backRadius))
            .background(colors.ground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TactileIconButton(
                icon = LowfreqIcons.Back,
                contentDescription = "back",
                onClick = onBack,
            )
            Text(
                text = "playlist",
                style = MonoMetaStyle,
                color = colors.inkMuted,
            )
            TactileIconButton(
                icon = LowfreqIcons.Trash,
                contentDescription = "delete playlist",
                tint = colors.accent,
                iconSize = 18.dp,
                onClick = {
                    tactile?.tick()
                    showDeleteConfirm = true
                },
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentBottomPadding + 24.dp),
        ) {
            item(key = "header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(
                            url = playlist.coverUrl,
                            contentDescription = playlist.name,
                            cornerRadius = 14.dp,
                            modifier = Modifier.size(92.dp),
                        )
                        Spacer(Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.inkPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "${tracks.size} tracks · ${formatDuration(totalMs)}",
                                style = MonoMetaStyle,
                                color = colors.inkSecondary,
                            )
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.inkPrimary)
                                .clickable(enabled = tracks.isNotEmpty()) {
                                    tracks.firstOrNull()?.let { onPlayTrack(it, tracks, playlist.name) }
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = LowfreqIcons.Play,
                                contentDescription = null,
                                tint = colors.inkInverse,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "play",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkInverse,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .clickable(enabled = tracks.isNotEmpty(), onClick = onShufflePlay)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = LowfreqIcons.Shuffle,
                                contentDescription = null,
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "shuffle",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkPrimary,
                            )
                        }

                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .clickable(enabled = tracks.isNotEmpty(), onClick = onDownloadAll)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = LowfreqIcons.Download,
                                contentDescription = null,
                                tint = colors.inkPrimary,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "offline",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.inkPrimary,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                }
            }

            if (tracks.isEmpty()) {
                item(key = "empty") {
                    EmptyNotice(
                        message = "playlist is empty",
                        subtext = "tap the menu on any song to add it here",
                    )
                }
            } else {
                itemsIndexed(tracks, key = { _, t -> "plt_${t.id}" }) { index, track ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlayTrack(track, tracks, playlist.name) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "%02d".format(index + 1),
                                style = MonoIndexStyle,
                                color = if (track.id == activeTrackId) colors.accent else colors.inkMuted,
                                modifier = Modifier.width(24.dp),
                            )
                            ArtworkImage(
                                url = track.thumbnailUrl,
                                contentDescription = track.title,
                                cornerRadius = 9.dp,
                                modifier = Modifier.size(46.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.titleMedium,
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
                            if (index > 0) {
                                TactileIconButton(
                                    icon = LowfreqIcons.ArrowUp,
                                    contentDescription = "move up",
                                    tint = colors.inkMuted,
                                    iconSize = 15.dp,
                                    touchSize = 40.dp,
                                    onClick = { onMoveTrack(index, index - 1) },
                                )
                            }
                            if (index < tracks.lastIndex) {
                                TactileIconButton(
                                    icon = LowfreqIcons.ArrowDown,
                                    contentDescription = "move down",
                                    tint = colors.inkMuted,
                                    iconSize = 15.dp,
                                    touchSize = 40.dp,
                                    onClick = { onMoveTrack(index, index + 1) },
                                )
                            }
                            TactileIconButton(
                                icon = LowfreqIcons.Close,
                                contentDescription = "remove from playlist",
                                tint = colors.inkMuted,
                                iconSize = 15.dp,
                                touchSize = 40.dp,
                                onClick = { onRemoveTrack(track.id) },
                            )
                        }
                        if (index < tracks.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                thickness = 0.75.dp,
                                color = colors.hairline.copy(alpha = 0.7f),
                            )
                        }
                    }
                }
            }
        }
    }
}
