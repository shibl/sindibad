@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.art

import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sindibad.android.audio.Hit as Note
import org.sindibad.android.audio.MusicEngine
import org.sindibad.android.audio.Score
import org.sindibad.android.audio.Synth
import org.sindibad.android.domain.art.ArtLibrary
import org.sindibad.android.domain.art.Picture
import org.sindibad.android.domain.art.Shape
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.gameClickable
import org.sindibad.android.ui.quest.QuestActions
import org.sindibad.android.ui.quest.QuestKit
import org.sindibad.android.ui.rememberCanvasFont
import org.sindibad.android.ui.science.spotLabel

// The art island's part of the quest player (web: core/studio/games.ts): its ten games drawn natively, its
// pictures (ArtPicture) for «أتعلّم» and the shared questions, and its words on the result card. The rules are
// in domain/quest/ArtGames; here only what the child sees and taps. Every target is at least 48 dp, and the
// pictures that are tapped at a point (paint, glue, fold, perspective) also give TalkBack one action per part.

internal val lib get() = ArtLibrary.get

/** A paint's colour on screen. */
fun paintColor(id: String): Color = argb(lib.paint(id)?.c)?.let { Color(it) } ?: Color.Gray

/** Names for the rhythm tiles, for TalkBack (the web shows the tiles only). */
private val TILE_NAMES = mapOf(
    "b-red" to "خرزة حمراء", "b-yellow" to "خرزة صفراء", "b-blue" to "خرزة زرقاء", "b-green" to "خرزة خضراء", "b-white" to "خرزة بيضاء",
    "b-black" to "خرزة سوداء", "b-orange" to "خرزة برتقالية", "tr-ry" to "مربّع أحمر وأصفر", "tr-by" to "مربّع أزرق وأصفر",
    "tr-gk" to "مربّع أخضر وأسود", "tr-rb" to "مربّع أحمر وأزرق", "tr-yk" to "مربّع أصفر وأسود", "zig" to "خطّ متكسّر", "wave" to "خطّ متموّج",
    "stripes" to "خطوط مستقيمة", "dots" to "أربع نقاط", "rings" to "دائرتان", "checker" to "مربّعات", "red" to "مربّع أحمر", "petal" to "بتلة",
    "dot" to "نقطة", "leaf" to "ورقة شجر", "tri" to "مثلّث", "st-k" to "حجر أسود", "st-w" to "حجر أبيض", "st-y" to "حجر أصفر",
    "x-red" to "علامة حمراء", "x-green" to "علامة خضراء", "diamond" to "معيّن",
)
fun tileName(id: String) = TILE_NAMES[id] ?: "نقش"

/** Where a spot of a picture is, in its units: its touch box, or the shapes it draws. */
fun spotBox(p: Picture, id: String): RectF? {
    val own = p.shapes.filter { it.spot == id && it.t == null }
    val hit = own.filter { it.part == "hit" }.ifEmpty { own }
    if (hit.isEmpty()) return null
    val out = RectF(); var first = true
    for (s in hit) {
        val path = placedPath(s) ?: continue
        val b = RectF(); path.computeBounds(b, true)
        if (first) { out.set(b); first = false } else out.union(b)
    }
    if (first) return null
    out.intersect(0f, 0f, p.w.toFloat(), p.h.toFloat())
    return out
}

class ArtKit(private val engine: MusicEngine, private val scope: CoroutineScope, private val calm: Boolean) : QuestKit {
    private fun perform(build: () -> Score) { scope.launch { engine.play(withContext(Dispatchers.Default) { build() }) } }

    override fun pictureSpots(step: Explore): Set<String> {
        val p = lib.views[step.view] ?: return emptySet()
        return step.spots.map { it.id }.filter { spotBox(p, it) != null }.toSet()
    }
    /** A soft «pop» when a part opens. */
    override fun onSpot(step: Explore, spot: Spot) = perform { Score(listOf(Note(0.0, Synth.piano("E5", .25, .07))), emptyList(), .3) }
    override fun hasArt(name: String) = name in lib.arts || (name.startsWith("svg:") && name.removePrefix("svg:") in lib.icons)
    @Composable override fun Art(name: String, modifier: Modifier) {
        if (name.startsWith("svg:")) lib.icons[name.removePrefix("svg:")]?.let { ArtThumb(it.shapes, it.w, it.h, modifier) }
        else lib.arts[name]?.let { Painting(it, modifier) }
    }
    @Composable override fun Show(name: String) = QuestionPicture(name)
    override fun play(sound: Sound) {}
    override fun stepOpened(step: Step) {}
    override fun silence() = engine.stop()
    override fun feedback(good: Boolean, finished: Boolean) = engine.answer(good)
    /** A right part inside a game: a light tick. */
    private fun tick() = perform { Score(listOf(Note(0.0, Synth.piano("G5", .18, .06))), emptyList(), .2) }
    override fun answered(step: Step, before: StepState, after: StepState) { if (step is ArtGame && !after.done) tick() }

    override val bookName get() = "التربية الفنية البصرية والجمالية"
    override val gainChip get() = "🖼️ لوحة في الرواق"
    override val allDoneNext get() = "🎉 امتلأ رواق اللوحات!"

    @Composable override fun Picture(step: Explore, state: StepState, glow: Set<String>, act: QuestActions) {
        val p = lib.views[step.view] ?: return
        val drawn = pictureSpots(step)
        val spots = step.spots.filter { it.id in drawn }
        SpotPicture(p, step.title, calm,
            labels = spots.filter { it.id in state.found }.mapNotNull { s -> spotLabel(s)?.let { s.id to it } }.toMap(),
            targets = spots.map { s -> SpotTarget(s.id, s.name + if (s.id in state.found) "، اكتُشف" else "", glow = s.id in glow,
                enabled = !step.guided || s.id in glow || s.id in state.found, done = s.id in state.found) },
            onTap = act.tap)
    }

    @Composable override fun labelPicture(step: LabelStep, state: StepState, act: QuestActions): Boolean {
        val p = lib.views[step.view] ?: return false
        val want = StepMachine.expected(step, state)
        val asks = step.ask.filter { spotBox(p, it.id) != null }
        SpotPicture(p, step.q.replace("**", ""), calm = true,
            labels = step.ask.filter { it.id in state.found }.associate { it.id to it.name },
            // TalkBack reads the parts by number: their names are the answers.
            targets = asks.mapIndexed { i, a ->
                val done = a.id in state.found
                SpotTarget(a.id, if (done) a.name else "جزء من الصورة ${i + 1}", glow = state.reveal && a.id == want, enabled = !state.done && !done, done = done)
            },
            onTap = act.tap)
        return true
    }

    @Composable override fun QuestionPicture(name: String) {
        if (name.startsWith("art:")) {
            lib.arts[name.removePrefix("art:")]?.let { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Painting(it, Modifier.width(220.dp).height(176.dp).semantics { contentDescription = "لوحة السؤال" }) } }
            return
        }
        val p = lib.views[name] ?: return
        val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
        ArtCanvas(p.w, p.h, "صورة السؤال") { painter.picture(this, p, ArtLook(), 1f) }
    }

    @Composable override fun game(step: Step, state: StepState, act: QuestActions): Boolean {
        when (step) {
            is ArtMix -> MixGame(step, state, act)
            is ArtPaint -> PaintGame(step, state, act, calm)
            is ArtVanish -> VanishGame(step, state, act, calm)
            is ArtFold -> FoldGame(step, state, act, calm)
            is ArtCollage -> CollageGame(step, state, act, calm)
            is ArtPattern -> PatternGame(step, state, act)
            is ArtMirror -> MirrorGame(step, state, act)
            is ArtGallery -> GalleryGame(step, state, act)
            is ArtPress -> PressGame(step, state, act)
            is ArtCraft -> CraftGame(step, state, act, this)
            else -> return false
        }
        return true
    }
}

// ---------- pictures with spots ----------

data class SpotTarget(val id: String, val description: String, val glow: Boolean, val enabled: Boolean, val done: Boolean)

/** A picture with a touch target of at least 48 dp over each spot (small ones on top); glowing spots are framed gold. */
@Composable
fun SpotPicture(p: Picture, description: String, calm: Boolean, labels: Map<String, String>, targets: List<SpotTarget>, onTap: (String) -> Unit) {
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val boxes = remember(p) { targets.mapNotNull { t -> spotBox(p, t.id)?.let { t.id to it } }.toMap() }
    val glowing = targets.filter { it.glow }.map { it.id }.toSet()
    val pulse by rememberPulse(glowing.isNotEmpty(), calm)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val k = maxWidth / p.w.toFloat()
        ArtCanvas(p.w, p.h, description) {
            painter.picture(this, p, ArtLook(labels = labels), 1f)
            val stroke = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE; strokeWidth = 3f; color = argb("#f2c14e")!!; alpha = (140 + 115 * pulse).toInt()
            }
            for (id in glowing) boxes[id]?.let { b -> drawRoundRect(RectF(b.left + 1, b.top + 1, b.right - 1, b.bottom - 1), 8f, 8f, stroke) }
        }
        targets.filter { it.id in boxes }.sortedWith(compareBy<SpotTarget>({ !it.done }, { -boxes.getValue(it.id).let { b -> b.width() * b.height() } })).forEach { t ->
            val b = boxes.getValue(t.id)
            val min = 48.dp / k
            val bw = maxOf(b.width(), min); val bh = maxOf(b.height(), min)
            val x = (b.centerX() - bw / 2).coerceIn(0f, maxOf(0f, p.w.toFloat() - bw)); val y = (b.centerY() - bh / 2).coerceIn(0f, maxOf(0f, p.h.toFloat() - bh))
            Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(k * x, k * y).size(k * bw, k * bh)
                .gameClickable(enabled = t.enabled, role = Role.Button) { onTap(t.id) }
                .semantics { contentDescription = t.description; if (t.glow) stateDescription = "يلمع ✨" })
        }
    }
}

/** A little painting (100 × 80) in its frame. */
@Composable
fun Painting(shapes: List<Shape>, modifier: Modifier) {
    Box(modifier.background(Color(0xFFC98A4A), RoundedCornerShape(4.dp)).border(2.dp, Ink, RoundedCornerShape(4.dp)).padding(4.dp)) {
        ArtThumb(shapes, 100.0, 80.0, Modifier.fillMaxSize().background(Color.White))
    }
}

// ---------- shared bits ----------

// ---------- mix ----------

// ---------- paint ----------

// ---------- vanish ----------

// ---------- fold ----------

// ---------- collage ----------

// ---------- pattern ----------

// ---------- mirror ----------

// ---------- gallery ----------

// ---------- press ----------

// ---------- craft ----------

/** «ريشة», the art island's helper: a little paintbrush with a face. */
@Composable
fun BrushHelper(mood: org.sindibad.android.domain.Mood, modifier: Modifier = Modifier) {
    Canvas(modifier.padding(5.dp)) {
        val s = size.minDimension
        val ox = (size.width - s) / 2; val oy = (size.height - s) / 2
        fun o(x: Float, y: Float) = androidx.compose.ui.geometry.Offset(ox + x * s, oy + y * s)
        val ink = Ink
        // The wooden handle, the metal band, the bristles with a drop of paint.
        drawRoundRect(Color(0xFFC98A4A), o(.42f, .5f), androidx.compose.ui.geometry.Size(s * .16f, s * .48f), androidx.compose.ui.geometry.CornerRadius(s * .06f))
        drawRect(Color(0xFFC9CFD6), o(.38f, .42f), androidx.compose.ui.geometry.Size(s * .24f, s * .1f))
        val tip = androidx.compose.ui.graphics.Path().apply {
            moveTo(o(.36f, .44f).x, o(.36f, .44f).y); quadraticTo(o(.3f, .2f).x, o(.3f, .2f).y, o(.5f, .02f).x, o(.5f, .02f).y)
            quadraticTo(o(.7f, .2f).x, o(.7f, .2f).y, o(.64f, .44f).x, o(.64f, .44f).y); close()
        }
        drawPath(tip, Color(0xFFE8453C))
        drawPath(tip, ink, style = androidx.compose.ui.graphics.drawscope.Stroke(s * .02f))
        // The face on the bristles.
        if (mood == org.sindibad.android.domain.Mood.Cheer) {
            drawArc(ink, 180f, 180f, false, o(.4f, .24f), androidx.compose.ui.geometry.Size(s * .08f, s * .07f), style = androidx.compose.ui.graphics.drawscope.Stroke(s * .025f))
            drawArc(ink, 180f, 180f, false, o(.53f, .24f), androidx.compose.ui.geometry.Size(s * .08f, s * .07f), style = androidx.compose.ui.graphics.drawscope.Stroke(s * .025f))
        } else { drawCircle(ink, s * .035f, o(.44f, .27f)); drawCircle(ink, s * .035f, o(.57f, .27f)) }
        if (mood == org.sindibad.android.domain.Mood.Oops) drawLine(ink, o(.45f, .37f), o(.56f, .37f), s * .025f)
        else drawArc(ink, 0f, 180f, false, o(.44f, .31f), androidx.compose.ui.geometry.Size(s * .13f, s * .08f), style = androidx.compose.ui.graphics.drawscope.Stroke(s * .025f))
        if (mood == org.sindibad.android.domain.Mood.Think) drawCircle(Color(0xFF7FD8F0), s * .06f, o(.82f, .14f))
        // A drop of blue paint.
        drawCircle(Color(0xFF2F7FD6), s * .05f, o(.24f, .82f))
        drawCircle(Color(0xFFFFD23F), s * .04f, o(.78f, .74f))
    }
}
