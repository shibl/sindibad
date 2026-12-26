package org.sindibad.android.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

internal object JourneySound {
    private fun pluck(hz: Double, seconds: Double, volume: Double): FloatArray =
        tone(hz, seconds, volume) { phase ->
            val cycle = phase - floor(phase)
            (4 * abs(cycle - .5) - 1) * .68 + sin(2 * PI * phase) * .32
        }

    private fun tone(hz: Double, seconds: Double, volume: Double, endRatio: Double = 1.0,
                     wave: (Double) -> Double = { sin(2 * PI * it) }): FloatArray {
        val size = (seconds * Synth.RATE).toInt()
        var phase = 0.0
        return FloatArray(size) { i ->
            val progress = i.toDouble() / (size - 1)
            val gain = volume * minOf(1.0, i / (Synth.RATE * .008)) * (1 - progress).pow(3)
            phase += hz * (1 + progress * (endRatio - 1)) / Synth.RATE
            (gain * wave(phase)).toFloat()
        }
    }

    val tap by lazy { pluck(660.0, .07, .12) }
    val good by lazy { Score(listOf(Hit(0.0, pluck(784.0, .12, .19)), Hit(.09, pluck(1047.0, .18, .20))), emptyList(), .27) }
    val bad by lazy { tone(220.0, .22, .16, endRatio = .7) }
    val win by lazy {
        val notes = listOf(523.0, 659.0, 784.0, 1047.0, 784.0, 1047.0, 1319.0)
        Score(notes.mapIndexed { i, hz -> Hit(i * .11, pluck(hz, .24, .18)) }, emptyList(), .9)
    }

    val loss by lazy {
        val notes = listOf(392.0, 330.0, 262.0)
        Score(notes.mapIndexed { i, hz -> Hit(i * .15, pluck(hz, .28, .14)) }, emptyList(), .58)
    }

    fun voice(speaker: String, text: String, greeting: Boolean = false): Score {
        val base = 137.0 + Math.floorMod(speaker.hashCode(), 4) * 24
        val count = (text.length / 9).coerceIn(1, 6)
        val notes = listOf(1.0, 1.11, .98, 1.16, 1.05, 1.10, .89).take(count + 1)
        val greetingTime = if (greeting) .29 else 0.0
        val phrase = notes.mapIndexed { i, pitch ->
            val ends = i == notes.lastIndex
            val volume = if (i % 2 == 0) .088 else .064
            Hit(greetingTime + i * .135, tone(base * pitch, if (ends) .22 else .18, volume, if (ends) .88 else 1.055) { phase ->
                val wave = phase * 2 * PI
                .72 * sin(wave) + .19 * sin(wave * 2) + .09 * sin(wave * 3)
            })
        }
        val hits = if (greeting) {
            // A bright, voiced two-syllable acknowledgment before the usual speaking hum.
            val hello = tone(base * 1.34, .19, .13, endRatio = 1.24) { phase ->
                val wave = phase * 2 * PI
                .54 * sin(wave) + .30 * sin(wave * 2) + .16 * sin(wave * 3)
            }
            val reply = tone(base * 1.48, .18, .11, endRatio = .77) { phase ->
                val wave = phase * 2 * PI
                .63 * sin(wave) + .24 * sin(wave * 2) + .13 * sin(wave * 3)
            }
            listOf(Hit(0.0, hello), Hit(.105, reply)) + phrase
        } else phrase
        return Score(hits, emptyList(), greetingTime + count * .135 + .22)
    }

    fun feedback(engine: MusicEngine, correct: Boolean) {
        engine.answer(correct)
    }
}
