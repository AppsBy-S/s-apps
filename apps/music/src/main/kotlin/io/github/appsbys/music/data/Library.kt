package io.github.appsbys.music.data

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val artistId: Long,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    /** MediaStore track number: disc * 1000 + track. */
    val track: Int,
    /** Relative path of the containing folder, e.g. "Music/Rock/". */
    val folder: String,
) {
    val uri: Uri get() = songUri(id)
}

data class Album(val id: Long, val title: String, val artist: String, val songs: List<Song>)

data class Artist(val id: Long, val name: String, val songs: List<Song>, val albumCount: Int)

data class Folder(val path: String, val name: String, val songs: List<Song>)

data class Library(
    val songs: List<Song>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val folders: List<Folder>,
) {
    val byId: Map<Long, Song> = songs.associateBy { it.id }

    fun album(id: Long): Album? = albums.firstOrNull { it.id == id }
    fun artist(id: Long): Artist? = artists.firstOrNull { it.id == id }
    fun folder(path: String): Folder? = folders.firstOrNull { it.path == path }

    companion object {
        val Empty = Library(emptyList(), emptyList(), emptyList(), emptyList())
    }
}

fun songUri(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

fun albumArtUri(albumId: Long): Uri = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)

/** The media ID is the MediaStore ID, so the playback service can rebuild the URI from it. */
fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(id.toString())
    .setUri(uri)
    .setMediaMetadata(
        MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .build(),
    )
    .build()
