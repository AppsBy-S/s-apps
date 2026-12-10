package io.github.appsbys.notes.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val content: String = "",
    val pinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

fun Note.isBlank(): Boolean = title.isBlank() && content.isBlank()

fun Note.matches(query: String): Boolean =
    query.isBlank() ||
        title.contains(query.trim(), ignoreCase = true) ||
        content.contains(query.trim(), ignoreCase = true)

/** Plain-text form used for sharing and exporting: title, blank line, body. */
fun noteText(title: String, content: String): String =
    listOf(title.trim(), content.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")

fun Note.asText(): String = noteText(title, content)
