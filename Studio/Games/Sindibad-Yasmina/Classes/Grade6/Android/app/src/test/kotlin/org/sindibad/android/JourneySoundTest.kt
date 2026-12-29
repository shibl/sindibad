package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.audio.AmbientLoops
import org.sindibad.android.audio.AmbientScene
import org.sindibad.android.audio.ambientScene
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.Soundtrack
import org.sindibad.android.audio.soundtrack
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.LessonSession
import org.sindibad.android.domain.Preferences
import org.sindibad.android.domain.quest.QuestRun
import org.sindibad.android.domain.quest.StepState
import kotlin.math.abs

class JourneySoundTest {
    @Test fun `button and answer sounds remain audible`() {
        assertTrue(JourneySound.tap.any { abs(it) > .02f })
        assertEquals(2, JourneySound.good.hits.size)
        assertTrue(JourneySound.bad.any { abs(it) > .02f })
        assertEquals(7, JourneySound.win.hits.size)
    }

    @Test fun `outcomes and dialogue have distinct short cues`() {
        val win = JourneySound.win
        val loss = JourneySound.loss
        val speech = JourneySound.voice("هُدهُد", "أهلاً بك في جزيرة الحروف!")
        assertNotEquals(win.hits.size, loss.hits.size)
        assertFalse(win.hits.first().samples.contentEquals(loss.hits.first().samples))
        assertTrue(speech.hits.size > 1)
        for (sample in (win.hits + loss.hits + speech.hits).map { it.samples }) {
            assertTrue(sample.any { abs(it) > .02f })
            assertTrue(sample.all { it.isFinite() && abs(it) < .25f })
        }
    }

    @Test fun `each recording plays in its intended scenes`() {
        for (screen in listOf(Screen.Home, Screen.Profiles, Screen.Story)) {
            assertEquals(Soundtrack.Title, AppUiState(screen = screen).soundtrack())
        }
        for (screen in listOf(Screen.Sea, Screen.Voyages, Screen.Isle, Screen.LettersWalk)) {
            assertEquals(Soundtrack.Islands, AppUiState(screen = screen, isle = "social").soundtrack())
        }
        for (screen in listOf(Screen.Math, Screen.Farm, Screen.Science, Screen.Atlas, Screen.Art)) {
            assertEquals(Soundtrack.Stages, AppUiState(screen = screen).soundtrack())
        }
        assertEquals(Soundtrack.Stages, AppUiState(
            screen = Screen.Lesson, session = LessonSession("run", "player", "math-test", emptyList(), 1),
        ).soundtrack())
        assertEquals("audio/track.ogg", Soundtrack.Title.asset)
        assertEquals("audio/alt-1.ogg", Soundtrack.Islands.asset)
        assertEquals("audio/alt-2.ogg", Soundtrack.Stages.asset)
    }

    @Test fun `island recordings play only during walks`() {
        val tracks = mapOf(
            "music" to "Classical_Hints.ogg",
            "science" to "Geometry_of_Water.ogg",
            "art" to "The_Oasis_Riddle.ogg",
            "math" to "Counting_Tiles_in_the_Sun.ogg",
        )
        for ((region, file) in tracks) {
            val walk = AppUiState(screen = Screen.Isle, isle = region)
            assertEquals("audio/$file", walk.soundtrack()?.asset)
            assertEquals(Soundtrack.Islands, walk.copy(screen = Screen.Sea).soundtrack())
        }
    }

    @Test fun `listening and instruments have clear audio`() {
        for (region in listOf("music", "english", "math", "science", "social", "art")) {
            val expected = if (region == "music" || region == "english") null else Soundtrack.Stages
            val quest = QuestRun("run", "player", region, "lesson", 1, state = StepState(1))
            assertEquals(expected, AppUiState(screen = Screen.Quest, quest = quest).soundtrack())
            val lesson = LessonSession("run", "player", "$region-test", emptyList(), 1)
            assertEquals(expected, AppUiState(screen = Screen.Lesson, session = lesson).soundtrack())
        }
        for (screen in listOf(Screen.Music, Screen.WordBook)) {
            assertNull(AppUiState(screen = screen).soundtrack())
        }
    }

    @Test fun `waves and village chatter coexist without restarting the sea`() {
        val waves = shortArrayOf(1024, 2048, 3072)
        val people = shortArrayOf(4096, 8192)
        val loops = AmbientLoops()
        fun sample() = FloatArray(1).also(loops::addTo).single()
        loops.set(waves, null)
        assertTrue(loops.active)
        assertEquals(.03125f * AmbientLoops.SHORE_GAIN, sample(), .00001f)
        loops.set(waves, people)
        assertEquals(.0625f * AmbientLoops.SHORE_GAIN + .125f * AmbientLoops.CROWD_GAIN, sample(), .00001f)
        loops.set(waves, people)
        assertEquals(.09375f * AmbientLoops.SHORE_GAIN + .25f * AmbientLoops.CROWD_GAIN, sample(), .00001f)
        loops.set(waves, null)
        assertEquals(.03125f * AmbientLoops.SHORE_GAIN, sample(), .00001f)
        loops.set(null, null)
        assertFalse(loops.active)
        assertEquals(0f, sample())
    }

    @Test fun `village chatter is restricted to the walking island`() {
        assertEquals(AmbientScene.Village, AppUiState(screen = Screen.LettersWalk).ambientScene())
        for (screen in listOf(Screen.Sea, Screen.Isle, Screen.Arabic)) {
            assertEquals(AmbientScene.Shore, AppUiState(screen = screen).ambientScene())
        }
        for (screen in listOf(Screen.Home, Screen.Lesson, Screen.Quest)) {
            assertEquals(AmbientScene.Silent, AppUiState(screen = screen).ambientScene())
        }
    }

    @Test fun `greeting has its own voiced syllables before the dialog hum`() {
        val hum = JourneySound.voice("الراوي", "أهلاً بك!")
        val greeted = JourneySound.voice("الراوي", "أهلاً بك!", greeting = true)
        assertEquals(hum.hits.size + 2, greeted.hits.size)
        assertEquals(0.0, greeted.hits.first().at)
        assertTrue(greeted.hits[2].at >= .29)
        assertTrue(greeted.hits.first().samples.any { abs(it) > .05f })
    }

    @Test fun `old sound settings survive and music can be saved separately`() {
        val json = GameRepository.json
        assertEquals(Preferences(sound = false), json.decodeFromString<Preferences>("""{"sound":false}"""))
        val musicOff = Preferences(music = false)
        assertEquals(musicOff, json.decodeFromString<Preferences>(json.encodeToString(musicOff)))
        assertTrue(musicOff.sound)
    }
}
