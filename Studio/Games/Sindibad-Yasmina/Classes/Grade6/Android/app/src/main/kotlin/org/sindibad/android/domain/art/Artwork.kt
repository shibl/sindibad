package org.sindibad.android.domain.art

import kotlinx.serialization.Serializable

// «مرسمي», the free easel (web: core/studio/easel.ts): its colours, brush sizes and modes, a drawing as strokes,
// and the compact text a saved drawing is kept in on the device (the web does not keep drawings; Android
// keeps a few per profile, offline, in the profile's save).

/** A saved drawing: an id and its strokes in [Artwork.encode]'s compact form. */
@Serializable data class Artwork(val id: String, val data: String)

/** One stroke: a paint (index into [Easel.COLORS]), a size (0..2), the eraser, a mode, and its points (0..1). */
data class EaselStroke(val color: Int, val size: Int, val erase: Boolean, val mode: EaselMode, val points: List<Pair<Float, Float>>) {
    /** The lines the stroke draws: itself, its mirror, or its eight turns. */
    fun copies(): List<List<Pair<Float, Float>>> {
        val each = points.map { (x, y) -> Symmetry.copies(mode, x, y) }
        val n = each.firstOrNull()?.size ?: return emptyList()
        return List(n) { k -> each.map { it[k] } }
    }
}

object Easel {
    /** The web easel's ten colours with their names. */
    val COLORS = listOf(
        0xFF1F1612 to "الأسود", 0xFFE8453C to "الأحمر", 0xFFF28C1A to "البرتقاليّ", 0xFFFFD23F to "الأصفر", 0xFF34B04A to "الأخضر",
        0xFF2F7FD6 to "الأزرق", 0xFF8A4FC9 to "البنفسجيّ", 0xFFFF9FC4 to "الورديّ", 0xFF6B4226 to "البنّيّ", 0xFFA9D8FF to "الأزرق الفاتح",
    )
    const val PAPER = 0xFFFFFDF6
    /** Brush widths, as a share of the sheet's width, with their names; the eraser is 1.6 times wider. */
    val SIZES = listOf(.008f to "رفيعة", .018f to "متوسّطة", .04f to "عريضة")
    const val ERASER = 1.6f
    /** Points closer than this (a share of the sheet) are skipped, as on the web. */
    const val STEP = .003f
    /** A drawing keeps at most this many points (a long scribble stops growing: about 10 KB saved). */
    const val MAX_POINTS = 2400
    /** A profile keeps at most this many drawings; the oldest is not dropped silently: saving asks to delete one first. */
    const val MAX_WORKS = 12

    fun width(size: Int, erase: Boolean) = SIZES[size.coerceIn(0, 2)].first * if (erase) ERASER else 1f
    fun points(strokes: List<EaselStroke>) = strokes.sumOf { it.points.size }

    /** Adds a point to the last stroke unless it is too close to the one before or the drawing is full. */
    fun extend(strokes: List<EaselStroke>, x: Float, y: Float): List<EaselStroke> {
        val last = strokes.lastOrNull() ?: return strokes
        if (points(strokes) >= MAX_POINTS) return strokes
        val p = last.points.lastOrNull()
        if (p != null && kotlin.math.hypot(p.first - x, p.second - y) < STEP) return strokes
        return strokes.dropLast(1) + last.copy(points = last.points + (x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)))
    }
}

/**
 * The compact text of a drawing: "e1" then, per stroke, three characters (colour, size + 3 × eraser, mode),
 * two for its number of points, and four per point (x and y on 12 bits, 0..4095). All characters are
 * base64url, so the text is plain JSON-safe ASCII.
 */
object ArtworkCodec {
    private const val VERSION = "e1"
    private const val DIGITS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private const val SCALE = 4095

    fun encode(strokes: List<EaselStroke>): String = buildString {
        append(VERSION)
        for (s in strokes) {
            if (s.points.isEmpty()) continue
            val n = minOf(s.points.size, SCALE)
            append(DIGITS[s.color.coerceIn(0, Easel.COLORS.lastIndex)])
            append(DIGITS[s.size.coerceIn(0, 2) + if (s.erase) 3 else 0])
            append(DIGITS[s.mode.ordinal])
            twelve(n)
            for ((x, y) in s.points.take(n)) { twelve((x.coerceIn(0f, 1f) * SCALE).toInt()); twelve((y.coerceIn(0f, 1f) * SCALE).toInt()) }
        }
    }

    private fun StringBuilder.twelve(v: Int) { append(DIGITS[v shr 6 and 63]); append(DIGITS[v and 63]) }

    /** The strokes of a saved text; null when it is not one (a damaged save shows nothing rather than failing). */
    fun decode(text: String): List<EaselStroke>? {
        if (!text.startsWith(VERSION)) return null
        var i = VERSION.length
        fun digit(): Int { val d = DIGITS.indexOf(text[i++]); require(d >= 0); return d }
        fun twelve() = digit() shl 6 or digit()
        return runCatching {
            buildList {
                while (i < text.length) {
                    val color = digit(); val kind = digit(); val mode = digit()
                    require(color <= Easel.COLORS.lastIndex && kind <= 5 && mode < EaselMode.entries.size)
                    val n = twelve()
                    val points = List(n) { twelve().toFloat() / SCALE to twelve().toFloat() / SCALE }
                    add(EaselStroke(color, kind % 3, kind >= 3, EaselMode.entries[mode], points))
                }
            }
        }.getOrNull()
    }
}

/** Keeps a drawing: replaces the one with its id, or adds it while there is room; an empty drawing is not kept. */
fun org.sindibad.android.domain.Profile.saveArtwork(work: Artwork): org.sindibad.android.domain.Profile {
    val strokes = ArtworkCodec.decode(work.data) ?: return this
    if (strokes.isEmpty() || Easel.points(strokes) > Easel.MAX_POINTS) return this
    return when {
        artworks.any { it.id == work.id } -> copy(artworks = artworks.map { if (it.id == work.id) work else it })
        artworks.size >= Easel.MAX_WORKS -> this
        else -> copy(artworks = artworks + work)
    }
}
