package io.github.appsbys.pdf.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.appsbys.pdf.R
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
fun ViewerScreen(
    state: ViewerState,
    onBack: () -> Unit,
    onPassword: (String) -> Unit,
    onPageChanged: (Int) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxSize()) {
        when (state) {
            ViewerState.Closed, is ViewerState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is ViewerState.NeedsPassword -> PasswordDialog(
                wrong = state.wrong,
                onSubmit = onPassword,
                onDismiss = onBack,
            )
            is ViewerState.Failed -> ErrorMessage(state.message, onBack)
            is ViewerState.Ready -> Viewer(state, onBack, onPageChanged)
        }
    }
}

@Composable
private fun ErrorMessage(message: Int, onBack: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(PdfIcons.Pdf, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(message), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onBack) { Text(stringResource(R.string.back)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
private fun Viewer(state: ViewerState.Ready, onBack: () -> Unit, onPageChanged: (Int) -> Unit) {
    val document = state.document
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = remember(document) { LazyListState(firstVisibleItemIndex = state.initialPage) }
    var showBars by rememberSaveable { mutableStateOf(true) }
    var showGoTo by rememberSaveable { mutableStateOf(false) }
    val currentPage by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex } }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .debounce(500)
            .collect { onPageChanged(it) }
    }

    ImmersiveMode(enabled = !showBars)

    val topPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp
    val bottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 72.dp

    Box(Modifier.fillMaxSize()) {
        ZoomablePages(
            document = document,
            cache = state.cache,
            listState = listState,
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
            onTap = { showBars = !showBars },
        )

        AnimatedVisibility(visible = showBars, enter = fadeIn(), exit = fadeOut()) {
            TopAppBar(
                title = { Text(state.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(PdfIcons.Back, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showGoTo = true }) {
                        Icon(PdfIcons.GoToPage, contentDescription = stringResource(R.string.go_to_page))
                    }
                    IconButton(onClick = { sharePdf(context, state.uri, state.name) }) {
                        Icon(PdfIcons.Share, contentDescription = stringResource(R.string.share))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
                ),
            )
        }

        AnimatedVisibility(
            visible = showBars,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.clickable { showGoTo = true },
            ) {
                Text(
                    stringResource(R.string.page_indicator, currentPage + 1, document.pageCount),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (showGoTo) {
        GoToPageDialog(
            pageCount = document.pageCount,
            onGo = { page ->
                showGoTo = false
                scope.launch { listState.scrollToItem(page) }
            },
            onDismiss = { showGoTo = false },
        )
    }
}

/** Hides the status and navigation bars while reading full screen. */
@Composable
private fun ImmersiveMode(enabled: Boolean) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, enabled) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
