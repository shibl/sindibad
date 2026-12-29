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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.sindibad.android.ui.art.ArtPaths
import java.util.concurrent.atomic.AtomicInteger

/** Pictures with the same content are stored once: id → the id that is stored (tools/pack-pictures.py). */
private object StoredPictures {
    private var same: Map<String, String>? = null
    @Synchronized fun path(assets: AssetManager, id: String): String {
        val known = same ?: assets.open("pictures/same.txt").bufferedReader().useLines { lines ->
            lines.associate { it.substringBefore('=') to it.substringAfter('=') }
        }.also { same = it }
        return "pictures/${known[id] ?: id}.webp"
    }
}

internal fun AssetManager.hasPicture(id: String): Boolean = runCatching { open(StoredPictures.path(this, id)).close() }.isSuccess

private fun AssetManager.decode(id: String, options: BitmapFactory.Options): Bitmap? =
    open(StoredPictures.path(this, id)).use { BitmapFactory.decodeStream(it, null, options) }

/**
 * Reads a picture straight into graphics memory, so the app does not keep a second copy of every pixel. It can only be
 * drawn: pass [drawOnly] = false to read or change its pixels. [sample] 2 or 4 reads a half or a quarter of its width.
 */
internal fun AssetManager.picture(id: String, drawOnly: Boolean = true, sample: Int = 1): Bitmap {
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        if (drawOnly) inPreferredConfig = Bitmap.Config.HARDWARE
    }
    return requireNotNull(decode(id, options)) { "Invalid picture: $id" }
}

private fun AssetManager.pictureSize(id: String): IntSize {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(id, options)
    return IntSize(options.outWidth, options.outHeight)
}

/**
 * How much smaller a [picture] can be read (1, 2 or 4) and still have a pixel for every pixel of [shown], magnified up
 * to [zoom] times. A side of [shown] that is 0 is not known yet and does not count.
 */
internal fun pictureSample(picture: IntSize, shown: IntSize, zoom: Float, crop: Boolean): Int {
    val sides = listOf(shown.width to picture.width, shown.height to picture.height).filter { it.first > 0 }
    if (sides.isEmpty() || crop && sides.size < 2) return 1
    val scales = sides.map { (on, of) -> on.toFloat() / of }
    val needed = (if (crop) scales.max() else scales.min()) * zoom
    return if (needed <= .25f) 4 else if (needed <= .5f) 2 else 1
}

/** How far the player can magnify what is on screen; pictures are read sharp enough for it. */
internal val LocalPictureZoom = staticCompositionLocalOf { 1f }

internal object ArtCache {
    private val bitmaps = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.width * value.height * 4
    }
    fun get(assets: AssetManager, id: String, sample: Int = 1): Bitmap =
        bitmaps.get("$id/$sample") ?: assets.picture(id, sample = sample).also { bitmaps.put("$id/$sample", it) }
    /** The system asks for memory back (app in the background, or a low-memory phone): drop the cached art (#15). */
    fun trim() {
        bitmaps.evictAll()
        SvgPaths.clear()
        ArtPaths.clear()
    }
}

private val loading = AtomicInteger()
private suspend fun <T> load(read: () -> T): T {
    loading.incrementAndGet()
    try { return withContext(Dispatchers.IO) { read() } } finally { loading.decrementAndGet() }
}

/** Returns once the pictures of a scene that has just opened are there, so they do not pop in one by one. */
internal suspend fun awaitPictures() {
    withTimeoutOrNull(1500) {
        // A picture is asked for once its place has a size, a frame or two after the scene opens.
        repeat(3) { withFrameNanos { } }
        while (loading.get() > 0) withFrameNanos { }
        withFrameNanos { }
    }
}

/** A picture from the APK at its full size, for a Canvas scene; null while it loads. */
@Composable
fun rememberSharedBitmap(id: String): ImageBitmap? {
    val assets = LocalContext.current.applicationContext.assets
    return produceState<ImageBitmap?>(null, id) {
        value = load { ArtCache.get(assets, id).asImageBitmap() }
    }.value
}

/** A picture from the APK, read no larger than it is shown. */
@Composable
fun SharedArt(id: String, description: String?, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Fit) {
    val assets = LocalContext.current.applicationContext.assets
    val zoom = LocalPictureZoom.current
    // The largest size it had here: a picture that shrinks or pulses is not read again. Not tied to the id, because a
    // new picture in the same place gets no new size.
    var shown by remember { mutableStateOf<IntSize?>(null) }
    var read by remember(id) { mutableIntStateOf(Int.MAX_VALUE) }
    val bitmap by produceState<ImageBitmap?>(null, id, shown, zoom) {
        val size = shown ?: return@produceState
        load {
            // Only plain fitting is worked out; any other way of filling its place reads the whole picture.
            val sample = if (contentScale != ContentScale.Fit && contentScale != ContentScale.Crop) 1
                else pictureSample(assets.pictureSize(id), size, zoom, contentScale == ContentScale.Crop)
            if (sample < read) ArtCache.get(assets, id, sample).asImageBitmap() to sample else null
        }?.let { (image, sample) -> value = image; read = sample }
    }
    Box(modifier.onSizeChanged { now ->
        val before = shown ?: IntSize.Zero
        shown = IntSize(maxOf(before.width, now.width), maxOf(before.height, now.height))
    }) { bitmap?.let { Image(it, description, Modifier.fillMaxSize(), contentScale = contentScale) } }
}
