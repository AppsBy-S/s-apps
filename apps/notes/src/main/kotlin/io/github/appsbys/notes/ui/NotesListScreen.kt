package io.github.appsbys.notes.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.appsbys.notes.NotesViewModel
import io.github.appsbys.notes.R
import io.github.appsbys.notes.data.Note
import io.github.appsbys.notes.data.asText

@Composable
fun NotesListScreen(viewModel: NotesViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val grid by viewModel.grid.collectAsStateWithLifecycle()

    val exportFile = stringResource(R.string.export_file_name)
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri -> if (uri != null) viewModel.exportAll(uri) }

    Scaffold(
        topBar = {
            SearchHeader(
                query = query,
                onQueryChange = viewModel::setQuery,
                grid = grid,
                onToggleLayout = viewModel::toggleLayout,
                onExport = { exportLauncher.launch(exportFile) },
                modifier = Modifier.statusBarsPadding(),
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { viewModel.newNote() }) {
                Icon(NotesIcons.Add, contentDescription = stringResource(R.string.note_new))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = notes ?: return@Scaffold
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(if (query.isBlank()) R.string.notes_empty else R.string.notes_no_results),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val (pinned, others) = list.partition { it.pinned }
        val onShare = { note: Note -> shareText(context, note.title, note.asText()) }

        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(if (grid) 2 else 1),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 88.dp,
            ),
            verticalItemSpacing = 8.dp,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (pinned.isNotEmpty()) {
                item(key = "header_pinned", span = StaggeredGridItemSpan.FullLine) {
                    SectionHeader(stringResource(R.string.section_pinned))
                }
                items(pinned, key = { it.id }) { note ->
                    NoteCard(note, grid, viewModel::openNote, viewModel::setPinned, onShare, viewModel::delete)
                }
                if (others.isNotEmpty()) {
                    item(key = "header_others", span = StaggeredGridItemSpan.FullLine) {
                        SectionHeader(stringResource(R.string.section_others))
                    }
                }
            }
            items(others, key = { it.id }) { note ->
                NoteCard(note, grid, viewModel::openNote, viewModel::setPinned, onShare, viewModel::delete)
            }
        }
    }
}

@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    grid: Boolean,
    onToggleLayout: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 4.dp),
        ) {
            Icon(NotesIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_hint),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange(""); focusManager.clearFocus() }) {
                    Icon(NotesIcons.Clear, contentDescription = stringResource(R.string.search_clear))
                }
            }
            IconButton(onClick = onToggleLayout) {
                Icon(
                    imageVector = if (grid) NotesIcons.List else NotesIcons.Grid,
                    contentDescription = stringResource(if (grid) R.string.layout_list else R.string.layout_grid),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(NotesIcons.More, contentDescription = stringResource(R.string.more_options))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.export_all)) },
                        onClick = { menuOpen = false; onExport() },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp, bottom = 4.dp),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCard(
    note: Note,
    grid: Boolean,
    onOpen: (Long) -> Unit,
    onSetPinned: (Long, Boolean) -> Unit,
    onShare: (Note) -> Unit,
    onDelete: (Note) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.medium

    Box {
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(
                    onClick = { onOpen(note.id) },
                    onLongClick = { menuOpen = true },
                ),
        ) {
            Column(Modifier.padding(16.dp)) {
                val title = note.title.trim()
                val content = note.content.trim()
                if (title.isNotEmpty()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (title.isNotEmpty() && content.isNotEmpty()) Spacer(Modifier.height(4.dp))
                if (content.isNotEmpty()) {
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (grid) 10 else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (note.pinned) R.string.unpin else R.string.pin)) },
                leadingIcon = { Icon(if (note.pinned) NotesIcons.Pinned else NotesIcons.Pin, contentDescription = null) },
                onClick = { menuOpen = false; onSetPinned(note.id, !note.pinned) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.share)) },
                leadingIcon = { Icon(NotesIcons.Share, contentDescription = null) },
                onClick = { menuOpen = false; onShare(note) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(NotesIcons.Delete, contentDescription = null) },
                onClick = { menuOpen = false; onDelete(note) },
            )
        }
    }
}
