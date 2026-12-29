package org.sindibad.android.ui.sea

import android.content.Context
import android.util.Log
import android.view.TextureView
import com.google.android.filament.MaterialInstance
import com.google.android.filament.gltfio.FilamentAsset
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.ui.hasPicture
import org.sindibad.android.ui.picture

/**
 * The 3D sea, drawn natively with Filament: the islands (Shared/Art/models/sea/), Arwad, the ship and the dolphins
 * (tools/make-voyage.mjs), the chosen child and Hudhud as the very drawings of the game, the whale that surfaces now and
 * then, gulls, clouds over islands still under fog, and the haze over the water. The water and the sky are materials of
 * our own (art/materials/). Where everyone aboard stands is in [SeaCast].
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
    /** The player's name for the sail, as a model ([SailLettering]). */
    sailName: () -> ByteArray,
    /** Called on the main thread with the sea's layout and the ship's place each time the view (or the ship) changes. */
    private val onView: (SeaLayout.Frame, SeaLayout.V3) -> Unit,
    onError: (Throwable) -> Unit,
    private var topHudPx: Int = 0,
    private var bottomInsetPx: Int = 0,
    /** A new captain comes in from the open sea first ([SeaLayout.Arrival]). */
    private var arriving: Boolean = false,
    /** Called on the main thread when the next part of that voyage begins. */
    private val onLeg: (SeaLayout.Leg) -> Unit = {},
    /** With every frame: how fast the ship goes and how deep its bow is, both 0 to 1, for the sound of the water. */
    private val onWater: (Double, Double) -> Unit = { _, _ -> },
    private val onDive: () -> Unit = {},
) : FilamentStage(context, textureView, quality, SKY, LIGHT, onError) {

    private val isles = mutableMapOf<String, FilamentAsset>()
    private val ship: FilamentAsset
    private val child: List<Pair<Crew.Part, FilamentAsset>>
    private val bird: List<Pair<Crew.Part, FilamentAsset>>
    private var birdInFront = false
    private val under = BooleanArray(3) { true }
    private val lettering: FilamentAsset?
    private val whale: FilamentAsset?
    private val gulls: List<Int>
    private val dolphins: List<Int>
    private val clouds = mutableMapOf<String, List<FilamentAsset>>()
    private val water: Surface3
    /** Only on the way to Arwad is the camera low enough to see the horizon. */
    private val sky: Surface3?
    private val skyline: FilamentAsset?
    /** Parts of a model that move by themselves, with their place in it. */
    private val parts = mutableMapOf<String, Pair<Int, SeaLayout.V3>>()
    /** From the south to the north: the order in which they come up out of the sea. */
    private var rows = listOf<String>()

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
    private var facing = Math.PI
    private var voyage: SeaLayout.Voyage? = null
    private var arrival: SeaLayout.Arrival? = null
    private var arrivalClock = 0.0
    private var leg = SeaLayout.Leg.Sailing
    private var sailed = 0.0
    private var dockHold = 0.0
    private var arrive: (() -> Unit)? = null
    private var abort: (() -> Unit)? = null
    private var zoom = 1.0
    private var pivot: SeaLayout.V3? = null

    init {
        try {
            for ((id, model) in models) isles[id] = load("sea/$model")
            ship = load("sea/ship")
            child = drawing(hero, Crew.child)
            bird = drawing("hudhud", Crew.bird)
            // The child stands before the sail and its name, and before every island.
            isles.values.forEach { layer(it, 0) }
            part(ship, "flag", "pennant")
            isles["home"]?.let { town -> for (name in listOf("flag", "early", "late", "boat0", "boat1", "boat2")) part(town, name) }
            // The sea is worth sailing without it, should a phone refuse the picture.
            lettering = try { load(sailName()) } catch (e: Exception) { Log.w("Sea", "No name on the sail", e); null }
            lettering?.let { layer(it, 0) }
            whale = if (quality.idle) load("sea/whale") else null
            gulls = if (quality.gulls > 0) loadMany("sea/gull", quality.gulls) else emptyList()
            dolphins = if (quality.idle) loadMany("sea/dolphin", 3) else emptyList()
            water = disc(.6, 520.0, 46, 72).let { (xyz, idx) -> surface("sea", xyz, idx, 520f, fog = true) }
            water.material.setParameter("fine", if (quality.fine) 1f else 0f)
            sky = if (arriving) ball(800.0, 16, 32).let { (xyz, idx) -> surface("sky", xyz, idx, 800f, fog = false) } else null
            skyline = if (arriving) load("sea/skyline").also { far ->
                for (e in far.renderableEntities) engine.renderableManager.let { it.setFogEnabled(it.getInstance(e), false) }
            } else null
            for (it in listOfNotNull(water, sky)) SUN.let { way -> it.material.setParameter("sunWay", way.x.toFloat(), way.y.toFloat(), way.z.toFloat()) }
            for (id in fogged) clouds[id] = CLOUDS.map { load("sea/cloud") }
            for (id in fogged) isles[id]?.let(::dim)
        } catch (t: Throwable) { destroy(); throw t }
        attach()
    }

    /** The parts of a drawing that there are pictures of (only Yasmina has a braid). */
    private fun drawing(id: String, parts: List<Crew.Part>) = parts.filter { context.assets.hasPicture("crew/$id-${it.name}") }.map { part ->
        val bitmap = context.assets.picture("crew/$id-${part.name}", drawOnly = false)
        val model = load(PictureModel.glb(Crew.corners(part), PictureModel.grid(1, 1, 1), PictureModel.png(bitmap), bothSides = true))
        bitmap.recycle()
        layer(model, part.layer)
        part to model
    }

    private fun stand(parts: List<Pair<Crew.Part, FilamentAsset>>, pose: SeaCast.Pose, units: Double, mirror: Boolean, now: (Crew.Part) -> Crew.Place) {
        for ((part, model) in parts) now(part).let { place(model.root, pose, it.x, it.y, it.turn, if (it.seen) 1 / units else 1e-6, mirror) }
    }

    private fun part(asset: FilamentAsset, name: String, key: String = name) {
        val entity = asset.getFirstEntityByName(name)
        if (entity == 0) return
        val at = engine.transformManager.let { it.getTransform(it.getInstance(entity), null as FloatArray?) }
        parts[key] = entity to SeaLayout.V3(at[12].toDouble(), at[13].toDouble(), at[14].toDouble())
    }

    private fun move(key: String, up: Double = 0.0, turn: Double = 0.0) {
        val (entity, at) = parts[key] ?: return
        place(entity, at.x, at.y + up, at.z, yaw = turn)
    }

    override fun struggling() {
        super.struggling()
        water.material.setParameter("fine", 0f)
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
        if (sailing || arriving) return false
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
        if (sailing || arriving || !alive) return
        val b = base ?: return
        val current = frame ?: return
        val centre = pivot ?: SeaLayout.near(b, shipPos)
        val from = current.ground((x - dx).toDouble(), (y - dy).toDouble())
        zoom = (zoom * ratio).coerceIn(SeaLayout.MIN_ZOOM, SeaLayout.MAX_ZOOM)
        val to = SeaLayout.browse(b, centre, zoom).ground(x.toDouble(), y.toDouble())
        if (from != null && to != null) {
            pivot = SeaLayout.within(b, centre + (from - to), zoom)
        }
        reframe()
    }

    private fun reframe(followShip: Boolean = sailing) {
        val b = base ?: return
        val overview = SeaLayout.browse(b, pivot ?: SeaLayout.near(b, shipPos), zoom)
        val active = voyage
        val coming = arrival
        val fr = when {
            coming != null -> coming.view(overview, arrivalClock)
            active != null -> SeaLayout.voyageView(b, overview, active, sailed, zoom)
            followShip -> SeaLayout.follow(b, shipPos, zoom)
            else -> overview
        }
        frame = fr
        // The haze keeps its distance as the chart is made smaller or larger.
        if (coming == null) (fr.eye - fr.target).let { sqrt(it dot it) }.let { air(maxOf(it * 1.35, 60.0), maxOf(it * 3.8, 180.0), 0.0) }
        lookAt(fr.eye.x, fr.eye.y, fr.eye.z, fr.target.x, fr.target.y, fr.target.z, fr.fov)
        place(water.entity, fr.target.x, 0.0, fr.target.z)
        sky?.let { place(it.entity, fr.eye.x, fr.eye.y, fr.eye.z) }
        animate()
    }

    override fun presented() {
        frame?.let { onView(it, shipPos) }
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

    // ---------- The water and the air ----------

    /** The haze over the sea, from [near] to [far], and how warm the light is: 1 as in the opening, 0 as over the chart. */
    private fun air(near: Double, far: Double, warm: Double) {
        val haze = mix(SKY, 0xFFE0B8, warm)
        fog(haze, near, far)
        for (it in listOfNotNull(water, sky)) {
            linear(haze).let { c -> it.material.setParameter("haze", c[0], c[1], c[2]) }
            linear(mix(0x79C4E8, 0x58AEE2, warm)).let { c -> it.material.setParameter("sky", c[0], c[1], c[2]) }
        }
    }

    /** Every island at its place, as far out of the water as it is by now. */
    private fun raise() {
        val fr = base ?: return
        val shores = FloatArray(30)
        rows.forEachIndexed { i, id ->
            val p = fr.islands.getValue(id)
            val grown = if (id == "home") 1.0 else arrival?.risen(i - 1, arrivalClock) ?: 1.0
            isles[id]?.let { place(it.root, p.x, -7 * (1 - grown), p.z, SeaLayout.BIG * maxOf(.001, grown)) }
            shores[i * 3] = p.x.toFloat(); shores[i * 3 + 1] = p.z.toFloat()
            shores[i * 3 + 2] = if (grown < .02) 0f else (SeaLayout.RR * .97 * grown).toFloat()
        }
        water.material.setParameter("isles", MaterialInstance.FloatElement.FLOAT3, shores, 0, 10)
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
        rows = isles.keys.sortedByDescending { fr.islands.getValue(it).z }
        raise()
        for ((id, list) in clouds) {
            val p = fr.islands.getValue(id)
            list.forEachIndexed { i, c ->
                val (x, y, z, s) = CLOUDS[i]
                place(c.root, p.x + x * SeaLayout.BIG, y * SeaLayout.BIG, p.z + z * SeaLayout.BIG, s * SeaLayout.BIG)
            }
        }
        val goingTo = destination
        if (goingTo == null) {
            moor()
            if (arriving) {
                skyline?.let { place(it.root, shipPos.x, 0.0, shipPos.z) }
                arrival = SeaLayout.Arrival(shipPos).also(::comeIn)
                raise()
                shipYaw = heading
            }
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

    /** The ship and the haze at this moment of the first voyage. */
    private fun comeIn(coming: SeaLayout.Arrival) {
        val (p, h) = coming.ship(arrivalClock)
        shipPos = p; heading = h
        coming.haze(arrivalClock).let { (near, far, warm) -> air(near, far, warm) }
    }

    override fun step(dt: Double) {
        time += dt
        arrival?.let { coming ->
            arrivalClock += dt * 1000
            comeIn(coming)
            val now = coming.leg(arrivalClock)
            if (now == SeaLayout.Leg.Done) {
                arrival = null
                arriving = false
                sky?.let { show(it, false) }
                skyline?.let { show(it, false) }
                // It lies as it came: from the east, bow to the west.
                facing = Math.PI
                heading = facing
            }
            if (now != SeaLayout.Leg.Sailing) raise()
            reframe()
            if (now != leg) { leg = now; onLeg(now) }
            return
        }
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

    /** How strong the ship's wake is: 0 at a berth, 1 under full sail. */
    private fun way(): Double {
        arrival?.let { return it.wake(arrivalClock) }
        val v = voyage ?: return 0.0
        return smooth(0.0, 900.0, sailed) * smooth(0.0, 900.0, v.millis - sailed)
    }

    /** The ship rocks and turns to its heading with everyone aboard; dolphins, gulls and the whale; the water moves. */
    private fun animate() {
        val fr = frame ?: return
        val idle = quality.idle
        var turn = heading - shipYaw
        turn = atan2(sin(turn), cos(turn))
        shipYaw += if (idle) turn * 0.2 else turn
        val lively = idle || sailing || arriving
        val way = way()
        // three.js rotation.y = heading means the ship's length (+x) points along it: yaw = heading.
        val pose = SeaCast.ship(shipPos, shipYaw, time, way, lively)
        place(ship.root, pose)
        lettering?.let { place(it.root, pose) }
        val sailor = SeaCast.child(pose, fr.eye, SeaCast.side(pose, fr.eye), time, lively)
        stand(child, sailor, Crew.CHILD_UNITS, mirror = false) { Crew.child(it, time, lively) }
        val perch = SeaCast.bird(pose, fr.eye, time, lively)
        // Hudhud looks where the ship goes.
        stand(bird, perch, Crew.BIRD_UNITS, mirror = cos(shipYaw - perch.yaw) > 0) { Crew.bird(it, time, lively) }
        fun far(p: SeaLayout.V3) = (p - fr.eye).let { it dot it }
        val before = far(perch.at) < far(sailor.at)
        if (before != birdInFront) { birdInFront = before; for ((part, model) in bird) layer(model, part.layer + if (before) 6 else 0) }
        onWater(way, SeaCast.plunge(time))
        dolphins.forEachIndexed { i, d ->
            val leap = if (way > .3) SeaCast.dolphin(i, shipPos, shipYaw, time) else null
            place(d, leap ?: SeaCast.Pose(SeaLayout.V3(0.0, -50.0, 0.0)))
            // It is heard as it dives.
            val now = leap == null || leap.pitch < 0 && leap.at.y < .1
            if (now && !under[i]) onDive()
            under[i] = now
        }
        gulls.forEachIndexed { i, g -> place(g, SeaCast.gull(i, shipPos, time)) }
        if (idle) {
            move("pennant", turn = .16 * sin(time * 2.7))
            move("flag", turn = .2 * sin(time * 2.1))
            // The people of Arwad hop with joy when a new captain comes in.
            val joy = if (arriving) .16 else .03
            move("early", up = joy * maxOf(0.0, sin(time * 6.5)))
            move("late", up = joy * maxOf(0.0, sin(time * 6.5 + 2.4)))
            for (i in 0..2) move("boat$i", up = .05 * sin(time * 1.4 + i * 2))
        }
        whale?.let { w ->
            val now = if (arriving) null else SeaLayout.whale(fr, time)
            if (now == null) place(w.root, 0.0, -30.0, 0.0, 0.001)
            else place(w.root, now.first.x, now.first.y, now.first.z, 1.0, yaw = 0.0, roll = now.second)
        }
        for (it in listOfNotNull(water, sky)) it.material.setParameter("time", if (lively) time.toFloat() else 0f)
        water.material.setParameter("ship", shipPos.x.toFloat(), shipPos.z.toFloat(), cos(shipYaw).toFloat(), sin(shipYaw).toFloat())
        water.material.setParameter("wake", way.toFloat())
        dirty = true
    }

    private companion object {
        const val SKY = 0xA6DCEF
        /** Where the sun stands in the sky, low in the west. */
        val SUN = SeaLayout.V3(-.93, .15, -.34).unit()
        val LIGHT = Light(floatArrayOf(1f, .95f, .86f), 84_000f, floatArrayOf(-.45f, -.72f, -.52f),
            2, floatArrayOf(.80f, .88f, .98f, .14f, .17f, .20f, .04f, .03f, .02f, 0f, 0f, 0f))
        /** Clouds over an island under fog: x, y, z and size, in island units (the web's CLOUDS). */
        val CLOUDS = listOf(
            doubleArrayOf(-2.4, 0.9, 1.3, 1.0), doubleArrayOf(2.3, 0.8, 1.0, 1.05), doubleArrayOf(0.1, 1.0, 2.6, 0.95),
            doubleArrayOf(-1.8, 1.3, -1.7, 0.95), doubleArrayOf(2.0, 1.2, -1.6, 0.9), doubleArrayOf(0.5, 2.6, 0.6, 0.7),
        )
    }
}
