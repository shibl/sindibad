package org.sindibad.android.audio

import android.content.res.AssetManager
import android.util.Log
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Field recordings prepared as mono 16-bit PCM at [Synth.RATE]. */
internal object AmbientSound {
    fun load(assets: AssetManager, asset: String): FloatArray? = try {
        val bytes = assets.open(asset).use { it.readBytes() }
        if (bytes.isEmpty() || bytes.size % 2 != 0) throw IOException("Invalid ambience PCM")
        val pcm = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        FloatArray(pcm.remaining()) { pcm.get() / 32768f }
    } catch (error: IOException) {
        Log.w("SindibadAudio", "Could not load ${asset}", error)
        null
    }
}
