package org.sindibad.android.domain.walk

import org.sindibad.android.domain.*
import kotlin.random.Random

/** Location of each playable scene in the three-by-three illustration atlas. */
internal enum class LettersJob(val resident: String, val cell: Int) {
    Books("bookseller", 0), Story("storyteller", 1), Gate("calligrapher", 2),
    Class("teacher", 3), Verse("poet", 4), Mail("postman", 5), Letters("scribe", 6),
    Press("printer", 7), Fishing("fisher", 8), Necklace("kid", 8);

    val host get() = lettersIsland.people.first { it.id == resident }

    companion object {
        fun forTopic(topic: String) = entries.firstOrNull { it.host.quest?.topic == topic }
    }
}

/** A tray may be emptied in any order. Only a completed physical action counts as an attempt.
 * A missed object stays in play until repaired, retaining the original first-try score. */
internal fun LessonSession.workshopDrop(topic: Topic, objectId: String, response: List<Int>): LessonSession {
    if (phase != Phase.Question || finished || topicId != topic.id || resolved) return this
    val at = questionIds.indexOf(objectId)
    val traySize = if (topic.kind == ActivityKind.Sort) 3 else 1
    if (at !in index until minOf(questionIds.size, index + traySize)) return this
    val q = topic.questions.firstOrNull { it.id == objectId } ?: return this
    if (!q.valid(response) || response.distinct().size != response.size) return this
    val order = questionIds.toMutableList().apply { add(index, removeAt(at)) }
    // A guardian delivery costs one heart on a miss, exactly once, and changes rooms.
    if (guardian) return if (topicId == "guardian-arabic") submit(response, topic).advance() else this
    val next = copy(questionIds = order, attempts = if (objectId in missed) 1 else 0,
        lastCorrect = null, selection = emptyList()).submit(response, topic)
    return if (next.lastCorrect == true) next.advance()
    else next.copy(resolved = false, attempts = 1, selection = emptyList())
}

/** Keep the resident's sampled material, with one different sentence on each new page. */
internal fun LessonSession.beginWorkshop(topic: Topic): LessonSession {
    if (topic.id != topicId || finished) return this
    if (phase == Phase.Question && (index > 0 || resolved || attempts > 0)) return if (resolved) advance() else this
    if (reviewing) return returnToQuestion().beginWorkshop(topic)
    if (topic.kind != ActivityKind.Word) return copy(phase = Phase.Question)
    val bank = topic.questions.associateBy { it.id }
    val seen = mutableSetOf<List<String>>()
    val opening = when (LettersJob.forTopic(topic.id)) {
        LettersJob.Story, LettersJob.Gate -> listOf("0", "1").mapNotNull { row ->
            topic.questions.firstOrNull { it.id.endsWith("-$row-$row") }?.id
        }
        else -> emptyList()
    }
    val pages = (opening + questionIds + topic.questions.shuffled(Random(seed)).map { it.id })
        .filter { seen.add(bank.getValue(it).choices) }.take(questionIds.size)
    return copy(phase = Phase.Question, questionIds = if (pages.size == questionIds.size) pages else questionIds)
}

internal fun Question.workshopLine(): String = when (id) {
    "five-0" -> "هذه رسالة الأفعال الخمسة. اختمها بفعل مضارع متصل بواو الجماعة."
    "five-1" -> "سجّل في الدفتر علامة رفع الأفعال الخمسة."
    "five-2" -> "اختم سجلّ النصب والجزم بالعلامة المناسبة للأفعال الخمسة."
    "five-6" -> "أنتما تدرسان بجدّ. ضع علامة رفع «تدرسان» في خانة الختم."
    "five-7" -> "أرسِل إلى دُرج الاستثناء الوزن الذي لا ينتمي إلى الأفعال الخمسة."
    else -> prompt
}

/** A partial line of type can be rearranged, including swapping two already set pieces. */
internal fun List<Int>.placeType(piece: Int, slot: Int, available: IntRange): List<Int> {
    if (piece !in available || slot !in indices) return this
    val previous = indexOf(piece)
    return toMutableList().apply {
        if (previous >= 0) this[previous] = this[slot]
        this[slot] = piece
    }
}


/** The two existing lesson variants score different roles. Both now require the
 * whole sentence, including the linking verb. Never credit a partly correct room. */
internal fun Question.classDelivery(desks: List<Int>): List<Int>? {
    if (choices.size != 3 || desks.sorted() != listOf(0, 1, 2)) return null
    val role = answer.single()
    if (desks.indices.all { desks[it] == it }) return answer
    return listOf(desks.first { it != role })
}
