package org.sindibad.android.domain.isle

import java.util.PriorityQueue
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import org.sindibad.android.content.Places

// The walkable 3D island as plain Kotlin (no Android, no Filament), so it is unit-tested:
// the path graph and walking routes, the camera rig and its clamps, projection to the
// screen and back, and which landmark the hero stands at. ui/isle/ draws it.
//
// Mirrors the web game's island stage (Web/core/farm/scene.ts: the rig, drag, pinch,
// flick glide, clamps; Web/core/isle/island.ts: places, the helper's walk, focus).

/** A point in the island's world, in metres; y is up. */
data class P3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: P3) = P3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: P3) = P3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Double) = P3(x * k, y * k, z * k)
    infix fun dot(o: P3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: P3) = P3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun unit() = sqrt(this dot this).let { P3(x / it, y / it, z / it) }
    /** Distance on the ground (x, z only). */
    fun flat(o: P3) = hypot(x - o.x, z - o.z)
}

/**
 * The walkable network: the island's paths as a graph. Lines that meet at a shared point
 * are joined there; a line ending on (or crossing) another is joined where they touch; and
 * pieces still apart (the farm's path by the fields) are joined by their nearest points,
 * so every place can be reached.
 */
class PathGraph(lines: List<List<P3>>) {
    val nodes: List<P3>
    private val adj: List<MutableList<Int>>
    private val segments: List<Pair<Int, Int>>

    /** Where a point is nearest to the network: on the edge a–b, at fraction t. */
    data class Snap(val a: Int, val b: Int, val t: Double, val point: P3, val distance: Double)

    init {
        // 1. Segments, split where another line ends on them or crosses them.
        val segs = lines.flatMap { line -> line.zipWithNext() }.filter { (a, b) -> a.flat(b) > 1e-9 }
        val cuts = segs.map { mutableListOf(0.0, 1.0) }
        for ((i, s) in segs.withIndex()) for ((j, o) in segs.withIndex()) {
            if (i == j) continue
            for (end in listOf(o.first, o.second)) {
                val t = along(s.first, s.second, end)
                if (t in 0.02..0.98 && lerp(s.first, s.second, t).flat(end) < TOUCH) cuts[i] += t
            }
            cross(s.first, s.second, o.first, o.second)?.let { t -> if (t in 0.02..0.98) cuts[i] += t }
        }
        // 2. Nodes: points within JOIN of each other are one node.
        val pts = mutableListOf<P3>()
        fun node(p: P3): Int {
            val i = pts.indexOfFirst { it.flat(p) < JOIN }
            if (i >= 0) return i
            pts += p; return pts.size - 1
        }
        val edges = mutableSetOf<Pair<Int, Int>>()
        for ((i, s) in segs.withIndex()) {
            val ids = cuts[i].distinct().sorted().map { node(lerp(s.first, s.second, it)) }
            for ((a, b) in ids.zipWithNext()) if (a != b) edges += minOf(a, b) to maxOf(a, b)
        }
        // 3. Join pieces still apart by their nearest nodes.
        while (true) {
            val comp = components(pts.size, edges)
            if (comp.distinct().size <= 1) break
            var best: Pair<Int, Int>? = null; var bestD = Double.MAX_VALUE
            for (a in pts.indices) if (comp[a] == comp[0]) for (b in pts.indices) if (comp[b] != comp[0]) {
                val d = pts[a].flat(pts[b]); if (d < bestD) { bestD = d; best = a to b }
            }
            edges += best!!
        }
        nodes = pts
        segments = edges.toList()
        adj = List(pts.size) { mutableListOf() }
        for ((a, b) in edges) { adj[a] += b; adj[b] += a }
    }

    val edgeCount get() = adj.sumOf { it.size } / 2
    val connected get() = components(nodes.size, adj.flatMapIndexed { a, l -> l.map { a to it } }.toSet()).distinct().size == 1

    /** The nearest point of the network to (x, z). */
    fun snap(x: Double, z: Double): Snap {
        var bestA = 0
        var bestB = 0
        var bestT = 0.0
        var bestDistance = Double.POSITIVE_INFINITY
        for ((a, b) in segments) {
            val from = nodes[a]
            val to = nodes[b]
            val dx = to.x - from.x
            val dz = to.z - from.z
            val t = (((x - from.x) * dx + (z - from.z) * dz) / (dx * dx + dz * dz)).coerceIn(0.0, 1.0)
            val offX = from.x + dx * t - x
            val offZ = from.z + dz * t - z
            val distance = offX * offX + offZ * offZ
            if (distance < bestDistance) {
                bestA = a
                bestB = b
                bestT = t
                bestDistance = distance
            }
        }
        if (bestA == bestB) return Snap(0, 0, 0.0, nodes[0], hypot(nodes[0].x - x, nodes[0].z - z))
        return Snap(bestA, bestB, bestT, lerp(nodes[bestA], nodes[bestB], bestT), sqrt(bestDistance))
    }

    /** The shortest way along the network from one point to another (both snapped onto it first). */
    fun route(from: P3, to: P3): List<P3> {
        val s = snap(from.x, from.z); val g = snap(to.x, to.z)
        val out = mutableListOf(from, s.point)
        val sameEdge = (s.a == g.a && s.b == g.b) || s.a == s.b
        if (!sameEdge) {
            // Dijkstra from the snapped start (joined to its edge's two ends) to the goal's edge.
            val dist = DoubleArray(nodes.size) { Double.MAX_VALUE }
            val prev = IntArray(nodes.size) { -1 }
            val queue = PriorityQueue<Pair<Double, Int>>(compareBy { it.first })
            for (n in listOf(s.a, s.b)) { val d = s.point.flat(nodes[n]); if (d < dist[n]) { dist[n] = d; queue += d to n } }
            while (queue.isNotEmpty()) {
                val (d, n) = queue.poll()
                if (d > dist[n]) continue
                for (m in adj[n]) {
                    val nd = d + nodes[n].flat(nodes[m])
                    if (nd < dist[m]) { dist[m] = nd; prev[m] = n; queue += nd to m }
                }
            }
            val end = listOf(g.a, g.b).minBy { dist[it] + nodes[it].flat(g.point) }
            val chain = generateSequence(end) { prev[it].takeIf { p -> p >= 0 } }.toList().asReversed()
            out += chain.map { nodes[it] }
        }
        out += g.point
        return out.fold(mutableListOf()) { acc, p -> if (acc.isEmpty() || acc.last().flat(p) > 1e-6) acc += p; acc }
    }

    companion object {
        const val JOIN = 1e-3
        const val TOUCH = 0.3
        fun lerp(a: P3, b: P3, t: Double) = a + (b - a) * t
        /** How far along a→b the point p projects (on the ground). */
        fun along(a: P3, b: P3, p: P3): Double {
            val dx = b.x - a.x; val dz = b.z - a.z
            val l2 = dx * dx + dz * dz
            return if (l2 < 1e-12) 0.0 else ((p.x - a.x) * dx + (p.z - a.z) * dz) / l2
        }
        /** Where a→b crosses c→d, as a fraction of a→b, or null. */
        fun cross(a: P3, b: P3, c: P3, d: P3): Double? {
            val rx = b.x - a.x; val rz = b.z - a.z; val sx = d.x - c.x; val sz = d.z - c.z
            val den = rx * sz - rz * sx
            if (kotlin.math.abs(den) < 1e-12) return null
            val t = ((c.x - a.x) * sz - (c.z - a.z) * sx) / den
            val u = ((c.x - a.x) * rz - (c.z - a.z) * rx) / den
            return if (t in 0.0..1.0 && u in 0.0..1.0) t else null
        }
        private fun components(n: Int, edges: Set<Pair<Int, Int>>): IntArray {
            val parent = IntArray(n) { it }
            fun find(i: Int): Int { var k = i; while (parent[k] != k) k = parent[k]; return k }
            for ((a, b) in edges) parent[find(a)] = find(b)
            return IntArray(n) { find(it) }
        }
        fun of(isle: Places.Isle) = PathGraph(isle.paths.map { line -> line.map { P3(it[0], it[1], it[2]) } })
    }
}

/** A route being walked: a polyline and how far along it the hero is. */
class Walk(val points: List<P3>) {
    private val lengths = points.zipWithNext { a, b -> a.flat(b) }
    val length = lengths.sum()
    fun at(s: Double): P3 {
        var left = s.coerceIn(0.0, length)
        for ((i, l) in lengths.withIndex()) {
            if (left <= l || i == lengths.lastIndex) return if (l < 1e-9) points[i + 1] else PathGraph.lerp(points[i], points[i + 1], (left / l).coerceIn(0.0, 1.0))
            left -= l
        }
        return points.last()
    }
    /** The way the hero faces at s: radians about y, 0 = +z (three.js's atan2(dx, dz)). */
    fun heading(s: Double): Double {
        var left = s.coerceIn(0.0, length)
        for ((i, l) in lengths.withIndex()) {
            if ((left <= l || i == lengths.lastIndex) && l > 1e-9) return atan2(points[i + 1].x - points[i].x, points[i + 1].z - points[i].z)
            left -= l
        }
        return 0.0
    }
}

/** A point on screen, in pixels from the top left; `ahead` is false behind the camera. */
data class Px(val x: Double, val y: Double, val ahead: Boolean = true)

/** The camera for one screen: projects the world to pixels and taps back to the ground. */
class Lens(val eye: P3, val target: P3, val fovDeg: Double, val width: Double, val height: Double) {
    private val f = (target - eye).unit()
    private val r = (f cross P3(0.0, 1.0, 0.0)).unit()
    private val u = r cross f
    private val t = tan(Math.toRadians(fovDeg / 2))
    private val aspect = width / height

    fun project(p: P3): Px {
        val d = p - eye
        val z = d dot f
        if (z <= 0.01) return Px(0.0, 0.0, ahead = false)
        val nx = (d dot r) / (z * t * aspect)
        val ny = (d dot u) / (z * t)
        return Px((nx + 1) / 2 * width, (1 - ny) / 2 * height)
    }
    /** On screen (with a margin, as the web's `project().on`). */
    fun onScreen(p: Px) = p.ahead && p.x in -0.075 * width..1.075 * width && p.y in -0.075 * height..1.075 * height

    /** Where the ray through pixel (x, y) meets the level plane at height [level], or null. */
    fun ground(x: Double, y: Double, level: Double = 0.0): P3? {
        val ray = f + r * ((2 * x / width - 1) * t * aspect) + u * ((1 - 2 * y / height) * t)
        if (ray.y > -1e-6) return null
        return eye + ray * ((level - eye.y) / ray.y)
    }
}

/**
 * The camera rig: a target on the ground looked at from above at a fixed yaw and pitch
 * (scene.ts `rig`). Drag pans, pinch zooms between [min] and [max], a flick glides, and the
 * target stays inside the island's bounds. Walking uses a gentle follow in both motion modes.
 */
class Rig(spec: Places.CameraSpec, portrait: Boolean) {
    val yaw = spec.yaw
    val pitch = (spec.pitch - .13).coerceAtLeast(.42)
    val min = spec.min
    val max = spec.max
    private val bounds = spec.bounds
    var target = P3(spec.start[0], 0.0, spec.start[1]); private set
    var goal = target; private set
    var dist = if (portrait) spec.dist[0] else spec.dist[1]; private set
    var goalDist = dist; private set
    private var following = false
    private var velX = 0.0
    private var velZ = 0.0
    var held = false
        private set

    fun eye() = P3(
        target.x + sin(yaw) * cos(pitch) * dist,
        target.y + sin(pitch) * dist,
        target.z + cos(yaw) * cos(pitch) * dist,
    )

    fun clamp(p: P3) = P3(p.x.coerceIn(-bounds.x, bounds.x), p.y, p.z.coerceIn(bounds.zMin, bounds.zMax))

    fun beginDrag() {
        held = true
        following = false
        stop()
        goal = target
        goalDist = dist
    }

    /** Gesture samples update the destination. Display frames ease toward it. */
    fun pan(dx: Double, dz: Double, dt: Double = 1.0 / 60) {
        following = false
        val next = clamp(P3(goal.x + dx, goal.y, goal.z + dz))
        val rate = 1.0 / dt.coerceIn(.008, .06)
        val blend = 1 - exp(-dt.coerceIn(.008, .06) * 22)
        velX += ((next.x - goal.x) * rate - velX) * blend
        velZ += ((next.z - goal.z) * rate - velZ) * blend
        goal = next
    }

    fun endDrag(releaseAge: Double) {
        held = false
        if (releaseAge > .08) stop()
    }

    /** Pinch: fingers apart by [ratio] (new / old) zoom in. */
    fun pinch(ratio: Double) {
        if (ratio > 0) goalDist = (goalDist / ratio).coerceIn(min, max)
    }
    /** Look at a point (and zoom), easing there. */
    fun focus(x: Double, z: Double, d: Double? = null) {
        following = false
        goal = clamp(P3(x, 0.0, z))
        if (d != null) goalDist = d.coerceIn(min, max)
        velX = 0.0; velZ = 0.0
    }
    fun track(hero: P3) {
        following = true
        goal = clamp(hero + P3(0.0, 1.1, 0.0))
        stop()
    }

    fun stop() { velX = 0.0; velZ = 0.0 }

    /** One frame: glide, clamp, ease. True while it still moves. */
    fun step(dt: Double, calm: Boolean): Boolean {
        if (!held && (velX * velX + velZ * velZ) > .01) {
            if (calm) stop() else {
                val decay = exp(-dt * 11)
                val travel = (1 - decay) / 11
                goal = clamp(P3(goal.x + velX * travel, goal.y, goal.z + velZ * travel))
                velX *= decay
                velZ *= decay
            }
        }
        val before = target to dist
        if (calm && !following) { target = goal; dist = goalDist } else {
            val panEase = 1 - exp(-dt * if (following) 5.0 else if (held) 31.0 else 19.0)
            target = target + (goal - target) * panEase
            dist += (goalDist - dist) * (if (calm) 1.0 else 1 - exp(-dt * if (held) 25 else 16))
            if (target.flat(goal) < 1e-4 && kotlin.math.abs(target.y - goal.y) < 1e-4) target = goal
            if (kotlin.math.abs(goalDist - dist) < 1e-4) dist = goalDist
        }
        val moved = before.first.flat(target) > 1e-4 || kotlin.math.abs(before.first.y - target.y) > 1e-4 || kotlin.math.abs(before.second - dist) > 1e-4
        return moved || (!held && velX * velX + velZ * velZ > .01)
    }
}

/**
 * One island in play: the hero walking the paths, the helper following, the camera
 * following the hero, and which landmark the hero reached. Calls come from the main
 * thread only (Compose gestures and the Choreographer frame loop).
 */
class IsleWorld(val isle: Places.Isle, val calm: Boolean, width: Double = 1080.0, height: Double = 1920.0) {
    val graph = PathGraph.of(isle)
    var width = width; private set
    var height = height; private set
    var rig = Rig(isle.camera, width < height); private set
    var hero: P3 = start(); private set
    var heading = 0.0; private set
    var helper: P3 = hero + P3(1.6, 0.0, 1.2); private set
    private var walk: Walk? = null
    private var walked = 0.0
    private val approachPoints = isle.places.associate { it.id to graph.snap(it.x, it.z).point }
    /** The place the hero is walking to, if any. */
    var destination: String? = null; private set
    val walking get() = walk != null

    /** The hero starts on the path nearest the camera's start (where the web's helper waits). */
    private fun start(): P3 {
        val s = isle.camera.start
        return graph.snap(s[0], s[1] + 4).point
    }

    fun resize(w: Double, h: Double) {
        if (w <= 0 || h <= 0) return
        val turned = (w < h) != (width < height)
        width = w; height = h
        if (turned) rig = Rig(isle.camera, w < h).also { it.focus(hero.x, hero.z); it.step(1.0, true) }
    }
    fun fov() = if (width < height) isle.camera.fov[0] else isle.camera.fov[1]
    fun lens() = Lens(rig.eye(), rig.target, fov(), width, height)

    /** Where the hero stands to visit a place: the path point nearest it. */
    fun approach(place: Places.Place) = approachPoints.getValue(place.id)

    fun nearestInteraction(): Places.Place? = isle.places.filter { canInteract(it) }
        .minByOrNull { hypot(it.x - hero.x, it.z - hero.z) }

    fun canInteract(place: Places.Place): Boolean =
        hypot(hero.x - place.x, hero.z - place.z) <= place.r + 2.0 || hero.flat(approach(place)) <= ARRIVE + 1.5

    fun cancelRoute() {
        walk = null
        destination = null
    }

    /** The landmark at a ground point: within its reach, or at its approach point; nearest first. */
    fun placeAt(x: Double, z: Double): Places.Place? = isle.places
        .filter { p -> hypot(p.x - x, p.z - z) <= p.r || approach(p).flat(P3(x, 0.0, z)) <= ARRIVE }
        .minByOrNull { hypot(it.x - x, it.z - z) }

    /** The landmark nearest a ground point, however far. */
    fun nearest(x: Double, z: Double): Places.Place = isle.places.minBy { hypot(it.x - x, it.z - z) }

    /** Walk to a place and report arrival when the route finishes. */
    fun walkTo(id: String): String? {
        val place = isle.place(id) ?: return null
        destination = id
        return go(approach(place))
    }

    /** A tap at pixel (x, y): a landmark → walk there; the ground → walk to the nearest path point. */
    fun tap(x: Double, y: Double): String? {
        val lens = lens()
        placeHit(lens, x, y)?.let { return walkTo(it.id) }
        // The terraces stand at different heights: settle the hit on its own terrace.
        var hit = lens.ground(x, y, 0.0) ?: return null
        repeat(3) { hit = lens.ground(x, y, isle.levelAt(hit.z)) ?: hit }
        destination = null
        return go(graph.snap(hit.x, hit.z).point)
    }

    /** The landmark drawn under a pixel: its footprint, or its body up to its height. */
    fun placeHit(lens: Lens, x: Double, y: Double): Places.Place? = isle.places.filter { p ->
        val foot = lens.project(P3(p.x, p.y, p.z)); val top = lens.project(P3(p.x, p.y + p.height, p.z))
        val edge = lens.project(P3(p.x + p.r * cos(rig.yaw), p.y, p.z - p.r * sin(rig.yaw)))
        val half = hypot(edge.x - foot.x, edge.y - foot.y)
        foot.ahead && x in foot.x - half..foot.x + half && y in top.y - half * 0.3..foot.y + half * 0.5
    }.minByOrNull { p -> lens.project(P3(p.x, p.y, p.z)).let { hypot(it.x - x, it.y - y) } }

    private fun go(to: P3): String? {
        val route = graph.route(hero, to)
        if (route.size < 2) {
            hero = route.last()
            if (route.size >= 2) heading = Walk(route).heading(Double.MAX_VALUE)
            walk = null
            rig.track(hero)
            lastMoved = true
            helper = hero + P3(1.6, 0.0, 1.2)
            return arrive()
        }
        walk = Walk(route); walked = 0.0
        rig.track(hero)
        return null
    }

    private fun arrive(): String? {
        val id = destination ?: placeAt(hero.x, hero.z)?.id
        destination = null
        return id
    }

    /** The joystick: x to the right of the screen, y down it, each up to 1. The hero keeps near the paths. */
    var stick: Pair<Double, Double> = 0.0 to 0.0
    private var speedX = 0.0
    private var speedZ = 0.0

    /** Walks by the joystick; true while the hero moves. */
    private fun steer(dt: Double): Boolean {
        val (x, y) = stick
        val held = x != 0.0 || y != 0.0
        if (held) cancelRoute()
        else if (walk != null) { speedX = 0.0; speedZ = 0.0; return false }
        // Up the screen is away from the camera, whichever way it looks at the island.
        val toX = (cos(rig.yaw) * x + sin(rig.yaw) * y) * SPEED
        val toZ = (-sin(rig.yaw) * x + cos(rig.yaw) * y) * SPEED
        val ease = 1 - exp(-dt * if (held) 9 else 15)
        speedX += (toX - speedX) * ease
        speedZ += (toZ - speedZ) * ease
        if (hypot(speedX, speedZ) < .05) return false
        val wanted = P3(hero.x + speedX * dt, 0.0, hero.z + speedZ * dt)
        val path = graph.snap(wanted.x, wanted.z)
        val near = if (path.distance <= ROOM) wanted else path.point + (wanted - path.point.copy(y = 0.0)) * (ROOM / path.distance)
        val step = hero.flat(near)
        if (step < 1e-4) return false
        // Where two paths meet, the nearer one changes: no faster than a walk there either.
        val to = (hero + (near - hero) * (SPEED * 1.1 * dt / step).coerceAtMost(1.0)).copy(y = path.point.y)
        heading = atan2(to.x - hero.x, to.z - hero.z)
        hero = to
        return true
    }

    fun pan(dx: Double, dz: Double, dt: Double = 1.0 / 60) {
        if (!walking) rig.pan(dx, dz, dt)
    }
    fun pinch(ratio: Double) { rig.pinch(ratio) }

    /**
     * One frame of [dt] seconds. Returns the place the hero just reached, if any.
     * [moved] tells the caller whether anything changed (so a still, calm island is not redrawn).
     */
    fun step(dt: Double): String? {
        var reached: String? = null
        val lastHero = hero
        val usedRoute = walk != null
        walk?.let { w ->
            walked += dt * SPEED
            hero = w.at(walked)
            heading = w.heading(walked)
            if (walked >= w.length) { walk = null; reached = arrive() }
        }
        val movedHero = steer(dt) || usedRoute
        if (movedHero) rig.track(hero)
        val distance = lastHero.flat(hero)
        inStride = distance > 1e-4
        stride += distance * 1.45
        // The helper trots after the hero (island.ts stepHelper: straight, a little slower).
        val goal = hero + P3(1.6, 0.0, 1.2)
        val d = helper.flat(goal)
        helper = if (d < 1e-4) helper else if (calm || d < 0.05) goal.copy(y = groundY(goal)) else {
            val k = minOf(d, dt * HELPER_SPEED) / d
            P3(helper.x + (goal.x - helper.x) * k, 0.0, helper.z + (goal.z - helper.z) * k).let { it.copy(y = groundY(it)) }
        }
        lastMoved = rig.step(dt, calm) || movedHero || d > 0.05 || reached != null
        return reached
    }
    var lastMoved = true; private set
    var stride = 0.0; private set
    var inStride = false; private set

    /** The ground's height under a point: the path's where it climbs, else the terrace's. */
    fun groundY(p: P3): Double {
        val s = graph.snap(p.x, p.z)
        return if (s.distance < 1.6) maxOf(s.point.y, isle.levelAt(p.z)) else isle.levelAt(p.z)
    }

    companion object {
        /** Walking speed, metres a second (the web's helpers walk at 6–7). */
        const val SPEED = 6.0
        const val HELPER_SPEED = 6.5
        /** How far from a path the joystick can take the hero. */
        const val ROOM = 1.5
        /** The hero this close to a place's approach point is at it. */
        const val ARRIVE = 1.5
    }
}
