package io.github.appsbys.notes.ui

import android.content.Context
import android.content.Intent

/** Opens the system share sheet with the note as plain text. */
internal fun shareText(context: Context, title: String, text: String) {
    if (text.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        if (title.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, title.trim())
    }
    context.startActivity(Intent.createChooser(send, null))
}
