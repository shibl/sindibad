package org.sindibad.android.ui

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sindibad.android.ui.art.ArtPaths

/**
 * Reads a picture straight into graphics memory, so the app does not keep a second copy of every pixel. It can only be
 * drawn: pass [drawOnly] = false to read or change its pixels.
 */
internal fun AssetManager.picture(path: String, drawOnly: Boolean = true): Bitmap {
    val options = BitmapFactory.Options().apply { if (drawOnly) inPreferredConfig = Bitmap.Config.HARDWARE }
    return requireNotNull(open(path).use { BitmapFactory.decodeStream(it, null, options) }) { "Invalid picture: $path" }
}

internal object ArtCache {
    val bitmaps = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.width * value.height * 4
    }
    /** The system asks for memory back (app in the background, or a low-memory phone): drop the cached art (#15). */
    fun trim() {
        bitmaps.evictAll()
        SvgPaths.clear()
        ArtPaths.clear()
    }
}

/** An exported picture from the APK (the only thing the web shares with this app); null while it loads. */
@Composable
fun rememberSharedBitmap(id: String): ImageBitmap? {
    val context = LocalContext.current.applicationContext
    return produceState<ImageBitmap?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val bitmap = ArtCache.bitmaps.get(id) ?: context.assets.picture("png/$id.png").also { ArtCache.bitmaps.put(id, it) }
            bitmap.asImageBitmap()
        }
    }.value
}

@Composable
fun SharedArt(id: String, description: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val bitmap = rememberSharedBitmap(id)
    Box(modifier) { bitmap?.let { Image(it, description, Modifier.fillMaxSize(), contentScale = contentScale) } }
}
