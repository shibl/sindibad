package org.sindibad.android.domain

import kotlin.random.Random
import kotlinx.serialization.Serializable

@Serializable
enum class Hero(val arabic: String, val asset: String) {
    Sindbad("سندباد", "sindbad"), Yasmina("ياسمينة", "yasmina")
}

@Serializable
enum class GameLanguage { Arabic, English }

@Serializable
data class Preferences(
    val sound: Boolean = true, val haptics: Boolean = true, val calm: Boolean = false, val largeText: Boolean = false,
    val music: Boolean = true,
    val soundVolume: Float = 1f, val musicVolume: Float = 1f,
)

@Serializable
data class TopicRecord(val stars: Int = 0, val best: Float = 0f, val plays: Int = 0, val missed: List<String> = emptyList())

/** The school years this game is for. */
val GRADES = 1..6

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val hero: Hero,
    val topics: Map<String, TopicRecord> = emptyMap(),
    val pearls: Int = 0,
    val preferences: Preferences = Preferences(),
    val completedSessions: List<String> = emptyList(),
    val guardians: Set<String> = emptySet(),
    val owned: Set<String> = emptySet(),
    val style: Map<String, String> = emptyMap(),
    val barn: Barn = Barn(),
    val certificateEarned: Boolean = false,
    val wordBook: List<Vocabulary> = emptyList(),
    val gallery: Map<String, List<Int>> = emptyMap(),
    /** Quests finished at least once, per island (music: one golden note each). */
    val islandQuests: Map<String, List<String>> = emptyMap(),
    /** Islands whose helper has already said hello. */
    val helpersMet: Set<String> = emptySet(),
    /** The sticker book: sticker ids in the order they were earned (web: save.stickers, core/stickers.ts). */
    val stickers: List<String> = emptyList(),
    /** Countries whose atlas card was opened on the globe, ISO ids in the order visited (web: save.world.atlas.visited). */
    val atlasVisited: List<String> = emptyList(),
    /** English quests opened, in the order opened (web: save.world.english.seen): their words fill the word book. */
    val englishSeen: List<String> = emptyList(),
    /** The word book's flash cards: the longest run of right cards (web: save.world.english.best). */
    val wordCardsBest: Int = 0,
    /** «مرسمي»: drawings saved on this device, oldest first (Artwork's compact strokes; the web keeps none). */
    val artworks: List<org.sindibad.android.domain.art.Artwork> = emptyList(),
    /** Existing profiles have already sailed. Only a new player gets the opening story once. */
    val introSeen: Boolean = true,
    /** The star won in the playable opening, on top of the lessons' stars. */
    val firstStar: Boolean = false,
    /** The school year the child chose, one of [GRADES]. Older saves have none, and the game asks once. */
    val grade: Int? = null,
    val curriculum: CurriculumProgress = CurriculumProgress(),
    val lettersWalk: org.sindibad.android.domain.walk.WalkProgress = org.sindibad.android.domain.walk.WalkProgress(),
) {
    val totalStars get() = topics.values.sumOf { it.stars } + if (firstStar) 1 else 0
    /** Nothing left to ask before the sea. */
    val readyToSail get() = introSeen && grade != null
    fun starsIn(region: String) = topics.filterKeys { it.startsWith("$region-") || (region == "treasure" && it == "review-treasure") }.values.sumOf { it.stars }
}

@Serializable
data class GameStore(
    val version: Int = 1, val activeId: String? = null, val profiles: List<Profile> = emptyList(),
    val language: GameLanguage = GameLanguage.Arabic,
) {
    val active get() = profiles.find { it.id == activeId }
    fun updateProfile(id: String, update: (Profile) -> Profile): GameStore {
        require(profiles.any { it.id == id }) { "Unknown profile" }
        return copy(profiles = profiles.map { if (it.id == id) update(it) else it })
    }
    fun complete(session: LessonSession): GameStore {
        require(session.finished)
        return updateProfile(session.profileId) { p ->
            if (session.id in p.completedSessions) p else if (session.guardian) {
                val region = session.topicId.removePrefix("guardian-")
                val won = session.guardianHealth == 0
                p.copy(
                    pearls = p.pearls + if (won) { if (region in p.guardians) 5 else 20 } else 0,
                    guardians = if (won) p.guardians + region else p.guardians,
                    completedSessions = (p.completedSessions + session.id).takeLast(128),
                )
            } else {
                val stars = starsFor(session.correct, session.questionIds.size)
                p.record(session.topicId, session.correct, session.questionIds.size, session.questionIds, session.missed).copy(
                    completedSessions = (p.completedSessions + session.id).takeLast(128),
                    certificateEarned = p.certificateEarned || (session.topicId == "review-treasure" && stars >= 1),
                )
            }
        }
    }
}

/** Best stars and score stay; new stars give 5 pearls each; missed questions come back first next time. */
fun Profile.record(topicId: String, correct: Int, total: Int, asked: List<String>, missedNow: List<String>): Profile {
    val prev = topics[topicId] ?: TopicRecord()
    val stars = starsFor(correct, total)
    val missed = (prev.missed - asked.toSet() + missedNow).distinct().takeLast(30)
    return copy(
        pearls = pearls + (stars - prev.stars).coerceAtLeast(0) * 5,
        topics = topics + (topicId to TopicRecord(
            stars = maxOf(prev.stars, stars),
            best = maxOf(prev.best, if (total == 0) 0f else correct.toFloat() / total),
            plays = prev.plays + 1, missed = missed,
        )),
    )
}

fun starsFor(correct: Int, total: Int): Int {
    require(correct >= 0 && total >= 0 && correct <= total)
    return starsForRatio(correct.toDouble(), total.toDouble())
}

/** Stars for a score that may be fractional (a quest step scores the share of its parts right first try). */
fun starsForRatio(ok: Double, total: Double): Int {
    require(ok >= 0 && total >= 0 && ok <= total + 1e-9)
    if (total == 0.0) return 0
    val ratio = ok / total + 1e-9
    return when { ratio >= .9 -> 3; ratio >= .7 -> 2; ratio >= .5 -> 1; else -> 0 }
}

/** A quest's result for its topic: like [record], best stars and score stay, new stars give 5 pearls each. */
fun Profile.recordScore(topicId: String, ok: Double, total: Double): Profile {
    val prev = topics[topicId] ?: TopicRecord()
    val stars = starsForRatio(ok, total)
    return copy(
        pearls = pearls + (stars - prev.stars).coerceAtLeast(0) * 5,
        topics = topics + (topicId to prev.copy(
            stars = maxOf(prev.stars, stars),
            best = maxOf(prev.best, if (total == 0.0) 0f else (ok / total).toFloat().coerceIn(0f, 1f)),
            plays = prev.plays + 1,
        )),
    )
}

data class Island(
    val id: String, val name: String, val subject: String, val art: String,
    val color: Long, val nativeReady: Boolean = false,
)

val islands = listOf(
    Island("arabic", "جزيرة الحروف", "اللغة العربية", "letters", 0xFFD0507E, nativeReady = true),
    Island("farm", "مزرعتي السعيدة", "التربية الزراعية", "farm", 0xFF6AA84F, nativeReady = true),
    Island("music", "جزيرة الأنغام", "التربية الموسيقية", "music", 0xFF8A63C9, nativeReady = true),
    Island("math", "جزيرة الأرقام", "الرياضيات", "numbers", 0xFFC7373F, nativeReady = true),
    Island("art", "جزيرة الألوان", "التربية الفنية", "palette", 0xFFE2543A, nativeReady = true),
    Island("science", "جزيرة العلوم", "العلوم", "science", 0xFF2F8A5F, nativeReady = true),
    Island("social", "جزيرة الأطلس", "الدراسات الاجتماعية", "atlas", 0xFFC98D1C, nativeReady = true),
    Island("english", "جزيرة Hello", "اللغة الإنكليزية", "english", 0xFF2F6FD0, nativeReady = true),
    Island("treasure", "جزيرة الكنز", "مراجعة شاملة", "treasure", 0xFFE0A93A, nativeReady = true),
)

// A single optional stop with two book tracks. Neither changes the core star totals or certificate gates.
internal val sailingIslands = islands.filterNot { it.id == "farm" }

/**
 * A word kept in the child's word book. Saves before 0.9.0 hold only en, ar and sentence; [pic] and [quest] (the
 * English quest it comes from) are filled for words saved since, and looked up in the book for older ones.
 */
@Serializable
data class Vocabulary(val en: String, val ar: String, val sentence: String, val pic: String? = null, val quest: String? = null)

@Serializable
data class LearnCard(val title: String, val text: String, val example: List<String> = emptyList(), val labels: List<String> = emptyList(), val art: List<String> = emptyList(), val tools: List<String> = emptyList(), val requiredTools: List<String> = emptyList(), val notes: List<String> = emptyList(),
    val options: List<String> = emptyList(), val response: String = "", val sequence: List<String> = emptyList(),
    val feedback: String = "", val clue: String = "", val words: List<Vocabulary> = emptyList(), val spoken: String = "")
enum class ActivityKind { Word, Sort, Choice, Build, NumberLine, Angle, Fill, Market }
data class NumberControl(val min: Double, val max: Double, val ticks: Int, val acceptable: IntRange? = null) {
    init { require(min.isFinite() && max.isFinite() && min < max && ticks in 1..1000) }
    fun value(index: Int) = min + (max - min) * index / ticks
    fun label(index: Int): String {
        val v = value(index)
        return if (v % 1.0 == 0.0) v.toInt().toString().replace('-', '−')
        else java.math.BigDecimal.valueOf(v).setScale(3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('-', '−')
    }
}
data class Question(
    val id: String, val prompt: String, val choices: List<String>, val answer: List<Int>,
    val hint: String, val explanation: String, val stimulus: String = "",
    val slots: List<String> = emptyList(),
    val art: List<String> = emptyList(), val number: NumberControl? = null,
) {
    fun valid(answer: List<Int>) = if (number != null) answer.size == 1 && answer[0] in 0..number.ticks
        else answer.size == this.answer.size && answer.all { it in choices.indices }
    fun accepts(answer: List<Int>) = valid(answer) &&
        (number?.acceptable?.let { answer.single() in it } ?: (answer == this.answer))
    fun numberLabel(index: Int): String = when {
        id.startsWith("math-fractions-line-") -> "$index/${(number!!.ticks / (number.max - number.min)).toInt()}"
        id.startsWith("math-equivalent-") -> "$index/${number!!.ticks}"
        else -> requireNotNull(number).label(index)
    }
    fun answerText() = if (number != null) numberLabel(answer.single())
        else answer.joinToString(" ") { choices[it] }
}
data class Topic(
    val id: String, val title: String, val blurb: String, val kind: ActivityKind,
    val cards: List<LearnCard>, val questions: List<Question>, val roundCount: Int,
) {
    init {
        require(cards.isNotEmpty() && questions.size >= roundCount && roundCount > 0)
        require(questions.map { it.id }.distinct().size == questions.size)
        require(questions.all { q ->
            (q.number != null || q.choices.size >= 2) && q.answer.isNotEmpty() && q.accepts(q.answer) &&
                q.hint.isNotBlank() && q.explanation.isNotBlank() &&
                (kind != ActivityKind.Build || q.answer.size == q.slots.size)
        })
    }
}

@Serializable
enum class Phase { Learn, Question, Result }

/** Immutable session state; UI recomposition cannot advance or award a lesson. */
@Serializable
data class LessonSession(
    val id: String, val profileId: String, val topicId: String,
    val questionIds: List<String>, val seed: Int,
    val phase: Phase = Phase.Learn, val cardIndex: Int = 0,
    val reviewing: Boolean = false, val index: Int = 0,
    val attempts: Int = 0, val resolved: Boolean = false,
    val correct: Int = 0, val missed: List<String> = emptyList(),
    val selection: List<Int> = emptyList(), val lastCorrect: Boolean? = null,
    val payment: List<Int> = emptyList(),
    val guardianHealth: Int = 100, val hearts: Int = 3, val streak: Int = 0,
) {
    val finished get() = phase == Phase.Result
    val guardian get() = topicId.startsWith("guardian-")
    fun nextCard(topic: Topic): LessonSession {
        require(phase == Phase.Learn)
        return if (cardIndex + 1 < topic.cards.size) copy(cardIndex = cardIndex + 1)
        else copy(phase = Phase.Question, reviewing = false)
    }
    fun review() = if (phase == Phase.Question) copy(phase = Phase.Learn, cardIndex = 0, reviewing = true) else this
    fun returnToQuestion() = if (reviewing) copy(phase = Phase.Question, reviewing = false) else this
    fun choose(choice: Int, topic: Topic): LessonSession {
        if (phase != Phase.Question || resolved) return this
        val q = currentQuestion(topic)
        if (choice !in q.choices.indices) return this
        return if (topic.kind == ActivityKind.Build) {
            if (choice in selection) copy(selection = selection - choice, lastCorrect = null)
            else if (selection.size < q.answer.size) copy(selection = selection + choice, lastCorrect = null) else this
        } else submit(listOf(choice), topic)
    }
    fun selectNumber(index: Int, topic: Topic): LessonSession {
        val n = currentQuestion(topic).number ?: return this
        if (phase != Phase.Question || resolved) return this
        return copy(selection = listOf(index.coerceIn(0, n.ticks)), lastCorrect = null)
    }
    fun pay(coin: Int, add: Boolean, topic: Topic): LessonSession {
        if (phase != Phase.Question || resolved || topic.kind != ActivityKind.Market || coin !in coins) return this
        val next = if (add) payment + coin else payment.toMutableList().apply { remove(coin) }
        if (next.size > 200 || next.sum() > 1000) return this
        return copy(payment = next, selection = listOf(next.sum()), lastCorrect = null)
    }
    fun submit(answer: List<Int>, topic: Topic): LessonSession {
        if (phase != Phase.Question || resolved) return this
        val q = currentQuestion(topic)
        if (!q.valid(answer)) return this
        val right = q.accepts(answer)
        val done = guardian || right || attempts >= 1
        val nextStreak = if (right) streak + 1 else 0
        return copy(
            attempts = attempts + 1, resolved = done, lastCorrect = right,
            correct = correct + if (right && attempts == 0) 1 else 0,
            missed = if (!right) (missed + q.id).distinct() else missed,
            selection = if (topic.kind == ActivityKind.Build && !right && !done) emptyList() else answer,
            guardianHealth = if (guardian && right) (guardianHealth - if (nextStreak >= 3) 30 else 20).coerceAtLeast(0) else guardianHealth,
            hearts = if (guardian && !right) (hearts - 1).coerceAtLeast(0) else hearts,
            streak = nextStreak,
        )
    }
    fun advance(): LessonSession {
        if (!resolved || phase != Phase.Question) return this
        return if (index == questionIds.lastIndex || (guardian && (guardianHealth == 0 || hearts == 0))) copy(phase = Phase.Result)
        else copy(index = index + 1, attempts = 0, resolved = false, selection = emptyList(), payment = emptyList(), lastCorrect = null)
    }
    fun currentQuestion(topic: Topic) = topic.questions.first { it.id == questionIds[index] }
    fun choiceOrder(topic: Topic): List<Int> {
        val q = currentQuestion(topic)
        // Sentence word order is meaningful; quizzes and block trays are shuffled.
        return if (topic.kind == ActivityKind.Word || topic.kind == ActivityKind.Sort) q.choices.indices.toList()
        else q.choices.indices.shuffled(Random(seed + index))
    }
    companion object {
        val coins = listOf(100, 50, 20, 10, 5, 1)
        fun start(id: String, profile: Profile, topic: Topic, seed: Int): LessonSession {
            val random = Random(seed)
            val missed = profile.topics[topic.id]?.missed.orEmpty().toSet()
            val priority = topic.questions.filter { it.id in missed }.shuffled(random).take((topic.roundCount + 1) / 2)
            val remaining = topic.questions.filter { it !in priority }.shuffled(random).take(topic.roundCount - priority.size)
            return LessonSession(id, profile.id, topic.id, (priority + remaining).map { it.id }, seed)
        }
    }
}
