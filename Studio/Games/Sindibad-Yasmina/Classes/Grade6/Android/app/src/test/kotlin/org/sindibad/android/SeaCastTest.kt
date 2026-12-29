package org.sindibad.android

import kotlin.math.PI
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.sindibad.android.ui.sea.SeaCast
import org.sindibad.android.ui.sea.SeaLayout
import org.sindibad.android.ui.sea.SeaLayout.V3

class SeaCastTest {
    private val sea = V3(4.0, 0.0, -9.0)
    private fun far(a: V3, b: V3) = (a - b).let { kotlin.math.sqrt(it dot it) }

    @Test fun `the child and Hudhud stay aboard while the ship rocks and turns`() {
        for (step in 0..200) {
            val time = step * .13
            val ship = SeaCast.ship(sea, step * .1, time, 1.0, lively = true)
            val eye = sea + V3(9.0, 5.0, 12.0)
            val child = SeaCast.child(ship, eye, SeaCast.side(ship, eye), time, lively = true)
            val bird = SeaCast.bird(ship, eye, time, lively = true)
            assertTrue(far(child.at, ship.at) < 2.2 && child.at.y in .2..1.2, "the child is at ${child.at}")
            assertTrue(far(bird.at, ship.at) < 3.6 && bird.at.y in .6..2.0, "Hudhud is at ${bird.at}")
        }
    }

    @Test fun `the drawn child looks at the camera from every side`() {
        val ship = SeaCast.ship(sea, PI, 0.0, 0.0, lively = false)
        for ((eye, yaw) in listOf(V3(0.0, 1.0, 40.0) to 0.0, V3(40.0, 1.0, 0.0) to PI / 2, V3(-40.0, 1.0, 0.0) to -PI / 2))
            assertEquals(yaw, SeaCast.child(ship, ship.at + eye, 0.0, 0.0, lively = false).yaw, .06)
    }

    @Test fun `in the calm version nothing sways`() {
        val eye = sea + V3(0.0, 9.0, 20.0)
        fun aboard(time: Double) = SeaCast.ship(sea, 0.0, time, 1.0, false)
            .let { listOf(it, SeaCast.child(it, eye, 1.0, time, false), SeaCast.bird(it, eye, time, false)) }
            .flatMap { listOf(it.at.x, it.at.y, it.at.z, it.scale, it.yaw, it.pitch, it.roll) }.map { it + 0.0 } // -0.0 is 0.0 too
        assertEquals(aboard(0.0), aboard(3.7))
    }

    @Test fun `dolphins leap out of the water and go under again`() {
        val leaps = (0 until 400).mapNotNull { SeaCast.dolphin(1, sea, 0.0, it * .02) }
        assertTrue(leaps.maxOf { it.at.y } > 1)
        assertTrue(leaps.size < 250, "it is under the water in between")
        assertNotNull(leaps.firstOrNull { it.at.y < 0 })
    }

    @Test fun `the islands come up one after the other once Arwad is reached`() {
        val arrival = SeaLayout.Arrival(V3(0.0, 0.0, 0.0))
        var ms = 0.0
        while (arrival.leg(ms) != SeaLayout.Leg.Docked) { assertEquals(0.0, arrival.risen(0, ms), 1e-9); ms += 100 }
        while (arrival.leg(ms) != SeaLayout.Leg.Done) {
            for (i in 0 until 8) assertTrue(arrival.risen(i, ms) in 0.0..1.2)
            ms += 100
        }
        for (i in 0 until 9) assertEquals(1.0, arrival.risen(i, ms), 1e-9)
    }
}
