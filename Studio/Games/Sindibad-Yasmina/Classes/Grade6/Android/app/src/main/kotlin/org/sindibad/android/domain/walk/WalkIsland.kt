package org.sindibad.android.domain.walk

import kotlinx.serialization.Serializable
import org.sindibad.android.data.GameRepository
import kotlin.math.floor
import kotlin.math.hypot

@Serializable data class WalkProgress(
    val letters: Set<String> = emptySet(),
    val pearls: Set<Int> = emptySet(),
    val chests: Set<String> = emptySet(),
    val rewarded: Set<String> = emptySet(),
    val items: Set<String> = emptySet(),
    val puzzles: Set<String> = emptySet(),
    val monument: Boolean = false,
)

internal data class Spot(val x: Double, val y: Double) {
    fun distance(other: Spot) = hypot(x - other.x, y - other.y)
    operator fun plus(other: Spot) = Spot(x + other.x, y + other.y)
}
internal fun List<Double>.spot() = Spot(this[0], this[1])

@Serializable internal data class WalkProp(val kind: String, val at: List<Double>, val block: List<Double>? = null, val opens: String? = null)
@Serializable internal data class WalkSign(val at: List<Double>, val text: String, val puzzle: String? = null)
@Serializable internal data class WalkChest(val id: String, val at: List<Double>, val pearls: Int)
@Serializable internal data class WalkFind(val id: String, val at: List<Double>, val name: String, val icon: String, val lines: List<String>)
@Serializable internal data class WalkPuzzle(
    val id: String, val title: String, val rows: List<Double>, val cols: List<Double>, val reset: List<Double>,
    val steps: List<String>, val sentences: List<List<String>>, val intro: List<String>, val fail: String, val done: String,
) {
    fun covers(p: Spot) = cols.any { kotlin.math.abs(it - p.x) < .5 } && rows.any { kotlin.math.abs(it - p.y) < .5 }

    fun deal(random: kotlin.random.Random = kotlin.random.Random.Default): List<WalkStone> {
        val sentence = sentences.random(random)
        return rows.flatMapIndexed { row, y ->
            cols.zip(sentence.shuffled(random)).map { (x, word) -> WalkStone(Spot(x, y), row, word, word == sentence[row]) }
        }
    }
}
internal data class WalkStone(val at: Spot, val row: Int, val word: String, val correct: Boolean) {
    fun enteredFrom(p: Spot) = kotlin.math.abs(p.x - at.x) < .5 && kotlin.math.abs(p.y - at.y) < .5
}
@Serializable internal data class WalkQuest(
    val topic: String, val letter: String? = null, val pearls: Int? = null, val fetch: String? = null,
    val intro: List<String>, val accept: String, val decline: String, val done: List<String>, val retry: List<String>, val after: List<String>,
)
@Serializable internal data class WalkLook(val skin: String = "#e3a878", val robe: String = "#3f6fb0", val prop: String? = null)
@Serializable internal data class WalkPerson(val id: String, val name: String, val at: List<Double>, val quest: WalkQuest? = null,
    val talk: List<String> = emptyList(), val look: WalkLook = WalkLook())
@Serializable internal data class WalkMonumentReward(val icon: String, val title: String, val text: String)
@Serializable internal data class WalkMonument(val name: String, val partial: String, val hint: String,
    val place: List<String>, val complete: String, val reward: WalkMonumentReward? = null)
@Serializable internal data class WalkSprite(val w: Double, val h: Double, val ax: Double, val ay: Double, val flat: Boolean, val height: Double)

@Serializable internal data class WalkIsland(
    val id: String, val name: String, val spawn: List<Double>, val tiles: List<String>,
    val people: List<WalkPerson>, val objects: List<WalkProp>, val signs: List<WalkSign>,
    val pearls: List<List<Double>>, val chests: List<WalkChest>, val finds: List<WalkFind> = emptyList(),
    val puzzles: List<WalkPuzzle> = emptyList(), val tokens: List<String>, val monument: WalkMonument,
    val artwork: Map<String, WalkSprite>,
) {
    val columns get() = tiles.first().length
    val rows get() = tiles.size
    /** The village introduces the lessons in the order of the map's residents. */
    fun nextPerson(progress: WalkProgress): WalkPerson? =
        people.firstOrNull { it.id in introduction && it.id !in progress.rewarded }
            ?: people.firstOrNull { it.quest != null && it.id !in progress.rewarded }

    private val introduction get() = setOf("storyteller", "bookseller", "calligrapher")

    // Reconstruct pre-eight-letter saves from resident IDs, never from obsolete glyphs.
    fun restored(progress: WalkProgress): WalkProgress {
        val earned = people.filter { it.id in progress.rewarded }.mapNotNull { it.quest?.letter }.toSet()
        return progress.copy(letters = earned, monument = progress.monument && earned.containsAll(tokens))
    }

    fun canTalk(person: WalkPerson, progress: WalkProgress): Boolean =
        introduction.all { it in progress.rewarded } || nextPerson(progress)?.id == person.id

    fun tile(at: Spot): Char = tiles.getOrNull(floor(at.y).toInt())?.getOrNull(floor(at.x).toInt()) ?: '~'

    fun gateOpen(prop: WalkProp, progress: WalkProgress): Boolean =
        prop.opens != null && people.firstOrNull { it.id == prop.opens }?.quest?.letter in progress.letters

    fun canWalk(at: Spot, progress: WalkProgress): Boolean = canWalk(at, progress, emptyMap())

    fun canWalk(at: Spot, progress: WalkProgress, peopleAt: Map<String, Spot>, except: String? = null): Boolean {
        val feet = listOf(at, Spot(at.x - .28, at.y), Spot(at.x + .28, at.y), Spot(at.x, at.y - .168), Spot(at.x, at.y + .112))
        return feet.none { point ->
            val t = tile(point)
            t == '#' || (t in "~w" && puzzles.none { it.covers(point) }) || objects.any { prop ->
                val block = prop.block ?: return@any false
                val anchor = prop.at.spot()
                !gateOpen(prop, progress) && kotlin.math.abs(anchor.x - point.x) < block[0] / 2 &&
                    point.y > anchor.y - block[1] && point.y < anchor.y
            } || people.any { person ->
                val resident = peopleAt[person.id] ?: person.at.spot()
                person.id != except && Spot(resident.x, resident.y - .15).distance(point) < .42
            }
        }
    }

    /** Quarter-tile cells leave room for the hero's footprint on paths one tile wide. */
    fun route(from: Spot, target: Spot, progress: WalkProgress, range: Double = .55): List<Spot>? {
        if (from.distance(target) < minOf(.20, range) || (range > .8 && from.distance(target) < range)) return emptyList()
        val width = columns * 4
        val height = rows * 4
        fun point(i: Int) = Spot((i % width + .5) / 4.0, (i / width + .5) / 4.0)
        fun cell(at: Spot) = (at.y * 4).toInt().coerceIn(0, height - 1) * width + (at.x * 4).toInt().coerceIn(0, width - 1)
        val initial = cell(from)
        val previous = IntArray(width * height) { -1 }
        val open = ArrayDeque<Int>()
        val passable = ByteArray(width * height)
        fun clear(i: Int): Boolean {
            if (passable[i] == 0.toByte()) passable[i] = if (canWalk(point(i), progress)) 1 else 2
            return passable[i] == 1.toByte()
        }
        previous[initial] = initial
        open.add(initial)
        val directions = intArrayOf(1, 0, -1, 0, 0, 1, 0, -1)
        var best = -1
        var bestDistance = range
        while (open.isNotEmpty()) {
            val i = open.removeFirst()
            val p = point(i)
            val distance = p.distance(target)
            if (distance < bestDistance && clear(i)) {
                best = i
                bestDistance = distance
                if (distance < .18 || range > .8) break
            }
            val x = i % width
            val y = i / width
            for (d in directions.indices step 2) {
                val nx = x + directions[d]
                val ny = y + directions[d + 1]
                if (nx !in 0 until width || ny !in 0 until height) continue
                val next = ny * width + nx
                if (previous[next] >= 0 || !clear(next)) continue
                val q = point(next)
                val fromPoint = if (i == initial) from else p
                if (!canWalk(Spot((fromPoint.x + q.x) / 2, (fromPoint.y + q.y) / 2), progress)) continue
                previous[next] = i
                open.add(next)
            }
        }
        if (best < 0) return null
        val path = ArrayList<Spot>()
        while (best != initial) {
            path += point(best)
            best = previous[best]
        }
        return path.asReversed().let { if (range <= .8 && bestDistance < .18 && canWalk(target, progress)) it + target else it }
    }
}

internal val lettersIsland: WalkIsland by lazy {
    val raw = requireNotNull(WalkIsland::class.java.getResourceAsStream("/walk/arabic.json"))
    GameRepository.json.decodeFromString(raw.bufferedReader().use { it.readText() })
}
