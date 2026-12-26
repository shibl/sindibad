package org.sindibad.android.ui.art

import androidx.core.graphics.withClip
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale
import androidx.core.graphics.withTranslation
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Typeface
import android.util.LruCache
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import org.sindibad.android.R
import org.sindibad.android.domain.art.Pattern
import org.sindibad.android.domain.art.Picture
import org.sindibad.android.domain.art.Shape
import org.sindibad.android.ui.Sand
import kotlin.math.floor

// The art island's pictures, drawn natively from art-pictures.json (the web's own SVG pictures, converted by
// tools/import-art.mjs into paths, fills, strokes, matrices, patterns and words): Android paths on the canvas,
// no bitmaps. A part may be coloured (paint), glued (collage), shown from a craft's stage, or glow.

/** How a picture is drawn now. */
data class ArtLook(
    /** Painted regions: region id → colour (ARGB). */
    val painted: Map<String, Int> = emptyMap(),
    /** Regions still to paint (dashed outline). */
    val todo: Set<String> = emptySet(),
    val glowRegions: Set<String> = emptySet(),
    /** Collage outlines: glued, waiting for the piece in hand (blue), glowing. */
    val glued: Set<String> = emptySet(),
    val targets: Set<String> = emptySet(),
    val glowSlots: Set<String> = emptySet(),
    /** A craft's stage (null: every shape). */
    val stage: Int? = null,
    /** The words a found spot shows on the picture. */
    val labels: Map<String, String> = emptyMap(),
    val glowSpots: Set<String> = emptySet(),
)

private const val INK = 0xFF3B2414.toInt()
private const val GLOW_FILL = 0xFFFFF2A8.toInt()
private const val GLOW_STROKE = 0xFFE0A400.toInt()
private const val TARGET = 0xFF3F8FD6.toInt()

/** "#rrggbb", "#rrggbbaa" → ARGB; null for none and patterns. */
fun argb(c: String?): Int? {
    if (c == null || !c.startsWith("#")) return null
    val h = c.substring(1)
    return when (h.length) {
        6 -> (0xFF000000 or h.toLong(16)).toInt()
        8 -> ((h.substring(6).toLong(16) shl 24) or h.substring(0, 6).toLong(16)).toInt()
        else -> null
    }
}

/** Parsed paths, shared by every picture (the same `d` is parsed once). */
object ArtPaths {
    private val cache = LruCache<String, Path>(3000)
    fun of(d: String): Path = cache[d] ?: PathParser().parsePathString(d).toPath().asAndroidPath().also { cache.put(d, it) }
}

private fun matrixOf(m: List<Double>) = Matrix().apply {
    setValues(floatArrayOf(m[0].toFloat(), m[2].toFloat(), m[4].toFloat(), m[1].toFloat(), m[3].toFloat(), m[5].toFloat(), 0f, 0f, 1f))
}

/** A shape's path in picture units (its matrix applied): for hit tests and bounds. */
fun placedPath(s: Shape): Path? {
    val d = s.d ?: return null
    val p = Path(ArtPaths.of(d))
    s.m?.let { p.transform(matrixOf(it)) }
    return p
}

/** Draws shapes on an Android canvas already scaled to picture units. */
class ArtPainter(private val font: Typeface) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bounds = RectF()

    fun draw(canvas: android.graphics.Canvas, shapes: List<Shape>, patterns: Map<String, Pattern>?, look: ArtLook = ArtLook(), pulse: Float = 1f) {
        for (s in shapes) shape(canvas, s, patterns, look, pulse)
    }

    private fun alpha(c: Int, k: Double) = (c and 0x00FFFFFF) or (((c ushr 24) * k).toInt().coerceIn(0, 255) shl 24)

    private fun shape(canvas: android.graphics.Canvas, s: Shape, patterns: Map<String, Pattern>?, look: ArtLook, pulse: Float) {
        if (look.stage != null && !s.shownAt(look.stage)) return
        var fillC: String? = s.f
        var strokeC: Int? = argb(s.s)
        var width = (s.w ?: 1.0).toFloat()
        var dash: FloatArray? = s.dash?.map { it.toFloat() }?.toFloatArray()
        s.slot?.let { slot ->
            val done = slot in look.glued
            when (s.part) {
                "fill", "art" -> if (!done) return
                "line" -> when {
                    done -> { fillC = null; dash = null; width = 1.6f; strokeC = INK }
                    slot in look.glowSlots -> { fillC = "#ffd23f99"; strokeC = alpha(GLOW_STROKE, .55 + .45 * pulse); width = 2.6f }
                    slot in look.targets -> { strokeC = TARGET; width = 2.6f }
                }
            }
        }
        var fillOverride: Int? = null
        s.region?.let { r ->
            look.painted[r]?.let { fillOverride = it }
            if (r in look.glowRegions && r !in look.painted) { fillOverride = blend(argb(fillC) ?: -1, GLOW_FILL, pulse); strokeC = GLOW_STROKE; width = 2f + 2f * pulse }
            else if (r in look.todo && r !in look.painted) dash = floatArrayOf(5f, 3f)
        }
        if (s.part == "hit") return
        val o = s.o ?: 1.0
        canvas.withSave {
            s.m?.let { concat(matrixOf(it)) }
            if (s.t != null) { words(this, s, look, o); return@withSave }
            val path = ArtPaths.of(s.d ?: return@withSave)
            path.fillType = if (s.eo) Path.FillType.EVEN_ODD else Path.FillType.WINDING
            val f = fillOverride ?: argb(fillC)
            if (f != null) {
                fill.color = alpha(f, o * (s.fo ?: 1.0))
                drawPath(path, fill)
            } else if (fillC?.startsWith("url:") == true) {
                patterns?.get(fillC!!.removePrefix("url:"))?.let { tile(this, path, it, look, o) }
            }
            if (strokeC != null) {
                line.color = alpha(strokeC!!, o)
                line.strokeWidth = width
                line.strokeCap = if (s.cap == "round") Paint.Cap.ROUND else Paint.Cap.BUTT
                line.strokeJoin = if (s.join == "round") Paint.Join.ROUND else Paint.Join.MITER
                line.pathEffect = dash?.let { DashPathEffect(it, 0f) }
                drawPath(path, line)
            }
        }
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(sh: Int) = (((a shr sh) and 0xFF) * (1 - t) + ((b shr sh) and 0xFF) * t).toInt()
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun tile(canvas: android.graphics.Canvas, path: Path, p: Pattern, look: ArtLook, o: Double) {
        path.computeBounds(bounds, true)
        canvas.withClip(path) {
            val w = p.w.toFloat(); val h = p.h.toFloat()
            var y = floor(bounds.top / h) * h
            while (y < bounds.bottom) {
                var x = floor(bounds.left / w) * w
                while (x < bounds.right) {
                    withTranslation(x, y) { for (s in p.shapes) shape(this, s.copy(o = (s.o ?: 1.0) * o), null, look, 1f) }
                    x += w
                }
                y += h
            }
        }
    }

    private fun words(canvas: android.graphics.Canvas, s: Shape, look: ArtLook, o: Double) {
        val t = if (s.kind == "lab") s.spot?.let { look.labels[it] } ?: s.t.orEmpty() else s.t.orEmpty()
        if (t.isEmpty()) return
        val size = when (s.kind) { "lab" -> 13f; "t" -> 12f; else -> s.size.toFloat() }
        text.textSize = size
        text.typeface = if (s.kind == "emo") Typeface.DEFAULT else if (s.bold || s.kind == "lab" || s.kind == "t") font else Typeface.DEFAULT
        text.textAlign = if (s.anchor == "start") Paint.Align.LEFT else Paint.Align.CENTER
        val x = s.x.toFloat()
        val y = s.y.toFloat() + if (s.kind == "emo") size * .35f else 0f
        if (s.kind == "lab") {
            text.style = Paint.Style.STROKE; text.strokeWidth = 3f; text.color = alpha(-1, o)
            canvas.drawText(t, x, y, text)
        }
        text.style = Paint.Style.FILL
        text.color = alpha(argb(s.f) ?: if (s.kind == "lab") 0xFF6A3FB0.toInt() else INK, o)
        canvas.drawText(t, x, y, text)
    }
}

/** The font of the pictures' words (the app's Arabic font). */
@Composable
fun rememberArtFont(): Typeface {
    val context = LocalContext.current
    return remember { runCatching { ResourcesCompat.getFont(context, R.font.baloo_arabic_800) }.getOrNull() ?: Typeface.DEFAULT_BOLD }
}

/** A glow that pulses (still in calm mode). */
@Composable
fun rememberPulse(on: Boolean, calm: Boolean): State<Float> {
    if (!on || calm) return rememberUpdatedState(1f)
    return rememberInfiniteTransition(label = "glow").animateFloat(0f, 1f, infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
}

/** Something on a picture that can be tapped: the shapes tagged with its id (exact), or a box. */
data class Hit(val id: String, val label: String, val path: Path?, val box: RectF)

/** Builds the hit targets of a picture's tagged shapes (regions, slots, spots…). */
fun hitsOf(shapes: List<Shape>, tag: (Shape) -> String?, label: (String) -> String, only: Set<String>? = null): List<Hit> {
    val byId = LinkedHashMap<String, Path>()
    for (s in shapes) {
        val id = tag(s) ?: continue
        if (only != null && id !in only) continue
        if (s.t != null) continue
        val p = placedPath(s) ?: continue
        byId.getOrPut(id) { Path() }.addPath(p)
    }
    return byId.map { (id, p) -> val b = RectF(); p.computeBounds(b, true); Hit(id, label(id), p, b) }
}

/**
 * The target under a tap at (x, y) in picture units: a small target's box grown to `minUnits` first (so it can
 * be hit with a fingertip), then the topmost exact shape.
 */
fun hitAt(hits: List<Hit>, x: Float, y: Float, minUnits: Float): String? {
    val small = hits.filter { it.box.width() < minUnits || it.box.height() < minUnits }
        .filter { h ->
            val cx = h.box.centerX(); val cy = h.box.centerY()
            val hw = maxOf(h.box.width(), minUnits) / 2; val hh = maxOf(h.box.height(), minUnits) / 2
            x in cx - hw..cx + hw && y in cy - hh..cy + hh
        }
        .minByOrNull { it.box.width() * it.box.height() }
    if (small != null) return small.id
    for (h in hits.asReversed()) {
        val p = h.path ?: continue
        if (!h.box.contains(x, y)) continue
        val r = Region(); r.setPath(scaled(p, 4f), Region(-4000, -4000, 4000, 4000))
        if (r.contains((x * 4).toInt(), (y * 4).toInt())) return h.id
    }
    return null
}

private fun scaled(p: Path, k: Float) = Path(p).apply { transform(Matrix().apply { setScale(k, k) }) }

/**
 * A picture of `w` × `h` units filling the width. Taps come back in picture units; TalkBack reads `description`
 * and gets one action per target (`actions`: label → what it does).
 */
@Composable
fun ArtCanvas(
    w: Double, h: Double, description: String, modifier: Modifier = Modifier, state: String? = null,
    actions: List<Pair<String, () -> Unit>> = emptyList(), onTap: ((x: Float, y: Float, unitsPerDp: Float) -> Unit)? = null,
    draw: android.graphics.Canvas.() -> Unit,
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = maxWidth
        val height = width * (h / w).toFloat()
        val tap = rememberUpdatedState(onTap)
        Canvas(
            Modifier.size(width, height).clip(RoundedCornerShape(14.dp)).border(1.dp, Sand, RoundedCornerShape(14.dp))
                .then(if (onTap != null) Modifier.pointerInput(w) {
                    detectTapGestures { o ->
                        val k = size.width / w.toFloat()
                        tap.value?.invoke(o.x / k, o.y / k, with(density) { 1.dp.toPx() } / k)
                    }
                } else Modifier)
                .semantics {
                    contentDescription = description
                    state?.let { stateDescription = it }
                    if (actions.isNotEmpty()) customActions = actions.map { (label, act) -> CustomAccessibilityAction(label) { act(); true } }
                },
        ) {
            val k = size.width / w.toFloat()
            drawIntoCanvas { c ->
                val n = c.nativeCanvas
                n.withScale(k, k) { draw() }
            }
        }
    }
}

/** A picture of the library (a view, a painting, a tile…) at a fixed size, for buttons and cards. */
@Composable
fun ArtThumb(shapes: List<Shape>, w: Double, h: Double, modifier: Modifier, patterns: Map<String, Pattern>? = null, look: ArtLook = ArtLook()) {
    val font = rememberArtFont()
    val painter = remember(font) { ArtPainter(font) }
    Canvas(modifier) {
        val k = minOf(size.width / w.toFloat(), size.height / h.toFloat())
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            n.withTranslation((size.width - w.toFloat() * k) / 2, (size.height - h.toFloat() * k) / 2) {
                scale(k, k)
                painter.draw(this, shapes, patterns, look)
            }
        }
    }
}

/** Draws a whole library picture. */
fun ArtPainter.picture(canvas: android.graphics.Canvas, p: Picture, look: ArtLook, pulse: Float) = draw(canvas, p.shapes, p.patterns, look, pulse)
