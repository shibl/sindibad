package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.audio.OpeningSound
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.*
import org.sindibad.android.ui.sea.SailLettering
import org.sindibad.android.ui.sea.SeaLayout
import kotlin.math.abs

class OnboardingTest {
    @Test fun `a finger clears only the fog it passes over`() {
        val fog = FogSweep(340f, 300f)
        assertEquals(0f, fog.share)
        fog.wipe(100f, 100f, 34f)
        assertTrue(fog.isClear(100f, 100f))
        assertFalse(fog.isClear(200f, 100f))
        val once = fog.share
        assertTrue(once > 0f && once < .1f)
        fog.wipe(100f, 100f, 34f)
        assertEquals(once, fog.share, "the same place counts once")
        fog.wipe(-500f, 9000f, 34f)
        assertEquals(once, fog.share, "outside the island")
        assertFalse(fog.isClear(-1f, 0f))
    }

    @Test fun `a few strokes over the island are enough and one is not`() {
        val fog = FogSweep(350f, 300f)
        fun stroke(y: Float) { var x = 0f; while (x <= 350f) { fog.wipe(x, y, 34f); x += 12f } }
        stroke(40f)
        assertTrue(fog.share < .35f)
        stroke(110f); stroke(180f)
        assertTrue(fog.share < .75f)
        stroke(250f)
        assertTrue(fog.share > .62f)
    }

    @Test fun `every language has one answer among three letters`() {
        for (language in GameLanguage.entries) {
            val puzzle = missingLetters.getValue(language)
            assertEquals(3, puzzle.choices.distinct().size)
            assertEquals(1, puzzle.choices.count { it == puzzle.answer })
            assertEquals(puzzle.whole, puzzle.before.trimEnd('ـ') + puzzle.answer + puzzle.after.trimStart('ـ'))
        }
    }

    @Test fun `the first star is added to the lessons and old saves have none`() {
        val old = GameRepository.json.decodeFromString<Profile>("""{"id":"old","name":"Old save","hero":"Sindbad"}""")
        assertFalse(old.firstStar)
        assertEquals(0, old.totalStars)
        val child = old.copy(firstStar = true, topics = mapOf("arabic-jumla" to TopicRecord(stars = 2)))
        assertEquals(3, child.totalStars)
        assertEquals(child, GameRepository.json.decodeFromString<Profile>(GameRepository.json.encodeToString(child)))
    }

    @Test fun `every sound of the opening is heard and none is distorted`() {
        for (sound in OpeningSound.everything()) {
            val mix = sound.mix()
            val loudest = mix.maxOf { abs(it) }
            assertTrue(loudest in .05f..(.9f), "peak $loudest")
            assertTrue(mix.none { it.isNaN() })
        }
        assertEquals(6, GRADES.map { OpeningSound.grade(it) }.distinct().size)
    }

    @Test fun `the name on the 3D sail reads the right way from both sides`() {
        val corners = SailLettering.corners()
        fun at(i: Int) = SeaLayout.V3(corners[i * 5].toDouble(), corners[i * 5 + 1].toDouble(), corners[i * 5 + 2].toDouble())
        val row = SailLettering.COLUMNS + 1
        assertEquals(2 * SailLettering.FACE * 5, corners.size)
        for ((face, towards) in listOf(0 to -1.0, SailLettering.FACE to 1.0)) for (i in 0 until SailLettering.FACE) {
            // The front of each face looks away from the cloth, and the picture runs from left to right as seen from there.
            if (i % row == row - 1 || i + row >= SailLettering.FACE) continue
            val normal = (at(face + i + 1) - at(face + i)) cross (at(face + i + row) - at(face + i))
            assertTrue(normal.unit().z * towards > .5, "face $face bends too far at $i")
            assertTrue(corners[(face + i + 1) * 5 + 3] > corners[(face + i) * 5 + 3])
            assertTrue(at(face + i).let { (it.z - SailLettering.cloth(it.x, it.y)) * towards } > .04, "in front of the cloth")
        }
    }

    @Test fun `Hudhud's wing strikes down on every beat that is heard`() {
        assertEquals(OpeningSound.wingBeats, OpeningSound.wings.hits.map { it.at })
        for ((beat, next) in OpeningSound.wingBeats.zipWithNext()) {
            assertEquals(1f, OpeningSound.wingAt(beat), 1e-3f)
            assertEquals(0f, OpeningSound.wingAt(beat + (next - beat) * .35), 1e-3f)
        }
        assertEquals(0f, OpeningSound.wingAt(2.2))
    }
}
