package org.sindibad.android.domain

import kotlin.math.ceil
import kotlin.math.floor

/** The playable opening, in order: Hudhud's letter, the fog, the hero, the language, the grade, the name on the sail, the first star. Then the ship sails to Arwad. */
enum class StoryStep { Letter, Fog, Hero, Language, Grade, Name, Star }

/**
 * The steps this child will see. Another child on the same phone needs a hero, a grade and a name; a player from before
 * grades existed is only asked for the grade.
 */
fun storySteps(store: GameStore, newChild: Boolean): List<StoryStep> = when {
    store.profiles.isEmpty() -> StoryStep.entries
    newChild -> listOf(StoryStep.Hero, StoryStep.Grade, StoryStep.Name)
    store.active?.introSeen == true -> listOf(StoryStep.Grade)
    else -> StoryStep.entries
}

/** A child who closed the game after choosing a name comes back to the first star. */
fun firstStoryStep(store: GameStore, newChild: Boolean): StoryStep = when {
    store.profiles.isEmpty() -> StoryStep.Letter
    newChild -> StoryStep.Hero
    store.active?.grade == null -> StoryStep.Grade
    else -> StoryStep.Star
}

/** How much of an area a finger has wiped clean, counted in small squares. */
class FogSweep(width: Float, height: Float, private val cell: Float = 20f) {
    private val columns = ceil(width / cell).toInt().coerceAtLeast(1)
    private val rows = ceil(height / cell).toInt().coerceAtLeast(1)
    private val clear = BooleanArray(columns * rows)
    private var count = 0
    val share: Float get() = count.toFloat() / clear.size

    fun wipe(x: Float, y: Float, radius: Float) {
        for (row in index(y - radius)..index(y + radius)) for (column in index(x - radius)..index(x + radius)) {
            if (row !in 0 until rows || column !in 0 until columns) continue
            val dx = (column + .5f) * cell - x
            val dy = (row + .5f) * cell - y
            val at = row * columns + column
            if (!clear[at] && dx * dx + dy * dy <= radius * radius) {
                clear[at] = true
                count++
            }
        }
    }

    fun isClear(x: Float, y: Float): Boolean {
        val column = index(x)
        val row = index(y)
        return column in 0 until columns && row in 0 until rows && clear[row * columns + column]
    }

    private fun index(at: Float) = floor(at / cell).toInt()
}

/**
 * The opening's one question: a word with a missing letter, and three letters to try.
 * Draft content, pending review by Syrian educators.
 */
data class MissingLetter(val before: String, val after: String, val whole: String, val choices: List<String>, val answer: String)

val missingLetters = mapOf(
    // No other choice makes a real word.
    GameLanguage.Arabic to MissingLetter("سـ", "ـينة", "سفينة", listOf("ق", "ف", "ب"), "ف"),
    GameLanguage.English to MissingLetter("S", "IP", "SHIP", listOf("R", "H", "B"), "H"),
)
