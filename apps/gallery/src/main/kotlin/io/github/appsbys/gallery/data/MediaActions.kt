package io.github.appsbys.gallery.data

import android.app.Activity
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * Share, trash, restore and delete. Changes to other apps' files go through MediaStore requests,
 * so the system asks the user to confirm (unless Gallery has the "Media management" special access).
 */
class MediaActions(
    private val context: Context,
    private val launcher: ActivityResultLauncher<IntentSenderRequest>,
) {
    fun share(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val intent = if (items.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = items[0].mimeType
                putExtra(Intent.EXTRA_STREAM, items[0].uri)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = when {
                    items.all { !it.isVideo } -> "image/*"
                    items.all { it.isVideo } -> "video/*"
                    else -> "*/*"
                }
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(items.map { it.uri }))
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            context.startActivity(Intent.createChooser(intent, null))
        } catch (_: ActivityNotFoundException) {
        }
    }

    /** Moves to the system trash; items are deleted for good after 30 days. */
    fun trash(items: List<MediaItem>) = launch(items) {
        MediaStore.createTrashRequest(context.contentResolver, it, true)
    }

    fun restore(items: List<MediaItem>) = launch(items) {
        MediaStore.createTrashRequest(context.contentResolver, it, false)
    }

    fun deleteForever(items: List<MediaItem>) = launch(items) {
        MediaStore.createDeleteRequest(context.contentResolver, it)
    }

    private fun launch(items: List<MediaItem>, request: (List<android.net.Uri>) -> PendingIntent) {
        if (items.isEmpty()) return
        runCatching {
            val pending = request(items.map { it.uri })
            launcher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
        }
    }
}

/** [onDone] is called with true when the user confirmed a trash, restore or delete. */
@Composable
fun rememberMediaActions(onDone: (Boolean) -> Unit): MediaActions {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        onDone(it.resultCode == Activity.RESULT_OK)
    }
    return remember(context, launcher) { MediaActions(context, launcher) }
}
