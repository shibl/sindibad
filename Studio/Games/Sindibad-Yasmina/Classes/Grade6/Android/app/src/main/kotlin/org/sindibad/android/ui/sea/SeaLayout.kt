package org.sindibad.android.ui.sea

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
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
    const val BIG = 1.43         // islands are drawn this much bigger than their models
    const val RR = R * BIG       // an island's radius on the map
    const val ROW = 16.0         // from one island's row to the next, in depth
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
        /** How far north and south the view may be moved. */
        val reach: ClosedFloatingPointRange<Double> = eye.z..eye.z,
        val fov: Double = FOV,
    ) {
        private val f = (target - eye).unit()
        private val r = (f cross V3(0.0, 1.0, 0.0)).unit()
        private val u = r cross f
        private val t = tan(Math.toRadians(fov / 2))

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
     * The sea chart as it opens. It is as wide as the screen and taller than it: the islands lie one below the other,
     * port and starboard in turn, and a finger moves along them. The view opens on Arwad, at the bottom, inside the
     * screen minus the given margins (pixels).
     */
    fun fit(width: Double, height: Double, top: Double = 0.0, bottom: Double = 0.0, side: Double = 14.0,
            includeFarm: Boolean = true): Frame {
        val stops = if (includeFarm) positions else positions - "farm"
        // Wider screens spread the islands further apart.
        val sx = (.28 + ((width - 2 * side) / ((height - top - bottom) * .8) - .7) * .4).coerceIn(.28, .75)
        val rows = stops.keys.sortedByDescending { stops.getValue(it).second }
        val islands = stops.mapValues { (id, p) -> V3((p.first - 50) * sx, 0.0, ((rows.size - 1) / 2.0 - rows.indexOf(id)) * ROW) }
        val minX = islands.values.minOf { it.x }; val maxX = islands.values.maxOf { it.x }
        val middle = (minX + maxX) / 2
        val safeT = top + side; val safeB = height - bottom - side
        val back = V3(0.0, sin(PITCH), cos(PITCH))
        fun frame(d: Double, z: Double, reach: ClosedFloatingPointRange<Double> = z..z) =
            V3(middle, 0.0, z).let { Frame(width, height, islands, it + back * d, it, sx, reach) }

        // The nearest camera that shows the outermost islands whole, low on the screen where they look largest.
        val low = safeT + (safeB - safeT) * .75
        val d = least(5.0, 2000.0) {
            val fr = frame(it, 0.0)
            val z = fr.ground(width / 2, low)?.z ?: return@least false
            fr.project(V3(minX - RR, 0.0, z)).x >= side && fr.project(V3(maxX + RR, 0.0, z)).x <= width - side
        }
        // As far as a finger can go: Arwad just above the lower edge, the last island just under the top buttons.
        val south = rows.first().let { islands.getValue(it).z } + RR + 1.5 - frame(d, 0.0).ground(width / 2, safeB)!!.z
        val last = islands.getValue(rows.last())
        val north = -least(-last.z - 200, -last.z) { frame(d, -it).project(last + V3(0.0, TOP, 0.0)).y >= safeT }
        return if (north < south) frame(d, south, north..south) else frame(d, (north + south) / 2)
    }

    /** The smallest number from [from] to [to] that will do, when every larger one does too. */
    private inline fun least(from: Double, to: Double, enough: (Double) -> Boolean): Double {
        var lo = from; var hi = to
        repeat(48) { val mid = (lo + hi) / 2; if (enough(mid)) hi = mid else lo = mid }
        return hi
    }

    /** The whole sea at once, every island in it. */
    fun whole(base: Frame): Frame {
        val z = base.islands.values.map { it.z }
        val target = V3(base.target.x, 0.0, (z.min() + z.max()) / 2)
        val back = (base.eye - base.target).unit()
        fun frame(d: Double) = Frame(base.width, base.height, base.islands, target + back * d, target, base.spread, base.reach)
        return frame(least(5.0, 2000.0) { d ->
            frame(d).let { fr -> fr.framePoints().map(fr::project).all { it.ahead && it.x in 0.0..fr.width && it.y in fr.height * .1..fr.height * .97 } }
        })
    }

    /** The chart moved to where the ship lies. */
    fun near(base: Frame, ship: V3) = V3(base.target.x, 0.0, ship.z.coerceIn(base.reach))

    /** A place the chart may be moved to: no further than its last islands, and sideways only when it is enlarged. */
    fun within(base: Frame, wanted: V3, zoom: Double): V3 {
        val closer = (1 - 1 / zoom).coerceAtLeast(0.0)
        val z = base.islands.values.map { it.z }
        val side = (base.islands.values.maxOf { it.x } - base.target.x) * closer
        val north = base.reach.start + (z.min() - base.reach.start) * closer
        val south = base.reach.endInclusive + (z.max() - base.reach.endInclusive) * closer
        return V3(wanted.x.coerceIn(base.target.x - side, base.target.x + side), 0.0, wanted.z.coerceIn(minOf(north, south), maxOf(north, south)))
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

    const val MIN_ZOOM = .55
    const val MAX_ZOOM = 3.5

    fun browse(base: Frame, pivot: V3, zoom: Double): Frame {
        val offset = (base.eye - base.target) * (1.0 / zoom.coerceIn(MIN_ZOOM, MAX_ZOOM))
        return Frame(base.width, base.height, base.islands, pivot + offset, pivot, base.spread, base.reach)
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

    /** Where the ship moors: beside the island, on the side towards the middle of the chart, where it stays in view. */
    fun berth(fr: Frame, id: String): V3 {
        val p = fr.islands[id] ?: fr.islands.getValue("home")
        val side = if (id == "home" || p.x <= fr.target.x) 1.0 else -1.0
        return V3(p.x + side * (RR + BERTH), 0.0, p.z + 1.1)
    }

    /** From an island's beach to the middle of the ship. */
    const val BERTH = 3.6

    /** A timed passage along a shoreline-safe sequence of waypoints. */
    class Voyage(val from: V3, val to: V3, private val points: List<V3> = listOf(from, to), millis: Double? = null) {
        private val segments = points.zipWithNext { start, end -> hypot(end.x - start.x, end.z - start.z) }
        val length = segments.sum()
        val millis = millis ?: (1800 + length * 74).coerceIn(2250.0, 4600.0)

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

    /**
     * A new captain's first voyage. The ship comes in from the open sea, first seen from before its bow; the camera swings
     * round it, and from behind it Arwad grows ahead. At the berth the camera rises, the other islands come up out of the
     * water one after the other, and it settles on the chart.
     */
    class Arrival(berth: V3) {
        private val voyage = Voyage(berth + V3(58.0, 0.0, 4.0), berth, millis = SAIL + 900)
        private var chart: Frame? = null
        private var sea: Frame? = null

        /** The ship's place and heading. */
        fun ship(ms: Double) = voyage.at(ms + 900)
        /** How strong its wake is, 0 to 1. */
        fun wake(ms: Double) = ease((SAIL - ms) / 1600)
        fun leg(ms: Double) = when {
            ms < SAIL -> Leg.Sailing
            ms < SAIL + REST -> Leg.Docked
            ms < SAIL + REST + RISE + LOOK + SETTLE -> Leg.Rising
            else -> Leg.Done
        }
        private fun up(ms: Double) = (ms - SAIL - REST) / RISE

        /** How far an island is out of the water: nothing until Arwad is reached, a little too far on the way, then 1. */
        fun risen(place: Int, ms: Double): Double {
            val t = ((ms - SAIL - REST - 500 - place * 230) / 800).coerceIn(0.0, 1.0)
            return if (t == 1.0) 1.0 else 1 + 2.3 * (t - 1).pow(3) + 1.3 * (t - 1).pow(2)
        }

        fun view(overview: Frame, ms: Double): Frame {
            if (chart !== overview) { chart = overview; sea = whole(overview) }
            // Up to where the whole sea is seen, and after a moment down to the chart, which opens on Arwad.
            val all = sea!!
            val down = ease((ms - SAIL - REST - RISE - LOOK) / SETTLE)
            if (down > 0) return Frame(overview.width, overview.height, overview.islands, all.eye + (overview.eye - all.eye) * down,
                all.target + (overview.target - all.target) * down, overview.spread, overview.reach)
            val up = ease(up(ms))
            val offset = all.eye - all.target
            val far = sqrt(offset dot offset)
            // From before the bow, along the side, to behind the ship.
            val swing = ease((ms - 500) / (SAIL * .72))
            val near = mix(14.0, 21.0, swing) + 3.0 * sin(PI * swing)
            val distance = near * (far / near).pow(up)
            val turn = mix(mix(-.95, 1.12, swing), 0.0, ease(up(ms) / .8))
            val tilt = mix(mix(.10, .20, swing), PITCH, up)
            val here = ship(ms).first + V3(mix(0.0, -2.2, swing.pow(5)), mix(2.7, 3.4, swing), 0.0)
            val target = here + (all.target - here) * ((distance - near) / (far - near))
            val eye = target + V3(sin(turn) * cos(tilt), sin(tilt), cos(turn) * cos(tilt)) * distance
            return Frame(overview.width, overview.height, overview.islands, eye, target, overview.spread, overview.reach, mix(50.0, FOV, up))
        }

        /** Where the haze begins and where it hides everything, and how warm it is: 1 as in the opening, 0 as over the chart. */
        fun haze(ms: Double): Triple<Double, Double, Double> {
            val up = ease(up(ms))
            return Triple(mix(34.0, 230.0, up), mix(300.0, 760.0, up), 1 - ease(up(ms) / .6))
        }

        private companion object {
            const val SAIL = 9500.0
            const val REST = 1500.0
            const val RISE = 3800.0
            const val LOOK = 900.0
            const val SETTLE = 1700.0
            fun mix(a: Double, b: Double, t: Double) = a + (b - a) * t
            fun ease(t: Double) = t.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
        }
    }

    enum class Leg { Sailing, Docked, Rising, Done }

    // ---------- The whale (sea.ts: it surfaces now and then, and blows) ----------

    /** Where the whale swims: in the open water beside Science Island. */
    fun whaleAt(fr: Frame) = V3(30 * fr.spread, 0.0, fr.islands.getValue("science").z)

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
