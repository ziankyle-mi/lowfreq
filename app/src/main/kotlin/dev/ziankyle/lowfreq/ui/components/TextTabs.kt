package dev.ziankyle.lowfreq.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.feedback.LocalTactile
import dev.ziankyle.lowfreq.ui.theme.LocalReducedMotion
import dev.ziankyle.lowfreq.ui.theme.LowfreqMotion
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun <T> TextTabs(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val colors = lowfreqColors
    val tactile = LocalTactile.current
    Row(
        Modifier.horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val active = selected == option
            val scale = animateFloatAsState(
                if (active) 1f else 0f,
                tween(if (LocalReducedMotion.current) 0 else LowfreqMotion.MicroMs),
                label = "selection",
            )
            Column(
                Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .selectable(active, role = Role.Tab) {
                        if (!active) {
                            tactile?.tick()
                            onSelect(option)
                        }
                    }.padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text(label(option), color = if (active) colors.inkPrimary else colors.inkSecondary,
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(20.dp, 2.dp).graphicsLayer { scaleX = scale.value }.background(colors.inkPrimary))
            }
        }
    }
}
