package io.github.appsbys.files.data

import java.io.File
import java.io.IOException

enum class SortBy { Name, Date, Size }

/** One row in a folder listing. [children] is only meaningful for folders. */
data class Entry(
    val file: File,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
    val children: Int,
)

/** Thrown when copying or moving a folder into itself or one of its subfolders. */
class IntoItselfException : IOException()

/** Plain java.io file operations. All of them block, so call them off the main thread. */
object FileOps {

    fun list(dir: File, showHidden: Boolean, sortBy: SortBy): List<Entry> {
        val files = dir.listFiles() ?: return emptyList()
        val entries = files
            .filter { showHidden || !it.name.startsWith(".") }
            .map { file ->
                val isDir = file.isDirectory
                Entry(
                    file = file,
                    isDirectory = isDir,
                    size = if (isDir) 0L else file.length(),
                    modified = file.lastModified(),
                    children = if (isDir) file.list()?.count { showHidden || !it.startsWith(".") } ?: 0 else 0,
                )
            }
        val byName = compareBy<Entry> { it.file.name.lowercase() }
        val order = when (sortBy) {
            SortBy.Name -> byName
            SortBy.Date -> compareByDescending<Entry> { it.modified }.then(byName)
            SortBy.Size -> compareByDescending<Entry> { if (it.isDirectory) it.children.toLong() else it.size }.then(byName)
        }
        // Folders always first.
        return entries.sortedWith(compareBy<Entry> { !it.isDirectory }.then(order))
    }

    /** Returns null when [name] can be used for a new file or folder inside [dir], else the reason. */
    fun checkName(dir: File, name: String): NameProblem? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() || trimmed == "." || trimmed == ".." || '/' in trimmed || '\u0000' in trimmed -> NameProblem.Invalid
            File(dir, trimmed).exists() -> NameProblem.Exists
            else -> null
        }
    }

    enum class NameProblem { Invalid, Exists }

    fun createFolder(dir: File, name: String): File {
        val folder = File(dir, name.trim())
        if (!folder.mkdir()) throw IOException("Can't create $folder")
        return folder
    }

    fun rename(file: File, newName: String): File {
        val target = File(file.parentFile, newName.trim())
        if (target.exists() || !file.renameTo(target)) throw IOException("Can't rename $file")
        return target
    }

    fun delete(file: File) {
        if (!file.deleteRecursively()) throw IOException("Can't delete $file")
    }

    fun copy(source: File, destDir: File): File {
        checkNotIntoItself(source, destDir)
        val target = freeName(destDir, source.name)
        source.copyRecursively(target)
        return target
    }

    fun move(source: File, destDir: File): File {
        if (source.parentFile?.canonicalPath == destDir.canonicalPath) return source
        checkNotIntoItself(source, destDir)
        val target = freeName(destDir, source.name)
        // A rename is instant on the same volume; across volumes fall back to copy + delete.
        if (source.renameTo(target)) return target
        source.copyRecursively(target)
        delete(source)
        return target
    }

    private fun checkNotIntoItself(source: File, destDir: File) {
        if (!source.isDirectory) return
        val src = source.canonicalPath
        val dest = destDir.canonicalPath
        if (dest == src || dest.startsWith(src + File.separator)) throw IntoItselfException()
    }

    /** "name.ext", or "name (1).ext", "name (2).ext"... if it already exists. */
    private fun freeName(dir: File, name: String): File {
        var target = File(dir, name)
        if (!target.exists()) return target
        val dot = name.lastIndexOf('.')
        val hasExtension = dot > 0 && !File(dir, name).isDirectory
        val base = if (hasExtension) name.substring(0, dot) else name
        val ext = if (hasExtension) name.substring(dot) else ""
        var n = 1
        while (target.exists()) {
            target = File(dir, "$base ($n)$ext")
            n++
        }
        return target
    }
}
