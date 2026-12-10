package io.github.appsbys.contacts.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import io.github.appsbys.contacts.R

/** Calls straight away when allowed, otherwise opens the dialer with the number. */
fun Context.call(number: String) {
    val direct = checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
    val action = if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL
    launch(Intent(action, Uri.fromParts("tel", number, null)))
}

fun Context.sendMessage(number: String) =
    launch(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))

fun Context.sendEmail(address: String) =
    launch(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(address))))

fun Context.openMap(address: String) =
    launch(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(address))))

fun Context.openWebsite(url: String) {
    val full = if (Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(url)) url else "https://$url"
    launch(Intent(Intent.ACTION_VIEW, Uri.parse(full)))
}

fun Context.shareVCard(uri: Uri) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/x-vcard"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    launch(Intent.createChooser(send, null))
}

fun Context.copyToClipboard(text: String) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(text, text))
}

private fun Context.launch(intent: Intent) {
    try {
        startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show()
    }
}
