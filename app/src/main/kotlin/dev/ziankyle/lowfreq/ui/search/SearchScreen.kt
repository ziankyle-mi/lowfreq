package dev.ziankyle.lowfreq.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalFocusManager
import dev.ziankyle.lowfreq.core.model.CatalogItem
import dev.ziankyle.lowfreq.core.model.SearchFilter
import dev.ziankyle.lowfreq.ui.components.TextTabs
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.ui.LowfreqUiState
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun SearchScreen(
    uiState: LowfreqUiState,
    activeTrackId: String?,
    onQueryChange: (String) -> Unit,
    onFilter: (SearchFilter) -> Unit,
    onOpen: (CatalogItem) -> Unit,
    onBack: () -> Unit,
    onSubmitSearch: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onTrackMore: (Track) -> Unit,
    contentBottomPadding: Dp,
) {
    val colors = lowfreqColors
    val focus = LocalFocusManager.current
    val results = key(uiState.searchQuery, uiState.searchFilter) { rememberLazyListState() }
    val state = rememberSaveableStateHolder()
    val depth = uiState.pages.size
    LaunchedEffect(depth) { state.removeState(depth + 1) }
    val page = uiState.pages.lastOrNull()
    if (page != null) {
        state.SaveableStateProvider(depth) {
            CatalogScreen(page, activeTrackId, onOpen, onBack, onPlayTrack, onTrackMore, contentBottomPadding)
        }
        return
    }
    val filter = uiState.searchFilter
    val all = filter == SearchFilter.ALL
    val artists = when (filter) {
        SearchFilter.ALL -> uiState.artists.take(2)
        SearchFilter.ARTISTS -> uiState.artists
        else -> emptyList()
    }
    val albums = when (filter) {
        SearchFilter.ALL -> uiState.albums.take(3)
        SearchFilter.ALBUMS -> uiState.albums
        else -> emptyList()
    }
    val songs = if (all || filter == SearchFilter.SONGS) uiState.searchResults else emptyList()
    val open: (CatalogItem) -> Unit = { focus.clearFocus(); onOpen(it) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
    ) {
        Text(
            text = "search",
            style = MaterialTheme.typography.displaySmall,
            color = colors.inkPrimary,
            modifier = Modifier
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 14.dp)
                .semantics { heading() },
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface)
                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = LowfreqIcons.Search,
                contentDescription = null,
                tint = colors.inkSecondary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (uiState.searchQuery.isEmpty()) {
                    Text(
                        text = "songs, artists, albums",
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.inkSecondary,
                    )
                }
                BasicTextField(
                    value = uiState.searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); onSubmitSearch(uiState.searchQuery) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (uiState.searchQuery.isNotEmpty()) {
                TactileIconButton(
                    icon = LowfreqIcons.Close,
                    contentDescription = "clear search",
                    tint = colors.inkSecondary,
                    iconSize = 16.dp,
                    touchSize = 48.dp,
                    onClick = { onQueryChange("") },
                )
            } else {
                Spacer(Modifier.height(48.dp))
            }
        }

        Spacer(Modifier.height(8.dp))
        TextTabs(SearchFilter.entries, filter, { it.label }, onFilter)
        LazyColumn(
            state = results,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentBottomPadding + 32.dp),
        ) {
            when {
                uiState.searchQuery.isNotBlank() -> {
                    if (artists.isNotEmpty()) {
                        if (all) item { GroupTitle("artists", onMore = { onFilter(SearchFilter.ARTISTS) }) }
                        items(artists, key = { it.id }) { CatalogRow(it, open) }
                    }
                    if (songs.isNotEmpty()) {
                        if (all) item { GroupTitle("songs", onMore = { onFilter(SearchFilter.SONGS) }) }
                        songRows(if (all) songs.take(4) else songs, activeTrackId, "search",
                            { track, _, source -> focus.clearFocus(); onPlayTrack(track, songs, source) }, onTrackMore)
                    }
                    if (albums.isNotEmpty()) {
                        if (all) item { GroupTitle("albums", onMore = { onFilter(SearchFilter.ALBUMS) }) }
                        items(albums, key = { it.id }) { CatalogRow(it, open) }
                    }
                    if (artists.isEmpty() && songs.isEmpty() && albums.isEmpty()) {
                        item {
                            when {
                                uiState.isSearching -> EmptyNotice("searching…")
                                filter in uiState.failedFilters || (all && uiState.failedFilters.isNotEmpty()) ->
                                    RetryNotice { onSubmitSearch(uiState.searchQuery) }
                                else -> EmptyNotice("no matches", "try another spelling or filter")
                            }
                        }
                    }
                }

                uiState.searchHistory.isNotEmpty() -> {
                    item(key = "hist_header") {
                        Text(
                            text = "recent",
                            style = MonoMetaStyle,
                            color = colors.inkSecondary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                        )
                    }
                    items(uiState.searchHistory, key = { "sh_$it" }) { query ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSubmitSearch(query) },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = query,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = colors.inkPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                TactileIconButton(
                                    icon = LowfreqIcons.Close,
                                    contentDescription = "remove search",
                                    tint = colors.inkMuted,
                                    iconSize = 15.dp,
                                    touchSize = 48.dp,
                                    onClick = { onDeleteHistory(query) },
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                thickness = 0.75.dp,
                                color = colors.hairline.copy(alpha = 0.6f),
                            )
                        }
                    }
                }

                else -> {
                    item(key = "search_idle") {
                        EmptyNotice(
                            message = "search your music",
                            subtext = "find an artist, song or album",
                        )
                    }
                }
            }
        }
    }
}
