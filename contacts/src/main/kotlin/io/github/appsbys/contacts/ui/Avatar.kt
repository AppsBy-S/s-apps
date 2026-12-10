package io.github.appsbys.contacts.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decoded contact photos, keyed by URI. Cleared when the app changes a photo. */
object PhotoCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun get(key: String): Bitmap? = cache.get(key)
    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }
    fun clear() = cache.evictAll()
}

/**
 * Round contact picture: the photo if there is one, otherwise the first letter of the
 * name on a color picked from the name (so it stays the same every time).
 */
@Composable
fun ContactAvatar(
    name: String,
    photoUri: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    preview: ImageBitmap? = null,
) {
    val context = LocalContext.current
    val loaded by produceState(photoUri?.let { PhotoCache.get(it)?.asImageBitmap() }, photoUri) {
        if (photoUri == null) {
            value = null
            return@produceState
        }
        PhotoCache.get(photoUri)?.let {
            value = it.asImageBitmap()
            return@produceState
        }
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(Uri.parse(photoUri))?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        bitmap?.let { PhotoCache.put(photoUri, it) }
        value = bitmap?.asImageBitmap()
    }
    val image = preview ?: loaded
    val shape = Modifier
        .size(size)
        .clip(CircleShape)
    if (image != null) {
        Image(image, contentDescription = null, modifier = modifier.then(shape), contentScale = ContentScale.Crop)
        return
    }
    val colors = MaterialTheme.colorScheme
    val palette = listOf(
        colors.primaryContainer to colors.onPrimaryContainer,
        colors.secondaryContainer to colors.onSecondaryContainer,
        colors.tertiaryContainer to colors.onTertiaryContainer,
    )
    val (bg, fg) = palette[Math.floorMod(name.hashCode(), palette.size)]
    val initial = name.trim().firstOrNull()?.takeIf { it.isLetterOrDigit() }?.uppercaseChar()
    Box(modifier.then(shape).background(bg), contentAlignment = Alignment.Center) {
        if (initial != null) {
            Text(initial.toString(), color = fg, fontSize = (size.value * 0.42f).sp)
        } else {
            Icon(ContactsIcons.Person, contentDescription = null, tint = fg, modifier = Modifier.size(size * 0.55f))
        }
    }
}
