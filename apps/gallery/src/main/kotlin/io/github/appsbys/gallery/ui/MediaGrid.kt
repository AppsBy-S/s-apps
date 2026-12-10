package io.github.appsbys.gallery.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import io.github.appsbys.gallery.data.MediaItem

private sealed interface GridEntry {
    data class Header(val key: Int, val label: String) : GridEntry
    data class Media(val item: MediaItem) : GridEntry
}

/**
 * Square grid of thumbnails. Tap opens, long press starts selecting; while selecting, taps toggle.
 * With [groupByMonth], a month header precedes each month.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaGrid(
    items: List<MediaItem>,
    selection: Set<Long>,
    onOpen: (MediaItem) -> Unit,
    onToggle: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    groupByMonth: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    state: LazyGridState = rememberLazyGridState(),
    header: (@Composable () -> Unit)? = null,
) {
    val entries: List<GridEntry> = remember(items, groupByMonth) {
        if (!groupByMonth) {
            items.map<MediaItem, GridEntry> { GridEntry.Media(it) }
        } else {
            buildList<GridEntry> {
                var month = -1
                for (item in items) {
                    val key = monthKey(item.dateMs)
                    if (key != month) {
                        month = key
                        add(GridEntry.Header(key, formatMonth(item.dateMs)))
                    }
                    add(GridEntry.Media(item))
                }
            }
        }
    }
    val selecting = selection.isNotEmpty()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(88.dp),
        modifier = modifier.fillMaxSize(),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (header != null) {
            item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
        }
        items(
            count = entries.size,
            key = { index ->
                when (val e = entries[index]) {
                    is GridEntry.Header -> "month-${e.key}"
                    is GridEntry.Media -> e.item.id
                }
            },
            span = { index -> if (entries[index] is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
            contentType = { index -> if (entries[index] is GridEntry.Header) "month" else "media" },
        ) { index ->
            when (val e = entries[index]) {
                is GridEntry.Header -> Text(
                    text = e.label,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp),
                )
                is GridEntry.Media -> MediaCell(
                    item = e.item,
                    selected = e.item.id in selection,
                    selecting = selecting,
                    modifier = Modifier.combinedClickable(
                        onClick = { if (selecting) onToggle(e.item) else onOpen(e.item) },
                        onLongClick = { onToggle(e.item) },
                    ),
                )
            }
        }
    }
}

@Composable
private fun MediaCell(item: MediaItem, selected: Boolean, selecting: Boolean, modifier: Modifier) {
    val thumb by rememberThumbnail(item.uri, GRID_THUMB_PX)
    val inset by animateFloatAsState(if (selected) 0.85f else 1f, label = "selection")
    val selectedShape = MaterialTheme.shapes.small
    Box(
        modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = inset
                    scaleY = inset
                    clip = selected
                    shape = selectedShape
                },
        ) {
            thumb?.let {
                Image(it, contentDescription = item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        if (item.isVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(MaterialTheme.shapes.extraSmall)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            ) {
                Icon(GalleryIcons.Play, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                Text(formatDuration(item.durationMs), color = Color.White, style = MaterialTheme.typography.labelSmall)
            }
        }
        if (selecting) {
            Icon(
                imageVector = if (selected) GalleryIcons.Checked else GalleryIcons.Unchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent, CircleShape),
            )
        }
    }
}
