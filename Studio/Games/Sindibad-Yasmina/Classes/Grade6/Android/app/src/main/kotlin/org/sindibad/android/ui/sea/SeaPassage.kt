package org.sindibad.android.ui.sea

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.sindibad.android.ui.sea.SeaLayout.V3

/** A visibility graph around the shoreline, with room for the ship's hull. */
internal class SeaPassage(private val shores: Collection<V3>) {
    private val clearance = SeaLayout.RR + 1.10

    fun isClear(from: V3, to: V3): Boolean {
        val dx = to.x - from.x
        val dz = to.z - from.z
        val length = dx * dx + dz * dz
        return shores.none { shore ->
            val along = if (length == 0.0) 0.0 else
                (((shore.x - from.x) * dx + (shore.z - from.z) * dz) / length).coerceIn(0.0, 1.0)
            val x = from.x + along * dx - shore.x
            val z = from.z + along * dz - shore.z
            x * x + z * z < clearance * clearance
        }
    }

    fun berth(frame: SeaLayout.Frame, id: String): V3 {
        val usual = SeaLayout.berth(frame, id)
        if (isClear(usual, usual)) return usual
        val island = frame.islands[id] ?: frame.islands.getValue("home")
        val outward = if (usual.x >= island.x) 1.0 else -1.0
        for (radius in listOf(SeaLayout.BERTH, 5.0, 7.0, 11.0)) {
            for (i in 0 until 24) {
                val angle = (i / 2 + i % 2) * (if (i % 2 == 0) -1 else 1) * PI / 12
                val point = island + V3(outward * (SeaLayout.RR + radius) * cos(angle), 0.0, (SeaLayout.RR + radius) * sin(angle))
                if (isClear(point, point)) return point
            }
        }
        // The edge of the sea is reachable even if an island is surrounded on all sides.
        return V3(shores.maxOf { it.x } + 20, 0.0, island.z)
    }

    /** Returning to the same island gets a short, safe turn off the berth. */
    fun voyage(start: V3, goal: V3): List<V3>? {
        if (start != goal) return route(start, goal)
        for (radius in listOf(4.0, 3.0, 2.0)) for (i in 0 until 12) {
            val angle = PI * i / 6
            val first = start + V3(cos(angle) * radius, 0.0, sin(angle) * radius)
            val second = start + V3(cos(angle + 1.1) * radius, 0.0, sin(angle + 1.1) * radius)
            if (isClear(start, first) && isClear(first, second) && isClear(second, start))
                return roundCorners(listOf(start, first, second, start))
        }
        return null
    }

    fun route(start: V3, goal: V3): List<V3>? {
        if (isClear(start, goal)) return listOf(start, goal)
        val points = mutableListOf(start, goal)
        val count = 16
        for (shore in shores) for (i in 0 until count) {
            val angle = 2 * PI * i / count
            val radius = clearance + .95
            val p = shore + V3(radius * cos(angle), 0.0, radius * sin(angle))
            if (isClear(p, p)) points.add(p)
        }
        val distances = DoubleArray(points.size) { Double.POSITIVE_INFINITY }
        val visited = BooleanArray(points.size)
        val previous = IntArray(points.size) { -1 }
        distances[0] = 0.0
        repeat(points.size) {
            var current = -1
            for (i in points.indices) {
                if (!visited[i] && distances[i].isFinite() &&
                    (current < 0 || distances[i] < distances[current])) current = i
            }
            if (current < 0) return null
            if (current == 1) {
                val path = generateSequence(1) { previous[it].takeIf { index -> index >= 0 } }
                    .map { points[it] }.toList().asReversed()
                return roundCorners(path)
            }
            visited[current] = true
            val from = points[current]
            for (i in points.indices) {
                if (visited[i]) continue
                val to = points[i]
                val distance = distances[current] + hypot(from.x - to.x, from.z - to.z)
                if (distance < distances[i] && isClear(from, to)) {
                    distances[i] = distance
                    previous[i] = current
                }
            }
        }
        return null
    }

    private fun roundCorners(path: List<V3>): List<V3> = buildList {
        add(path.first())
        for (i in 1 until path.lastIndex) {
            val corner = path[i]
            val before = corner + (path[i - 1] - corner) * .22
            val after = corner + (path[i + 1] - corner) * .22
            val curve = (0..5).map { sample ->
                val t = sample / 5.0
                before * ((1 - t) * (1 - t)) + corner * (2 * (1 - t) * t) + after * (t * t)
            }
            if (isClear(last(), before) && curve.zipWithNext().all { (a, b) -> isClear(a, b) }) addAll(curve)
            else add(corner)
        }
        add(path.last())
    }
}
