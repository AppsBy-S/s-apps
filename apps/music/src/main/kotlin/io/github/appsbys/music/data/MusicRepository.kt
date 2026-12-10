package io.github.appsbys.music.data

import android.content.Context
import android.provider.MediaStore
import io.github.appsbys.music.R
import java.text.Collator

object MusicRepository {

    /** Reads every music file from MediaStore and groups it into albums, artists and folders. */
    fun load(context: Context): Library {
        val unknownArtist = context.getString(R.string.unknown_artist)
        val unknownAlbum = context.getString(R.string.unknown_album)
        val songs = ArrayList<Song>()

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.RELATIVE_PATH,
        )
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val artistIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID)
            val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val trackCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val pathCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
            while (c.moveToNext()) {
                songs += Song(
                    id = c.getLong(idCol),
                    title = c.getString(titleCol).orEmpty().ifBlank { c.getString(nameCol).orEmpty() },
                    artist = c.getString(artistCol).known() ?: unknownArtist,
                    artistId = c.getLong(artistIdCol),
                    album = c.getString(albumCol).known() ?: unknownAlbum,
                    albumId = c.getLong(albumIdCol),
                    durationMs = c.getLong(durationCol),
                    track = c.getInt(trackCol),
                    folder = c.getString(pathCol).orEmpty(),
                )
            }
        }

        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        songs.sortWith { a, b -> collator.compare(a.title, b.title) }
        val inAlbumOrder = compareBy<Song> { it.track }.thenComparator { a, b -> collator.compare(a.title, b.title) }

        val albums = songs.groupBy { it.albumId }.map { (id, list) ->
            val sorted = list.sortedWith(inAlbumOrder)
            // The most common artist on the album, so compilations don't show a random track artist.
            val artist = list.groupingBy { it.artist }.eachCount().maxByOrNull { it.value }?.key ?: unknownArtist
            Album(id, sorted.first().album, artist, sorted)
        }.sortedWith { a, b -> collator.compare(a.title, b.title) }

        val artists = songs.groupBy { it.artistId }.map { (id, list) ->
            val sorted = list.sortedWith(
                compareBy<Song, String>(collator) { it.album }.then(inAlbumOrder),
            )
            Artist(id, list.first().artist, sorted, list.distinctBy { it.albumId }.size)
        }.sortedWith { a, b -> collator.compare(a.name, b.name) }

        val folders = songs.groupBy { it.folder }.map { (path, list) ->
            val name = path.trimEnd('/').substringAfterLast('/')
            Folder(path, name, list.sortedWith { a, b -> collator.compare(a.title, b.title) })
        }.sortedWith { a, b -> collator.compare(a.path, b.path) }

        return Library(songs, albums, artists, folders)
    }

    private fun String?.known(): String? =
        this?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
}
