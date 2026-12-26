package org.sindibad.android.domain.walk

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal data class ResidentPose(
    val at: Spot,
    val direction: Int = 1,
    val stride: Double = 0.0,
    val moving: Boolean = false,
)

/** Residents take short strolls from their authored quest locations and return home. */
internal class ResidentWalks(private val island: WalkIsland, private val random: Random = Random.Default) {
    private class Resident(val home: Spot, var idle: Double) {
        var pose = ResidentPose(home)
        var destination: Spot? = null
    }

    private val residents = island.people.mapIndexed { index, person ->
        person.id to Resident(person.at.spot(), 1.5 + index % 5 * 2.0 + random.nextDouble(0.0, 1.5))
    }.toMap()
    private val positions = residents.mapValues { it.value.home }.toMutableMap()

    fun snapshot(): Map<String, ResidentPose> = residents.mapValues { it.value.pose }

    /** A saved hero may be standing on a resident's home after returning from a lesson. */
    fun makeRoom(player: Spot, progress: WalkProgress) {
        for ((id, resident) in residents) {
            if (resident.home.distance(player) >= .8) continue
            val alternative = (0 until 16).asSequence().map { i ->
                val angle = i * PI / 8
                resident.home + Spot(cos(angle) * 1.18, sin(angle) * 1.18)
            }.firstOrNull { it.distance(player) >= .95 && clearPath(id, resident.home, it, progress) }
            if (alternative != null) {
                resident.pose = ResidentPose(alternative)
                positions[id] = alternative
            }
        }
    }

    fun canWalk(at: Spot, progress: WalkProgress): Boolean = island.canWalk(at, progress, positions)

    fun advance(dt: Double, progress: WalkProgress, player: Spot, paused: Boolean, calm: Boolean): Boolean {
        var changed = false
        for ((id, resident) in residents) {
            val previous = resident.pose
            val at = previous.at
            if (paused || at.distance(player) < 2.0) {
                resident.pose = previous.copy(moving = false)
            } else {
                if (resident.destination == null) {
                    resident.idle -= dt
                    if (resident.idle <= 0.0) {
                        resident.destination = destination(id, resident, progress)
                        resident.idle = random.nextDouble(6.5, 14.0) * if (calm) 1.3 else 1.0
                    }
                }
                val target = resident.destination
                if (target != null) {
                    val distance = at.distance(target)
                    val travel = minOf(distance, dt * if (calm) .65 else 1.0)
                    val next = if (distance < .001 || travel >= distance) target else Spot(
                        at.x + (target.x - at.x) * travel / distance,
                        at.y + (target.y - at.y) * travel / distance,
                    )
                    if (travel > .0001 && passable(id, next, progress) && next.distance(player) >= 1.6) {
                        val dx = next.x - at.x
                        positions[id] = next
                        resident.pose = ResidentPose(
                            next, if (abs(dx) > .0001) if (dx > 0) -1 else 1 else previous.direction,
                            previous.stride + travel * 5.8, moving = travel < distance,
                        )
                        if (travel >= distance) resident.destination = null
                    } else {
                        resident.destination = null
                        resident.pose = previous.copy(moving = false)
                    }
                } else {
                    resident.pose = previous.copy(moving = false)
                }
            }
            changed = changed || resident.pose != previous
        }
        return changed
    }

    private fun destination(id: String, resident: Resident, progress: WalkProgress): Spot? {
        val at = resident.pose.at
        if (at.distance(resident.home) > .05) {
            return resident.home.takeIf { clearPath(id, at, it, progress) }
        }
        repeat(12) {
            val angle = random.nextDouble(0.0, PI * 2)
            val distance = random.nextDouble(.65, 1.25)
            val candidate = resident.home + Spot(cos(angle) * distance, sin(angle) * distance)
            if (clearPath(id, at, candidate, progress)) return candidate
        }
        return null
    }

    private fun clearPath(id: String, from: Spot, to: Spot, progress: WalkProgress): Boolean {
        val steps = ceil(from.distance(to) / .16).toInt().coerceAtLeast(1)
        return (1..steps).all { i ->
            val k = i.toDouble() / steps
            passable(id, Spot(from.x + (to.x - from.x) * k, from.y + (to.y - from.y) * k), progress)
        }
    }

    private fun passable(id: String, at: Spot, progress: WalkProgress): Boolean =
        island.tile(at) !in "~w" && island.canWalk(at, progress, positions, except = id)
}
