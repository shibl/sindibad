package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.content.Topics
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.domain.GameStore
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.islands
import org.sindibad.android.domain.walk.Spot
import org.sindibad.android.domain.walk.WalkProgress
import org.sindibad.android.domain.walk.lettersIsland
import org.sindibad.android.domain.walk.spot
import org.sindibad.android.ui.opening.PortGeometry
import org.sindibad.android.ui.opening.PortTime
import org.sindibad.android.ui.opening.openingChart
import java.io.File
import kotlin.random.Random

class OpeningParityTest {
    @Test fun `voyage chart covers all grades and all playable regions`() {
        assertEquals((1..12).toList(), openingChart.voyages.map { it.grade })
        assertEquals(listOf(6), openingChart.voyages.filter { it.open }.map { it.grade })
        islands.forEach { assertTrue(it.id in openingChart.stops, it.id) }
        assertEquals("Letters Island", openingChart.stops.getValue("arabic").name.en)
    }

    @Test fun `port scenery switches at the browser hour boundaries`() {
        assertEquals(listOf(PortTime.Night, PortTime.Day, PortTime.Day, PortTime.Sunset, PortTime.Sunset, PortTime.Night),
            listOf(5, 6, 15, 16, 18, 19).map { PortTime.forHour(it) })
        assertEquals(335.4f, PortGeometry(390f, 844f).boatWidth, .01f)
    }

    @Test fun `old saves skip the new intro and keep migration defaults`() {
        val legacy = GameRepository.json.decodeFromString<GameStore>("""{"activeId":"old","profiles":[{"id":"old","name":"Old save","hero":"Sindbad"}]}""")
        assertTrue(legacy.active!!.introSeen)
        assertEquals(WalkProgress(), legacy.active!!.lettersWalk)
        assertEquals(GameLanguage.Arabic, legacy.language)
        val child = Profile("new", "New player", Hero.Yasmina, introSeen = false,
            lettersWalk = WalkProgress(letters = setOf("ع"), pearls = setOf(0, 2), puzzles = setOf("word-bridge"), chests = setOf("garden-chest")))
        val current = GameStore(activeId = child.id, profiles = listOf(child), language = GameLanguage.English)
        assertEquals(current, GameRepository.json.decodeFromString<GameStore>(GameRepository.json.encodeToString(current)))
    }

    @Test fun `walkable map contains every original villager and their native lesson`() {
        val map = lettersIsland
        val from = map.spawn.spot()
        val fresh = WalkProgress()
        assertEquals(24, map.columns)
        assertEquals(36, map.rows)
        assertTrue(map.canWalk(from, fresh))
        assertFalse(map.canWalk(Spot(0.5, 0.5), fresh))
        assertEquals("أبجديتنا", map.tokens.joinToString(""))
        for (person in map.people) {
            person.quest?.let { assertEquals(it.topic, Topics.get(it.topic, 42).id) }
            val destination = person.at.spot()
            val path = requireNotNull(map.route(from, destination, fresh, 1.55)) { "No path to ${person.id}" }
            assertTrue(path.all { map.canWalk(it, fresh) }, person.id)
            assertTrue((path.lastOrNull() ?: from).distance(destination) < 1.55, person.id)
        }
        val gate = map.objects.single { it.kind == "gate" }
        assertFalse(map.gateOpen(gate, fresh))
        val finalLetter = map.people.single { it.id == gate.opens }.quest!!.letter!!
        val unlocked = WalkProgress(letters = setOf(finalLetter))
        assertTrue(map.gateOpen(gate, unlocked))
        val monument = map.objects.single { it.kind == "monument" }.at.spot()
        assertNull(map.route(from, monument, fresh, 1.55))
        assertNotNull(map.route(from, monument, unlocked, 1.55))
    }

    @Test fun `only the next villager talks until the story is complete`() {
        val island = lettersIsland
        var progress = WalkProgress()
        val order = listOf("storyteller", "bookseller", "calligrapher")
        for (id in order) {
            assertEquals(id, island.nextPerson(progress)?.id)
            assertEquals(listOf(id), island.people.filter { island.canTalk(it, progress) }.map { it.id })
            progress = progress.copy(rewarded = progress.rewarded + id)
        }
        assertEquals(5, island.people.count { it.quest != null && it.id !in progress.rewarded })
        assertNotNull(island.nextPerson(progress))
        assertFalse(island.restored(progress.copy(monument = true)).monument)
        val all = island.people.filter { it.quest != null }.map { it.id }.toSet()
        val full = island.restored(progress.copy(rewarded = all, monument = true))
        assertEquals(island.tokens.toSet(), full.letters)
        assertTrue(full.monument)
        assertNull(island.nextPerson(full))
        assertTrue(island.people.all { island.canTalk(it, progress) })
        assertEquals("storyteller", island.nextPerson(WalkProgress(rewarded = setOf("calligrapher")))?.id)
    }

    @Test fun `bridge uses each sentence's three grammar roles on crossable stones`() {
        val bridge = lettersIsland.puzzles.single()
        repeat(10) { seed ->
            val deal = bridge.deal(Random(seed))
            assertEquals(9, deal.size)
            val words = deal.filter { it.correct }.sortedBy { it.row }.map { it.word }
            assertTrue(words in bridge.sentences)
            assertTrue(deal.all { lettersIsland.canWalk(it.at, WalkProgress()) })
        }
        val assets = File("src/main/assets/png/walk")
        assertTrue((lettersIsland.artwork.keys + "ground-arabic").all { assets.resolve("$it.png").isFile })
    }
}
