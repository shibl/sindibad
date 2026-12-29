package org.sindibad.android.ui.sea

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import org.sindibad.android.ui.sea.SeaLayout.V3

/**
 * The ship and everyone who travels with it, at one moment: where each stands and how it is turned. Pure math, so that it is
 * tested, and so that the scene can be drawn outside the phone too. [SeaRenderer] puts the models there.
 */
internal object SeaCast {
    /** A model's place: turned by [yaw] about y, then [pitch] about z (a ship's bow up), then [roll] about x. */
    data class Pose(val at: V3, val scale: Double = 1.0, val yaw: Double = 0.0, val pitch: Double = 0.0, val roll: Double = 0.0)

    const val SHIP = .95
    /** On the ship, in its own units: the child amidships on the deck, Hudhud on the bow. */
    private val DECK = V3(1.42, .62, .34)
    private val BOW = V3(2.62, 1.28, 0.0)
    const val CHILD = 2.25
    const val BIRD = 1.0

    /** [way] is 0 at the berth and 1 under full sail. */
    fun ship(at: V3, yaw: Double, time: Double, way: Double, lively: Boolean): Pose {
        val k = if (lively) 1.0 else 0.0
        return Pose(at.copy(y = -.05 + k * (.07 * sin(time * 1.5) + .03 * sin(time * 2.3))), SHIP, yaw,
            pitch = k * (.022 * sin(time * 1.35 + .6) * (1 + 1.3 * way) + .018 * way), roll = k * (.035 * sin(time * 1.05) + .05 * way))
    }

    /** A point of the ship, in the world. */
    fun on(ship: Pose, p: V3): V3 {
        val y1 = p.y * cos(ship.roll) - p.z * sin(ship.roll); val z1 = p.y * sin(ship.roll) + p.z * cos(ship.roll)
        val x2 = p.x * cos(ship.pitch) - y1 * sin(ship.pitch); val y2 = p.x * sin(ship.pitch) + y1 * cos(ship.pitch)
        return ship.at + V3(x2 * cos(ship.yaw) + z1 * sin(ship.yaw), y2, -x2 * sin(ship.yaw) + z1 * cos(ship.yaw)) * ship.scale
    }

    /** Which rail of the ship is nearer to the camera, from -1 to 1. */
    fun side(ship: Pose, eye: V3): Double {
        val d = (eye - ship.at).let { it.copy(y = 0.0) }.unit()
        return ((d.x * sin(ship.yaw) + d.z * cos(ship.yaw)) * 4).coerceIn(-1.0, 1.0)
    }

    /** The drawn child, always turned to the camera, by the rail nearer to it. */
    fun child(ship: Pose, eye: V3, side: Double, time: Double, lively: Boolean): Pose =
        facing(clear(on(ship, DECK.copy(z = DECK.z * side)), eye), eye, CHILD).let { if (lively) it.copy(pitch = .04 * sin(time * 1.9)) else it }

    /** How deep the bow is in the water: 0 up, 1 down, with the pitch of [ship]. */
    fun plunge(time: Double) = .5 - .5 * sin(time * 1.35 + .6)

    fun hopping(time: Double) = time % 4.6 < 1.2

    /** Hudhud looks ahead from the bow and hops now and then. */
    fun bird(ship: Pose, eye: V3, time: Double, lively: Boolean): Pose {
        val hop = if (lively && hopping(time)) maxOf(0.0, sin(time * 5.2)) * .16 else 0.0
        return facing(on(ship, BOW) + V3(0.0, hop, 0.0), eye, BIRD)
    }

    /** Seen from high above, the sail would hide the child's face: then the drawing comes towards the eye, in front of it. */
    private fun clear(at: V3, eye: V3): V3 {
        val d = (eye - at).unit()
        return at + d * (2.2 * ((d.y - .35) / .25).coerceIn(0.0, 1.0))
    }

    /** A picture standing at [at], turned to the eye and leaning back a little when it is seen from above. */
    private fun facing(at: V3, eye: V3, size: Double): Pose {
        val d = (eye - at).unit()
        return Pose(at, size, yaw = atan2(d.x, d.z), roll = -kotlin.math.asin(d.y.coerceIn(-1.0, 1.0)) * .7)
    }

    /** Dolphins leap beside the ship while it sails; null while one is under the water. */
    fun dolphin(i: Int, ship: V3, yaw: Double, time: Double): Pose? {
        val k = ((time + i * .55) / 2.9) % 1
        if (k > .46) return null
        val t = k / .46
        val ahead = 1.2 - i * 1.9 + 3.4 * t
        val out = -(3.3 + i * .75)
        val at = V3(ship.x + ahead * cos(yaw) + out * sin(yaw), -.45 + 1.75 * sin(PI * t), ship.z - ahead * sin(yaw) + out * cos(yaw))
        return Pose(at, 1.05, yaw, pitch = 1.0 * cos(PI * t))
    }

    /** Gulls glide round the masthead on the way in. */
    fun gull(i: Int, ship: V3, time: Double): Pose {
        val a = time * (.55 + .08 * i) + i * 2.1
        val r = 4.6 + 1.5 * i
        return Pose(ship + V3(cos(a) * r - 2, 6.6 + i * .9 + .4 * sin(a * 2), sin(a) * r), 1.25, yaw = atan2(-cos(a), -sin(a)), roll = .3)
    }
}
