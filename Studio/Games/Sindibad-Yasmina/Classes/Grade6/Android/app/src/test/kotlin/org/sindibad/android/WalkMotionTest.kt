package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.domain.walk.HudhudMotion
import org.sindibad.android.domain.walk.WalkFacing
import org.sindibad.android.domain.walk.lettersIsland
import org.sindibad.android.domain.walk.Spot
import org.sindibad.android.domain.walk.smoothSpot

class WalkMotionTest {
    @Test fun `walking faces the actual direction and holds that direction when stopped`() {
        assertEquals(WalkFacing.Back, WalkFacing.Front.fromMovement(0.0, -1.0))
        assertEquals(WalkFacing.Front, WalkFacing.Back.fromMovement(0.0, 1.0))
        assertEquals(WalkFacing.Left, WalkFacing.Front.fromMovement(-1.0, 0.0))
        assertEquals(WalkFacing.Right, WalkFacing.Back.fromMovement(1.0, 0.0))
        assertEquals(WalkFacing.Back, WalkFacing.Back.fromMovement(0.0, 0.0))
        assertEquals(WalkFacing.Right, WalkFacing.Right.fromMovement(.70, -.71))
        assertEquals(WalkFacing.Back, WalkFacing.Right.fromMovement(.2, -.9))
    }

    @Test fun `the Letters monument has its authored key reward`() {
        assertEquals(8, lettersIsland.tokens.size)
        assertEquals("🗝️", lettersIsland.monument.reward?.icon)
    }

    @Test fun `camera follows with a frame independent delay`() {
        val start = Spot(0.0, 0.0)
        val target = Spot(3.0, 2.0)
        val first = smoothSpot(start, target, .05, 4.5)
        assertTrue(first.x in .01..2.99)
        var fine = start
        repeat(60) { fine = smoothSpot(fine, target, 1.0 / 60, 4.5) }
        val coarse = smoothSpot(start, target, 1.0, 4.5)
        assertEquals(coarse.x, fine.x, 1e-9)
        assertEquals(coarse.y, fine.y, 1e-9)
        assertTrue(fine.distance(target) < .05)
    }

    @Test fun `Hudhud catches up, perches and lands on walkable ground`() {
        var hero = Spot(0.0, 0.0)
        val bird = HudhudMotion(hero)
        val velocity = Spot(3.2, 0.0)
        repeat(100) {
            hero = hero + Spot(.032, 0.0)
            bird.advance(.01, hero, velocity, -1) { true }
        }
        assertTrue(bird.pose.flight > .95)
        assertTrue(bird.pose.at.distance(hero) < 2.0)
        repeat(250) { bird.advance(.01, hero, Spot(0.0, 0.0), -1) { true } }
        assertTrue(bird.pose.flight < .05)
        assertEquals(1.01, bird.pose.altitude, .02)
        var landed = false
        var hopped = false
        repeat(1100) {
            val pose = bird.advance(.01, hero, Spot(0.0, 0.0), -1) { true }
            landed = landed || pose.altitude < .09
            hopped = hopped || pose.hop > .02
        }
        assertTrue(landed)
        assertTrue(hopped)
        assertEquals(1.01, bird.pose.altitude, .03)
    }

    @Test fun `Hudhud stays perched when nearby ground is blocked`() {
        val hero = Spot(0.0, 0.0)
        val bird = HudhudMotion(hero)
        repeat(1700) {
            val pose = bird.advance(.01, hero, Spot(0.0, 0.0), 1) { false }
            assertEquals(1.01, pose.altitude, .001)
            assertEquals(0.0, pose.hop)
        }
    }
}
