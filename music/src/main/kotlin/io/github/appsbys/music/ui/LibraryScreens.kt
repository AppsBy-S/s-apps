package io.github.appsbys.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.appsbys.music.R
import io.github.appsbys.music.data.Album
import io.github.appsbys.music.data.Artist
import io.github.appsbys.music.data.Folder
import io.github.appsbys.music.data.Library
import io.github.appsbys.music.data.Song

/** What the lists need from the player and the navigation. */
class SongActions(
    val currentId: Long?,
    val play: (songs: List<Song>, index: Int, shuffle: Boolean) -> Unit,
    val playNext: (Song) -> Unit,
    val addToQueue: (Song) -> Unit,
    val openAlbum: (Long) -> Unit,
    val openArtist: (Long) -> Unit,
)

// ---------- Tabs ----------

@Composable
fun SongsTab(songs: List<Song>, actions: SongActions, modifier: Modifier = Modifier) {
    if (songs.isEmpty()) return EmptyState(stringResource(R.string.library_empty), modifier)
    LazyColumn(modifier.fillMaxSize()) {
        item(key = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            ) {
                FilledTonalButton(onClick = { actions.play(songs, 0, true) }) {
                    Icon(MusicIcons.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.shuffle_all), modifier = Modifier.padding(start = 8.dp))
                }
                Text(
                    pluralStringResource(R.plurals.song_count, songs.size, songs.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
            SongRow(song, actions, onClick = { actions.play(songs, index, false) })
        }
    }
}

@Composable
fun AlbumsTab(albums: List<Album>, onOpen: (Album) -> Unit, modifier: Modifier = Modifier) {
    if (albums.isEmpty()) return EmptyState(stringResource(R.string.library_empty), modifier)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        items(albums, key = { it.id }) { album ->
            Column(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onOpen(album) },
            ) {
                AlbumArt(album.id, Modifier.fillMaxWidth().aspectRatio(1f), corner = 12.dp)
                Text(
                    album.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp),
                )
                Text(
                    album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
    }
}

@Composable
fun ArtistsTab(artists: List<Artist>, onOpen: (Artist) -> Unit, modifier: Modifier = Modifier) {
    if (artists.isEmpty()) return EmptyState(stringResource(R.string.library_empty), modifier)
    LazyColumn(modifier.fillMaxSize()) {
        items(artists, key = { it.id }) { artist -> ArtistRow(artist, onOpen) }
    }
}

@Composable
fun FoldersTab(folders: List<Folder>, onOpen: (Folder) -> Unit, modifier: Modifier = Modifier) {
    if (folders.isEmpty()) return EmptyState(stringResource(R.string.library_empty), modifier)
    LazyColumn(modifier.fillMaxSize()) {
        items(folders, key = { it.path }) { folder ->
            ListItem(
                headlineContent = { Text(folderName(folder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = {
                    Text(
                        folder.path.ifEmpty { "/" } + " · " +
                            pluralStringResource(R.plurals.song_count, folder.songs.size, folder.songs.size),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                leadingContent = { RoundIcon(MusicIcons.Folders) },
                modifier = Modifier.clickable { onOpen(folder) },
            )
        }
    }
}

@Composable
fun folderName(folder: Folder): String = folder.name.ifEmpty { stringResource(R.string.internal_storage) }

// ---------- Detail pages ----------

@Composable
fun AlbumPage(album: Album, actions: SongActions, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        item(key = "header") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                AlbumArt(album.id, Modifier.width(220.dp).aspectRatio(1f), size = ArtSize.Large, corner = 16.dp)
                Text(
                    album.title,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Text(
                    album.artist,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.small)
                        .clickable { album.songs.firstOrNull()?.let { actions.openArtist(it.artistId) } }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
                SummaryLine(album.songs)
                PlayButtons(album.songs, actions)
            }
        }
        itemsIndexed(album.songs, key = { _, song -> song.id }) { index, song ->
            SongRow(
                song,
                actions,
                onClick = { actions.play(album.songs, index, false) },
                leading = {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Text(
                            (song.track % 1000).takeIf { it > 0 }?.toString() ?: "–",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                showAlbum = false,
            )
        }
    }
}

@Composable
fun ArtistPage(artist: Artist, actions: SongActions, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        item(key = "header") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    artist.name,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    pluralStringResource(R.plurals.album_count, artist.albumCount, artist.albumCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                SummaryLine(artist.songs)
                PlayButtons(artist.songs, actions)
            }
        }
        itemsIndexed(artist.songs, key = { _, song -> song.id }) { index, song ->
            SongRow(song, actions, onClick = { actions.play(artist.songs, index, false) })
        }
    }
}

@Composable
fun FolderPage(folder: Folder, actions: SongActions, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        item(key = "header") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    folder.path.ifEmpty { "/" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                SummaryLine(folder.songs)
                PlayButtons(folder.songs, actions)
            }
        }
        itemsIndexed(folder.songs, key = { _, song -> song.id }) { index, song ->
            SongRow(song, actions, onClick = { actions.play(folder.songs, index, false) })
        }
    }
}

// ---------- Search ----------

@Composable
fun SearchResults(
    library: Library,
    query: String,
    actions: SongActions,
    onOpenAlbum: (Album) -> Unit,
    onOpenArtist: (Artist) -> Unit,
    modifier: Modifier = Modifier,
) {
    val q = query.trim()
    if (q.isEmpty()) return
    val songs = remember(library, q) {
        library.songs.filter {
            it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
    }
    val albums = remember(library, q) {
        library.albums.filter { it.title.contains(q, ignoreCase = true) || it.artist.contains(q, ignoreCase = true) }
    }
    val artists = remember(library, q) { library.artists.filter { it.name.contains(q, ignoreCase = true) } }
    if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) {
        return EmptyState(stringResource(R.string.search_no_results), modifier)
    }
    LazyColumn(modifier.fillMaxSize()) {
        if (artists.isNotEmpty()) {
            item(key = "h-artists") { SectionHeader(stringResource(R.string.tab_artists)) }
            items(artists.take(5), key = { "ar${it.id}" }) { ArtistRow(it, onOpenArtist) }
        }
        if (albums.isNotEmpty()) {
            item(key = "h-albums") { SectionHeader(stringResource(R.string.tab_albums)) }
            items(albums.take(5), key = { "al${it.id}" }) { album ->
                ListItem(
                    headlineContent = { Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(album.artist, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { AlbumArt(album.id, Modifier.size(48.dp)) },
                    modifier = Modifier.clickable { onOpenAlbum(album) },
                )
            }
        }
        if (songs.isNotEmpty()) {
            item(key = "h-songs") { SectionHeader(stringResource(R.string.tab_songs)) }
            itemsIndexed(songs, key = { _, song -> "s${song.id}" }) { index, song ->
                SongRow(song, actions, onClick = { actions.play(songs, index, false) })
            }
        }
    }
}

// ---------- Building blocks ----------

@Composable
fun SongRow(
    song: Song,
    actions: SongActions,
    onClick: () -> Unit,
    leading: @Composable () -> Unit = { AlbumArt(song.albumId, Modifier.size(48.dp)) },
    showAlbum: Boolean = true,
) {
    val current = song.id == actions.currentId
    ListItem(
        headlineContent = {
            Text(
                song.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (current) FontWeight.SemiBold else null,
            )
        },
        supportingContent = {
            Text(
                if (showAlbum) "${song.artist} · ${song.album}" else "${song.artist} · ${formatDuration(song.durationMs)}",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = leading,
        trailingContent = { SongMenu(song, actions, showAlbum) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun SongMenu(song: Song, actions: SongActions, showGoToAlbum: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(MusicIcons.More, contentDescription = stringResource(R.string.more_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.play_next)) },
                leadingIcon = { Icon(MusicIcons.PlayNext, contentDescription = null) },
                onClick = { open = false; actions.playNext(song) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.add_to_queue)) },
                leadingIcon = { Icon(MusicIcons.AddToQueue, contentDescription = null) },
                onClick = { open = false; actions.addToQueue(song) },
            )
            if (showGoToAlbum) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.go_to_album)) },
                    leadingIcon = { Icon(MusicIcons.Albums, contentDescription = null) },
                    onClick = { open = false; actions.openAlbum(song.albumId) },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.go_to_artist)) },
                leadingIcon = { Icon(MusicIcons.Artists, contentDescription = null) },
                onClick = { open = false; actions.openArtist(song.artistId) },
            )
        }
    }
}

@Composable
private fun ArtistRow(artist: Artist, onOpen: (Artist) -> Unit) {
    ListItem(
        headlineContent = { Text(artist.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                pluralStringResource(R.plurals.album_count, artist.albumCount, artist.albumCount) + " · " +
                    pluralStringResource(R.plurals.song_count, artist.songs.size, artist.songs.size),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = { RoundIcon(MusicIcons.Artists) },
        modifier = Modifier.clickable { onOpen(artist) },
    )
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
    }
}

@Composable
private fun SummaryLine(songs: List<Song>) {
    Text(
        pluralStringResource(R.plurals.song_count, songs.size, songs.size) + " · " +
            formatDuration(songs.sumOf { it.durationMs }),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun PlayButtons(songs: List<Song>, actions: SongActions) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp),
    ) {
        Button(onClick = { actions.play(songs, 0, false) }) {
            Icon(MusicIcons.Play, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.play), modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(onClick = { actions.play(songs, 0, true) }) {
            Icon(MusicIcons.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(stringResource(R.string.shuffle), modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}
