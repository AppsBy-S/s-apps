package io.github.appsbys.gallery.viewer

import android.app.Activity
import android.text.format.Formatter
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.appsbys.gallery.R
import io.github.appsbys.gallery.data.MediaActions
import io.github.appsbys.gallery.data.MediaItem
import io.github.appsbys.gallery.ui.GalleryIcons
import io.github.appsbys.gallery.ui.LARGE_THUMB_PX
import io.github.appsbys.gallery.ui.formatDateTime
import io.github.appsbys.gallery.ui.formatDuration
import io.github.appsbys.gallery.ui.loadFullImage
import io.github.appsbys.gallery.ui.rememberThumbnail

enum class ViewerMode {
    /** Items from the library: share and move to trash. */
    Library,

    /** Items in the trash: restore or delete forever. */
    Trash,

    /** A single file opened from another app: share only. */
    External,
}

/** Full-screen pager over [items], starting at the item with [startId]. */
@Composable
fun ViewerScreen(
    items: List<MediaItem>,
    startId: Long,
    mode: ViewerMode,
    actions: MediaActions,
    onClose: () -> Unit,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val startIndex = remember { items.indexOfFirst { it.id == startId }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = startIndex) { items.size }
    var chrome by rememberSaveable { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }
    val current = items.getOrNull(pager.currentPage.coerceIn(0, items.lastIndex))

    BackHandler(onBack = onClose)
    ImmersiveSystemBars(visible = chrome)

    Surface(color = Color.Black, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize()) {
            HorizontalPager(
                state = pager,
                key = { items[it].id },
                beyondViewportPageCount = 1,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                val item = items[page]
                val isCurrent = pager.settledPage == page
                if (item.isVideo) {
                    VideoPage(item, isCurrent, onTap = { chrome = !chrome })
                } else {
                    ImagePage(item, isCurrent, onTap = { chrome = !chrome })
                }
            }

            AnimatedVisibility(
                visible = chrome,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent)))
                        .statusBarsPadding()
                        .padding(4.dp),
                ) {
                    IconButton(onClick = onClose) {
                        Icon(GalleryIcons.Back, contentDescription = stringResource(R.string.back))
                    }
                    Text(
                        text = current?.let { if (it.dateMs > 0) formatDateTime(it.dateMs) else it.name } ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    )
                    if (current != null) {
                        IconButton(onClick = { showInfo = true }) {
                            Icon(GalleryIcons.Info, contentDescription = stringResource(R.string.action_info))
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = chrome && current != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp),
                ) {
                    val item = current ?: return@Row
                    when (mode) {
                        ViewerMode.Library -> {
                            BarAction(GalleryIcons.Share, R.string.action_share) { actions.share(listOf(item)) }
                            BarAction(GalleryIcons.Delete, R.string.action_delete) { actions.trash(listOf(item)) }
                        }
                        ViewerMode.Trash -> {
                            BarAction(GalleryIcons.Restore, R.string.action_restore) { actions.restore(listOf(item)) }
                            BarAction(GalleryIcons.DeleteForever, R.string.action_delete_forever) {
                                actions.deleteForever(listOf(item))
                            }
                        }
                        ViewerMode.External -> {
                            BarAction(GalleryIcons.Share, R.string.action_share) { actions.share(listOf(item)) }
                        }
                    }
                }
            }
        }
    }

    if (showInfo && current != null) {
        InfoDialog(current, onDismiss = { showInfo = false })
    }
}

@Composable
private fun BarAction(icon: ImageVector, label: Int, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Icon(icon, contentDescription = null)
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

private sealed interface FullImage {
    data object Loading : FullImage
    data object Failed : FullImage
    data class Loaded(val bitmap: ImageBitmap) : FullImage
}

@Composable
private fun ImagePage(item: MediaItem, isCurrent: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    val thumb by rememberThumbnail(item.uri, LARGE_THUMB_PX)
    val full by produceState<FullImage>(FullImage.Loading, item.uri) {
        value = loadFullImage(context, item.uri)?.let { FullImage.Loaded(it.asImageBitmap()) } ?: FullImage.Failed
    }
    val bitmap = (full as? FullImage.Loaded)?.bitmap ?: thumb
    when {
        bitmap != null -> ZoomableImage(bitmap, item.name, isCurrent, onTap)
        full == FullImage.Failed -> TapBox(onTap) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(GalleryIcons.Broken, contentDescription = null, modifier = Modifier.size(48.dp))
                Text(stringResource(R.string.load_failed), modifier = Modifier.padding(top = 8.dp))
            }
        }
        else -> TapBox(onTap) { CircularProgressIndicator(color = Color.White) }
    }
}

/**
 * Shows the poster frame with a play button. Playing uses the platform VideoView with its own
 * controls; while a video plays, Back stops it (swiping is paused until then).
 */
@Composable
private fun VideoPage(item: MediaItem, isCurrent: Boolean, onTap: () -> Unit) {
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(isCurrent) { if (!isCurrent) playing = false }
    BackHandler(enabled = playing) { playing = false }

    if (playing) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setOnPreparedListener { start() }
                        setOnCompletionListener { playing = false }
                        setOnErrorListener { _, _, _ ->
                            playing = false
                            true
                        }
                        setVideoURI(item.uri)
                    }
                },
                onRelease = { it.stopPlayback() },
            )
        }
    } else {
        val thumb by rememberThumbnail(item.uri, LARGE_THUMB_PX)
        TapBox(onTap) {
            thumb?.let {
                Image(it, contentDescription = item.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
            IconButton(
                onClick = { playing = true },
                modifier = Modifier
                    .size(72.dp)
                    .background(Color.Black.copy(alpha = 0.5f), CircleShape),
            ) {
                Icon(
                    GalleryIcons.Play,
                    contentDescription = stringResource(R.string.action_play),
                    modifier = Modifier.size(48.dp),
                )
            }
        }
    }
}

@Composable
private fun TapBox(onTap: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun InfoDialog(item: MediaItem, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.action_info)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoRow(R.string.info_name, item.name)
                if (item.dateMs > 0) InfoRow(R.string.info_date, formatDateTime(item.dateMs))
                item.bucketName?.let { InfoRow(R.string.info_album, it) }
                if (item.width > 0 && item.height > 0) InfoRow(R.string.info_resolution, "${item.width} × ${item.height}")
                if (item.isVideo && item.durationMs > 0) InfoRow(R.string.info_duration, formatDuration(item.durationMs))
                if (item.sizeBytes > 0) InfoRow(R.string.info_size, Formatter.formatShortFileSize(context, item.sizeBytes))
                InfoRow(R.string.info_type, item.mimeType)
            }
        },
    )
}

@Composable
private fun InfoRow(label: Int, value: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Light-on-dark system bars while the viewer is open; hides them with the viewer controls. */
@Composable
private fun ImmersiveSystemBars(visible: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    val controller = remember(window, view) { WindowCompat.getInsetsController(window, view) }
    DisposableEffect(controller) {
        val lightStatus = controller.isAppearanceLightStatusBars
        val lightNav = controller.isAppearanceLightNavigationBars
        controller.isAppearanceLightStatusBars = false
        controller.isAppearanceLightNavigationBars = false
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            controller.show(WindowInsetsCompat.Type.systemBars())
            controller.isAppearanceLightStatusBars = lightStatus
            controller.isAppearanceLightNavigationBars = lightNav
        }
    }
    LaunchedEffect(visible) {
        if (visible) controller.show(WindowInsetsCompat.Type.systemBars())
        else controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
