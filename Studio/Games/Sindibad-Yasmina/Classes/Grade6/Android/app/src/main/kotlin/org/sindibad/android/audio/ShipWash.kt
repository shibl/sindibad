package org.sindibad.android.audio

import kotlin.math.PI
import kotlin.math.sin

/**
 * The water along the ship, made while it sails: the screen says how fast the ship goes and how deep its bow is, many
 * times a second, and the sound follows. It swells as the bow goes down, and falls silent as the ship stops, or when the
 * screen says nothing any more.
 */
internal class ShipWash {
    @Volatile private var way = 0f
    @Volatile private var plunge = 0f
    @Volatile private var told = 0L
    @Volatile private var level = 0f
    private var seed = 0x2545F491
    private var low = 0f; private var band = 0f; private var deep = 0f
    private val bubbles = Array(5) { Bubble() }

    private class Bubble { var left = 0; var size = 1; var hz = 0.0; var phase = 0.0; var gain = 0f }

    private val fresh get() = System.nanoTime() - told < 400_000_000
    val active get() = level > QUIET || way > .01f && fresh

    /** [way]: 0 at rest, 1 under full sail. [plunge]: 0 with the bow up, 1 with the bow deep in the water. */
    fun follow(way: Float, plunge: Float) { this.way = way; this.plunge = plunge; told = System.nanoTime() }

    private fun noise(): Float {
        seed = seed xor (seed shl 13); seed = seed xor (seed ushr 17); seed = seed xor (seed shl 5)
        return seed / 2147483648f
    }

    fun addTo(out: FloatArray) {
        if (!active) return
        val speed = if (fresh) way else 0f
        val target = speed * (.32f + .68f * plunge * plunge)
        // A deeper bow throws up more water: louder, and brighter.
        val f = (2 * sin(PI * (330 + 620 * level) / Synth.RATE)).toFloat()
        var now = level
        for (i in out.indices) {
            now += (target - now) * .0004f
            val white = noise()
            low += f * band
            band += f * (white - low - .8f * band)
            deep += .018f * (white - deep)
            out[i] += now * (.42f * band + .55f * deep)
        }
        for (b in bubbles) {
            if (b.left <= 0) {
                if (now < .05f || (noise() + 1) / 2 > .03f + .10f * now) continue
                b.size = (Synth.RATE * (.03 + .05 * (noise() + 1) / 2)).toInt(); b.left = b.size
                b.hz = 380.0 + 420 * (noise() + 1); b.phase = 0.0; b.gain = .05f * now
            }
            for (i in out.indices) {
                if (b.left <= 0) break
                val t = 1 - b.left.toDouble() / b.size
                b.phase += b.hz * (1 + .7 * t) / Synth.RATE
                out[i] += (b.gain * sin(PI * t) * sin(2 * PI * b.phase)).toFloat()
                b.left--
            }
        }
        level = if (target == 0f && now < QUIET) 0f else now
    }

    private companion object { const val QUIET = .0015f }
}
