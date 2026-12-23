package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.domain.walk.ResidentWalks
import org.sindibad.android.domain.walk.Spot
import org.sindibad.android.domain.walk.WalkProgress
import org.sindibad.android.domain.walk.lettersIsland
import org.sindibad.android.domain.walk.spot
import kotlin.random.Random

class ResidentWalksTest {
    private val island = lettersIsland
    private val progress = WalkProgress()

    @Test fun `residents stroll and return within walkable quest neighborhoods`() {
        val crowd = ResidentWalks(island, Random(42))
        val homes = island.people.associate { it.id to it.at.spot() }
        val moved = mutableSetOf<String>()
        val outside = Spot(-10.0, -10.0)
        repeat(600) {
            crowd.advance(.05, progress, outside, paused = false, calm = false)
            val poses = crowd.snapshot()
            val positions = poses.mapValues { it.value.at }
            for ((id, pose) in poses) {
                val home = homes.getValue(id)
                assertTrue(home.distance(pose.at) <= 1.251, id)
                assertTrue(island.canWalk(pose.at, progress, positions, except = id), id)
                assertFalse(crowd.canWalk(pose.at, progress), id)
                if (home.distance(pose.at) > .5) moved += id
            }
        }
        assertEquals(homes.keys, moved)
    }

    @Test fun `residents stop for nearby players and conversations`() {
        val crowd = ResidentWalks(island, Random(7))
        val person = island.people.first()
        val start = crowd.snapshot().getValue(person.id).at
        repeat(300) { crowd.advance(.05, progress, start + Spot(0.0, .9), paused = false, calm = false) }
        assertEquals(start, crowd.snapshot().getValue(person.id).at)
        val before = crowd.snapshot().mapValues { it.value.at }
        repeat(100) { crowd.advance(.05, progress, Spot(0.0, 0.0), paused = true, calm = false) }
        assertEquals(before, crowd.snapshot().mapValues { it.value.at })
        assertTrue(crowd.snapshot().values.none { it.moving })
    }

    @Test fun `returning to a resident's original spot leaves the player room to move`() {
        val crowd = ResidentWalks(island, Random(8))
        val start = island.people.first().at.spot()
        crowd.makeRoom(start, progress)
        assertTrue(crowd.canWalk(start, progress))
    }
}
