package org.sindibad.android.domain.walk

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** Direction follows the actual displacement, including collisions along walls. */
internal enum class WalkFacing(val horizontal: Boolean) {
    Front(false), Back(false), Left(true), Right(true);

    fun fromMovement(dx: Double, dy: Double): WalkFacing {
        if (hypot(dx, dy) < .0001) return this
        val sideways = if (horizontal) abs(dx) * 1.15 >= abs(dy) else abs(dx) > abs(dy) * 1.15
        return if (sideways) {
            if (dx < 0) Left else Right
        } else {
            if (dy < 0) Back else Front
        }
    }
}

internal fun smoothSpot(from: Spot, to: Spot, dt: Double, response: Double): Spot {
    val blend = 1 - exp(-dt * response)
    return Spot(from.x + (to.x - from.x) * blend, from.y + (to.y - from.y) * blend)
}

internal data class BirdPose(val at: Spot, val altitude: Double, val flight: Double,
    val direction: Int, val bank: Float, val hop: Double)

/** Follow the sailor, occasionally land nearby, then return to the shoulder. */
internal class HudhudMotion(start: Spot) {
    var pose = BirdPose(start + Spot(.25, 0.0), 1.01, 0.0, 1, 0f, 0.0)
        private set
    private var idle = 0.0
    private var time = 0.0

    fun advance(dt: Double, hero: Spot, velocity: Spot, direction: Int,
        canLand: (Spot) -> Boolean): BirdPose {
        time += dt
        val speed = hypot(velocity.x, velocity.y)
        val moving = speed > .12
        idle = if (moving) 0.0 else idle + dt
        val age = idle % 15.0
        val landing = hero + Spot(-direction * .93, .28)
        val outing = !moving && age in 8.0..12.4 && canLand(landing)
        val onGround = outing && age in 9.5..11.2
        val target = when {
            moving -> hero + Spot(-velocity.x / speed * .82, -velocity.y / speed * .82)
            outing -> landing
            else -> hero + Spot(direction * .255, 0.0)
        }
        val targetAltitude = when {
            moving -> 1.08 + .08 * sin(time * 5)
            onGround -> .03
            outing -> .72
            else -> 1.01
        }
        val current = pose
        val at = if (current.at.distance(hero) > 5) target else smoothSpot(current.at, target, dt, 6.0)
        val altitude = current.altitude + (targetAltitude - current.altitude) * (1 - exp(-dt * 6))
        val airborne = moving || current.at.distance(target) > .12 || abs(targetAltitude - altitude) > .14
        val flight = current.flight + ((if (airborne) 1.0 else 0.0) - current.flight) * (1 - exp(-dt * 10))
        val dx = at.x - current.at.x
        val facing = if (abs(dx) > .005) if (dx > 0) -1 else 1 else direction
        val bank = (dx / dt.coerceAtLeast(.001) * 4).coerceIn(-12.0, 12.0).toFloat()
        val hop = if (onGround && altitude < .12) .10 * abs(sin(time * 9)) else 0.0
        pose = BirdPose(at, altitude, flight, facing, bank, hop)
        return pose
    }
}
