package org.sindibad.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.sindibad.android.domain.islands
import org.sindibad.android.ui.sea.SeaLayout
import org.sindibad.android.ui.sea.SeaLayout.Leg
import org.sindibad.android.ui.sea.SeaPassage
import java.io.File
import kotlin.math.hypot

class SeaLayoutTest {
    // Pixel sizes of the map area under the app bar: small, common and large
    // phones, and a tablet on its side.
    private val screens = listOf(720.0 to 1250.0, 1080.0 to 1900.0, 1440.0 to 2700.0, 2000.0 to 1250.0)

    private fun SeaLayout.Frame.at(z: Double) = SeaLayout.browse(this, SeaLayout.V3(target.x, 0.0, z), 1.0)

    @Test fun `the sea opens on Arwad and a finger reaches every island, whole and below the buttons`() {
        for ((w, h) in screens) {
            val top = h * .14
            val bottom = 64.0
            val fr = SeaLayout.fit(w, h, top = top, bottom = bottom)
            assertEquals(w, fr.width)
            assertEquals(h, fr.height)
            assertTrue(fr.target.z in fr.reach)
            for ((id, p) in fr.islands) {
                val view = fr.at(SeaLayout.near(fr, p).z)
                for (point in listOf(p + SeaLayout.V3(SeaLayout.RR, 0.0, 0.0), p - SeaLayout.V3(SeaLayout.RR, 0.0, 0.0), p + SeaLayout.V3(0.0, SeaLayout.TOP, 0.0))) {
                    val at = view.project(point)
                    assertTrue(at.ahead && at.x in 0.0..w && at.y in top..h - bottom, "$id at ${w.toInt()}×${h.toInt()}: $at")
                }
            }
            val home = fr.project(fr.islands.getValue("home"))
            assertTrue(home.x in 0.0..w && home.y in top..h - bottom, "Arwad is on the first screen")
        }
    }

    @Test fun `the whole sea can be seen at once`() {
        for ((w, h) in screens) {
            val all = SeaLayout.whole(SeaLayout.fit(w, h))
            for (p in all.framePoints().map(all::project)) assertTrue(p.ahead && p.x in 0.0..w && p.y in 0.0..h, "$p")
        }
    }

    @Test fun `there is open water between the islands and they are large on a phone`() {
        for ((w, h) in screens) {
            val fr = SeaLayout.fit(w, h)
            val pts = fr.islands.values.toList()
            for (i in pts.indices) for (j in i + 1 until pts.size) {
                val gap = hypot(pts[i].x - pts[j].x, pts[i].z - pts[j].z)
                assertTrue(gap >= SeaLayout.RR * 2.9, "islands $i and $j are close at ${w.toInt()}×${h.toInt()} ($gap)")
            }
        }
        val phone = SeaLayout.fit(1080.0, 2340.0, 300.0, 120.0)
        assertTrue(phone.at(phone.islands.getValue("math").z).islandWidth("math") >= 1080 * .3)
    }

    @Test fun `the view stops at the last islands and moves sideways only when it is enlarged`() {
        val fr = SeaLayout.fit(1080.0, 2340.0, 300.0, 120.0)
        val far = SeaLayout.V3(99.0, 0.0, -999.0)
        assertEquals(SeaLayout.V3(fr.target.x, 0.0, fr.reach.start), SeaLayout.within(fr, far, 1.0))
        assertTrue(SeaLayout.within(fr, far, 2.0).x > fr.target.x)
        assertTrue(SeaLayout.within(fr, far, 2.0).z < fr.reach.start)
    }

    @Test fun `a tap on an island finds that island`() {
        val fr = SeaLayout.fit(1080.0, 1900.0)
        for ((id, p) in fr.islands) {
            val view = fr.at(p.z)
            val at = view.project(SeaLayout.V3(p.x, 1.0, p.z))
            assertEquals(id, SeaLayout.hit(view, at.x, at.y))
        }
        assertEquals(null, SeaLayout.hit(fr, 2.0, 2.0))
    }

    @Test fun `every island of the game has a place on the sea`() {
        assertEquals(islands.map { it.id }.toSet() + "home", SeaLayout.positions.keys)
    }

    @Test fun `the positions match the web game's map`() {
        // Web/worlds/grade6.ts is the source; the native sea keeps in step.
        val web = File("../../Web/worlds/grade6.ts").readText()
        val found = Regex("""id: '(\w+)',[^\n]*?pos: \[([\d.]+), ([\d.]+)\]""").findAll(web)
            .associate { it.groupValues[1] to (it.groupValues[2].toDouble() to it.groupValues[3].toDouble()) }
        assertEquals(SeaLayout.positions, found.filterKeys { it in SeaLayout.positions })
        assertEquals(SeaLayout.positions.keys, found.keys.filter { it in SeaLayout.positions }.toSet())
    }

    @Test fun `a new captain sees the open sea, then Arwad, and at last every island`() {
        for ((w, h) in listOf(720.0 to 1280.0, 1080.0 to 2340.0, 1440.0 to 3120.0)) {
            val chart = SeaLayout.fit(w, h, top = 300.0, bottom = 120.0)
            val shores = SeaPassage(chart.islands.values)
            val berth = shores.berth(chart, "home")
            val arrival = SeaLayout.Arrival(berth)
            val others = (chart.islands.keys - "home").sortedByDescending { chart.islands.getValue(it).z }
            // The other islands are under water until Arwad is reached.
            fun seen(ms: Double) = arrival.view(chart, ms).let { view ->
                chart.islands.filter { (id, p) -> (id == "home" || arrival.risen(others.indexOf(id), ms) > .02) &&
                    view.project(p).let { it.ahead && it.x in 0.0..w && it.y in 0.0..h } }.keys
            }
            assertEquals(emptySet<String>(), seen(0.0))
            assertTrue(shores.isClear(arrival.ship(0.0).first, berth), "the way in is free")
            var ms = 0.0
            var eye = arrival.view(chart, 0.0).eye
            var all = false
            while (arrival.leg(ms) != Leg.Done) {
                val leg = arrival.leg(ms)
                if (leg == Leg.Sailing || leg == Leg.Docked) assertTrue((seen(ms) - "home").isEmpty(), "${seen(ms)} at $ms ms, ${w.toInt()}×${h.toInt()}")
                if (leg == Leg.Docked) assertTrue("home" in seen(ms), "Arwad is ahead at the berth")
                if (seen(ms) == chart.islands.keys) all = true
                ms += 16
                val next = arrival.view(chart, ms).eye
                assertTrue((next - eye).let { it dot it } < 6.0, "the camera jumps at $ms ms")
                eye = next
            }
            assertEquals(berth, arrival.ship(ms).first)
            assertTrue(all, "the whole sea is seen")
            val end = arrival.view(chart, ms)
            assertTrue((end.eye - chart.eye).let { it dot it } < 1e-6, "it ends as the map")
        }
    }
}
