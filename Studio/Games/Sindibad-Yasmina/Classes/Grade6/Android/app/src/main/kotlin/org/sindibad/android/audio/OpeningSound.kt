package org.sindibad.android.audio

import java.util.Random
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** The sounds of the playable opening (ui/opening/Onboarding.kt): one for every press, choice and movement. All made here, no files. */
internal object OpeningSound {
    /** A tone that slides from [hz] to [to], with a little of its octave so that small speakers carry it. */
    private fun slide(hz: Double, to: Double, seconds: Double, volume: Double, fade: Double = 3.0): FloatArray {
        val size = (seconds * Synth.RATE).toInt()
        var phase = 0.0
        return FloatArray(size) { i ->
            val t = i.toDouble() / size
            phase += hz * (to / hz).pow(t) / Synth.RATE
            val gain = volume * minOf(1.0, i / (Synth.RATE * .004)) * (1 - t).pow(fade)
            (gain * (.8 * sin(2 * PI * phase) + .2 * sin(4 * PI * phase))).toFloat()
        }
    }

    /** Air, paper and water: noise heard through a band that slides from [from] to [to] hertz. [peak]: when it is loudest, 0 to 1. */
    private fun swish(from: Double, to: Double, seconds: Double, volume: Double, peak: Double = .35): FloatArray {
        val random = Random(7)
        val size = (seconds * Synth.RATE).toInt()
        var low = 0.0
        var band = 0.0
        return FloatArray(size) { i ->
            val t = i.toDouble() / size
            val f = 2 * sin(PI * from * (to / from).pow(t) / Synth.RATE)
            low += f * band
            band += f * (random.nextDouble() * 2 - 1 - low - .7 * band)
            val gain = if (t < peak) t / peak else ((1 - t) / (1 - peak)).pow(1.6)
            (volume * gain * band).toFloat()
        }
    }

    /** A struck bell: partials that are not quite in tune. */
    private fun bell(hz: Double, seconds: Double, volume: Double): FloatArray {
        val size = (seconds * Synth.RATE).toInt()
        val partials = listOf(Triple(1.0, 1.0, 3.0), Triple(2.0, .5, 4.5), Triple(2.76, .3, 6.0), Triple(5.4, .12, 10.0))
        return FloatArray(size) { i ->
            val t = i.toDouble() / size
            val attack = minOf(1.0, i / (Synth.RATE * .003))
            (volume * attack * partials.sumOf { (k, loud, fade) -> loud * (1 - t).pow(fade) * sin(2 * PI * hz * k * i / Synth.RATE) } / 1.9).toFloat()
        }
    }

    private fun score(vararg hits: Pair<Double, FloatArray>) =
        Score(hits.map { (at, samples) -> Hit(at, samples) }, emptyList(), hits.maxOf { (at, samples) -> at + samples.size.toDouble() / Synth.RATE })

    // ---------- Pressing and choosing ----------

    /** Any button. */
    val press by lazy { score(0.0 to slide(380.0, 760.0, .10, .30), 0.0 to swish(2500.0, 3500.0, .03, .22, .1)) }
    /** A choice is made: a hero, or "that's my grade". */
    val choose by lazy { score(0.0 to bell(659.0, .30, .20), .08 to bell(988.0, .45, .24)) }
    /** Another idea for a name: a quick shuffle of cards. */
    val shuffle by lazy { score(*Array(4) { i -> i * .055 to swish(1500.0 + 500 * i, 2600.0 + 500 * i, .07, .34, .2) }, .24 to slide(520.0, 880.0, .10, .22)) }
    /** A letter typed into the name. */
    val type by lazy { score(0.0 to slide(900.0, 700.0, .045, .17), 0.0 to swish(3000.0, 2000.0, .02, .18, .1)) }
    /** One note for each grade, going up the scale. */
    private val notes by lazy { listOf(523.25, 587.33, 659.25, 698.46, 783.99, 880.0).map { score(0.0 to bell(it, .7, .32)) } }
    fun grade(grade: Int) = notes[(grade - 1).coerceIn(notes.indices)]

    // ---------- What moves ----------

    /** From one scene to the next. */
    val glide by lazy { score(0.0 to swish(260.0, 900.0, .75, .34, .45)) }
    /** When each wing beat of Hudhud's flight is heard, in seconds: they slow down. */
    val wingBeats = List(13) { i -> i * (.115 + i * .004) }
    val wings by lazy { score(*Array(wingBeats.size) { i -> wingBeats[i] to swish(900.0, 380.0, .10, .32 * (1 - i * .045), .3) }) }
    /** How high the wing is, from 0 to 1, so many [seconds] into the flight: it strikes down on each beat. */
    fun wingAt(seconds: Double): Float {
        val beat = wingBeats.indexOfLast { it <= seconds }.coerceAtLeast(0)
        val last = beat == wingBeats.lastIndex
        val t = (seconds - wingBeats[beat]) / (if (last) .16 else wingBeats[beat + 1] - wingBeats[beat])
        fun ease(x: Double) = (x * x * (3 - 2 * x)).toFloat()
        return if (t < .35) 1f - ease(t / .35) else if (last) 0f else ease((t - .35) / .65)
    }
    val land by lazy { score(0.0 to slide(210.0, 90.0, .16, .34), 0.0 to swish(1200.0, 500.0, .10, .22, .1)) }
    val seal by lazy { score(0.0 to swish(3200.0, 900.0, .07, .5, .05), 0.0 to slide(240.0, 110.0, .14, .32), .10 to swish(1300.0, 4200.0, .42, .34, .5), .30 to bell(1319.0, .5, .14)) }
    val wipe by lazy { score(0.0 to swish(700.0, 1700.0, .20, .24, .4)) }
    /** The people under the fog, one after another. */
    private val people by lazy { listOf(659.25, 783.99, 1046.5).map { score(0.0 to bell(it, .55, .26)) } }
    fun found(count: Int) = people[(count - 1).coerceIn(people.indices)]
    /** Three questions pop up over three heads. */
    val questions by lazy { score(*Array(3) { i -> i * .13 to slide(420.0 + 90 * i, 840.0 + 180 * i, .09, .26) }) }
    val jump by lazy { score(0.0 to slide(300.0, 820.0, .30, .26, 1.8), .02 to swish(500.0, 1700.0, .45, .24, .4)) }
    val splash by lazy { score(0.0 to swish(1700.0, 420.0, .50, .55, .08), 0.0 to slide(170.0, 70.0, .28, .34), .16 to slide(620.0, 980.0, .07, .10), .25 to slide(760.0, 1180.0, .06, .08)) }
    val pick by lazy { score(0.0 to slide(480.0, 720.0, .08, .28)) }
    /** The letter is over the gap: let go now. */
    val near by lazy { score(0.0 to bell(1174.7, .16, .16)) }
    val drop by lazy { score(0.0 to slide(320.0, 170.0, .11, .34), 0.0 to swish(1800.0, 900.0, .04, .26, .1)) }
    /** The star flies to the island. */
    val twinkle by lazy {
        val scale = listOf(1046.5, 1174.7, 1318.5, 1568.0, 1760.0, 2093.0, 2349.3, 2637.0)
        score(*Array(scale.size) { i -> .55 + i * .16 to bell(scale[i], .40, .13) })
    }
    val arrive by lazy { score(0.0 to bell(784.0, 1.0, .24), .09 to bell(1046.5, 1.0, .24), .18 to bell(1568.0, 1.2, .20)) }
    /** A dolphin dives back into the water. */
    val plop by lazy { score(0.0 to swish(1500.0, 480.0, .30, .17, .08), .04 to slide(420.0, 760.0, .07, .06)) }
    /** Two strokes of the ship's bell: off we go. */
    val shipBell by lazy { score(0.0 to bell(880.0, 1.0, .34), .26 to bell(880.0, 1.5, .34)) }

    private val all get() = listOf(wings, land, seal, press, choose, shuffle, type, glide, wipe, questions, jump, splash, pick, near, drop,
        twinkle, arrive, plop, shipBell) + notes + people
    /** Makes them all ahead of the first tap. Takes a moment: call it off the main thread. */
    fun warmUp() { all }
    /** For the tests. */
    internal fun everything() = all
}
