package io.github.appsbys.gallery.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.appsbys.gallery.R
import io.github.appsbys.gallery.data.MediaActions
import io.github.appsbys.gallery.data.MediaItem

/**
 * A titled grid with multi-select. Used for the Photos tab, a single album and the trash.
 *
 * @param onBack shows a back arrow when not null.
 * @param windowInsets insets the grid must keep clear of (the navigation bar when there is no bottom bar).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaGridScreen(
    title: String,
    items: List<MediaItem>,
    loaded: Boolean,
    isTrash: Boolean,
    emptyText: String,
    actions: MediaActions,
    onOpen: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    groupByMonth: Boolean = false,
    windowInsets: WindowInsets = WindowInsets(0),
    header: (@Composable () -> Unit)? = null,
) {
    var selection by remember { mutableStateOf(emptySet<Long>()) }
    // Drop selected ids that disappeared (deleted, moved to trash...).
    LaunchedEffect(items) {
        if (selection.isNotEmpty()) {
            val ids = items.mapTo(HashSet()) { it.id }
            selection = selection.filterTo(HashSet()) { it in ids }
        }
    }
    val selecting = selection.isNotEmpty()
    val selectedItems = { items.filter { it.id in selection } }

    BackHandler(enabled = onBack != null && !selecting) { onBack?.invoke() }
    BackHandler(enabled = selecting) { selection = emptySet() }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = windowInsets,
        topBar = {
            TopAppBar(
                colors = if (selecting) {
                    TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                } else {
                    TopAppBarDefaults.topAppBarColors()
                },
                title = {
                    Text(if (selecting) pluralStringResource(R.plurals.selected_count, selection.size, selection.size) else title)
                },
                navigationIcon = {
                    when {
                        selecting -> IconButton(onClick = { selection = emptySet() }) {
                            Icon(GalleryIcons.Close, contentDescription = stringResource(R.string.action_clear_selection))
                        }
                        onBack != null -> IconButton(onClick = onBack) {
                            Icon(GalleryIcons.Back, contentDescription = stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (selecting) {
                        IconButton(onClick = { selection = items.mapTo(HashSet()) { it.id } }) {
                            Icon(GalleryIcons.SelectAll, contentDescription = stringResource(R.string.action_select_all))
                        }
                        if (isTrash) {
                            IconButton(onClick = { actions.restore(selectedItems()) }) {
                                Icon(GalleryIcons.Restore, contentDescription = stringResource(R.string.action_restore))
                            }
                            IconButton(onClick = { actions.deleteForever(selectedItems()) }) {
                                Icon(GalleryIcons.DeleteForever, contentDescription = stringResource(R.string.action_delete_forever))
                            }
                        } else {
                            IconButton(onClick = { actions.share(selectedItems()) }) {
                                Icon(GalleryIcons.Share, contentDescription = stringResource(R.string.action_share))
                            }
                            IconButton(onClick = { actions.trash(selectedItems()) }) {
                                Icon(GalleryIcons.Delete, contentDescription = stringResource(R.string.action_delete))
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        when {
            !loaded -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            items.isEmpty() && header == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(emptyText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> MediaGrid(
                items = items,
                selection = selection,
                onOpen = onOpen,
                onToggle = { item ->
                    selection = if (item.id in selection) selection - item.id else selection + item.id
                },
                groupByMonth = groupByMonth,
                contentPadding = padding,
                header = header,
            )
        }
    }
}

/** Small explanatory text shown above a grid. */
@Composable
fun GridNote(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
    )
}
