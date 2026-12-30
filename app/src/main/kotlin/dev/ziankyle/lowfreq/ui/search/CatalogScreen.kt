package dev.ziankyle.lowfreq.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.model.CatalogItem
import dev.ziankyle.lowfreq.core.model.CatalogPage
import dev.ziankyle.lowfreq.core.model.PageKind
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.components.TrackRow
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
internal fun CatalogScreen(
    page: CatalogPage,
    activeTrackId: String?,
    onOpen: (CatalogItem) -> Unit,
    onBack: () -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onTrackMore: (Track) -> Unit,
    bottom: Dp,
) {
    val colors = lowfreqColors
    val entry = page.item
    val artist = entry.kind == PageKind.ARTIST
    val album = entry.kind == PageKind.ALBUM
    val source = if (artist || album) entry.title else entry.artist
    Column(Modifier.fillMaxSize().background(colors.ground)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TactileIconButton(LowfreqIcons.Back, "back", onBack)
            Text(when (entry.kind) {
                PageKind.ARTIST -> "artist"
                PageKind.ALBUM -> "album"
                else -> entry.artist
            }, color = colors.inkSecondary, style = MaterialTheme.typography.titleSmall,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }

        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = bottom + 34.dp)) {
            item {
                if (album) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                        ArtworkImage(entry.artwork, entry.title, Modifier.widthIn(max = 256.dp).fillMaxWidth(.72f), 5.dp)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (artist) ArtworkImage(entry.artwork, entry.title, Modifier.size(92.dp), 46.dp)
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.displaySmall, color = colors.inkPrimary,
                            modifier = Modifier.semantics { heading() })
                        if (album) {
                            val count = page.tracks.size
                            val info = listOf(entry.artist, entry.year, when (count) {
                                0 -> ""
                                1 -> "1 song"
                                else -> "$count songs"
                            }).filter { it.isNotBlank() }
                            Text(info.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    page.tracks.firstOrNull()?.let { first ->
                        TactileIconButton(
                            LowfreqIcons.Play, if (album) "play album" else "play top songs",
                            { onPlayTrack(first, page.tracks, source) },
                            Modifier.clip(CircleShape).background(colors.inkPrimary), tint = colors.inkInverse,
                        )
                    }
                }
                if (page.loading) EmptyNotice("loading…")
                if (page.failed) RetryNotice { onOpen(entry) }
            }
            if (page.tracks.isNotEmpty()) {
                if (artist) item {
                    GroupTitle("top songs", page.moreSongs?.let { { onOpen(it) } })
                }
                if (album) item { HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = colors.hairline) }
                songRows(page.tracks, activeTrackId, source, onPlayTrack, onTrackMore, numbered = album)
            }
            page.shelves.forEach { shelf ->
                if (artist) {
                    item {
                        GroupTitle(shelf.title, shelf.more?.let { { onOpen(it) } })
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(shelf.releases, key = { it.id }) { release ->
                                Column(Modifier.width(142.dp).clickable { onOpen(release) }.padding(bottom = 14.dp)) {
                                    ArtworkImage(release.artwork, release.title, Modifier.fillMaxWidth(), 5.dp)
                                    Text(release.title, color = colors.inkPrimary, style = MaterialTheme.typography.titleMedium,
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
                                    Text(release.year, color = colors.inkSecondary, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                } else {
                    items(shelf.releases, key = { it.id }) { CatalogRow(it, onOpen) }
                }
            }
        }
    }
}

internal fun LazyListScope.songRows(
    tracks: List<Track>, activeTrackId: String?, source: String,
    onPlay: (Track, List<Track>, String) -> Unit, onMore: (Track) -> Unit, numbered: Boolean = false,
) {
    itemsIndexed(tracks, key = { index, song -> "song_${index}_${song.id}" }) { index, song ->
        TrackRow(
            track = song, isActive = song.id == activeTrackId, showDivider = index < tracks.lastIndex,
            indexNumber = if (numbered) index + 1 else null,
            onClick = { onPlay(song, tracks, source) }, onMoreClick = { onMore(song) },
        )
    }
}

@Composable
internal fun GroupTitle(title: String, onMore: (() -> Unit)?) {
    val colors = lowfreqColors
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.headlineSmall, color = colors.inkPrimary,
            modifier = Modifier.weight(1f).semantics { heading() })
        if (onMore != null) {
            Text("see all", style = MaterialTheme.typography.titleSmall, color = colors.inkSecondary,
                modifier = Modifier.clickable(role = Role.Button, onClickLabel = "see all $title", onClick = onMore)
                    .padding(horizontal = 20.dp, vertical = 16.dp))
        }
    }
}

@Composable
internal fun CatalogRow(entry: CatalogItem, onOpen: (CatalogItem) -> Unit) {
    val colors = lowfreqColors
    val artist = entry.kind == PageKind.ARTIST
    Row(Modifier.fillMaxWidth().clickable { onOpen(entry) }.padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        ArtworkImage(entry.artwork, entry.title, Modifier.size(54.dp), if (artist) 27.dp else 5.dp)
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            val subtitle = if (artist) "artist" else listOf(entry.artist, entry.year)
                .filter { it.isNotBlank() }.joinToString("  ·  ")
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(LowfreqIcons.ChevronDown, null, Modifier.size(16.dp).rotate(-90f), tint = colors.inkSecondary)
    }
}

@Composable
internal fun RetryNotice(onRetry: () -> Unit) {
    EmptyNotice("couldn’t load music", "tap to retry", Modifier.clickable(role = Role.Button, onClick = onRetry))
}
