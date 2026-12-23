package dev.ziankyle.lowfreq.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.AppTheme
import dev.ziankyle.lowfreq.core.model.formatStorageSize
import dev.ziankyle.lowfreq.ui.LowfreqUiState
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.SectionHeader
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.MonoMetaStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import dev.ziankyle.lowfreq.ui.theme.paletteFor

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
    val reducedMotion = LocalReducedMotion.current
    var filter by rememberSaveable { mutableStateOf(ThemeFilter.ALL) }

    val coreThemes = remember(filter) {
        AppTheme.entries
            .filter { !it.isJapaneseSet }
            .filter { theme ->
                when (filter) {
                    ThemeFilter.ALL -> true
                    ThemeFilter.DARK -> theme.isDark
                    ThemeFilter.LIGHT -> !theme.isDark
                }
            }
    }
    val japaneseThemes = remember(filter) {
        AppTheme.entries
            .filter { it.isJapaneseSet }
            .filter { theme ->
                when (filter) {
                    ThemeFilter.ALL -> true
                    ThemeFilter.DARK -> theme.isDark
                    ThemeFilter.LIGHT -> !theme.isDark
                }
            }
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "settings",
                    style = MaterialTheme.typography.displaySmall,
                    color = colors.inkPrimary,
                    modifier = Modifier.semantics { heading() },
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(colors.accent),
                    )
                    Text(
                        text = "${uiState.theme.displayName} · ${if (uiState.theme.isDark) "dark" else "light"}",
                        style = MonoMetaStyle,
                        color = colors.inkSecondary,
                    )
                }
            }
        }

        item(key = "active_specimen") {
            ActiveThemeSpecimenCard(
                theme = uiState.theme,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(14.dp))
        }

        item(key = "filter_tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ThemeFilter.entries.forEach { tab ->
                    val isSelected = filter == tab
                    val duration = if (reducedMotion) 0 else LowfreqMotion.MicroMs
                    val labelColor by animateColorAsState(
                        targetValue = if (isSelected) colors.inkPrimary else colors.inkMuted,
                        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
                        label = "themeFilterText",
                    )
                    val underlineWidth by animateDpAsState(
                        targetValue = if (isSelected) 18.dp else 0.dp,
                        animationSpec = tween(duration, easing = LowfreqMotion.EaseOut),
                        label = "themeFilterUnderline",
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
                                    if (filter != tab) {
                                        tactile?.tick()
                                        filter = tab
                                    }
                                },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = tab.label,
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

        if (coreThemes.isNotEmpty()) {
            item(key = "core_header") {
                SectionHeader(
                    title = "Core",
                    trailing = "%02d base".format(coreThemes.size),
                )
                Spacer(Modifier.height(12.dp))
            }

            item(key = "core_grid") {
                ThemePairRow(
                    first = coreThemes[0],
                    second = coreThemes.getOrNull(1),
                    activeTheme = uiState.theme,
                    onSelectTheme = onSelectTheme,
                )
                Spacer(Modifier.height(24.dp))
            }
        }

        if (japaneseThemes.isNotEmpty()) {
            item(key = "japanese_header") {
                SectionHeader(
                    title = "Japanese · set iii",
                    trailing = "%02d themes".format(japaneseThemes.size),
                )
                Spacer(Modifier.height(12.dp))
            }

            val rows = japaneseThemes.chunked(2)
            items(
                items = rows,
                key = { pair -> "jp_${pair.joinToString("_") { it.name }}" },
            ) { pair ->
                ThemePairRow(
                    first = pair[0],
                    second = pair.getOrNull(1),
                    activeTheme = uiState.theme,
                    onSelectTheme = onSelectTheme,
                )
                Spacer(Modifier.height(12.dp))
            }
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
                    text = "lowfreq · 1.1.0",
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
private fun ActiveThemeSpecimenCard(
    theme: AppTheme,
    modifier: Modifier = Modifier,
) {
    val colors = lowfreqColors
    val shape = RoundedCornerShape(18.dp)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(0.75.dp, colors.hairline.copy(alpha = 0.8f), shape)
            .padding(16.dp),
    ) {
        // Authentic 4-stop horizontal gradient ribbon
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(Brush.horizontalGradient(*colors.specimenStops.toTypedArray())),
        )

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "active theme",
                    style = MonoMetaStyle,
                    color = colors.inkMuted,
                )
                Spacer(Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = theme.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = theme.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .padding(bottom = 2.dp),
                    )
                }
            }
            if (!theme.kanji.isNullOrBlank()) {
                Spacer(Modifier.width(10.dp))
                Text(
                    text = theme.kanji,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.inkMuted,
                    maxLines = 1,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        HorizontalDivider(
            thickness = 0.75.dp,
            color = colors.hairline.copy(alpha = 0.7f),
        )

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            colors.specimenStops.zip(colors.shadeHexes).forEach { (stop, hex) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(stop.second)
                            .border(0.5.dp, colors.hairline, CircleShape),
                    )
                    Text(
                        text = hex,
                        style = MonoMetaStyle,
                        color = colors.inkSecondary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePairRow(
    first: AppTheme,
    second: AppTheme?,
    activeTheme: AppTheme,
    onSelectTheme: (AppTheme) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ThemeSpecimenTile(
            theme = first,
            isSelected = activeTheme == first,
            onClick = { onSelectTheme(first) },
            modifier = Modifier.weight(1f),
        )
        if (second != null) {
            ThemeSpecimenTile(
                theme = second,
                isSelected = activeTheme == second,
                onClick = { onSelectTheme(second) },
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ThemeSpecimenTile(
    theme: AppTheme,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeColors = lowfreqColors
    val palette = remember(theme) { paletteFor(theme) }
    val tactile = LocalTactile.current
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed && !reducedMotion) 0.975f else 1f,
        animationSpec = tween(if (reducedMotion) 0 else LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "themeTilePress",
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) activeColors.inkPrimary else activeColors.hairline.copy(alpha = 0.85f),
        animationSpec = tween(if (reducedMotion) 0 else LowfreqMotion.MicroMs, easing = LowfreqMotion.EaseOut),
        label = "themeTileBorder",
    )
    val borderWidth = if (isSelected) 1.5.dp else 0.75.dp
    val shape = RoundedCornerShape(16.dp)

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(palette.ground)
            .border(borderWidth, borderColor, shape)
            .semantics { selected = isSelected }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = palette.inkPrimary),
                role = Role.RadioButton,
                onClick = {
                    if (!isSelected) {
                        tactile?.click()
                        onClick()
                    } else {
                        tactile?.tick()
                    }
                },
            ),
    ) {
        // Gradient specimen header (exact Ruben Hume stops)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(Brush.horizontalGradient(*palette.specimenStops.toTypedArray()))
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(palette.ground.copy(alpha = 0.86f))
                        .border(0.75.dp, palette.inkPrimary.copy(alpha = 0.4f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = LowfreqIcons.Check,
                        contentDescription = "selected",
                        tint = palette.inkPrimary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }

        // Matte body painted in the theme's real ground + ink tokens
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = theme.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!theme.kanji.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = theme.kanji,
                        style = MonoMetaStyle,
                        color = palette.inkMuted,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(2.dp))

            Text(
                text = theme.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.inkSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    palette.specimenStops.forEach { (_, stopColor) ->
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(stopColor)
                                .border(0.5.dp, palette.hairline, CircleShape),
                        )
                    }
                }
                Text(
                    text = if (isSelected) "active" else if (theme.isDark) "dark" else "light",
                    style = MonoMetaStyle,
                    color = if (isSelected) palette.accent else palette.inkMuted,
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
