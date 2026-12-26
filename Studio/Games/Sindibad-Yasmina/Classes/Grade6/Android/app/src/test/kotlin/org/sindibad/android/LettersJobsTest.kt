package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.content.ArabicTopics
import org.sindibad.android.domain.*
import org.sindibad.android.domain.walk.*

class LettersJobsTest {
    private val player = Profile("p", "علي", Hero.Sindbad)

    @Test fun `the classroom needs all three residents of the sentence even when one role is already right`() {
        val topic = ArabicTopics.get(requireNotNull(LettersJob.Class.host.quest).topic)
        for (item in topic.questions) {
            assertNull(item.classDelivery(listOf(0, 1, -1)))
            assertNull(item.classDelivery(listOf(1, 1, 2)))
            for (verb in 0..2) for (noun in 0..2) {
                if (verb == noun) continue
                val seating = listOf(verb, noun, 3 - verb - noun)
                assertEquals(seating == listOf(0, 1, 2), item.accepts(requireNotNull(item.classDelivery(seating))))
            }
        }
    }

    @Test fun `the Arabic guardian draws only playable resident objects and charges each heart once`() {
        val topic = org.sindibad.android.content.Topics.get("guardian-arabic", 7)
        for (item in topic.questions) {
            val original = ArabicTopics.all.single { lesson -> lesson.questions.any { it.id == item.id } }
            assertNotNull(LettersJob.forTopic(original.id))
            val q = original.questions.single { it.id == item.id }
            assertEquals(q.choices, item.choices)
            assertEquals(q.answer, item.answer)
        }
        val scene = LessonSession.start("guard", player, topic, 7).beginWorkshop(topic)
        val item = scene.currentQuestion(topic)
        val miss = item.choices.indices.first { it !in item.answer }
        val lost = scene.workshopDrop(topic, item.id, listOf(miss))
        assertEquals(2, lost.hearts)
        assertEquals(1, lost.index)
        assertEquals(lost, lost.workshopDrop(topic, item.id, listOf(miss)))
        val won = scene.workshopDrop(topic, item.id, item.answer)
        assertEquals(80, won.guardianHealth)
        assertEquals(3, won.hearts)
    }

    @Test fun `the pictures match both opening pages and later pages use different sentences`() {
        val openings = mapOf(
            LettersJob.Story to listOf(listOf("البحرُ", "واسعٌ"), listOf("السفينةُ", "سريعةٌ")),
            LettersJob.Gate to listOf(listOf("كتبَ", "الطالبُ", "الدرسَ"), listOf("قرأتْ", "ياسمينةُ", "القصةَ")),
        )
        for ((job, illustrated) in openings) {
            val topic = ArabicTopics.get(requireNotNull(job.host.quest).topic)
            val bank = topic.questions.associateBy { it.id }
            repeat(24) { seed ->
                val run = LessonSession.start(topic.id, player, topic, seed).beginWorkshop(topic)
                val sentences = run.questionIds.map { bank.getValue(it).choices }
                assertEquals(illustrated, sentences.take(2))
                assertTrue(sentences.drop(2).none { it in illustrated })
            }
        }
    }

    @Test fun `every resident has a location and every scored room uses its own complete bank`() {
        assertEquals(lettersIsland.people.map { it.id }.toSet(), LettersJob.entries.map { it.resident }.toSet())
        assertEquals(10, LettersJob.entries.map { it.resident }.distinct().size)
        assertEquals(8, LettersJob.entries.count { it.host.quest != null })
        assertTrue(LettersJob.entries.all { it.cell in 0..8 })
        assertEquals(ArabicTopics.all.map { it.id }.toSet(), LettersJob.entries.mapNotNull { it.host.quest?.topic }.toSet())
        for (topic in ArabicTopics.all) {
            val job = requireNotNull(LettersJob.forTopic(topic.id))
            assertEquals(topic.id, job.host.quest?.topic)
            val scene = LessonSession.start(topic.id, player, topic, 451).beginWorkshop(topic)
            assertEquals(Phase.Question, scene.phase)
            assertEquals(topic.roundCount, scene.questionIds.size)
            assertEquals(topic.roundCount, scene.questionIds.toSet().size)
            if (topic.kind == ActivityKind.Word) assertEquals(topic.roundCount,
                scene.questionIds.map { id -> topic.questions.first { it.id == id }.choices }.distinct().size)
            topic.questions.forEach { q ->
                assertTrue(q.accepts(q.answer))
                when (job) {
                    LettersJob.Class, LettersJob.Verse, LettersJob.Gate -> {
                        assertEquals(3, q.choices.size)
                        assertTrue(q.answer.single() in 1..2)
                    }
                    LettersJob.Story -> assertEquals(2, q.choices.size)
                    LettersJob.Books, LettersJob.Mail -> assertTrue(q.stimulus.isNotEmpty() && q.choices.size == 3)
                    LettersJob.Press -> assertEquals(q.slots.size, q.answer.size)
                    LettersJob.Letters -> assertEquals(4, q.choices.size)
                    else -> fail<Unit>("guides should be unscored")
                }
            }
        }
    }

    @Test fun `a tray can be emptied out of order with no skipped or double credited books`() {
        val topic = ArabicTopics.get("arabic-plurals")
        var scene = LessonSession.start("s", player, topic, 7).beginWorkshop(topic)
        val original = scene.questionIds.toSet()
        val third = topic.questions.single { it.id == scene.questionIds[2] }
        scene = scene.workshopDrop(topic, third.id, third.answer)
        assertEquals(1, scene.index)
        assertEquals(third.id, scene.questionIds.first())
        assertEquals(1, scene.correct)
        assertEquals(scene, scene.workshopDrop(topic, third.id, third.answer))
        assertEquals(scene, scene.workshopDrop(topic, "unknown", listOf(0)))
        assertEquals(scene, scene.workshopDrop(topic, scene.questionIds[1], listOf(30)))
        assertEquals(original, scene.questionIds.toSet())
    }

    @Test fun `misplaced letters retain their first attempt status even after working on another letter`() {
        val topic = ArabicTopics.get("arabic-tenses")
        var scene = LessonSession.start("post", player, topic, 8).beginWorkshop(topic)
        val item = scene.currentQuestion(topic)
        val miss = listOf((item.answer.single() + 1) % 3)
        repeat(5) { scene = scene.workshopDrop(topic, item.id, miss) }
        assertFalse(scene.resolved)
        assertEquals(0, scene.index)
        assertEquals(listOf(item.id), scene.missed)
        val other = topic.questions.first { it.id == scene.questionIds[2] }
        scene = scene.workshopDrop(topic, other.id, other.answer)
        scene = scene.workshopDrop(topic, item.id, item.answer)
        assertEquals(2, scene.index)
        assertEquals(1, scene.correct)
        assertEquals(listOf(item.id), scene.missed)
    }

    @Test fun `the press supports moving swapping and undoing blocks without duplicate type`() {
        val slots = listOf(-1, -1, -1).placeType(3, 0, 0..4).placeType(0, 1, 0..4)
        assertEquals(listOf(0, 3, -1), slots.placeType(3, 1, 0..4))
        assertEquals(listOf(-1, 0, 3), slots.placeType(3, 2, 0..4))
        assertEquals(slots, slots.placeType(7, 2, 0..4))
        assertEquals(slots, slots.placeType(3, 5, 0..4))
    }

    @Test fun `all eight workshops finish on the same reward and replay path as their topics`() {
        for (topic in ArabicTopics.all) {
            var scene = LessonSession.start(topic.id, player, topic, 231).beginWorkshop(topic)
            repeat(topic.roundCount) {
                val task = scene.currentQuestion(topic)
                scene = scene.workshopDrop(topic, task.id, task.answer)
            }
            assertTrue(scene.finished)
            assertEquals(topic.roundCount, scene.correct)
            assertEquals(3, starsFor(scene.correct, topic.roundCount))
            val store = GameStore(activeId = "p", profiles = listOf(player)).complete(scene)
            assertEquals(3, store.active!!.topics.getValue(topic.id).stars)
            assertEquals(store, store.complete(scene))
        }
    }
}
