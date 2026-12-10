package io.github.appsbys.gallery.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.appsbys.gallery.R
import io.github.appsbys.gallery.data.MediaAccess
import io.github.appsbys.gallery.data.MediaPermissions
import io.github.appsbys.gallery.data.rememberMediaActions
import io.github.appsbys.gallery.viewer.ViewerMode
import io.github.appsbys.gallery.viewer.ViewerScreen

@Composable
fun GalleryApp(vm: GalleryViewModel = viewModel()) {
    val context = LocalContext.current
    var access by remember { mutableStateOf(MediaPermissions.access(context)) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = MediaPermissions.access(context)
        if (access != MediaAccess.None) vm.refresh()
    }
    val requestAccess = { permissionLauncher.launch(MediaPermissions.request) }

    // Permissions can change in Settings while we're in the background.
    LifecycleResumeEffect(Unit) {
        access = MediaPermissions.access(context)
        if (access != MediaAccess.None) vm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (access == MediaAccess.None && !askedOnce) {
            askedOnce = true
            requestAccess()
        }
    }

    if (access == MediaAccess.None) {
        PermissionScreen(
            onGrant = requestAccess,
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
        )
        return
    }

    val actions = rememberMediaActions { }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = vm.tab == Tab.Photos,
                        onClick = { vm.tab = Tab.Photos },
                        icon = { Icon(if (vm.tab == Tab.Photos) GalleryIcons.PhotosSelected else GalleryIcons.Photos, null) },
                        label = { Text(stringResource(R.string.tab_photos)) },
                    )
                    NavigationBarItem(
                        selected = vm.tab == Tab.Albums,
                        onClick = { vm.tab = Tab.Albums },
                        icon = { Icon(if (vm.tab == Tab.Albums) GalleryIcons.AlbumsSelected else GalleryIcons.Albums, null) },
                        label = { Text(stringResource(R.string.tab_albums)) },
                    )
                }
            },
        ) { padding ->
            val modifier = Modifier.padding(padding)
            when (vm.tab) {
                Tab.Photos -> MediaGridScreen(
                    title = stringResource(R.string.tab_photos),
                    items = vm.items,
                    loaded = vm.loaded,
                    isTrash = false,
                    emptyText = stringResource(R.string.photos_empty),
                    actions = actions,
                    onOpen = { vm.viewer = ViewerTarget(Source.All, it.id) },
                    groupByMonth = true,
                    modifier = modifier,
                    header = if (access == MediaAccess.Partial) {
                        { LimitedAccessBanner(onManage = requestAccess) }
                    } else {
                        null
                    },
                )
                Tab.Albums -> AlbumsScreen(
                    albums = vm.albums,
                    trash = vm.trash,
                    loaded = vm.loaded,
                    onOpenAlbum = { vm.openSource = Source.InAlbum(it.id, it.name) },
                    onOpenTrash = { vm.openSource = Source.Trash },
                    modifier = modifier,
                )
            }
        }

        vm.openSource?.let { source ->
            val items = remember(vm.items, vm.trash, source) { vm.itemsFor(source) }
            val isTrash = source == Source.Trash
            MediaGridScreen(
                title = when (source) {
                    is Source.InAlbum -> source.name ?: stringResource(R.string.unknown_album)
                    else -> stringResource(R.string.trash)
                },
                items = items,
                loaded = vm.loaded,
                isTrash = isTrash,
                emptyText = stringResource(if (isTrash) R.string.trash_empty else R.string.album_empty),
                actions = actions,
                onOpen = { vm.viewer = ViewerTarget(source, it.id) },
                onBack = { vm.openSource = null },
                windowInsets = WindowInsets.navigationBars,
                header = if (isTrash && items.isNotEmpty()) {
                    { GridNote(stringResource(R.string.trash_hint)) }
                } else {
                    null
                },
            )
        }

        vm.viewer?.let { target ->
            val items = remember(vm.items, vm.trash, target.source) { vm.itemsFor(target.source) }
            ViewerScreen(
                items = items,
                startId = target.itemId,
                mode = if (target.source == Source.Trash) ViewerMode.Trash else ViewerMode.Library,
                actions = actions,
                onClose = { vm.viewer = null },
            )
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit, onOpenSettings: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                GalleryIcons.Albums,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Text(
                stringResource(R.string.permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 24.dp),
            )
            Text(
                stringResource(R.string.permission_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
            Button(onClick = onGrant, modifier = Modifier.padding(top = 32.dp)) {
                Text(stringResource(R.string.permission_grant))
            }
            OutlinedButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.permission_open_settings))
            }
        }
    }
}

@Composable
private fun LimitedAccessBanner(onManage: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
            Text(
                stringResource(R.string.limited_access_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).padding(vertical = 12.dp),
            )
            TextButton(onClick = onManage) { Text(stringResource(R.string.limited_access_manage)) }
        }
    }
}
