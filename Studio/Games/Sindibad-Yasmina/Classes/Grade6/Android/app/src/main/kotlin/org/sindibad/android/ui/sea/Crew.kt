package org.sindibad.android.ui.sea

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The child and Hudhud aboard, as moving drawings: each is cut into parts at its joints (tools/make-crew.mjs), in the units
 * of the drawing. Pure math; [SeaRenderer] shows the parts on the ship.
 */
internal object Crew {
    /** A piece of the drawing: its box there, the joint it turns on, and its [layer], the higher the nearer. */
    class Part(val name: String, val x: Int, val y: Int, val w: Int, val h: Int, val jointX: Double, val jointY: Double, val layer: Int)
    /** Where a part's joint is now (from between the feet, y up) and how far it is turned, in radians. */
    class Place(val x: Double, val y: Double, val turn: Double, val seen: Boolean = true)

    val child = listOf(
        Part("body", 30, 74, 120, 218, 100.0, 287.0, 2), Part("braid", 48, 106, 32, 96, 64.0, 110.0, 3),
        Part("sleeve", 112, 94, 56, 58, 129.0, 137.0, 3), Part("head", 46, 26, 120, 108, 100.0, 122.0, 4),
        Part("lids", 70, 70, 60, 32, 100.0, 122.0, 5), Part("hand", 138, 70, 40, 54, 152.0, 110.0, 5),
    )
    val bird = listOf(Part("body", 0, 0, 160, 132, 78.0, 129.0, 0), Part("wing", 66, 58, 74, 50, 76.0, 82.0, 1), Part("lids", 36, 42, 24, 24, 48.0, 54.0, 1))
    /** Drawing units in one unit of a [SeaCast] height. */
    const val CHILD_UNITS = 300.0
    const val BIRD_UNITS = 140.0

    /** The corners of a part around its joint, for [PictureModel.glb]. */
    fun corners(p: Part): FloatArray {
        val left = (p.x - p.jointX).toFloat(); val right = left + p.w
        val top = (p.jointY - p.y).toFloat(); val bottom = top - p.h
        return floatArrayOf(left, bottom, 0f, 0f, 1f, right, bottom, 0f, 1f, 1f, left, top, 0f, 0f, 0f, right, top, 0f, 1f, 0f)
    }

    /** The arm: 0 hangs, 1 is up. The child waves as it sets out and as it reaches Arwad, and every few seconds. */
    fun raised(time: Double): Double {
        val t = time % WAVE
        return if (t < 3.0) ease(t.let { if (time < WAVE) 1.0 else it / .4 }) else 1 - ease((t - 3.0) / .45)
    }

    /** The eyes shut for a moment, now and then twice in a row. */
    fun blinks(time: Double): Boolean {
        val t = (time + 1.7) % 3.3
        val twice = ((time + 1.7) / 3.3).toInt() % 3 == 1
        return t < .14 || twice && t in .30.. .43
    }

    fun child(part: Part, time: Double, lively: Boolean): Place {
        if (!lively) return Place(part.jointX - 100, 287 - part.jointY, 0.0, part.name != "lids")
        val up = raised(time)
        val beat = 2 * PI * 1.7 * time
        val hop = 3.0 * up * abs(sin(beat / 2))
        val sleeve = rad(-112 * (1 - up) + 6 * sin(beat) * up)
        val head = rad(2.4 * sin(time * 1.1) + 2.6 * up * sin(beat / 2))
        fun at(turn: Double, seen: Boolean = true) = Place(part.jointX - 100, 287 - part.jointY + hop, turn, seen)
        return when (part.name) {
            "body" -> at(0.0)
            "braid" -> at(rad(5 * sin(time * 1.9 - .5)))
            "sleeve" -> at(sleeve)
            "head" -> at(head)
            "lids" -> at(head, blinks(time))
            else -> { // The hand goes where the end of the sleeve is, and turns further.
                val x = 23.0; val y = 27.0
                Place(29 + x * cos(sleeve) - y * sin(sleeve), 150 + x * sin(sleeve) + y * cos(sleeve) + hop,
                    sleeve + rad((-6 + 26 * sin(beat - .5)) * up + 12 * (1 - up)))
            }
        }
    }

    fun bird(part: Part, time: Double, lively: Boolean): Place {
        val x = part.jointX - 78; val y = 129 - part.jointY
        return when (part.name) {
            "wing" -> Place(x, y, if (lively && SeaCast.hopping(time)) rad(44 * abs(sin(time * 13))) else 0.0)
            "lids" -> Place(x, y, 0.0, lively && blinks(time * .83 + 1))
            else -> Place(x, y, 0.0)
        }
    }

    /** Twice this is when the ship reaches Arwad. */
    private const val WAVE = 4.75
    private fun rad(degrees: Double) = degrees * PI / 180
    private fun ease(t: Double) = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
}
