package io.github.appsbys.pdf.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel

/** The launcher entry point: recent files, and the viewer on top. */
@Composable
fun PdfApp(vm: PdfViewModel = viewModel()) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.open(uri)
    }

    LifecycleResumeEffect(Unit) {
        vm.refreshRecents()
        onPauseOrDispose { }
    }

    val viewer = vm.viewer
    if (viewer == ViewerState.Closed) {
        HomeScreen(
            recents = vm.recents,
            onOpenPicker = { picker.launch(arrayOf("application/pdf")) },
            onOpenRecent = { vm.open(it.uri) },
            onRemoveRecent = { vm.forget(it.uri) },
            onClearRecents = vm::clearRecents,
        )
    } else {
        BackHandler { vm.close() }
        ViewerScreen(
            state = viewer,
            onBack = vm::close,
            onPassword = vm::submitPassword,
            onPageChanged = vm::onPageChanged,
        )
    }
}
