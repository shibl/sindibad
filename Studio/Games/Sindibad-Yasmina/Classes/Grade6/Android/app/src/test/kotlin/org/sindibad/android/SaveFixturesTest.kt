package org.sindibad.android

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.sindibad.android.content.MathTopics
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.*
import org.sindibad.android.domain.art.Artwork
import org.sindibad.android.domain.art.ArtworkCodec
import org.sindibad.android.domain.art.EaselMode
import org.sindibad.android.domain.art.EaselStroke
import org.sindibad.android.domain.art.Easel
import java.io.File

/**
 * Release readiness (#15): the DataStore document `game.v1` written by every earlier version still opens.
 * Each fixture in test/resources/saves is the shape that version's Profile encoded (encodeDefaults = true, so
 * every field it had is present and the later ones are absent): 0.2/0.3 had no farm, 0.4 the first barn and word
 * book, 0.5 the farm scene's runs, 0.6 island quests, 0.7 stickers, 0.8 the atlas visits, 0.9 the English word
 * book fields, 0.10 and 0.11 the easel's drawings.
 */
class SaveFixturesTest {
    @TempDir lateinit var dir: File

    private fun fixture(version: String) =
        requireNotNull(javaClass.getResource("/saves/game-v$version.json")) { "no fixture for $version" }.readText()

    @ParameterizedTest
    @ValueSource(strings = ["0.2", "0.3", "0.4", "0.5", "0.6", "0.7", "0.8", "0.9", "0.10", "0.11"])
    fun `every earlier version's save decodes and keeps its progress`(version: String) {
        val store = GameRepository.decode(fixture(version))
        assertEquals(1, store.version)
        assertEquals(listOf("one", "two"), store.profiles.map { it.id })
        val p = store.active!!
        assertEquals(Hero.Sindbad, p.hero)
        assertEquals(40, p.pearls)
        assertEquals(Preferences(sound = false, haptics = true, calm = true, largeText = true), p.preferences)
        assertEquals(3, p.topics.getValue("arabic-fael-mafool").stars)
        assertEquals(setOf("sail-gold"), p.owned)
        assertEquals("sail-gold", p.style["sail"])
        val minor = version.substringAfter('.').toInt()
        if (minor >= 4) {
            assertEquals(12, p.barn.coins)
            assertEquals("hello", p.wordBook.single().en)
            assertEquals(listOf(0, 1, 2, 3), p.gallery["old-painting"])
        } else assertEquals(Barn(), p.barn)
        if (minor >= 5) assertEquals(1, p.barn.runs.getValue("plot-0").misses) else assertTrue(p.barn.runs.isEmpty())
        assertEquals(if (minor >= 6) listOf("scale") else emptyList<String>(), p.islandQuests["music"].orEmpty())
        assertEquals(if (minor >= 7) listOf("newton") else emptyList<String>(), p.stickers)
        assertEquals(if (minor >= 8) listOf("SY", "LB") else emptyList<String>(), p.atlasVisited)
        assertEquals(if (minor >= 9) 4 else 0, p.wordCardsBest)
        assertEquals(if (minor >= 10) 1 else 0, p.artworks.size)
        if (minor >= 10) assertNotNull(ArtworkCodec.decode(p.artworks.single().data))
        // Re-encoding with today's shape and decoding again changes nothing.
        assertEquals(store, GameRepository.decode(GameRepository.json.encodeToString(store)))
    }

    @ParameterizedTest
    @ValueSource(strings = ["0.2", "0.4", "0.5", "0.9", "0.11"])
    fun `rewards stay idempotent on a migrated save`(version: String) {
        val store = GameRepository.decode(fixture(version))
        val topic = MathTopics.all.first()
        var session = LessonSession.start("migrated-run", store.active!!, topic, 0)
        repeat(topic.cards.size) { session = session.nextCard(topic) }
        while (!session.finished) session = session.submit(session.currentQuestion(topic).answer, topic).advance()
        val once = store.complete(session)
        assertTrue(once.active!!.pearls > 40, "a first finish pays pearls")
        assertEquals(once, once.complete(session), "saving the same run again changes nothing")
        assertEquals(store.profiles[1], once.profiles[1], "the other profile is untouched")
    }

    @Test fun `volume settings survive serialization and old profiles retain full volume`() {
        val changed = Preferences(soundVolume = .25f, musicVolume = .6f)
        val encoded = GameRepository.json.encodeToString(changed)
        assertEquals(changed, GameRepository.json.decodeFromString<Preferences>(encoded))
        val older = GameRepository.json.decodeFromString<Preferences>("""{"sound":true,"music":true}""")
        assertEquals(1f, older.soundVolume)
        assertEquals(1f, older.musicVolume)
    }

    @Test fun `corrupt or foreign saves are refused, never silently replaced`() {
        val good = fixture("0.11")
        val bad = listOf(
            good.substring(0, good.length / 2), // cut off mid-write
            good.replace("\"version\": 1", "\"version\": 2"), // a newer app's save
            good.replace("\"pearls\": 40", "\"pearls\": -1"),
            good.replace("\"stars\": 3", "\"stars\": 9"),
            good.replace("\"activeId\": \"one\"", "\"activeId\": \"nobody\""),
            good.replace("\"id\": \"two\"", "\"id\": \"one\""),
            "",
            "null",
        )
        for (raw in bad) assertThrows(Exception::class.java, { GameRepository.decode(raw) }, raw.take(60))
    }

    @Test fun `a corrupt document is left on disk when an update fails`() = runTest {
        val file = File(dir, "corrupt.preferences_pb")
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try {
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val broken = fixture("0.11").replace("\"pearls\": 40", "\"pearls\": -1")
            store.edit { it[stringPreferencesKey("game.v1")] = broken }
            val repository = GameRepository(store)
            assertThrows(Exception::class.java) { kotlinx.coroutines.runBlocking { repository.states.first() } }
            assertThrows(Exception::class.java) { kotlinx.coroutines.runBlocking { repository.update { GameStore() } } }
            assertEquals(broken, store.data.first()[stringPreferencesKey("game.v1")], "the child's data is kept for repair")
        } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
    }

    /**
     * The save size budget (docs/RELEASE-READINESS.md): the whole document is rewritten on every farm tap, so a
     * full profile must stay small. The heaviest parts are the 12 easel drawings (at most 2,400 points each) and the
     * word book and the missed-question lists (at most 30 ids per topic). Budget: 384 KB per profile at every
     * limit at once (about 150 topics, 12 full drawings, 300 words), 1.5 MB for four such profiles. A real child's save
     * is far smaller; see docs/RELEASE-READINESS.md for the measured numbers.
     */
    @Test fun `a profile at every limit stays within the save size budget`() {
        val full = (0 until Easel.MAX_WORKS).map { w ->
            val strokes = (0 until 24).map { s ->
                EaselStroke(s % Easel.COLORS.size, s % 3, false, EaselMode.entries[s % EaselMode.entries.size],
                    List(Easel.MAX_POINTS / 24) { i -> (i * 37 % 4096) / 4095f to (i * 53 % 4096) / 4095f })
            }
            Artwork("easel-$w", ArtworkCodec.encode(strokes))
        }
        val words = (0 until 300).map { Vocabulary("word$it", "كلمة $it", "This is the sentence for word number $it.", "pic$it", "quest${it % 24}") }
        val topics = (0 until 150).associate { "island-topic-$it" to TopicRecord(3, 1f, 9, List(30) { q -> "island-topic-$it-$q" }) }
        val profile = Profile("p", "مغامر طويل الاسم", Hero.Yasmina, topics = topics, pearls = 9999,
            completedSessions = List(128) { java.util.UUID.randomUUID().toString() }, wordBook = words, artworks = full,
            islandQuests = mapOf("music" to List(10) { "q$it" }, "science" to List(17) { "q$it" }, "social" to List(25) { "q$it" },
                "art" to List(25) { "q$it" }, "english" to List(24) { "q$it" }),
            stickers = List(54) { "sticker-$it" }, atlasVisited = List(173) { "C$it" }, englishSeen = List(24) { "q$it" })
        val one = GameRepository.json.encodeToString(GameStore(activeId = "p", profiles = listOf(profile))).toByteArray().size
        val four = GameRepository.json.encodeToString(GameStore(activeId = "p0",
            profiles = List(4) { profile.copy(id = "p$it") })).toByteArray().size
        println("save size at the limits: one profile $one bytes, four profiles $four bytes")
        assertTrue(one < 384 * 1024, "one full profile is $one bytes")
        assertTrue(four < 1536 * 1024, "four full profiles are $four bytes")
        assertTrue(full.all { it.data.length <= 4 + 24 * 5 + Easel.MAX_POINTS * 4 })
    }
}
