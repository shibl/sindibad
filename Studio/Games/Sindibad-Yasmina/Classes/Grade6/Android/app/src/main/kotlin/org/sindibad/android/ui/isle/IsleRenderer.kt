package org.sindibad.android.ui.isle

import android.content.Context
import android.view.TextureView
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import org.sindibad.android.content.Places
import org.sindibad.android.domain.isle.IsleWorld
import org.sindibad.android.domain.isle.P3
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.ui.sea.FilamentStage

/**
 * One walkable 3D island, drawn natively with Filament: its terraces (the shared terrain
 * model, or the farm's ground drawn here as the web draws it), the paths, every landmark at
 * its place and turn, the props (only the `lite` ones on budget phones), the helper trotting
 * after the hero, the sea around it fading into the island's haze, and a few mist puffs
 * drifting over the water. The hero and the labels are Compose views on top
 * (ui/isle/Isle3D.kt), placed with [IsleWorld.lens].
 */
internal class IsleRenderer(
    context: Context,
    textureView: TextureView,
    private val world: IsleWorld,
    quality: Quality,
    /** The camera or the hero moved: the overlay should be placed again. */
    private val onMoved: (time: Double, stride: Double) -> Unit,
    /** The hero reached a place. */
    private val onArrive: (String) -> Unit,
    onError: (Throwable) -> Unit,
) : FilamentStage(context, textureView, quality, hex(world.isle.look.sky), onError = onError) {

    private val isle = world.isle
    private val helper: FilamentAsset?
    private val mist = mutableListOf<Int>()
    private val gulls = mutableListOf<Int>()
    private val trees = mutableListOf<Pair<Places.Prop, Int>>()
    private var time = 0.0
    private var strideWeight = 0.0
    private var helperYaw = 0.0
    private var lastHelper = world.helper
    private var cameraTarget: P3? = null
    private var cameraDistance = 0.0
    private var overlayDirty = true

    init {
        try {
            val look = isle.look
            fog(hex(look.sky), look.fog[0], look.fog[1])
            water()
            isle.terrain?.let { load(it) }
            isle.ground?.let { farmGround(it) }
            paths()
            for (p in isle.places) p.model?.let { place(load(it).root, p.x, p.y, p.z, yaw = p.ry) }
            for ((model, props) in Quality.props(isle, quality.lowRam).groupBy { it.model }) {
                val roots = if (props.size == 1) listOf(load(model).root) else loadMany(model, props.size)
                props.zip(roots).forEach { (p, root) ->
                    place(root, p.x, p.y, p.z, yaw = p.ry)
                    if (quality.idle && (model.endsWith("/palm") || model.endsWith("/tree"))) trees += p to root
                }
            }
            helper = isle.helper?.let { load(it) }
            if (quality.mist) mist += loadMany("sea/cloud", MIST.size)
            if (quality.gulls > 0) gulls += loadMany("sea/gull", quality.gulls.coerceAtMost(2))
        } catch (t: Throwable) { destroy(); throw t }
        attach()
    }

    // ---------- The ground ----------

    /** The sea: shallow by the beach, deep further out, the island's haze far away. */
    private fun water() {
        val b = isle.isle
        val half = max(b.hx, b.hz) + 140
        val n = 154
        val y = if (isle.ground != null) -0.45f else 0f
        val xyz = FloatArray((n + 1) * (n + 1) * 3)
        val rgb = IntArray((n + 1) * (n + 1))
        val (shallow, deep, far) = isle.look.sea.map(::hex)
        for (j in 0..n) for (i in 0..n) {
            // denser near the island: the grid is squeezed towards the middle
            val u = (i.toDouble() / n) * 2 - 1; val v = (j.toDouble() / n) * 2 - 1
            val x = b.cx + half * u * abs(u); val z = b.cz + half * v * abs(v)
            val k = j * (n + 1) + i
            xyz[k * 3] = x.toFloat(); xyz[k * 3 + 1] = y; xyz[k * 3 + 2] = z.toFloat()
            val d = roundRect(x - b.cx, z - b.cz, b.hx - 1.5, b.hz - 1.5, 12.0)
            var c = mix(shallow, deep, smooth(0.0, 14.0, d))
            c = mix(c, 0xFFFFFF, (1 - smooth(.22, .88, abs(d))) * .93)
            rgb[k] = mix(c, far, smooth(40.0, 130.0, d))
        }
        mesh(xyz, rgb, grid(n))
    }

    /** The farm's flat island: a sandy beach ring and the grass plateau with its cliff (farm models.ts island()). */
    private fun farmGround(g: Places.Ground) {
        slab(g.w + g.beach * 2, g.d + g.beach * 2, g.r + g.beach, top = -0.25, bottom = -1.6, cap = 0xF3D596, side = 0xDCB46C)
        slab(g.w, g.d, g.r, top = 0.0, bottom = -0.9, cap = 0x79C85A, side = 0xB07A48)
        // The six fields: bare soil squares (each 3.6 m, models.ts PLOT).
        val xyz = ArrayList<Float>(); val rgb = ArrayList<Int>(); val idx = ArrayList<Int>()
        for ((x, z) in isle.plots.map { it[0] to it[1] }) {
            val h = 1.8f; val base = rgb.size
            for ((dx, dz) in listOf(-h to -h, h to -h, h to h, -h to h)) { xyz += listOf(x.toFloat() + dx, 0.05f, z.toFloat() + dz); rgb += 0x8D5D36 }
            idx += listOf(base, base + 2, base + 1, base, base + 3, base + 2)
        }
        if (idx.isNotEmpty()) mesh(xyz.toFloatArray(), rgb.toIntArray(), idx.toIntArray(), lift = true)
    }

    /** A flat rounded-rectangle top at [top] with a cliff down to [bottom]. */
    private fun slab(w: Double, d: Double, r: Double, top: Double, bottom: Double, cap: Int, side: Int) {
        val ring = roundRectOutline(w, d, r, 10)
        val n = ring.size
        val xyz = FloatArray((1 + n * 3) * 3)
        val rgb = IntArray(1 + n * 3)
        xyz[1] = top.toFloat(); rgb[0] = cap
        ring.forEachIndexed { i, (x, z) ->
            for ((k, yc) in listOf(top to cap, top to side, bottom to mix(side, 0x000000, 0.25)).withIndex()) {
                val v = 1 + k * n + i
                xyz[v * 3] = x.toFloat(); xyz[v * 3 + 1] = yc.first.toFloat(); xyz[v * 3 + 2] = z.toFloat(); rgb[v] = yc.second
            }
        }
        val idx = ArrayList<Int>()
        for (i in 0 until n) {
            val j = (i + 1) % n
            idx += listOf(0, 1 + j, 1 + i)                       // the top, a fan from the middle
            val a = 1 + n + i; val b = 1 + n + j; val c = 1 + 2 * n + i; val e = 1 + 2 * n + j
            idx += listOf(a, b, c, b, e, c)                      // the cliff
        }
        mesh(xyz, rgb, idx.toIntArray())
    }

    /** The paths as ribbons with a darker edge (ground.ts pathRibbon; the farm's dirt paths). */
    private fun paths() {
        val (mid, edge) = isle.pathColors.map(::hex)
        val w = isle.pathWidth
        val xyz = ArrayList<Float>(); val rgb = ArrayList<Int>(); val idx = ArrayList<Int>()
        for (line in isle.paths) {
            var pts = line.map { P3(it[0], it[1], it[2]) }
            if (pts.size == 2) {
                // a dirt segment with round-ish ends: run on half a width past each end
                val (a, b) = pts; val l = a.flat(b).coerceAtLeast(1e-6)
                val ux = (b.x - a.x) / l; val uz = (b.z - a.z) / l
                pts = listOf(P3(a.x - ux * w / 2, a.y, a.z - uz * w / 2), P3(b.x + ux * w / 2, b.y, b.z + uz * w / 2))
            }
            val offsets = doubleArrayOf(-w / 2, -w / 2 + 0.3, w / 2 - 0.3, w / 2)
            val cols = intArrayOf(edge, mid, mid, edge)
            val base = rgb.size
            for ((i, p) in pts.withIndex()) {
                val a = pts[maxOf(0, i - 1)]; val b = pts[minOf(pts.lastIndex, i + 1)]
                val tx = b.x - a.x; val tz = b.z - a.z; val l = hypot(tx, tz).coerceAtLeast(1e-6)
                val nx = -tz / l; val nz = tx / l
                for ((k, o) in offsets.withIndex()) {
                    xyz += listOf((p.x + nx * o).toFloat(), (p.y + 0.06).toFloat(), (p.z + nz * o).toFloat())
                    rgb += if (k in 1..2 && i % 6 < 3) mix(cols[k], 0x000000, 0.03) else cols[k]
                }
            }
            for (i in 0 until pts.size - 1) for (j in 0..2) {
                val a = base + i * 4 + j; val b = a + 1; val c = a + 4; val d = c + 1
                idx += listOf(a, c, b, b, c, d)
            }
        }
        mesh(xyz.toFloatArray(), rgb.toIntArray(), idx.toIntArray(), lift = true)
    }

    // ---------- Every frame ----------

    override fun layout(width: Int, height: Int) {
        world.resize(width.toDouble(), height.toDouble())
        world.step(0.0)
        camera(force = true)
        animate()
        overlayDirty = true
    }

    private fun camera(force: Boolean = false): Boolean {
        val rig = world.rig
        if (!force && rig.target == cameraTarget && rig.dist == cameraDistance) return false
        cameraTarget = rig.target
        cameraDistance = rig.dist
        val eye = rig.eye()
        lookAt(eye.x, eye.y, eye.z, rig.target.x, rig.target.y, rig.target.z, world.fov())
        return true
    }

    override fun step(dt: Double) {
        time += dt
        val reached = world.step(dt)
        val stride = if (world.inStride) 1.0 else 0.0
        val previous = strideWeight
        strideWeight += (stride - strideWeight) * (1 - exp(-dt * 12))
        if (abs(stride - strideWeight) < .004) strideWeight = stride
        if (camera() || world.lastMoved || quality.idle || previous != strideWeight) overlayDirty = true
        if (world.lastMoved || quality.idle) animate()
        reached?.let(onArrive)
    }

    override fun presented() {
        if (overlayDirty) { overlayDirty = false; onMoved(time, strideWeight) }
    }

    /** The helper hops after the hero; the mist drifts. */
    private fun animate() {
        val idle = quality.idle
        helper?.let { h ->
            val p = world.helper
            val dx = p.x - lastHelper.x; val dz = p.z - lastHelper.z
            val moving = hypot(dx, dz) > 1e-3
            if (moving) helperYaw = atan2(dx, dz)
            lastHelper = p
            val bob = if (!idle) 0.0 else .72 + .23 * sin(time * 7.5)
            val bank = if (idle) .13 * sin(time * 5) else 0.0
            place(h.root, p.x, p.y + .42 + bob, p.z,
                yaw = if (moving || !idle) helperYaw else world.rig.yaw + sin(time * 1.2) * .25, roll = bank)
        }
        for ((tree, root) in trees) {
            place(root, tree.x, tree.y, tree.z, yaw = tree.ry, roll = .035 * sin(time * 1.45 + tree.x * .7 + tree.z))
        }
        val b = isle.isle
        mist.forEachIndexed { i, root ->
            val (ax, az, s) = MIST[i]
            val drift = if (idle) sin(time * 0.05 + i * 1.7) * 6 else 0.0
            place(root, b.cx + ax * (b.hx + 14) + drift, 2.5 + i % 2, b.cz + az * (b.hz + 10), s, yaw = i * 0.8)
        }
        gulls.forEachIndexed { i, root ->
            val angle = time * .19 + i * 2.7
            val x = b.cx + cos(angle) * (b.hx + 8)
            val z = b.cz + sin(angle) * (b.hz + 8)
            place(root, x, 8 + 1.2 * sin(angle * 3), z, yaw = atan2(-cos(angle), -sin(angle)))
        }
        dirty = true
    }

    private companion object {
        /** Mist puffs over the water: across, along (in island half-sizes) and size. */
        val MIST = listOf(Triple(-1.0, 0.4, 2.4), Triple(1.0, -0.3, 2.8), Triple(-0.8, -0.9, 2.2), Triple(0.9, 0.8, 2.0))

        /** Signed distance from a point to a rounded rectangle of half-sizes hx, hz, corner r (the web's water shader). */
        fun roundRect(x: Double, z: Double, hx: Double, hz: Double, r: Double): Double {
            val qx = abs(x) - (hx - r); val qz = abs(z) - (hz - r)
            return hypot(max(qx, 0.0), max(qz, 0.0)) + minOf(max(qx, qz), 0.0) - r
        }
        /** The outline of a w × d rectangle with corners of radius r, centred on the origin. */
        fun roundRectOutline(w: Double, d: Double, r: Double, steps: Int): List<Pair<Double, Double>> {
            val hx = w / 2 - r; val hz = d / 2 - r
            val corners = listOf(Triple(hx, hz, 0.0), Triple(-hx, hz, Math.PI / 2), Triple(-hx, -hz, Math.PI), Triple(hx, -hz, Math.PI * 1.5))
            return corners.flatMap { (cx, cz, a0) -> (0..steps).map { k -> val a = a0 + Math.PI / 2 * k / steps; (cx + cos(a) * r) to (cz + sin(a) * r) } }
        }
        fun grid(n: Int) = IntArray(n * n * 6).also { idx ->
            var k = 0
            for (j in 0 until n) for (i in 0 until n) {
                val a = j * (n + 1) + i; val b = a + 1; val c = a + n + 1; val d = c + 1
                for (v in intArrayOf(a, c, b, b, c, d)) idx[k++] = v
            }
        }
    }
}
