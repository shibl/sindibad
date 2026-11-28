package org.sindibad.android.domain.art

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// The pure geometry and colour rules of the art island's games and of the free easel (web core/studio/games.ts,
// easel.ts). No Android here: the JVM tests check them.

/** Paints: what a region accepts and what two pots make (web games.ts fits(), MIX). */
object Palette {
    /** A region that wants `want` (a colour id or a tag such as 'warm') accepts the paint `id`. */
    fun fits(want: String, id: String, lib: ArtLibrary = ArtLibrary.get) = want == id || lib.paint(id)?.tags?.contains(want) == true
    /** What the pots make together: the mix of their ids sorted (the web's key), or null when the table has none. */
    fun mix(pots: Collection<String>, lib: ArtLibrary = ArtLibrary.get): String? = lib.mix[pots.sorted().joinToString("+")]
}

/** Symmetry: the mirror grid and the easel's copies of a stroke. */
object Symmetry {
    /** The column mirrored across the middle of a grid `width` columns wide. */
    fun mirrorColumn(c: Int, width: Int) = width - 1 - c
    /** The mirror game's character at (r, c) of the whole grid: the left half as given, the right half mirrored. */
    fun cellOf(half: List<String>, r: Int, c: Int): Char {
        val wh = half[0].length
        return if (c < wh) half[r][c] else half[r][mirrorColumn(c, wh * 2)]
    }

    /**
     * The copies of a point drawn by the easel (coordinates 0..1 on a sheet `aspect` = height / width):
     * itself; with its mirror across the vertical middle; or turned `n` times round the centre (mandala).
     */
    fun copies(mode: EaselMode, x: Float, y: Float, aspect: Float = 1f, n: Int = MANDALA_TURNS): List<Pair<Float, Float>> = when (mode) {
        EaselMode.Free -> listOf(x to y)
        EaselMode.Mirror -> listOf(x to y, (1f - x) to y)
        EaselMode.Mandala -> {
            val cx = .5f; val cy = .5f * aspect
            val dx = x - cx; val dy = y * aspect - cy
            List(n) { i ->
                val a = i.toDouble() / n * 2 * PI
                val c = cos(a).toFloat(); val s = sin(a).toFloat()
                (cx + dx * c - dy * s) to ((cy + dx * s + dy * c) / aspect)
            }
        }
    }
    /** The web's mandala turns a line eight times round the centre. */
    const val MANDALA_TURNS = 8
}

enum class EaselMode { Free, Mirror, Mandala }

/** The perspective street of the vanish game (web games.ts vanish(): a 320 × 210 picture). */
object Perspective {
    /** The vanishing point, where the street's lines meet. */
    const val FX = 160.0
    const val FY = 78.0
    /** The three lines offered as the horizon; the right one passes through the vanishing point. */
    val HORIZONS = listOf(40, 78, 132)
    /** The three tree slots [x, y, height]: near (big), farther, far (small, by the vanishing point). */
    val SLOTS = listOf(Triple(64.0, 196.0, 60.0), Triple(100.0, 156.0, 36.0), Triple(127.0, 120.0, 19.0))
    /** The sizes offered for each tree: big, middle, small (index = the slot it fits). */
    val TREE_SIZES = listOf("كبيرة" to 46.0, "متوسّطة" to 30.0, "صغيرة" to 16.0)
    /** The web's hit circle round the point has a radius of 20 units; a phone may grow it for a fingertip. */
    fun hitsVanishingPoint(x: Double, y: Double, radius: Double = 20.0) = hypot(x - FX, y - FY) <= radius
    /** The horizon line tapped near y (within `band` units), or null. */
    fun horizonAt(y: Double, band: Double = 19.0): Int? = HORIZONS.minByOrNull { abs(it - y) }?.takeIf { abs(it - y) <= band }
    fun isHorizon(line: Int) = line.toDouble() == FY
    /**
     * The lines of the street all run to the vanishing point: a point (x, y) of a line from the near edge (x0, 210)
     * lies on it when it is collinear with that edge point and the vanishing point.
     */
    fun onLineToVanishingPoint(x0: Double, x: Double, y: Double, tolerance: Double = 0.5): Boolean {
        val t = (210.0 - y) / (210.0 - FY)
        return abs(x - (x0 + (FX - x0) * t)) <= tolerance
    }
    /** A size for a tree at depth y: things shrink linearly as they go towards the horizon. */
    fun scaleAt(y: Double, nearY: Double = 210.0) = ((y - FY) / (nearY - FY)).coerceIn(0.0, 1.0)
}

/** A straight fold line on the origami sheet and the folding of the paper over it. */
data class FoldLine(val x1: Double, val y1: Double, val x2: Double, val y2: Double) {
    /** The side of the line a point is on: > 0 one side, < 0 the other, 0 on it. */
    fun side(x: Double, y: Double) = (x2 - x1) * (y - y1) - (y2 - y1) * (x - x1)
    /** Where a point lands once the paper is folded over the line (its mirror image across it). */
    fun reflect(x: Double, y: Double): Pair<Double, Double> {
        val dx = x2 - x1; val dy = y2 - y1
        val t = ((x - x1) * dx + (y - y1) * dy) / (dx * dx + dy * dy)
        val px = x1 + t * dx; val py = y1 + t * dy
        return (2 * px - x) to (2 * py - y)
    }
    /** The distance from a point to the segment (a tap near the line chooses it). */
    fun distance(x: Double, y: Double): Double {
        val dx = x2 - x1; val dy = y2 - y1
        val t = (((x - x1) * dx + (y - y1) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
        return hypot(x - (x1 + t * dx), y - (y1 + t * dy))
    }
    val angleDegrees get() = Math.toDegrees(kotlin.math.atan2(y2 - y1, x2 - x1))

    companion object {
        private val TOKEN = Regex("[MLHVmlhv]|-?[\\d.]+")
        /** A straight line from the web's `d` (M x y then L x y, H x or V y). */
        fun of(d: String): FoldLine {
            val t = TOKEN.findAll(d).map { it.value }.toList()
            require(t.size >= 4 && t[0] == "M") { "fold line $d" }
            val x = t[1].toDouble(); val y = t[2].toDouble()
            return when (t[3]) {
                "L" -> FoldLine(x, y, t[4].toDouble(), t[5].toDouble())
                "H" -> FoldLine(x, y, t[4].toDouble(), y)
                "V" -> FoldLine(x, y, x, t[4].toDouble())
                else -> throw IllegalArgumentException("fold line $d")
            }
        }
    }
}
