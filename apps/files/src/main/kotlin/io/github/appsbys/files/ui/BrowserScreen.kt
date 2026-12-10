package io.github.appsbys.files.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SdStorage
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.appsbys.files.R
import io.github.appsbys.files.data.Entry
import io.github.appsbys.files.data.SortBy
import io.github.appsbys.files.data.Volume
import io.github.appsbys.files.data.iconFor
import java.io.File

private sealed interface DialogRequest {
    data object NewFolder : DialogRequest
    data class Rename(val file: File) : DialogRequest
    data class Delete(val files: List<File>) : DialogRequest
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(vm: FilesViewModel = viewModel()) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<DialogRequest?>(null) }

    LaunchedEffect(vm) {
        vm.messages.collect { snackbar.showSnackbar(context.getString(it)) }
    }
    // Pick up changes made by other apps and newly plugged-in drives.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshVolumes()
        vm.reload()
    }

    val selecting = vm.selection.isNotEmpty()
    BackHandler(enabled = !selecting && !vm.atRoot) { vm.up() }
    BackHandler(enabled = selecting) { vm.clearSelection() }

    Scaffold(
        topBar = {
            if (selecting) {
                SelectionBar(
                    vm = vm,
                    onDelete = { dialog = DialogRequest.Delete(vm.selection.toList()) },
                    onRename = { dialog = DialogRequest.Rename(it) },
                )
            } else {
                BrowseBar(vm)
            }
        },
        bottomBar = {
            vm.clip?.let { clip ->
                BottomAppBar {
                    val count = clip.files.size
                    Text(
                        pluralStringResource(if (clip.move) R.plurals.clip_move else R.plurals.clip_copy, count, count),
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    TextButton(onClick = vm::cancelClip) { Text(stringResource(R.string.cancel)) }
                    FilledTonalButton(
                        onClick = vm::paste,
                        enabled = !vm.busy,
                        modifier = Modifier.padding(end = 16.dp),
                    ) { Text(stringResource(R.string.paste_here)) }
                }
            }
        },
        floatingActionButton = {
            if (!selecting && vm.clip == null) {
                FloatingActionButton(onClick = { dialog = DialogRequest.NewFolder }) {
                    Icon(Icons.Outlined.CreateNewFolder, contentDescription = stringResource(R.string.new_folder))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            Breadcrumbs(volume = vm.volume, dir = vm.dir, onClick = vm::open)
            if (vm.loading || vm.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                Spacer(Modifier.height(4.dp))
            }
            HorizontalDivider()
            val listing = vm.listing
            if (listing != null) {
                key(listing.dir.path) {
                    FileList(
                        entries = listing.entries,
                        selection = vm.selection,
                        initialPosition = vm.scrollPosition(listing.dir),
                        onSavePosition = { index, offset -> vm.saveScrollPosition(listing.dir, index, offset) },
                        onClick = { entry ->
                            when {
                                selecting -> vm.toggle(entry.file)
                                entry.isDirectory -> vm.open(entry.file)
                                else -> openFile(context, entry.file)
                            }
                        },
                        onLongClick = { entry -> vm.toggle(entry.file) },
                    )
                }
            }
        }
    }

    when (val d = dialog) {
        DialogRequest.NewFolder -> NameDialog(
            title = stringResource(R.string.new_folder),
            confirmLabel = stringResource(R.string.create),
            dir = vm.dir,
            initial = "",
            onDismiss = { dialog = null },
            onConfirm = { name ->
                dialog = null
                vm.createFolder(name)
            },
        )
        is DialogRequest.Rename -> NameDialog(
            title = stringResource(R.string.rename),
            confirmLabel = stringResource(R.string.rename),
            dir = d.file.parentFile ?: vm.dir,
            initial = d.file.name,
            onDismiss = { dialog = null },
            onConfirm = { name ->
                dialog = null
                vm.rename(d.file, name)
            },
        )
        is DialogRequest.Delete -> DeleteDialog(
            count = d.files.size,
            onDismiss = { dialog = null },
            onConfirm = {
                dialog = null
                vm.delete(d.files)
            },
        )
        null -> Unit
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowseBar(vm: FilesViewModel) {
    var menu by remember { mutableStateOf(false) }
    var volumesMenu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Text(
                if (vm.atRoot) vm.volume.label else vm.dir.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (!vm.atRoot) {
                IconButton(onClick = { vm.up() }) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.navigate_up))
                }
            }
        },
        actions = {
            if (vm.volumes.size > 1) {
                Box {
                    IconButton(onClick = { volumesMenu = true }) {
                        Icon(Icons.Outlined.SdStorage, contentDescription = stringResource(R.string.storage_volumes))
                    }
                    DropdownMenu(expanded = volumesMenu, onDismissRequest = { volumesMenu = false }) {
                        vm.volumes.forEach { volume ->
                            DropdownMenuItem(
                                text = { Text(volume.label) },
                                leadingIcon = { Icon(volumeIcon(volume), contentDescription = null) },
                                onClick = {
                                    volumesMenu = false
                                    vm.open(volume.root)
                                },
                            )
                        }
                    }
                }
            }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    listOf(
                        SortBy.Name to R.string.sort_by_name,
                        SortBy.Date to R.string.sort_by_date,
                        SortBy.Size to R.string.sort_by_size,
                    ).forEach { (sort, label) ->
                        DropdownMenuItem(
                            text = { Text(stringResource(label)) },
                            trailingIcon = {
                                if (vm.sortBy == sort) Icon(Icons.Outlined.Check, contentDescription = null)
                            },
                            onClick = {
                                menu = false
                                vm.setSort(sort)
                            },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.show_hidden)) },
                        trailingIcon = { Checkbox(checked = vm.showHidden, onCheckedChange = null) },
                        onClick = {
                            menu = false
                            vm.toggleHidden()
                        },
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(vm: FilesViewModel, onDelete: () -> Unit, onRename: (File) -> Unit) {
    val context = LocalContext.current
    val selected = vm.selection.toList()
    val single = selected.singleOrNull()
    val onlyFiles = selected.none { it.isDirectory }
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        title = { Text(pluralStringResource(R.plurals.selected_count, selected.size, selected.size)) },
        navigationIcon = {
            IconButton(onClick = vm::clearSelection) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.clear_selection))
            }
        },
        actions = {
            BarAction(Icons.Outlined.ContentCopy, R.string.copy) { vm.putSelectionInClip(move = false) }
            BarAction(Icons.Outlined.ContentCut, R.string.move) { vm.putSelectionInClip(move = true) }
            if (onlyFiles) {
                BarAction(Icons.Outlined.Share, R.string.share) { shareFiles(context, selected) }
            }
            BarAction(Icons.Outlined.Delete, R.string.delete, onDelete)
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.select_all)) },
                        leadingIcon = { Icon(Icons.Outlined.SelectAll, contentDescription = null) },
                        onClick = {
                            menu = false
                            vm.selectAll()
                        },
                    )
                    if (single != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename)) },
                            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null) },
                            onClick = {
                                menu = false
                                onRename(single)
                            },
                        )
                    }
                    if (single != null && onlyFiles) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.open_with)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, contentDescription = null) },
                            onClick = {
                                menu = false
                                vm.clearSelection()
                                openFile(context, single, chooser = true)
                            },
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun BarAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, contentDescription = stringResource(label))
    }
}

private fun volumeIcon(volume: Volume): ImageVector = when {
    !volume.removable -> Icons.Outlined.PhoneAndroid
    volume.label.contains("usb", ignoreCase = true) -> Icons.Outlined.Usb
    else -> Icons.Outlined.SdStorage
}

/** "Internal storage > DCIM > Camera", each part tappable. */
@Composable
private fun Breadcrumbs(volume: Volume, dir: File, onClick: (File) -> Unit) {
    val parts = remember(volume, dir) {
        buildList {
            add(volume.label to volume.root)
            var current = volume.root
            dir.path.removePrefix(volume.root.path)
                .split(File.separatorChar)
                .filter { it.isNotEmpty() }
                .forEach { name ->
                    current = File(current, name)
                    add(name to current)
                }
        }
    }
    val state = rememberLazyListState()
    LaunchedEffect(parts.size) { state.animateScrollToItem(parts.lastIndex) }
    LazyRow(
        state = state,
        contentPadding = PaddingValues(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(parts) { index, (name, file) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                val last = index == parts.lastIndex
                TextButton(onClick = { onClick(file) }, enabled = !last) {
                    Text(
                        name,
                        color = if (last) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun FileList(
    entries: List<Entry>,
    selection: Set<File>,
    initialPosition: Pair<Int, Int>,
    onSavePosition: (Int, Int) -> Unit,
    onClick: (Entry) -> Unit,
    onLongClick: (Entry) -> Unit,
) {
    val state = remember { LazyListState(initialPosition.first, initialPosition.second) }
    DisposableEffect(Unit) {
        onDispose { onSavePosition(state.firstVisibleItemIndex, state.firstVisibleItemScrollOffset) }
    }
    if (entries.isEmpty()) {
        EmptyFolder()
        return
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        // Room for the floating button.
        contentPadding = PaddingValues(bottom = 96.dp),
    ) {
        items(entries, key = { it.file.path }) { entry ->
            FileRow(
                entry = entry,
                selected = entry.file in selection,
                onClick = { onClick(entry) },
                onLongClick = { onLongClick(entry) },
            )
        }
    }
}

@Composable
private fun FileRow(entry: Entry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    val amount = if (entry.isDirectory) {
        pluralStringResource(R.plurals.folder_items, entry.children, entry.children)
    } else {
        formatSize(context, entry.size)
    }
    val details = amount + "  ·  " + formatDate(context, entry.modified)
    val colors = MaterialTheme.colorScheme
    ListItem(
        modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick),
        colors = ListItemDefaults.colors(
            containerColor = if (selected) colors.secondaryContainer else colors.surface,
        ),
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        color = if (selected) colors.primary else if (entry.isDirectory) colors.primaryContainer else colors.surfaceContainerHighest,
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (selected) Icons.Outlined.Check else iconFor(entry),
                    contentDescription = null,
                    tint = if (selected) colors.onPrimary else if (entry.isDirectory) colors.onPrimaryContainer else colors.onSurfaceVariant,
                )
            }
        },
        headlineContent = { Text(entry.file.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = { Text(details, maxLines = 1) },
    )
}

@Composable
private fun EmptyFolder() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            Icons.Outlined.FolderOpen,
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(R.string.folder_empty),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
