package io.github.appsbys.music.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.appsbys.music.R
import io.github.appsbys.music.data.AudioPermission
import io.github.appsbys.music.data.Library

private enum class Tab { Songs, Albums, Artists, Folders }

/** Pages opened on top of the tabs, saved as strings so they survive rotation. */
private object Pages {
    fun album(id: Long) = "album:$id"
    fun artist(id: Long) = "artist:$id"
    fun folder(path: String) = "folder:$path"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicApp(
    libraryVm: LibraryViewModel = viewModel(),
    player: PlayerViewModel = viewModel(),
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(AudioPermission.granted(context)) }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = AudioPermission.granted(context)
        if (granted) libraryVm.refresh()
    }
    // The permission can change in Settings, and files can be added while we're in the background.
    LifecycleResumeEffect(Unit) {
        granted = AudioPermission.granted(context)
        if (granted) libraryVm.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        if (!granted && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(AudioPermission.permission)
        }
    }
    if (!granted) {
        PermissionScreen(
            onGrant = { permissionLauncher.launch(AudioPermission.permission) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                )
            },
        )
        return
    }

    val library by libraryVm.library.collectAsStateWithLifecycle()
    val state by player.state.collectAsStateWithLifecycle()
    val positionMs by player.positionMs.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(Tab.Songs) }
    val pages = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>(save = { it.toList() }, restore = { it.toMutableStateList() }),
    ) { mutableStateListOf() }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    var nowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }

    val currentSong = state.currentId?.let { library?.byId?.get(it) }
    val actions = SongActions(
        currentId = state.currentId,
        play = { songs, index, shuffle -> player.play(songs, index, shuffle) },
        playNext = player::playNext,
        addToQueue = player::addToQueue,
        openAlbum = { pages.add(Pages.album(it)) },
        openArtist = { pages.add(Pages.artist(it)) },
    )

    BackHandler(enabled = query != null && pages.isEmpty() && !nowPlayingOpen) { query = null }
    BackHandler(enabled = pages.isNotEmpty() && !nowPlayingOpen) { pages.removeAt(pages.lastIndex) }
    BackHandler(enabled = nowPlayingOpen && !queueOpen) { nowPlayingOpen = false }
    BackHandler(enabled = queueOpen) { queueOpen = false }

    Box(Modifier.fillMaxSize()) {
        val page = pages.lastOrNull()
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        when {
                            page != null -> Text(
                                pageTitle(page, library),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            query != null -> SearchField(query.orEmpty(), onChange = { query = it })
                            else -> Text(stringResource(R.string.app_name))
                        }
                    },
                    navigationIcon = {
                        if (page != null) {
                            IconButton(onClick = { pages.removeAt(pages.lastIndex) }) {
                                Icon(MusicIcons.Back, contentDescription = stringResource(R.string.back))
                            }
                        }
                    },
                    actions = {
                        if (page == null) {
                            if (query == null) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(MusicIcons.Search, contentDescription = stringResource(R.string.search))
                                }
                            } else {
                                IconButton(onClick = { query = null }) {
                                    Icon(MusicIcons.Close, contentDescription = stringResource(R.string.close_search))
                                }
                            }
                        }
                    },
                )
            },
            bottomBar = {
                Column {
                    if (state.hasMedia) {
                        MiniPlayer(
                            state = state,
                            song = currentSong,
                            positionMs = positionMs,
                            onTogglePlay = player::togglePlay,
                            onNext = player::next,
                            onOpen = { nowPlayingOpen = true },
                        )
                    }
                    NavigationBar {
                        TabItem(Tab.Songs, tab, MusicIcons.Songs, MusicIcons.SongsSelected, R.string.tab_songs) {
                            tab = it; pages.clear(); query = null
                        }
                        TabItem(Tab.Albums, tab, MusicIcons.Albums, MusicIcons.AlbumsSelected, R.string.tab_albums) {
                            tab = it; pages.clear(); query = null
                        }
                        TabItem(Tab.Artists, tab, MusicIcons.Artists, MusicIcons.ArtistsSelected, R.string.tab_artists) {
                            tab = it; pages.clear(); query = null
                        }
                        TabItem(Tab.Folders, tab, MusicIcons.Folders, MusicIcons.FoldersSelected, R.string.tab_folders) {
                            tab = it; pages.clear(); query = null
                        }
                    }
                }
            },
        ) { padding ->
            val modifier = Modifier.padding(padding)
            val lib = library
            when {
                lib == null -> LoadingState(modifier)
                page != null -> PageContent(page, lib, actions, onOpen = { pages.add(it) }, modifier = modifier)
                query != null -> SearchResults(
                    library = lib,
                    query = query.orEmpty(),
                    actions = actions,
                    onOpenAlbum = { pages.add(Pages.album(it.id)) },
                    onOpenArtist = { pages.add(Pages.artist(it.id)) },
                    modifier = modifier,
                )
                else -> when (tab) {
                    Tab.Songs -> SongsTab(lib.songs, actions, modifier)
                    Tab.Albums -> AlbumsTab(lib.albums, onOpen = { pages.add(Pages.album(it.id)) }, modifier = modifier)
                    Tab.Artists -> ArtistsTab(lib.artists, onOpen = { pages.add(Pages.artist(it.id)) }, modifier = modifier)
                    Tab.Folders -> FoldersTab(lib.folders, onOpen = { pages.add(Pages.folder(it.path)) }, modifier = modifier)
                }
            }
        }

        AnimatedVisibility(
            visible = nowPlayingOpen && state.hasMedia,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
        ) {
            NowPlayingScreen(
                state = state,
                song = currentSong,
                positionMs = positionMs,
                player = player,
                onCollapse = { nowPlayingOpen = false },
                onOpenQueue = { queueOpen = true },
            )
        }

        AnimatedVisibility(
            visible = queueOpen,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it },
        ) {
            QueueScreen(
                state = state,
                songsById = library?.byId.orEmpty(),
                player = player,
                onClose = { queueOpen = false },
            )
        }
    }
}

@Composable
private fun PageContent(
    page: String,
    library: Library,
    actions: SongActions,
    onOpen: (String) -> Unit,
    modifier: Modifier,
) {
    val type = page.substringBefore(':')
    val arg = page.substringAfter(':')
    val pageActions = SongActions(
        currentId = actions.currentId,
        play = actions.play,
        playNext = actions.playNext,
        addToQueue = actions.addToQueue,
        // Don't stack the same page twice.
        openAlbum = { if (Pages.album(it) != page) onOpen(Pages.album(it)) },
        openArtist = { if (Pages.artist(it) != page) onOpen(Pages.artist(it)) },
    )
    when (type) {
        "album" -> library.album(arg.toLongOrNull() ?: -1)?.let { AlbumPage(it, pageActions, modifier) }
        "artist" -> library.artist(arg.toLongOrNull() ?: -1)?.let { ArtistPage(it, pageActions, modifier) }
        "folder" -> library.folder(arg)?.let { FolderPage(it, pageActions, modifier) }
        else -> null
    } ?: EmptyState(stringResource(R.string.library_empty), modifier)
}

@Composable
private fun pageTitle(page: String, library: Library?): String {
    val arg = page.substringAfter(':')
    return when (page.substringBefore(':')) {
        "album" -> library?.album(arg.toLongOrNull() ?: -1)?.title
        "artist" -> library?.artist(arg.toLongOrNull() ?: -1)?.name
        "folder" -> library?.folder(arg)?.let { folderName(it) }
        else -> null
    }.orEmpty()
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabItem(
    tab: Tab,
    selected: Tab,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selectedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    label: Int,
    onSelect: (Tab) -> Unit,
) {
    NavigationBarItem(
        selected = tab == selected,
        onClick = { onSelect(tab) },
        icon = { Icon(if (tab == selected) selectedIcon else icon, contentDescription = null) },
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(stringResource(R.string.search_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
    )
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
                MusicIcons.Songs,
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
