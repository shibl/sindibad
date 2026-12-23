package org.sindibad.android.ui.sea

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Where the islands sit on the 3D sea and where the camera looks from.
 * Pure math with no Android or Filament types, so it is unit-tested; the
 * renderer and the Compose labels both use it, so they always agree.
 *
 * Mirrors the web game's 3D sea (Web/core/sea/sea.ts) and its map
 * positions (Web/worlds/grade6.ts): keep in step.
 */
object SeaLayout {
    const val R = 4.2            // an island model's radius at the waterline
    const val BIG = 1.25         // islands are drawn this much bigger than their models
    const val RR = R * BIG       // an island's radius on the map
    const val SZ = 0.75          // map rows → world depth
    const val TOP = 5 * BIG      // the tallest landmark, for framing
    const val PITCH = 0.73       // radians down from the horizon
    const val FOV = 40.0         // vertical field of view, degrees

    /** Map positions in percent: x across, y down. "home" is the port of Arwad. */
    val positions: Map<String, Pair<Double, Double>> = linkedMapOf(
        "home" to (50.0 to 93.0),
        "arabic" to (22.0 to 80.0),
        "farm" to (80.0 to 81.0),
        "math" to (56.0 to 63.0),
        "music" to (18.0 to 57.0),
        "art" to (83.0 to 53.0),
        "science" to (40.0 to 41.0),
        "social" to (78.0 to 32.0),
        "english" to (20.0 to 25.0),
        "treasure" to (55.0 to 10.0),
    )

    data class V3(val x: Double, val y: Double, val z: Double) {
        operator fun plus(o: V3) = V3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: V3) = V3(x - o.x, y - o.y, z - o.z)
        operator fun times(k: Double) = V3(x * k, y * k, z * k)
        infix fun dot(o: V3) = x * o.x + y * o.y + z * o.z
        infix fun cross(o: V3) = V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
        fun unit() = sqrt(this dot this).let { V3(x / it, y / it, z / it) }
    }

    /** A point on screen, in pixels from the top left; `ahead` is false behind the camera. */
    data class Px(val x: Double, val y: Double, val ahead: Boolean = true)

    /** The sea for one screen size: island centres, the camera, and projection to pixels. */
    class Frame(
        val width: Double, val height: Double, val islands: Map<String, V3>, val eye: V3, val target: V3,
        /** Map percent → world units across (the islands are spread to the screen's shape). */
        val spread: Double = 1.0,
    ) {
        private val f = (target - eye).unit()
        private val r = (f cross V3(0.0, 1.0, 0.0)).unit()
        private val u = r cross f
        private val t = tan(Math.toRadians(FOV / 2))

        fun project(p: V3): Px {
            val d = p - eye
            val z = d dot f
            if (z <= 0.01) return Px(0.0, 0.0, ahead = false)
            val nx = (d dot r) / (z * t * width / height)
            val ny = (d dot u) / (z * t)
            return Px((nx + 1) / 2 * width, (1 - ny) / 2 * height)
        }


        fun ground(x: Double, y: Double): V3? {
            val ray = f + r * ((2 * x / width - 1) * t * width / height) + u * ((1 - 2 * y / height) * t)
            if (ray.y >= -1e-6) return null
            return eye + ray * (-eye.y / ray.y)
        }

        /** How big an island looks on screen, in pixels across. */
        fun islandWidth(id: String): Double {
            val p = islands.getValue(id)
            return project(p + V3(RR, 0.0, 0.0)).x - project(p - V3(RR, 0.0, 0.0)).x
        }

        /** The points that must stay on screen: each island's edges and its landmark's top. */
        fun framePoints() = islands.values.flatMap { p ->
            listOf(p + V3(RR, 0.0, 0.0), p - V3(RR, 0.0, 0.0), p + V3(0.0, 0.0, RR), p - V3(0.0, 0.0, RR), p + V3(0.0, TOP, 0.0))
        }
    }

    /**
     * Spreads the islands to the screen's shape, then places the camera so all
     * of them fit inside the screen minus the given margins (pixels).
     */
    fun fit(width: Double, height: Double, top: Double = 0.0, bottom: Double = 0.0, side: Double = 14.0,
            includeFarm: Boolean = true): Frame {
        val stops = if (includeFarm) positions else positions - "farm"
        val xs = stops.values.map { it.first }
        val ys = stops.values.map { it.second }
        val spanX = xs.max() - xs.min()
        val spanZ = (ys.max() - ys.min()) * SZ
        // How wide to spread the islands: match the screen's shape (a little
        // narrower, to leave room for the labels at the sides).
        val aspect = (width - 2 * side) / ((height - top - bottom) * 0.8)
        val across = 2 * RR
        val sx = ((aspect * (spanZ + across) * sin(PITCH) * 0.85 - across) / spanX).coerceIn(0.4, 1.1)
        val islands = stops.mapValues { (_, p) -> V3((p.first - 50) * sx, 0.0, (p.second - 50) * SZ) }
        val minX = islands.values.minOf { it.x }; val maxX = islands.values.maxOf { it.x }
        val minZ = islands.values.minOf { it.z }; val maxZ = islands.values.maxOf { it.z }
        var target = V3((minX + maxX) / 2, 0.0, (minZ + maxZ) / 2)
        val safeL = side; val safeR = width - side; val safeT = top + side; val safeB = height - bottom - side
        val back = V3(0.0, sin(PITCH), cos(PITCH))

        fun frame(d: Double, at: V3) = Frame(width, height, islands, at + back * d, at, sx)
        fun bounds(fr: Frame) = fr.framePoints().map(fr::project).let { pts ->
            doubleArrayOf(pts.minOf { it.x }, pts.maxOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.y })
        }
        fun fits(b: DoubleArray) = b[0] >= safeL && b[1] <= safeR && b[2] >= safeT && b[3] <= safeB

        // The nearest camera whose picture is small enough, then centre it in
        // the safe area; step back a little if centring pushed an edge out.
        var lo = 5.0; var hi = 2000.0
        repeat(48) {
            val mid = (lo + hi) / 2
            val b = bounds(frame(mid, target))
            if (b[1] - b[0] <= safeR - safeL && b[3] - b[2] <= safeB - safeT) hi = mid else lo = mid
        }
        var d = hi
        repeat(6) {
            repeat(12) {
                val fr = frame(d, target)
                val b = bounds(fr)
                val dx = (safeL + safeR) / 2 - (b[0] + b[1]) / 2
                val dy = (safeT + safeB) / 2 - (b[2] + b[3]) / 2
                if (abs(dx) < 0.5 && abs(dy) < 0.5) return@repeat
                // world units per pixel at the target, along the ground
                val k = 2 * d * tan(Math.toRadians(FOV / 2)) / height
                target = V3(target.x - dx * k, 0.0, target.z - dy * k / sin(PITCH))
            }
            if (fits(bounds(frame(d, target)))) return frame(d, target)
            d *= 1.03
        }
        return frame(d, target)
    }

    /** Hit the island's foreshore or the silhouette of its landmark. */
    fun hit(frame: Frame, x: Double, y: Double): String? {
        val ground = frame.ground(x, y)
        return frame.islands.entries.mapNotNull { (id, p) ->
            val foot = frame.project(p)
            if (!foot.ahead) return@mapNotNull null
            val top = frame.project(p + V3(0.0, TOP, 0.0))
            val radius = frame.islandWidth(id) * .5
            val onShore = ground != null && hypot(ground.x - p.x, ground.z - p.z) <= RR
            val onLandmark = top.ahead && abs(x - foot.x) <= radius * .48 && y in top.y..foot.y
            if (onShore || onLandmark) id to hypot(x - foot.x, y - foot.y) else null
        }.minByOrNull { it.second }?.first
    }

    const val MIN_ZOOM = .72
    const val MAX_ZOOM = 3.5

    fun browse(base: Frame, pivot: V3, zoom: Double): Frame {
        val offset = (base.eye - base.target) * (1.0 / zoom.coerceIn(MIN_ZOOM, MAX_ZOOM))
        return Frame(base.width, base.height, base.islands, pivot + offset, pivot, base.spread)
    }

    /** The sailor stays centred until the destination berth is reached. */
    fun follow(base: Frame, ship: V3, zoom: Double): Frame {
        val offset = base.eye - base.target
        val distance = sqrt(offset dot offset)
        val close = (distance / zoom).coerceIn(25.0, 42.0)
        val pivot = ship + V3(0.0, 1.8, 0.0)
        return Frame(base.width, base.height, base.islands, pivot + offset.unit() * close, pivot, base.spread)
    }

    /** Ease out of the chart, follow just behind the boat, and catch up at the berth. */
    fun voyageView(base: Frame, overview: Frame, voyage: Voyage, elapsed: Double, zoom: Double): Frame {
        if (elapsed <= 0.0) return overview
        val arrival = ((voyage.millis - elapsed) / 550.0).coerceIn(0.0, 1.0)
        val trackingPoint = voyage.at(elapsed - 250.0 * arrival).first
        val tracking = follow(base, trackingPoint, zoom)
        if (elapsed >= 500.0) return tracking
        val launch = elapsed / 500.0
        val ease = launch * launch * (3 - 2 * launch)
        return Frame(base.width, base.height, base.islands,
            overview.eye + (tracking.eye - overview.eye) * ease,
            overview.target + (tracking.target - overview.target) * ease, base.spread)
    }

    // ---------- The ship ----------

    /** Where the ship moors at an island: beside it, on its open-sea side. */
    fun berth(fr: Frame, id: String): V3 {
        val p = fr.islands[id] ?: fr.islands.getValue("home")
        val side = if (id == "home" || p.x >= fr.target.x) 1.0 else -1.0
        return V3(p.x + side * (RR + 2.3), 0.0, p.z + 0.9)
    }

    /** A timed passage along a shoreline-safe sequence of waypoints. */
    class Voyage(val from: V3, val to: V3, private val points: List<V3> = listOf(from, to)) {
        private val segments = points.zipWithNext { start, end -> hypot(end.x - start.x, end.z - start.z) }
        val length = segments.sum()
        val millis = (1800 + length * 74).coerceIn(2250.0, 4150.0)

        private fun segment(e: Double): Pair<Int, Double> {
            var remaining = e.coerceIn(0.0, 1.0) * length
            for ((index, distance) in segments.withIndex()) {
                if (remaining <= distance || index == segments.lastIndex)
                    return index to (remaining / distance.coerceAtLeast(1e-8)).coerceIn(0.0, 1.0)
                remaining -= distance
            }
            return 0 to 0.0
        }

        fun tangent(e: Double): V3 {
            val index = segment(e).first
            return points[index + 1] - points[index]
        }

        fun at(ms: Double): Pair<V3, Double> {
            val k = (ms / millis).coerceIn(0.0, 1.0)
            val e = k * k * (3 - 2 * k)
            val (index, t) = segment(e)
            val direction = points[index + 1] - points[index]
            val point = if (k == 1.0) to else points[index] + direction * t
            return point to atan2(-direction.z, direction.x)
        }

        fun done(ms: Double) = ms >= millis
    }

    /** World-space flight, anchored to the map rather than the camera pivot. */
    fun gull(fr: Frame, time: Double, index: Int): Pair<V3, Double> {
        val anchor = whaleAt(fr)
        val angle = time * .25 + index * 2.1
        val radius = 9.0 + index * 3.5
        return (anchor + V3(cos(angle) * radius, 8.0 + sin(angle * 2) * .6, sin(angle) * radius * 1.6)) to
            atan2(-cos(angle) * 1.6, -sin(angle))
    }

    // ---------- The whale (sea.ts: it surfaces now and then, and blows) ----------

    /** Where the whale swims: off the music island, between the islands (map 24 %, 55 %). */
    fun whaleAt(fr: Frame) = V3((24 - 50) * fr.spread, 0.0, (55 - 50) * SZ)

    /** The whale at [time] seconds: position and roll, or null while it is under water. A 16 s cycle. */
    fun whale(fr: Frame, time: Double): Pair<V3, Double>? {
        val k = (time / 16) % 1
        val up = when { k < 0.12 -> k / 0.12; k < 0.55 -> 1.0; k < 0.68 -> 1 - (k - 0.55) / 0.13; else -> 0.0 }
        if (up <= 0) return null
        val at = whaleAt(fr)
        val roll = (if (k < 0.12) 0.25 else if (k > 0.55) -0.3 else 0.0) * up
        return V3(at.x + (k - 0.3) * 6, -1.1 + up * 1.05, at.z) to roll
    }
}
