package org.sindibad.android.ui.sea

import android.content.Context
import android.view.TextureView
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.sindibad.android.domain.isle.Quality

/**
 * The 3D sea, drawn natively with Filament from the shared GLB models
 * (Shared/Art/models/sea/, the ship from farm/dhow): the islands, the port, the ship
 * that sails between them, the whale that surfaces now and then, gulls, clouds over
 * islands still under fog, and the distance fog over the water. The water is a grid
 * coloured per vertex: shallow and foamy by the beaches, deep further out, fading into
 * the sky's haze far away (as Web/core/sea/sea.ts does in a shader).
 *
 * While the ship is docked the camera can pan and zoom. During a voyage it follows the ship.
 */
internal class SeaRenderer(
    context: Context,
    textureView: TextureView,
    /** Island id → model ("home" is the port), as in [SeaLayout.positions]. */
    private val models: Map<String, String>,
    /** Islands still under fog: clouds over them, and their colours dimmed. */
    private val fogged: Set<String>,
    quality: Quality,
    /** Where the ship is moored: "home" or an island's id. */
    shipAt: String,
    hero: String,
    /** Called on the main thread with the sea's layout each time the view (or the ship) changes. */
    private val onView: (SeaLayout.Frame) -> Unit,
    onError: (Throwable) -> Unit,
    private var topHudPx: Int = 0,
    private var bottomInsetPx: Int = 0,
) : FilamentStage(context, textureView, quality, SKY, onError) {

    private val isles = mutableMapOf<String, FilamentAsset>()
    private val ship: FilamentAsset
    private val passenger: FilamentAsset
    private val whale: FilamentAsset?
    private val gulls = mutableListOf<FilamentAsset>()
    private val clouds = mutableMapOf<String, List<FilamentAsset>>()
    private var water = 0

    private var base: SeaLayout.Frame? = null
    private var frame: SeaLayout.Frame? = null
    private var time = 0.0
    private var at = shipAt
    private var destination: String? = null
    private var passage: SeaPassage? = null
    private var shipPos = SeaLayout.V3(0.0, 0.0, 0.0)
    private var shipYaw = 0.0
    private var heading = 0.0
    /** Moored: 0 (bow to the right, +x) or π, from the way it last sailed. */
    private var facing = 0.0
    private var voyage: SeaLayout.Voyage? = null
    private var sailed = 0.0
    private var dockHold = 0.0
    private var arrive: (() -> Unit)? = null
    private var abort: (() -> Unit)? = null
    private var zoom = 1.0
    private var pivot: SeaLayout.V3? = null
    private val foam = mutableListOf<Int>()

    init {
        try {
            for ((id, model) in models) isles[id] = load("sea/$model")
            ship = load("farm/dhow")
            passenger = load("sea/passenger-$hero")
            whale = if (quality.idle) load("sea/whale") else null
            repeat(quality.gulls) { gulls += load("sea/gull") }
            for (id in fogged) clouds[id] = CLOUDS.map { load("sea/cloud") }
            for (id in fogged) isles[id]?.let(::dim)
            fog(SKY, 150.0, 420.0)
        } catch (t: Throwable) { destroy(); throw t }
        attach()
    }

    /** A misty silhouette for an island still under fog (the web's `SIL` colour). */
    private fun dim(asset: FilamentAsset) {
        val rm = engine.renderableManager
        for (e in asset.renderableEntities) {
            val ri = rm.getInstance(e)
            for (p in 0 until rm.getPrimitiveCount(ri)) rm.getMaterialInstanceAt(ri, p).setParameter("baseColorFactor", 0.42f, 0.55f, 0.66f, 1f)
        }
    }

    val sailing get() = arrive != null

    /**
     * Sail to an island, then call [then] after the dock is visible.
     * Ignored while already sailing.
     */
    fun sail(to: String, onAbort: () -> Unit, then: () -> Unit): Boolean {
        if (!alive) return false
        val fr = base ?: return false
        val pilot = passage ?: return false
        if (sailing) return false
        val berth = pilot.berth(fr, to)
        val route = pilot.voyage(shipPos, berth) ?: return false
        dockHold = 0.0
        voyage = SeaLayout.Voyage(shipPos, berth, route)
        sailed = 0.0
        destination = to
        arrive = then
        abort = onAbort
        reframe()
        return true
    }

    fun moveCamera(dx: Float, dy: Float, ratio: Float, x: Float, y: Float) {
        if (sailing || !alive) return
        val b = base ?: return
        val current = frame ?: return
        val centre = pivot ?: b.target
        val from = current.ground((x - dx).toDouble(), (y - dy).toDouble())
        zoom = (zoom * ratio).coerceIn(SeaLayout.MIN_ZOOM, SeaLayout.MAX_ZOOM)
        val to = SeaLayout.browse(b, centre, zoom).ground(x.toDouble(), y.toDouble())
        if (from != null && to != null) {
            val shifted = centre + (from - to)
            val stops = b.islands.values
            pivot = SeaLayout.V3(
                shifted.x.coerceIn(stops.minOf { it.x } - 8, stops.maxOf { it.x } + 8),
                0.0,
                shifted.z.coerceIn(stops.minOf { it.z } - 8, stops.maxOf { it.z } + 8),
            )
        }
        reframe()
    }

    fun zoomBy(ratio: Float) {
        val current = frame ?: return
        moveCamera(0f, 0f, ratio, (current.width / 2).toFloat(), (current.height / 2).toFloat())
    }

    private fun reframe(followShip: Boolean = sailing) {
        val b = base ?: return
        val overview = SeaLayout.browse(b, pivot ?: b.target, zoom)
        val active = voyage
        val fr = when {
            active != null -> SeaLayout.voyageView(b, overview, active, sailed, zoom)
            followShip -> SeaLayout.follow(b, shipPos, zoom)
            else -> overview
        }
        frame = fr
        lookAt(fr.eye.x, fr.eye.y, fr.eye.z, fr.target.x, fr.target.y, fr.target.z, SeaLayout.FOV)
        animate()
    }

    override fun presented() {
        frame?.let(onView)
        if (sailing && voyage == null && dockHold <= 0.0) {
            val then = arrive
            arrive = null
            abort = null
            then?.invoke()
        }
    }

    private fun moor() {
        val fr = base ?: return
        shipPos = passage?.berth(fr, at) ?: SeaLayout.berth(fr, at)
        // Side-on to the camera at its berth, still facing the way it sailed (sea.ts moor()).
        heading = facing
        shipYaw = heading
        dirty = true
    }

    // ---------- The water ----------

    /** A grid over the whole sea, coloured by the distance to the nearest beach. */
    private fun buildWater(fr: SeaLayout.Frame) {
        if (water != 0) destroyMesh(water)
        val centre = fr.target
        val half = 160.0
        val n = 160
        val xyz = FloatArray((n + 1) * (n + 1) * 3)
        val rgb = IntArray((n + 1) * (n + 1))
        val beaches = fr.islands.values.toList()
        for (j in 0..n) for (i in 0..n) {
            val x = centre.x - half + 2 * half * i / n
            val z = centre.z - half + 2 * half * j / n
            val v = j * (n + 1) + i
            xyz[v * 3] = x.toFloat(); xyz[v * 3 + 1] = 0f; xyz[v * 3 + 2] = z.toFloat()
            val d = beaches.minOf { hypot(x - it.x, z - it.z) } - SeaLayout.RR
            val c = mix(SHALLOW, DEEP, smooth(0.2, 6.5, d))
            rgb[v] = mix(c, SKY, smooth(70.0, 190.0, hypot(x - centre.x, z - centre.z)))
        }
        water = mesh(xyz, rgb, grid(n))
        foam.forEach(::destroyMesh)
        foam.clear()
        // Colour separate narrow strips so the shoreline stays sharp even when the water grid is distant.
        val bands = listOf(-.22 to 0x7DE1E5, .03 to 0xF5FFFC, .40 to 0xF5FFFC, .72 to 0x79DDE3)
        for (beach in beaches) {
            val segments = 64
            val ring = FloatArray(segments * bands.size * 3)
            val colors = IntArray(segments * bands.size)
            val triangles = ArrayList<Int>()
            for ((j, band) in bands.withIndex()) for (i in 0 until segments) {
                val angle = i * (2 * Math.PI / segments)
                val ripple = .10 * sin(7 * angle + beach.x) + .06 * cos(13 * angle)
                val radius = SeaLayout.RR + band.first + ripple
                val k = j * segments + i
                ring[k * 3] = (beach.x + radius * cos(angle)).toFloat()
                ring[k * 3 + 1] = .025f
                ring[k * 3 + 2] = (beach.z + radius * sin(angle)).toFloat()
                colors[k] = band.second
                if (j < bands.lastIndex) {
                    val next = j * segments + (i + 1) % segments
                    triangles += listOf(k, next, k + segments, next, next + segments, k + segments)
                }
            }
            foam += mesh(ring, colors, triangles.toIntArray())
        }
    }

    // ---------- Layout ----------

    fun setHudClearance(top: Int, bottom: Int) {
        if (topHudPx == top && bottomInsetPx == bottom) return
        topHudPx = top
        bottomInsetPx = bottom
        base?.let { layout(it.width.toInt(), it.height.toInt()) }
    }

    override fun layout(width: Int, height: Int) {
        // Keep the islands below the HUD without cropping the sky or water behind it.
        val fr = SeaLayout.fit(width.toDouble(), height.toDouble(),
            topHudPx.toDouble().coerceAtMost(height * .44), bottomInsetPx.toDouble().coerceAtMost(height * .18),
            includeFarm = "farm" in models)
        val oldBase = base
        base = fr
        frame = fr
        val pilot = SeaPassage(fr.islands.values)
        passage = pilot
        for ((id, asset) in isles) {
            val p = fr.islands.getValue(id)
            place(asset.root, p.x, 0.0, p.z, SeaLayout.BIG)
        }
        for ((id, list) in clouds) {
            val p = fr.islands.getValue(id)
            list.forEachIndexed { i, c ->
                val (x, y, z, s) = CLOUDS[i]
                place(c.root, p.x + x * SeaLayout.BIG, y * SeaLayout.BIG, p.z + z * SeaLayout.BIG, s * SeaLayout.BIG)
            }
        }
        buildWater(fr)
        val goingTo = destination
        if (goingTo == null) {
            moor()
            reframe(followShip = sailing)
        }
        if (goingTo != null) {
            val projected = shipPos.copy(x = shipPos.x * fr.spread / (oldBase?.spread ?: fr.spread))
            val start = if (pilot.isClear(projected, projected)) projected else pilot.berth(fr, at)
            val end = pilot.berth(fr, goingTo)
            val route = pilot.voyage(start, end)
            if (route != null) {
                shipPos = start
                voyage = SeaLayout.Voyage(start, end, route)
                sailed = 0.0
                reframe()
            } else {
                voyage = null
                destination = null
                arrive = null
                moor()
                reframe()
                val cancelled = abort
                abort = null
                cancelled?.invoke()
            }
        }
        animate()
    }

    override fun step(dt: Double) {
        time += dt
        voyage?.let { v ->
            sailed += dt * 1000
            val (p, h) = v.at(sailed)
            shipPos = p; heading = h
            if (v.done(sailed)) {
                voyage = null
                destination?.let { at = it }
                destination = null
                facing = if (v.tangent(1.0).x >= 0) 0.0 else Math.PI
                moor()
                dockHold = .38
                reframe(followShip = true)
            } else reframe()
        }
        if (voyage == null && dockHold > 0.0) {
            dockHold = (dockHold - dt).coerceAtLeast(0.0)
            dirty = true
        }
        if (quality.idle && voyage == null) animate()
    }

    /** The ship rocks and turns to its heading; the gulls circle; the whale surfaces. */
    private fun animate() {
        val fr = frame ?: return
        val idle = quality.idle
        var turn = heading - shipYaw
        turn = atan2(sin(turn), cos(turn))
        shipYaw += if (idle) turn * 0.2 else turn
        // three.js rotation.y = heading means the dhow's length (+x) points along it: yaw = heading.
        val lively = idle || sailing
        val rise = if (lively) .08 * sin(time * 2.1) - .05 else -.05
        val roll = if (lively) .06 * sin(time * 1.6) else 0.0
        val scale = .78
        place(ship.root, shipPos.x, rise, shipPos.z, scale, yaw = shipYaw, roll = roll)
        val deckX = -1.65
        val deckY = 1.06
        val x = scale * (deckX * cos(roll) - deckY * sin(roll))
        val deck = shipPos + SeaLayout.V3(x * cos(shipYaw),
            rise + scale * (deckX * sin(roll) + deckY * cos(roll)), -x * sin(shipYaw))
        val watch = if (lively) .16 * sin(time * 1.25) else 0.0
        place(passenger.root, deck.x, deck.y, deck.z, scale = 1.21,
            yaw = shipYaw + Math.PI * .37 + watch, roll = roll)
        gulls.forEachIndexed { i, g ->
            val (point, yaw) = SeaLayout.gull(fr, time, i)
            place(g.root, point.x, point.y, point.z, 1.0, yaw = yaw)
        }
        whale?.let { w ->
            val now = SeaLayout.whale(fr, time)
            if (now == null) place(w.root, 0.0, -30.0, 0.0, 0.001)
            else place(w.root, now.first.x, now.first.y, now.first.z, 1.0, yaw = 0.0, roll = now.second)
        }
        dirty = true
    }

    private companion object {
        const val SKY = 0xA6DCEF
        const val DEEP = 0x2794C6
        const val SHALLOW = 0x6FE0E6
        /** Clouds over an island under fog: x, y, z and size, in island units (the web's CLOUDS). */
        val CLOUDS = listOf(
            doubleArrayOf(-2.4, 0.9, 1.3, 1.0), doubleArrayOf(2.3, 0.8, 1.0, 1.05), doubleArrayOf(0.1, 1.0, 2.6, 0.95),
            doubleArrayOf(-1.8, 1.3, -1.7, 0.95), doubleArrayOf(2.0, 1.2, -1.6, 0.9), doubleArrayOf(0.5, 2.6, 0.6, 0.7),
        )
        /** Triangles over an (n + 1)² grid of vertices. */
        fun grid(n: Int) = IntArray(n * n * 6).also { idx ->
            var k = 0
            for (j in 0 until n) for (i in 0 until n) {
                val a = j * (n + 1) + i; val b = a + 1; val c = a + n + 1; val d = c + 1
                for (v in intArrayOf(a, c, b, b, c, d)) idx[k++] = v
            }
        }
    }
}
