package io.github.appsbys.notes.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.appsbys.notes.NotesEvent
import io.github.appsbys.notes.NotesViewModel
import io.github.appsbys.notes.R
import kotlinx.coroutines.launch

@Composable
fun NotesApp(viewModel: NotesViewModel) {
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            launch {
                when (event) {
                    is NotesEvent.Deleted -> {
                        val result = snackbar.showSnackbar(
                            message = context.getString(R.string.note_deleted),
                            actionLabel = context.getString(R.string.undo),
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) viewModel.restore(event.note)
                    }
                    is NotesEvent.Exported -> snackbar.showSnackbar(
                        context.resources.getQuantityString(R.plurals.export_done, event.count, event.count),
                    )
                    NotesEvent.ExportFailed -> snackbar.showSnackbar(context.getString(R.string.export_failed))
                }
            }
        }
    }

    val editor = viewModel.editor
    if (editor != null) {
        BackHandler { viewModel.closeEditor() }
        EditorScreen(
            state = editor,
            snackbar = snackbar,
            onTitleChange = viewModel::onTitleChange,
            onContentChange = viewModel::onContentChange,
            onBack = viewModel::closeEditor,
            onTogglePin = viewModel::toggleEditorPin,
            onShare = { shareText(context, editor.title, editor.text) },
            onDelete = viewModel::deleteFromEditor,
        )
    } else {
        NotesListScreen(viewModel = viewModel, snackbar = snackbar)
    }
}
