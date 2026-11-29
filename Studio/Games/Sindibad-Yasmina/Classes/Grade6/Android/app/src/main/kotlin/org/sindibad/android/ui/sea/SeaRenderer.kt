package org.sindibad.android.ui.sea

import android.content.Context
import android.view.TextureView
import com.google.android.filament.gltfio.FilamentAsset
import org.sindibad.android.domain.isle.Quality
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The 3D sea, drawn natively with Filament from the shared GLB models
 * (Shared/Art/models/sea/, the ship from farm/dhow): the islands, the port, the ship
 * that sails between them, the whale that surfaces now and then, gulls, clouds over
 * islands still under fog, and the distance fog over the water. The water is a grid
 * coloured per vertex: shallow and foamy by the beaches, deep further out, fading into
 * the sky's haze far away (as Web/core/sea/sea.ts does in a shader).
 *
 * A drag turns the view a little, and it eases back (sea.ts; not in calm mode).
 */
internal class SeaRenderer(
    context: Context,
    textureView: TextureView,
    /** Island id → model ("home" is the port), as in [SeaLayout.positions]. */
    private val models: Map<String, String>,
    /** Islands still under fog: clouds over them, and their colours dimmed. */
    private val fogged: Set<String>,
    /** Calm mode: no bobbing, no whale or gulls, no swoops; the ship moves at once. */
    private val calm: Boolean,
    quality: Quality,
    /** Where the ship is moored: "home" or an island's id. */
    shipAt: String,
    /** Called on the main thread with the sea's layout each time the view (or the ship) changes. */
    private val onView: (SeaLayout.Frame, SeaLayout.V3) -> Unit,
    onError: (Throwable) -> Unit,
) : FilamentStage(context, textureView, quality, SKY, onError) {

    private val isles = mutableMapOf<String, FilamentAsset>()
    private val ship: FilamentAsset
    private val whale: FilamentAsset?
    private val gulls = mutableListOf<FilamentAsset>()
    private val clouds = mutableMapOf<String, List<FilamentAsset>>()
    private var water = 0

    private var base: SeaLayout.Frame? = null
    private var frame: SeaLayout.Frame? = null
    private var time = 0.0
    private var at = shipAt
    private var shipPos = SeaLayout.V3(0.0, 0.0, 0.0)
    private var shipYaw = 0.0
    private var heading = 0.0
    /** Moored: 0 (bow to the right, +x) or π, from the way it last sailed. */
    private var facing = 0.0
    private var voyage: SeaLayout.Voyage? = null
    private var sailed = 0.0
    private var arrive: (() -> Unit)? = null
    private var dyaw = 0.0
    private var dpitch = 0.0
    private var held = false

    init {
        try {
            for ((id, model) in models) isles[id] = load("sea/$model")
            ship = load("farm/dhow")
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

    val sailing get() = voyage != null

    /**
     * Sail to an island, then call [then] (on the main thread). Calm: the ship is there at once.
     * Ignored while already sailing.
     */
    fun sail(to: String, then: () -> Unit) {
        if (!alive) { then(); return }
        val fr = frame ?: run { then(); return }
        if (voyage != null) return
        if (to == at || calm) { at = to; moor(); publish(); then(); return }
        voyage = SeaLayout.Voyage(SeaLayout.berth(fr, at), SeaLayout.berth(fr, to))
        sailed = 0.0
        at = to
        arrive = then
        dirty = true
    }

    /** A drag by (dx, dy) pixels turns the view a little (not in calm mode). */
    fun nudge(dx: Float, dy: Float) {
        if (calm || !alive) return
        held = true
        dyaw = (dyaw - dx * 0.004).coerceIn(-SeaLayout.NUDGE_YAW, SeaLayout.NUDGE_YAW)
        dpitch = (dpitch + dy * 0.003).coerceIn(SeaLayout.NUDGE_DOWN, SeaLayout.NUDGE_UP)
        reframe()
    }
    fun letGo() { held = false }

    private fun reframe() {
        val b = base ?: return
        val fr = SeaLayout.orbit(b, dyaw, dpitch)
        frame = fr
        lookAt(fr.eye.x, fr.eye.y, fr.eye.z, fr.target.x, fr.target.y, fr.target.z, SeaLayout.FOV)
        publish()
    }

    private fun publish() { frame?.let { onView(it, shipPos) } }

    private fun moor() {
        val fr = frame ?: return
        shipPos = SeaLayout.berth(fr, at)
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
            var c = mix(SHALLOW, DEEP, smooth(0.2, 6.5, d))
            // the foam line at the beach, and a softer ring rolling in further out
            val foam = (1 - smooth(0.0, 1.4, d)) + 0.35 * (1 - smooth(0.0, 0.9, kotlin.math.abs(d - 2.6)))
            c = mix(c, 0xFFFFFF, foam.coerceIn(0.0, 1.0) * 0.85)
            rgb[v] = mix(c, SKY, smooth(70.0, 190.0, hypot(x - centre.x, z - centre.z)))
        }
        water = mesh(xyz, rgb, grid(n))
    }

    // ---------- Layout ----------

    override fun layout(width: Int, height: Int) {
        val fr = SeaLayout.fit(width.toDouble(), height.toDouble())
        base = fr
        frame = fr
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
        moor()
        reframe()
        // A new screen size mid-voyage: the ship is there.
        if (voyage != null) { voyage = null; arrive?.also { arrive = null }?.invoke() }
        animate()
    }

    override fun step(dt: Double) {
        time += dt
        // the camera eases back after a drag
        if (!held && (kotlin.math.abs(dyaw) > 1e-4 || kotlin.math.abs(dpitch) > 1e-4)) {
            val k = exp(-dt * 3)
            dyaw *= k; dpitch *= k
            if (kotlin.math.abs(dyaw) < 1e-4) dyaw = 0.0
            if (kotlin.math.abs(dpitch) < 1e-4) dpitch = 0.0
            reframe()
        }
        voyage?.let { v ->
            sailed += dt * 1000
            val (p, h) = v.at(sailed)
            shipPos = p; heading = h
            if (v.done(sailed)) {
                voyage = null
                facing = if (v.tangent(1.0).x >= 0) 0.0 else Math.PI
                moor()
                val then = arrive; arrive = null
                publish()
                then?.invoke()
            } else publish()
            dirty = true
        }
        if (quality.idle || voyage != null) animate()
    }

    /** The ship rocks and turns to its heading; the gulls circle; the whale surfaces. */
    private fun animate() {
        val fr = frame ?: return
        val idle = quality.idle
        var turn = heading - shipYaw
        turn = atan2(sin(turn), cos(turn))
        shipYaw += if (idle) turn * 0.2 else turn
        // three.js rotation.y = heading means the dhow's length (+x) points along it: yaw = heading.
        place(ship.root, shipPos.x, if (idle) 0.06 * sin(time * 1.6) - 0.05 else -0.05, shipPos.z, 0.78,
            yaw = shipYaw, roll = if (idle) 0.05 * sin(time * 1.1) else 0.0)
        gulls.forEachIndexed { i, g ->
            val a = time * 0.25 + i * 2.1
            val r = 9 + i * 3.5
            place(g.root, fr.target.x + cos(a) * r, 8 + sin(a * 2) * 0.6, fr.target.z + sin(a) * r * 1.6, 1.0, yaw = atan2(-cos(a) * 1.6, -sin(a)))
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
