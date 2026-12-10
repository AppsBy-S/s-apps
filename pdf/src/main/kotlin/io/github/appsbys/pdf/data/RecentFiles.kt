package io.github.appsbys.pdf.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

data class RecentFile(
    val uri: Uri,
    val name: String,
    val pageCount: Int,
    /** 0-based page the file was left at. */
    val lastPage: Int,
    val openedAt: Long,
)

/** Recently opened files, kept in private app storage. Only the file's address is stored, never its content. */
class RecentFiles(private val context: Context) {
    private val prefs = context.getSharedPreferences("recent_files", Context.MODE_PRIVATE)

    fun load(): List<RecentFile> {
        val json = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(json)
            List(array.length()) { i ->
                val o = array.getJSONObject(i)
                RecentFile(
                    uri = Uri.parse(o.getString("uri")),
                    name = o.getString("name"),
                    pageCount = o.optInt("pageCount"),
                    lastPage = o.optInt("lastPage"),
                    openedAt = o.optLong("openedAt"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun find(uri: Uri): RecentFile? = load().firstOrNull { it.uri == uri }

    /** Adds or moves [file] to the top of the list. */
    fun put(file: RecentFile) {
        save(listOf(file) + load().filter { it.uri != file.uri })
    }

    fun updatePage(uri: Uri, page: Int) {
        save(load().map { if (it.uri == uri) it.copy(lastPage = page) else it })
    }

    fun remove(uri: Uri) {
        save(load().filter { it.uri != uri })
        releasePermission(uri)
    }

    fun clear() {
        load().forEach { releasePermission(it.uri) }
        save(emptyList())
    }

    private fun save(files: List<RecentFile>) {
        val kept = files.take(MAX)
        files.drop(MAX).forEach { releasePermission(it.uri) }
        val array = JSONArray()
        kept.forEach {
            array.put(
                JSONObject()
                    .put("uri", it.uri.toString())
                    .put("name", it.name)
                    .put("pageCount", it.pageCount)
                    .put("lastPage", it.lastPage)
                    .put("openedAt", it.openedAt),
            )
        }
        prefs.edit().putString(KEY, array.toString()).apply()
    }

    /** Keeps read access to [uri] across restarts, when the app that shared it allows it. */
    fun keepPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun releasePermission(uri: Uri) {
        runCatching {
            context.contentResolver.releasePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private companion object {
        const val KEY = "files"
        const val MAX = 30
    }
}

/** The file name shown to the user, as reported by the app that owns [uri]. */
fun displayName(context: Context, uri: Uri): String {
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()
    return name?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "PDF"
}
