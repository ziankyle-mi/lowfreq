package dev.ziankyle.lowfreq.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.AppTheme
import dev.ziankyle.lowfreq.core.model.formatStorageSize
import dev.ziankyle.lowfreq.ui.LowfreqUiState
import dev.ziankyle.lowfreq.ui.components.SectionHeader
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import dev.ziankyle.lowfreq.ui.components.TextTabs

private enum class ThemeFilter(val label: String) {
    ALL("all"),
    DARK("dark"),
    LIGHT("light"),
}

@Composable
fun SettingsScreen(
    uiState: LowfreqUiState,
    onSelectTheme: (AppTheme) -> Unit,
    onToggleHaptics: () -> Unit,
    onClearSearchHistory: () -> Unit,
    contentBottomPadding: Dp,
    listState: LazyListState = rememberLazyListState(),
) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    var filter by rememberSaveable { mutableStateOf(ThemeFilter.ALL) }
    val themes = AppTheme.entries.filter {
        filter == ThemeFilter.ALL || it.isDark == (filter == ThemeFilter.DARK)
    }
    val readyOfflineCount = uiState.downloadedTracks.count { it.isOfflineReady }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.ground),
        contentPadding = PaddingValues(bottom = contentBottomPadding + 24.dp),
    ) {
        item(key = "masthead") {
            Text(
                "settings", style = MaterialTheme.typography.displaySmall, color = colors.inkPrimary,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp).semantics { heading() },
            )
            ThemeRecord(uiState.theme)
        }
        item(key = "filter_tabs") {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("themes", modifier = Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall, color = colors.inkPrimary)
                TextTabs(ThemeFilter.entries, filter, { it.label }) { filter = it }
            }
        }
        items(themes, key = { it.name }) { theme ->
            ThemeRow(theme, theme == uiState.theme, onSelectTheme)
        }

        item(key = "preferences_section") {
            Spacer(Modifier.height(16.dp))
            SectionHeader(title = "Preferences")
            Spacer(Modifier.height(12.dp))

            val surfaceShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(surfaceShape)
                    .background(colors.surface)
                    .border(0.75.dp, colors.hairline.copy(alpha = 0.7f), surfaceShape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .clickable(role = Role.Switch) {
                            onToggleHaptics()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "haptics",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "tactile detents on controls",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    ArchitecturalToggle(checked = uiState.hapticsEnabled)
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    thickness = 0.75.dp,
                    color = colors.hairline.copy(alpha = 0.7f),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "offline cache",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.inkPrimary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$readyOfflineCount tracks stored locally",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.inkSecondary,
                        )
                    }
                    Text(
                        text = formatStorageSize(uiState.totalOfflineBytes),
                        style = MonoMetaStyle,
                        color = colors.inkPrimary,
                    )
                }

                if (uiState.searchHistory.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.75.dp,
                        color = colors.hairline.copy(alpha = 0.7f),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "search history",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.inkPrimary,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "${uiState.searchHistory.size} recent queries",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.inkSecondary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Button) {
                                    tactile?.remove()
                                    onClearSearchHistory()
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "clear",
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
        }

        item(key = "footer") {
            Spacer(Modifier.height(24.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "lowfreq · 1.3.0",
                    style = MonoMetaStyle,
                    color = colors.inkMuted,
                )
                Text(
                    text = "local-first · zero telemetry",
                    style = MonoMetaStyle,
                    color = colors.inkMuted,
                )
            }
        }
    }
}

@Composable
private fun ArchitecturalToggle(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val reducedMotion = LocalReducedMotion.current
    val duration = if (reducedMotion) 0 else LowfreqMotion.MicroMs

    val trackBg by animateColorAsState(
        targetValue = if (checked) colors.inkPrimary else colors.surfaceElevated,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "toggleTrack",
    )
    val trackBorder by animateColorAsState(
        targetValue = if (checked) colors.inkPrimary else colors.hairline,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "toggleBorder",
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) colors.inkInverse else colors.inkMuted,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "toggleThumb",
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 18.dp else 0.dp,
        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
        label = "toggleOffset",
    )

    Box(
        modifier = modifier
            .width(44.dp)
            .height(26.dp)
            .clip(CircleShape)
            .background(trackBg)
            .border(0.75.dp, trackBorder, CircleShape)
            .padding(3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(20.dp)
                .clip(CircleShape)
                .background(thumbColor),
        )
    }
}
