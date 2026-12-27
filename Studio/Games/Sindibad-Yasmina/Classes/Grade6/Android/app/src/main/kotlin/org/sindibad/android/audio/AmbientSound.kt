package org.sindibad.android.audio

import android.content.res.AssetManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Recordings for the mixer, all mono at [Synth.RATE]. A recording that cannot be read is silent, never a crash. */
internal object AmbientSound {
    /** A short cue, stored as raw 16-bit PCM so it is ready at once. */
    fun load(assets: AssetManager, asset: String): FloatArray? = attempt(asset) {
        val pcm = ByteBuffer.wrap(assets.open(asset).use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        FloatArray(pcm.remaining()) { pcm.get() / 32768f }
    }

    /** A long loop, stored as Ogg Vorbis and kept as 16-bit samples. Takes a moment: call it off the main thread. */
    fun loop(assets: AssetManager, asset: String): ShortArray? = attempt(asset) {
        val extractor = MediaExtractor()
        try {
            assets.openFd(asset).use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            val format = extractor.getTrackFormat(0)
            extractor.selectTrack(0)
            check(format.getInteger(MediaFormat.KEY_SAMPLE_RATE) == Synth.RATE && format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == 1)
            val codec = MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                decode(extractor, codec, (format.getLong(MediaFormat.KEY_DURATION) * Synth.RATE / 1_000_000).toInt())
            } finally { codec.release() }
        } finally { extractor.release() }
    }

    private fun decode(extractor: MediaExtractor, codec: MediaCodec, expected: Int): ShortArray {
        var samples = ShortArray(expected + Synth.RATE / 10)
        var size = 0
        var fed = false
        var idle = 0
        val info = MediaCodec.BufferInfo()
        while (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
            if (!fed) codec.dequeueInputBuffer(WAIT_US).takeIf { it >= 0 }?.let { slot ->
                val read = extractor.readSampleData(requireNotNull(codec.getInputBuffer(slot)), 0)
                fed = read < 0
                codec.queueInputBuffer(slot, 0, read.coerceAtLeast(0), extractor.sampleTime.coerceAtLeast(0),
                    if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                extractor.advance()
            }
            val slot = codec.dequeueOutputBuffer(info, WAIT_US)
            if (slot < 0) { check(++idle < 500) { "The decoder stopped answering" }; continue }
            idle = 0
            val pcm = requireNotNull(codec.getOutputBuffer(slot)).order(ByteOrder.nativeOrder()).asShortBuffer()
            val count = pcm.remaining()
            if (size + count > samples.size) samples = samples.copyOf((size + count) * 5 / 4)
            pcm.get(samples, size, count)
            size += count
            codec.releaseOutputBuffer(slot, false)
        }
        check(size > 0) { "No sound decoded" }
        return samples.copyOf(size)
    }

    private inline fun <T> attempt(asset: String, read: () -> T): T? = try { read() } catch (error: Exception) {
        Log.w("SindibadAudio", "Could not load $asset", error)
        null
    }

    private const val WAIT_US = 10_000L
}
