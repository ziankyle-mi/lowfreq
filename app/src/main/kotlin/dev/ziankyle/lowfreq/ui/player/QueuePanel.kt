package dev.ziankyle.lowfreq.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ziankyle.lowfreq.core.model.Track
import dev.ziankyle.lowfreq.ui.components.ArtworkImage
import dev.ziankyle.lowfreq.ui.components.EmptyNotice
import dev.ziankyle.lowfreq.ui.components.LowfreqIcons
import dev.ziankyle.lowfreq.ui.components.TactileIconButton
import dev.ziankyle.lowfreq.ui.theme.MonoIndexStyle
import dev.ziankyle.lowfreq.ui.theme.lowfreqColors

@Composable
fun QueuePanel(
    queue: List<Track>,
    currentIndex: Int,
    onJump: (Int) -> Unit,
    onRemove: (Int) -> Unit,
) {
    val colors = lowfreqColors
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            EmptyNotice(message = "queue is empty")
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 12.dp),
    ) {
        itemsIndexed(queue, key = { idx, t -> "q_${idx}_${t.id}" }) { idx, track ->
            val isCurrent = idx == currentIndex
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJump(idx) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "%02d".format(idx + 1),
                        style = MonoIndexStyle,
                        color = if (isCurrent) colors.accent else colors.inkMuted,
                        modifier = Modifier.width(26.dp),
                    )
                    ArtworkImage(
                        url = track.thumbnailUrl,
                        contentDescription = track.title,
                        cornerRadius = 8.dp,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleSmall,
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
                    if (!isCurrent) {
                        TactileIconButton(
                            icon = LowfreqIcons.Close,
                            contentDescription = "remove from queue",
                            tint = colors.inkMuted,
                            iconSize = 15.dp,
                            touchSize = 48.dp,
                            onClick = { onRemove(idx) },
                        )
                    }
                }
                if (idx < queue.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        thickness = 0.75.dp,
                        color = colors.hairline.copy(alpha = 0.6f),
                    )
                }
            }
        }
    }
}
