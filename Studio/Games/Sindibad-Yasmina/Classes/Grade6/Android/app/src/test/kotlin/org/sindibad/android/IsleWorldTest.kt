package org.sindibad.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.sindibad.android.content.Places
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.isle.IsleMap
import org.sindibad.android.domain.isle.IsleWorld
import org.sindibad.android.domain.isle.Lens
import org.sindibad.android.domain.isle.P3
import org.sindibad.android.domain.isle.PathGraph
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.domain.isle.Rig
import org.sindibad.android.domain.isle.Walk
import org.sindibad.android.ui.sea.SeaLayout
import kotlin.math.abs
import kotlin.math.hypot

class IsleWorldTest {
    private fun walkUntilArrived(world: IsleWorld, maxSeconds: Double = 60.0): String? {
        var t = 0.0
        while (t < maxSeconds) { world.step(1 / 30.0)?.let { return it }; t += 1 / 30.0; if (!world.walking) return null }
        return null
    }

    // ---------- The path graph ----------

    @Test fun `every island's paths make one network that reaches every place`() {
        for (isle in Places.all) {
            val g = PathGraph.of(isle)
            assertTrue(g.connected, "${isle.region}: paths in pieces")
            val world = IsleWorld(isle, calm = false)
            for (p in isle.places) {
                val route = g.route(world.hero, world.approach(p))
                assertTrue(route.size >= 2 || world.hero.flat(world.approach(p)) < 1e-6, "${isle.region}/${p.id}: no route")
                // The route runs along the network: each of its corners is on it.
                for (q in route.drop(1)) assertTrue(g.snap(q.x, q.z).distance < 1e-6, "${isle.region}/${p.id}: off the path at $q")
            }
        }
    }

    @Test fun `a line ending on another is joined where it touches, and the way follows it`() {
        val g = PathGraph(listOf(listOf(P3(0.0, 0.0, 0.0), P3(10.0, 0.0, 0.0)), listOf(P3(5.0, 0.0, 0.0), P3(5.0, 0.0, 5.0))))
        val route = g.route(P3(0.0, 0.0, 0.0), P3(5.0, 0.0, 5.0))
        assertEquals(10.0, Walk(route).length, 1e-9)
        assertTrue(route.any { it.flat(P3(5.0, 0.0, 0.0)) < 1e-9 }, "turns at the junction")
    }

    @Test fun `pieces apart are joined by their nearest points (the farm's path by the fields)`() {
        val g = PathGraph(listOf(listOf(P3(0.0, 0.0, 0.0), P3(4.0, 0.0, 0.0)), listOf(P3(7.0, 0.0, 0.0), P3(9.0, 0.0, 0.0))))
        assertTrue(g.connected)
        assertEquals(9.0, Walk(g.route(P3(0.0, 0.0, 0.0), P3(9.0, 0.0, 0.0))).length, 1e-9)
        assertTrue(PathGraph.of(Places.of("farm")!!).connected)
    }

    @Test fun `crossing lines are joined where they cross`() {
        val g = PathGraph(listOf(listOf(P3(-5.0, 0.0, 0.0), P3(5.0, 0.0, 0.0)), listOf(P3(0.0, 0.0, -5.0), P3(0.0, 0.0, 5.0))))
        assertEquals(10.0, Walk(g.route(P3(-5.0, 0.0, 0.0), P3(0.0, 0.0, 5.0))).length, 1e-9)
    }

    @Test fun `a walk is measured on the ground and keeps the path's height`() {
        val w = Walk(listOf(P3(0.0, 1.0, 0.0), P3(3.0, 1.0, 4.0), P3(3.0, 2.0, 10.0)))
        assertEquals(11.0, w.length, 1e-9)
        assertEquals(P3(1.5, 1.0, 2.0), w.at(2.5))
        assertEquals(1.5, w.at(8.0).y, 1e-9)
        assertEquals(P3(3.0, 2.0, 10.0), w.at(99.0))
        assertEquals(0.0, w.heading(7.0), 1e-9)   // along +z
    }

    // ---------- Walking to places ----------

    @Test fun `walking to a landmark arrives there and says so, the camera follows`() {
        for (isle in Places.all) {
            val world = IsleWorld(isle, calm = false, 1080.0, 1920.0)
            val far = isle.places.maxBy { it.flat(world.hero) }
            assertNull(world.walkTo(far.id), "not there yet")
            assertEquals(far.id, walkUntilArrived(world, 120.0), "${isle.region}: never reached ${far.id}")
            assertTrue(world.hero.flat(world.approach(far)) < 1e-6)
            repeat(120) { world.step(1 / 30.0) }
            val t = world.rig.target
            assertEquals(world.rig.clamp(P3(world.hero.x, 0.0, world.hero.z)).flat(t), 0.0, 0.05, "${isle.region}: camera follows")
        }
    }

    private fun Places.Place.flat(p: P3) = hypot(x - p.x, z - p.z)

    @Test fun `calm - the hero is there at once, the camera jumps, nothing idles`() {
        val isle = Places.of("science")!!
        val world = IsleWorld(isle, calm = true)
        val castle = isle.place("castle")!!
        assertEquals("castle", world.walkTo("castle"))
        assertFalse(world.walking)
        world.step(1 / 30.0)
        assertEquals(world.rig.goal, world.rig.target)
        world.step(1 / 30.0)
        assertFalse(world.lastMoved, "a still calm island is not redrawn")
        assertTrue(world.hero.flat(world.approach(castle)) < 1e-6)
    }

    @Test fun `a tap on a landmark walks there, a tap on open ground walks along the path`() {
        val isle = Places.of("social")!!
        val world = IsleWorld(isle, calm = true, 1080.0, 1920.0)
        world.step(0.0)
        val lens = world.lens()
        val place = isle.places.first { lens.onScreen(lens.project(P3(it.x, it.y, it.z))) }
        val foot = lens.project(P3(place.x, place.y + 0.5, place.z))
        assertEquals(place.id, world.tap(foot.x, foot.y))
        // Open ground near the path, away from any landmark.
        val world2 = IsleWorld(isle, calm = false, 1080.0, 1920.0)
        world2.step(0.0)
        val l2 = world2.lens()
        val p = l2.project(P3(14.0, 0.9, 32.0))
        world2.tap(p.x, p.y)
        walkUntilArrived(world2)
        assertTrue(world2.graph.snap(world2.hero.x, world2.hero.z).distance < 1e-6, "the hero stays on the path")
    }

    @Test fun `the landmark at a point - within its reach or at its approach, the nearest first`() {
        val isle = Places.of("science")!!
        val world = IsleWorld(isle, calm = true)
        val forest = isle.place("forest")!!
        assertEquals("forest", world.placeAt(forest.x, forest.z)?.id)
        val a = world.approach(forest)
        assertEquals("forest", world.placeAt(a.x, a.z)?.id)
        assertNull(world.placeAt(40.0, 40.0))
        assertEquals("castle", world.nearest(0.0, -60.0).id)
    }

    // ---------- The camera ----------

    @Test fun `the camera stays inside the island's bounds and its zoom limits`() {
        val spec = Places.of("science")!!.camera
        val rig = Rig(spec, portrait = true)
        assertEquals(spec.dist[0], rig.dist)
        rig.pan(500.0, -500.0)
        rig.step(1 / 30.0, calm = true)
        assertEquals(spec.bounds.x, rig.target.x, 1e-9)
        assertEquals(spec.bounds.zMin, rig.target.z, 1e-9)
        rig.pinch(100.0)
        assertEquals(spec.min, rig.dist)
        rig.pinch(0.001)
        assertEquals(spec.max, rig.dist)
        rig.focus(0.0, 999.0, 5.0)
        assertEquals(spec.bounds.zMax, rig.goal.z)
        assertEquals(spec.min, rig.goalDist)
    }

    @Test fun `the camera eases (no jump) unless calm, and a flick glides then stops`() {
        val spec = Places.of("art")!!.camera
        val rig = Rig(spec, portrait = true)
        val start = rig.target
        rig.focus(start.x, start.z - 20)
        rig.step(1 / 30.0, calm = false)
        assertTrue(abs(rig.target.z - start.z) in 0.5..19.0, "eased part way")
        val r2 = Rig(spec, portrait = true)
        r2.pan(0.0, -0.3)
        val after = r2.goal.z
        repeat(200) { r2.step(1 / 60.0, calm = false) }
        assertTrue(r2.goal.z < after - 0.3, "glides on")
        assertFalse(r2.step(1 / 60.0, calm = false), "and comes to rest")
    }

    @Test fun `the eye looks down at the rig's pitch, and the lens projects and unprojects`() {
        val spec = Places.of("music")!!.camera
        val rig = Rig(spec, portrait = true)
        val eye = rig.eye()
        assertEquals(rig.dist, Math.sqrt((eye - rig.target).let { it dot it }), 1e-9)
        assertEquals(spec.pitch, Math.asin((eye.y - rig.target.y) / rig.dist), 1e-9)
        val lens = Lens(eye, rig.target, 34.0, 1080.0, 1920.0)
        val c = lens.project(rig.target)
        assertEquals(540.0, c.x, 1e-6); assertEquals(960.0, c.y, 1e-6)
        for (p in listOf(P3(3.0, 0.0, 5.0), P3(-7.0, 2.1, -10.0))) {
            val px = lens.project(p)
            val back = lens.ground(px.x, px.y, p.y)!!
            assertEquals(0.0, back.flat(p), 1e-6)
        }
        assertFalse(lens.project(eye + (eye - rig.target)).ahead)
    }

    // ---------- Budget phones, calm ----------

    @Test fun `budget phones - low-RAM flag or a small memory class`() {
        assertTrue(Quality.lowRam(true, 512))
        assertTrue(Quality.lowRam(false, 128))
        assertTrue(Quality.lowRam(false, 192))
        assertFalse(Quality.lowRam(false, 256))
        val low = Quality.of(lowRam = true, calm = false)
        assertTrue(low.scale < 1 && low.frameMs > Quality.of(false, false).frameMs && !low.msaa && !low.mist && low.gulls == 0)
        val calm = Quality.of(lowRam = false, calm = true)
        assertFalse(calm.idle); assertEquals(0, calm.gulls)
    }

    @Test fun `budget phones keep only the lite props, and every landmark`() {
        val farm = Places.of("farm")!!
        val lite = Quality.props(farm, lowRam = true)
        assertTrue(lite.all { it.lite } && lite.size < farm.props.size)
        assertEquals(farm.props, Quality.props(farm, lowRam = false))
        assertTrue(lite.any { it.model == "farm/dhow" })
        assertTrue(lite.none { it.model == "farm/tree" || it.model == "farm/palm" })
    }

    // ---------- Island → place → quest ----------

    @Test fun `each place leads to its own quests, and the golden arrow to the next one`() {
        val isle = Places.of("science")!!
        val book = QuestBooks.get("science")
        assertEquals(book.questsAt("machines").map { it.id }, IsleMap.questsAt(isle, "machines").map { it.first })
        for ((id, topic) in IsleMap.questsAt(isle, "forest")) assertEquals(topic, book.quest(id).topic)
        val order = book.quests.map { it.topic }
        assertEquals(book.quests.first().station, IsleMap.next(isle, order, emptySet())?.id)
        assertNull(IsleMap.next(isle, order, order.toSet()))
        val forest = isle.place("forest")!!
        assertEquals(1 to 2, IsleMap.progress(forest, setOf(forest.topics[0])))
        assertEquals("plot-0", IsleMap.farmPlace("fields"))
        assertEquals("dairy", IsleMap.farmPlace("dairy"))
    }

    // ---------- The sea ----------

    @Test fun `the ship moors on an island's open-sea side and sails a gentle curve, at most 2,8 s`() {
        val fr = SeaLayout.fit(1080.0, 1900.0)
        for (id in fr.islands.keys) {
            val b = SeaLayout.berth(fr, id); val p = fr.islands.getValue(id)
            assertEquals(SeaLayout.RR + 2.3, abs(b.x - p.x), 1e-9)
            if (id != "home") assertTrue((b.x - p.x) * (p.x - fr.target.x) >= 0 || abs(p.x - fr.target.x) < 1e-9, "$id moors inland")
        }
        val v = SeaLayout.Voyage(SeaLayout.berth(fr, "home"), SeaLayout.berth(fr, "treasure"))
        assertTrue(v.millis in 800.0..2800.0)
        assertEquals(v.from, v.at(0.0).first)
        assertEquals(0.0, (v.at(v.millis).first - v.to).let { it dot it }, 1e-12)
        assertTrue(v.done(v.millis) && !v.done(v.millis / 2))
    }

    @Test fun `a drag turns the sea view only a little, and the whale surfaces now and then`() {
        val fr = SeaLayout.fit(1080.0, 1900.0)
        val same = SeaLayout.orbit(fr, 0.0, 0.0)
        assertEquals(0.0, (same.eye - fr.eye).let { it dot it }, 1e-9)
        val turned = SeaLayout.orbit(fr, 5.0, 5.0)
        val clamped = SeaLayout.orbit(fr, SeaLayout.NUDGE_YAW, SeaLayout.NUDGE_UP)
        assertEquals(0.0, (turned.eye - clamped.eye).let { it dot it }, 1e-9)
        val seen = (0 until 160).map { SeaLayout.whale(fr, it / 10.0) }
        assertTrue(seen.any { it == null } && seen.any { it != null })
        assertNotNull(SeaLayout.whale(fr, 16 * 0.3))
        assertNull(SeaLayout.whale(fr, 16 * 0.8))
    }
}
