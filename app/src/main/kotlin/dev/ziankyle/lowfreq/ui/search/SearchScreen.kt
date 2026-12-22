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
import androidx.compose.foundation.lazy.itemsIndexed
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
import dev.ziankyle.lowfreq.ui.components.TrackRow
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun SearchScreen(
    uiState: LowfreqUiState,
    activeTrackId: String?,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onPlayTrack: (Track, List<Track>, String) -> Unit,
    onTrackMore: (Track) -> Unit,
    contentBottomPadding: Dp,
) {
    val colors = lowfreqColors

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
                        color = colors.inkMuted,
                    )
                }
                BasicTextField(
                    value = uiState.searchQuery,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.inkPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(uiState.searchQuery) }),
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

        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = contentBottomPadding + 20.dp),
        ) {
            when {
                uiState.isSearching -> {
                    item(key = "searching") {
                        EmptyNotice(message = "searching...")
                    }
                }

                uiState.searchError != null -> {
                    item(key = "search_err") {
                        EmptyNotice(message = uiState.searchError)
                    }
                }

                uiState.searchResults.isNotEmpty() -> {
                    itemsIndexed(
                        items = uiState.searchResults,
                        key = { _, t -> "sr_${t.id}" },
                    ) { idx, track ->
                        TrackRow(
                            track = track,
                            isActive = track.id == activeTrackId,
                            showDivider = idx < uiState.searchResults.lastIndex,
                            onClick = { onPlayTrack(track, uiState.searchResults, "search") },
                            onMoreClick = { onTrackMore(track) },
                        )
                    }
                }

                uiState.searchHistory.isNotEmpty() -> {
                    item(key = "hist_header") {
                        Text(
                            text = "recent",
                            style = MonoMetaStyle,
                            color = colors.inkMuted,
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
                            message = "find any track",
                            subtext = "ad-free streaming and offline downloads",
                        )
                    }
                }
            }
        }
    }
}
