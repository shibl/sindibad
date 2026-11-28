package org.sindibad.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.sindibad.android.content.Places
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.FarmBook
import java.io.File

/** resources/islands/places.json (tools/import-places.mjs): the six 3D islands' layouts. */
class PlacesTest {
    private val models = File("../../Shared/Art/models")

    @Test fun `the six quest islands load, each once`() {
        assertEquals(listOf("farm", "music", "science", "social", "art", "english"), Places.all.map { it.region })
        assertEquals(listOf("farm", "tunes", "lab", "atlas", "studio", "english"), Places.all.map { it.key })
        for (isle in Places.all) {
            assertTrue(isle.places.isNotEmpty(), isle.region)
            assertEquals(isle.places.size, isle.places.map { it.id }.toSet().size, "${isle.region}: a place twice")
            assertTrue(isle.title.isNotBlank())
            assertTrue(isle.paths.isNotEmpty() && isle.paths.all { it.size >= 2 && it.all { p -> p.size == 3 } }, "${isle.region}: paths")
            assertEquals(3, isle.look.sea.size)
            assertEquals(2, isle.look.fog.size)
            assertEquals(2, isle.camera.fov.size)
            assertEquals(2, isle.camera.dist.size)
            assertTrue(isle.camera.min < isle.camera.max)
            assertTrue(isle.camera.bounds.zMin < isle.camera.bounds.zMax)
        }
        assertEquals(null, Places.of("arabic"))
        assertEquals("lab", Places.of("science")?.key)
    }

    @Test fun `every model an island draws is a shared GLB`() {
        for (isle in Places.all) for (m in isle.models) {
            assertTrue(File(models, "$m.glb").isFile, "${isle.region}: no Shared/Art/models/$m.glb")
            assertTrue(m.startsWith("${isle.key}/"), "${isle.region}: $m is another island's model")
        }
        // The farm's ground is drawn natively, as the web does; the others stand on their terrain model.
        for (isle in Places.all) assertEquals(isle.region == "farm", isle.terrain == null && isle.ground != null, isle.region)
    }

    @Test fun `every place maps to real quests of its island, and every quest to one place`() {
        for (isle in Places.all) {
            val topics = isle.places.flatMap { it.topics }
            assertEquals(topics.size, topics.toSet().size, "${isle.region}: a lesson at two places")
            for (t in topics) assertTrue(t.startsWith("${isle.region}-"), "${isle.region}: $t")
            if (isle.region == "farm") {
                assertEquals(FarmBook.book.quests.map { it.topic }.toSet(), topics.toSet())
                for (p in isle.places) {
                    val quests = FarmBook.book.quests.filter { it.topic in p.topics }
                    if (p.id == "fields") assertTrue(quests.all { it.crop }) else assertTrue(quests.all { it.place == p.id }, p.id)
                    assertEquals(p.topics.isEmpty(), p.workshop, p.id)
                }
                continue
            }
            val book = QuestBooks.get(isle.region)
            assertEquals(book.stations.map { it.id }.toSet(), isle.places.map { it.id }.toSet(), "${isle.region}: stations")
            assertEquals(book.quests.map { it.topic }.toSet(), topics.toSet(), "${isle.region}: quests")
            for (p in isle.places) {
                assertEquals(book.questsAt(p.id).map { it.topic }, p.topics, "${isle.region}/${p.id}: lessons or their order")
                assertEquals(book.stations.first { it.id == p.id }.name, p.name)
                assertNotNull(p.model, p.id)
            }
            for (t in topics) assertNotNull(Topics.inRegion(isle.region).firstOrNull { it.id == t }, "$t is not a lesson")
        }
    }

    @Test fun `places stand on the island, on their terrace, and labels sit above them`() {
        for (isle in Places.all) for (p in isle.places) {
            val b = isle.isle
            assertTrue(p.x in b.cx - b.hx..b.cx + b.hx && p.z in b.cz - b.hz..b.cz + b.hz, "${isle.region}/${p.id} is off the island")
            assertEquals(isle.levelAt(p.z), p.y, 1e-6, "${isle.region}/${p.id}: not on its terrace")
            assertTrue(p.r > 1 && p.height > 0.5, "${isle.region}/${p.id}: r ${p.r}, height ${p.height}")
        }
    }

    @Test fun `levelAt steps up the terraces as the web's does`() {
        val lab = Places.of("science")!!
        assertEquals(0.9, lab.levelAt(20.0))
        assertEquals(2.1, lab.levelAt(11.0))
        assertEquals(3.3, lab.levelAt(-13.0))
        assertEquals(4.6, lab.levelAt(-40.0))
        assertEquals(0.0, Places.of("farm")!!.levelAt(3.0))
    }
}
