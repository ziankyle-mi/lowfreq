package dev.ziankyle.lowfreq.ui.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.core.model.AppTheme
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors
import dev.ziankyle.lowfreq.ui.theme.paletteFor

@Composable
internal fun ThemeSwitch(dark: Boolean, onToggle: () -> Unit) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    val offset = animateDpAsState(
        if (dark) 0.dp else 32.dp,
        tween(if (LocalReducedMotion.current) 0 else 190, easing = LowfreqMotion.EaseOut),
        label = "dayNight",
    )
    Box(Modifier.size(76.dp, 48.dp).clip(CircleShape)
        .semantics { contentDescription = "dark theme" }
        .toggleable(value = dark, role = Role.Switch) { tactile?.click(); onToggle() },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(68.dp, 36.dp).background(colors.surfaceElevated, CircleShape).padding(3.dp)) {
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(offset.value.roundToPx(), 0) }
                .size(30.dp).background(colors.inkPrimary, CircleShape))
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(LowfreqIcons.Moon, LowfreqIcons.Sun).forEachIndexed { index, icon ->
                    Icon(icon, null, Modifier.size(30.dp).padding(7.dp),
                        tint = if (dark == (index == 0)) colors.inkInverse else colors.inkSecondary)
                }
            }
        }
    }
}

@Composable
internal fun ThemeRecord(theme: AppTheme) {
    val colors = lowfreqColors
    val reducedMotion = LocalReducedMotion.current
    Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().heightIn(min = 154.dp)
        .clip(RoundedCornerShape(10.dp)).background(colors.surface).clipToBounds()) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * .85f, size.height * .55f)
            val radius = size.width * .32f
            drawCircle(colors.ground, radius, center)
            repeat(26) { i ->
                drawCircle(colors.inkPrimary.copy(alpha = if (i % 6 == 0) .22f else .09f),
                    radius * (.97f - .023f * i), center, style = Stroke(.6.dp.toPx()))
            }
            drawCircle(colors.accent, radius * .35f, center)
            drawCircle(colors.ground, radius * .045f, center)
        }
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.56f).padding(16.dp)) {
            Text("current theme", style = MaterialTheme.typography.labelMedium, color = colors.inkSecondary)
            Spacer(Modifier.height(14.dp))
            Crossfade(
                targetState = theme,
                animationSpec = tween(if (reducedMotion) 0 else 180, easing = LowfreqMotion.EaseOut),
                label = "themeRecordLabel",
            ) { activeTheme ->
                Column {
                    Text(activeTheme.displayName, style = MaterialTheme.typography.headlineMedium, color = colors.inkPrimary)
                    Spacer(Modifier.height(3.dp))
                    Text(listOfNotNull(activeTheme.kanji, activeTheme.subtitle).joinToString("  ·  "),
                        style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
                }
            }
        }
    }
}

@Composable
internal fun ThemeRow(theme: AppTheme, active: Boolean, onSelect: (AppTheme) -> Unit) {
    val palette = paletteFor(theme)
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    HorizontalDivider(Modifier.padding(horizontal = 20.dp), thickness = .5.dp, color = colors.hairline)
    Row(
        Modifier.fillMaxWidth().selectable(active, role = Role.RadioButton) {
            if (!active) { tactile?.click(); onSelect(theme) }
        }.padding(horizontal = 20.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val shape = RoundedCornerShape(5.dp)
        Row(Modifier.size(76.dp, 40.dp).clip(shape).border(.5.dp, colors.inkPrimary.copy(.15f), shape)) {
            palette.specimenStops.forEachIndexed { i, (_, color) ->
                Box(Modifier.fillMaxHeight().weight(if (i == 0) 1.6f else 1f).background(color))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(theme.displayName, style = MaterialTheme.typography.titleMedium, color = colors.inkPrimary)
            Text(theme.subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary)
        }
        theme.kanji?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.inkSecondary) }
        Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
            if (active) Icon(LowfreqIcons.CheckCircle, null, tint = colors.inkPrimary)
            else Box(Modifier.size(16.dp).border(1.dp, colors.inkSecondary.copy(.55f), CircleShape))
        }
    }
}
