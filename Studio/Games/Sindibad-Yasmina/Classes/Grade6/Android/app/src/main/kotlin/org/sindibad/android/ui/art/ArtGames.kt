@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.art

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.domain.art.FoldLine
import org.sindibad.android.domain.art.Perspective
import org.sindibad.android.domain.art.Shape
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.Correct
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.Ltr
import org.sindibad.android.ui.PressSurface
import org.sindibad.android.ui.Sand
import org.sindibad.android.ui.gameClickable
import org.sindibad.android.ui.quest.AnswerButton
import org.sindibad.android.ui.quest.Ask
import org.sindibad.android.ui.quest.QuestActions
import org.sindibad.android.ui.quest.rich
import org.sindibad.android.ui.rememberCanvasFont

// The ten art games. ArtKit picks one per step; the pictures are ArtPicture.kt.

@Composable
private fun Task(text: String, icon: String = "👆") =
    Text(rich("$icon $text"), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Dots(n: Int, at: Int, done: Boolean) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = if (done) "اكتملت المراحل" else "المرحلة ${at + 1} من $n" },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
        repeat(n) { k ->
            val c = when { done || k < at -> Correct; k == at -> Gold; else -> Color(0xFFE3D3AD) }
            Box(Modifier.size(if (k == at && !done) 16.dp else 12.dp).background(c, CircleShape).border(2.dp, Ink, CircleShape))
        }
    }
}

@Composable
private fun Count(n: Int, of: Int) = Text("$n / $of", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)

/** A paint pot: its colour and name. */
@Composable
private fun Swatch(id: String, on: Boolean, glow: Boolean, enabled: Boolean = true, used: Boolean = false, onClick: () -> Unit) {
    val name = lib.paint(id)?.name ?: id
    PressSurface(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (on || glow) 3.dp else 1.dp, when { glow -> Gold; on -> Ink; else -> Sand }),
        color = when { glow -> Gold.copy(alpha = .25f); on -> Color(0xFFFFF6C8); else -> Color.White },
        modifier = Modifier.widthIn(min = 64.dp).heightIn(min = 56.dp).graphicsLayer { alpha = if (used) .45f else 1f }.semantics {
            contentDescription = name
            stateDescription = listOfNotNull(if (on) "مختار" else null, if (glow) "يلمع ✨" else null, if (used) "في الوعاء" else null).joinToString("، ")
        }) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(28.dp).background(paintColor(id), CircleShape).border(2.dp, Ink, CircleShape))
            Text(name, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

private val BOWL = listOf(
    Shape(d = "M30 102a70 6 0 1 0 140 0a70 6 0 1 0 -140 0Z", f = "#0000001f"),
    Shape(d = "M20 40 Q24 98 100 100 Q176 98 180 40Z", f = "#ffffff", s = "#3b2414", w = 4.0),
)

private val BOWL_RIM = listOf(
    Shape(d = "M20 40 Q24 98 100 100 Q176 98 180 40", s = "#3b2414", w = 4.0),
    Shape(d = "M20 40a80 14 0 1 0 160 0a80 14 0 1 0 -160 0Z", s = "#3b2414", w = 4.0),
    Shape(d = "M44 64 Q60 86 92 90", s = "#f2c6d8", w = 5.0, cap = "round"),
)

@Composable
internal fun MixGame(step: ArtMix, state: StepState, act: QuestActions) {
    step.q?.let { Ask(it) }
    val round = step.rounds[state.part.coerceAtMost(step.rounds.lastIndex)]
    if (!state.done) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text("اصنع", style = MaterialTheme.typography.titleMedium)
        Box(Modifier.size(28.dp).background(paintColor(round.want), CircleShape).border(2.dp, Ink, CircleShape))
        Text(lib.paint(round.want)?.name.orEmpty(), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        if (step.rounds.size > 1) Text("${state.part + 1} / ${step.rounds.size}", style = MaterialTheme.typography.bodyMedium)
    }
    val bowl = when (val p = state.pick) { null -> "#f3ead6"; ArtGames.MUD -> lib.mud; else -> lib.paint(p)?.c ?: "#f3ead6" }
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 260.dp)) {
            ArtCanvas(200.0, 110.0, "وعاء الألوان", state = if (state.pick == ArtGames.MUD) "لون آخر" else state.pick?.let { lib.paint(it)?.name }) {
                painter.draw(this, BOWL + Shape(d = "M26 44a74 12 0 1 0 148 0a74 12 0 1 0 -148 0Z", f = bowl) + BOWL_RIM, null)
            }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        step.potList.forEach { id ->
            val used = id in state.placed
            Swatch(id, on = false, glow = state.reveal && !state.done && id in round.from && !used, enabled = !state.done && !used, used = used) { act.tap(id) }
        }
    }
}

@Composable
internal fun PaintGame(step: ArtPaint, state: StepState, act: QuestActions, calm: Boolean) {
    step.q?.let { Ask(it) }
    val p = lib.views.getValue(step.view)
    val open = ArtGames.openRegions(step, state)
    val first = open.firstOrNull()
    val glowRegion = if (state.reveal && !state.done) setOfNotNull(first) else emptySet()
    val painted = state.placed.associate { it.substringBefore(':') to (argb(lib.paint(it.substringAfter(':'))?.c) ?: 0) }
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val pulse by rememberPulse(glowRegion.isNotEmpty(), calm)
    val hits = remember(p) { hitsOf(p.shapes, { it.region }, { it }) }
    val numbered = remember(p) { hits.map { it.id } }
    ArtCanvas(p.w, p.h, "صورة للتلوين: ${state.found.size} من ${step.regions.size} ملوّنة",
        actions = if (state.done) emptyList() else numbered.mapIndexed { i, r -> "لوّن الجزء ${i + 1}${if (r in state.found) " (ملوّن)" else ""}" to { act.tap("r:$r") } },
        onTap = if (state.done) null else { x, y, u -> hitAt(hits, x, y, 48 * u)?.let { act.tap("r:$it") } }) {
        painter.picture(this, p, ArtLook(painted = painted, todo = step.regions.keys, glowRegions = glowRegion), pulse)
    }
    Count(state.found.size, step.regions.size)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val want = first?.let { step.regions[it] }
        step.palette.forEach { id ->
            Swatch(id, on = state.pick == id, glow = state.reveal && !state.done && want != null && org.sindibad.android.domain.art.Palette.fits(want, id),
                enabled = !state.done) { act.tap("c:$id") }
        }
    }
}

private fun circle(cx: Double, cy: Double, r: Double) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0Z"

private fun tree(x: Double, y: Double, h: Double): List<Shape> {
    val m = listOf(h / 60, 0.0, 0.0, h / 60, x, y)
    return listOf(
        Shape(d = "M-3 -26h6v26h-6Z", f = "#8a5a34", m = m), Shape(d = circle(0.0, -38.0, 17.0), f = "#2f8a3f", m = m),
        Shape(d = circle(-9.0, -30.0, 10.0), f = "#3f9a4e", m = m), Shape(d = circle(9.0, -31.0, 10.0), f = "#47a556", m = m),
    )
}

private const val MOUNT = "M190 78 L232 46 L262 62 L292 40 L320 58 V78Z"

private val STREET: List<Shape> = buildList {
    add(Shape(d = "M0 0h320v210h-320Z", f = "#cfeeff"))
    add(Shape(d = "M0 78h320v132h-320Z", f = "#a6d98b"))
    add(Shape(d = "M160 78 L300 210 H20Z", f = "#f3e2bd")); add(Shape(d = "M160 78 L262 210 H58Z", f = "#4a4f5a"))
    add(Shape(d = "M160 78 L161 84 L163 96 L166 116 L170 146 L176 190 L178 210 H172 L168 186 L163 146 L161 116 L160 96Z", f = "#ffffff", o = .9))
    for ((x, y, h) in listOf(Triple(250.0, 170.0, 40.0), Triple(214.0, 124.0, 24.0), Triple(192.0, 100.0, 13.0))) {
        add(Shape(d = "M${x - 1.5} ${y - h * 2}h3v${h * 2}h-3Z", f = "#4d434c")); add(Shape(d = circle(x, y - h * 2, h * .16), f = "#ffd36b"))
    }
}

private val GUIDES = Shape(d = "M58 210 L160 78 M262 210 L160 78 M20 210 L160 78 M300 210 L160 78 M64 140 L160 78 M250 90 L160 78", s = "#e8453c", w = 1.6, dash = listOf(5.0, 4.0), o = .9)

private val HORIZON_NAMES = mapOf(40 to "الخطّ العلويّ", 78 to "الخطّ الأوسط", 132 to "الخطّ السفليّ")

@Composable
internal fun VanishGame(step: ArtVanish, state: StepState, act: QuestActions, calm: Boolean) {
    step.q?.let { Ask(it) }
    val task = ArtGames.vanishTask(step, state)
    task?.let { Task(ArtGames.VANISH_TASKS.getValue(it)) }
    val found = state.found.toSet()
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val pulse by rememberPulse(task != null, calm)
    val reveal = state.reveal && !state.done
    val shapes = buildList {
        addAll(STREET.take(1))
        add(Shape(d = MOUNT, f = if ("far" in found) lib.paint("lightblue")?.c else "#c9d4e8",
            s = if (task == "far") "#e0a400" else null, w = 3.0, dash = listOf(6.0, 4.0), o = if (task == "far") .55 + .45 * pulse else 1.0))
        addAll(STREET.drop(1))
        if ("point" in found) add(GUIDES)
        if (task == "horizon" || "horizon" in found) for (y in Perspective.HORIZONS) {
            val right = "horizon" in found
            if (right && y.toDouble() != Perspective.FY) continue
            add(Shape(d = "M0 ${y}H320", s = when { right -> "#e8453c"; reveal && y.toDouble() == Perspective.FY -> "#e0a400"; else -> "#3f8fd6" },
                w = when { right -> 3.0; reveal && y.toDouble() == Perspective.FY -> 5.0; else -> 2.5 }, dash = if (right) null else listOf(7.0, 5.0)))
        }
        Perspective.SLOTS.forEachIndexed { i, (x, y, h) ->
            if ("tree$i" in found) addAll(tree(x, y, h))
            else add(Shape(d = "M${x - h * .42} ${y}a${h * .42} ${h * .12} 0 1 0 ${h * .84} 0a${h * .42} ${h * .12} 0 1 0 ${-h * .84} 0Z",
                f = if (task == "tree$i") "#ffd23f99" else "#ffffff59", s = if (task == "tree$i") "#e0a400" else "#ffffff", w = 1.6, dash = listOf(4.0, 3.0)))
        }
        if ("point" in found || (reveal && task == "point")) {
            add(Shape(d = circle(Perspective.FX, Perspective.FY, 5.0), f = "#e8453c", s = "#ffffff", w = 2.0))
            if ("point" in found) add(Shape(t = "نقطة الفرار", x = Perspective.FX, y = Perspective.FY - 10, kind = "lab", bold = true))
            else add(Shape(d = circle(Perspective.FX, Perspective.FY, 20.0), s = "#e0a400", w = 3.0, o = .5 + .5 * pulse))
        }
    }
    // TalkBack: the street in nine parts (the point is in the middle row, the horizon's height).
    val areas = listOf("أعلى" to 30.0, "وسط" to 78.0, "أسفل" to 170.0).flatMap { (row, y) ->
        listOf("يسار" to 50.0, "منتصف" to 160.0, "يمين" to 270.0).map { (col, x) -> "$row $col الصورة" to (x to y) }
    }
    ArtCanvas(320.0, 210.0, "شارع يمتدّ إلى البعيد",
        actions = if (task == "point") areas.map { (label, at) -> label to { act.tap(if (Perspective.hitsVanishingPoint(at.first, at.second)) "f" else "x") } } else emptyList(),
        onTap = { x, y, u ->
            when (task) {
                "point" -> act.tap(if (Perspective.hitsVanishingPoint(x.toDouble(), y.toDouble(), maxOf(20.0, 24.0 * u))) "f" else "x")
                "horizon" -> Perspective.horizonAt(y.toDouble(), maxOf(10.0, 24.0 * u))?.let { act.tap("h:$it") }
            }
        }) { painter.draw(this, shapes, null) }
    when {
        task == "horizon" -> FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Perspective.HORIZONS.forEach { y -> AnswerButton(HORIZON_NAMES.getValue(y), glow = reveal && y.toDouble() == Perspective.FY, onClick = { act.tap("h:$y") }) }
        }
        task?.startsWith("tree") == true -> FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            ArtGames.treeSizes(state).forEach { i ->
                val (name, h) = Perspective.TREE_SIZES[i]
                AnswerButton(name, glow = reveal && "t:$i" == StepMachine.expected(step, state), description = "شجرة $name", onClick = { act.tap("t:$i") }) {
                    ArtThumb(tree(24.0, 60.0, h), 48.0, 62.0, Modifier.size(44.dp, 56.dp))
                }
            }
        }
        task == "far" -> FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            ArtGames.farPaints(state).forEach { id -> Swatch(id, on = false, glow = reveal && id == ArtGames.FAR_RIGHT) { act.tap("c:$id") } }
        }
    }
}

@Composable
internal fun FoldGame(step: ArtFold, state: StepState, act: QuestActions, calm: Boolean) {
    step.q?.let { Ask(it) }
    val stages = ArtGames.foldStages(step)
    val stage = stages[state.part.coerceAtMost(stages.lastIndex)]
    Task(stage.say)
    val order = ArtGames.foldOrder(step, state)
    val lines = stage.lines.orEmpty()
    val folds = remember(stage) { lines.map { FoldLine.of(it.d) } }
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val reveal = state.reveal && !state.done
    val pulse by rememberPulse(reveal, calm)
    // A fold: the sheet folds over (squeezes and comes back) as the next stage appears; at once in calm mode.
    val squeeze = remember { Animatable(1f) }
    LaunchedEffect(state.part) {
        if (!calm && state.part > 0) { squeeze.snapTo(.15f); squeeze.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    }
    val shapes = lines.mapIndexed { k, l -> Shape(d = l.d, s = if (reveal && l.ok) "#e0a400" else "#3f8fd6", w = if (reveal && l.ok) 6.0 else 3.0,
        dash = listOf(8.0, 6.0), cap = "round", o = if (reveal && l.ok) .55 + .45 * pulse else 1.0) }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.widthIn(max = 260.dp).graphicsLayer { scaleX = squeeze.value }) {
            ArtCanvas(200.0, 200.0, "ورقة الطيّ",
                actions = if (state.done) emptyList() else order.mapIndexed { n, k -> "اطوِ على الخطّ ${n + 1}" to { act.tap("l:$k") } },
                onTap = if (state.done) null else { x, y, u ->
                    folds.withIndex().minByOrNull { it.value.distance(x.toDouble(), y.toDouble()) }
                        ?.takeIf { it.value.distance(x.toDouble(), y.toDouble()) <= maxOf(11.0, 24.0 * u) }?.let { act.tap("l:${it.index}") }
                }) {
                painter.draw(this, stage.sheet, null)
                painter.draw(this, shapes, null)
            }
        }
    }
    if (!state.done) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        order.forEachIndexed { n, k -> AnswerButton("خطّ ${n + 1}", glow = reveal && lines[k].ok, description = "اطوِ على الخطّ ${n + 1}", onClick = { act.tap("l:$k") }) }
    }
    Dots(ArtGames.parts(step), state.part, state.done)
}

@Composable
internal fun CollageGame(step: ArtCollage, state: StepState, act: QuestActions, calm: Boolean) {
    step.q?.let { Ask(it) }
    val p = lib.views.getValue(step.view)
    val pieces = ArtGames.pieces(step)
    val pick = state.pick
    val reveal = state.reveal && !state.done
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val pulse by rememberPulse(reveal && pick != null, calm)
    val hits = remember(p) { hitsOf(p.shapes, { s -> s.slot?.takeIf { s.part == "line" } }, { it }) }
    val open = pieces.filter { it.id !in state.found }
    ArtCanvas(p.w, p.h, "لوحة اللصق: ${state.found.size} من ${pieces.size} قطع",
        actions = if (state.done || pick == null) emptyList() else hits.mapIndexed { i, h -> "ألصق في المكان ${i + 1}${if (h.id in state.found) " (ممتلئ)" else ""}" to { act.tap("s:${h.id}") } },
        onTap = if (state.done) null else { x, y, u -> hitAt(hits, x, y, 48 * u)?.let { act.tap("s:$it") } }) {
        painter.picture(this, p, ArtLook(glued = state.found.toSet(), targets = if (pick != null) open.map { it.id }.toSet() else emptySet(),
            glowSlots = if (reveal && pick != null) setOf(pick) else emptySet()), pulse)
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ArtGames.tray(step, state).forEach { piece ->
            val used = piece.id in state.found
            val on = pick == piece.id
            PressSurface(onClick = { act.tap("p:${piece.id}") }, enabled = !used && !state.done, shape = RoundedCornerShape(12.dp),
                border = BorderStroke(if (on) 3.dp else 1.dp, if (on) Color(0xFFE0A400) else Sand), color = if (on) Color(0xFFFFF6C8) else Color.White,
                modifier = Modifier.width(76.dp).heightIn(min = 64.dp).graphicsLayer { alpha = if (used) .3f else 1f }.semantics {
                    contentDescription = piece.label; stateDescription = when { used -> "مُلصقة"; on -> "في يدك"; else -> "" }
                }) {
                Column(Modifier.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    ArtThumb(piece.shapes, piece.box[2], piece.box[3], Modifier.size(46.dp, 40.dp), patterns = p.patterns)
                    Text(piece.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Tile(id: String?, modifier: Modifier) {
    val shapes = id?.let { lib.tiles[it] }
    if (shapes == null) Box(modifier.background(Color(0xFFFFFAF0)).border(2.dp, Color(0xFFC9A96A), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
        Text("?", color = Color(0xFFC9A96A), fontWeight = FontWeight.Bold)
    } else ArtThumb(shapes, 40.0, 40.0, modifier.clip(RoundedCornerShape(4.dp)))
}

@Composable
internal fun PatternGame(step: ArtPattern, state: StepState, act: QuestActions) {
    step.q?.let { Ask(it) }
    val start = ArtGames.patternStart(step)
    val at = start + state.part
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        FlowRow(Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(12.dp)).border(3.dp, if (state.done) Correct else Ink, RoundedCornerShape(12.dp)).padding(6.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "النقش: " + step.seq.mapIndexed { k, id -> if (k < at || state.done) tileName(id) else "؟" }.joinToString("، ")
            }, horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            step.seq.forEachIndexed { k, id ->
                val shown = k < at || state.done
                Tile(if (shown) id else null, Modifier.size(36.dp).then(if (k == at && !state.done) Modifier.border(3.dp, Gold, RoundedCornerShape(4.dp)) else Modifier))
            }
        }
    }
    val want = step.seq.getOrNull(at)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ArtGames.patternOptions(step, state).forEach { id ->
            AnswerButton("", glow = state.reveal && !state.done && id == want, enabled = !state.done, description = tileName(id), onClick = { act.tap(id) }) {
                Tile(id, Modifier.size(44.dp))
            }
        }
    }
}

@Composable
internal fun MirrorGame(step: ArtMirror, state: StepState, act: QuestActions) {
    step.q?.let { Ask(it) }
    val wh = step.grid[0].length; val w = wh * 2
    val targets = remember(step) { ArtGames.mirrorTargets(step).toSet() }
    val next = ArtGames.expected(step, state)
    val scroll = rememberScrollState()
    val cell = 48.dp
    val density = LocalDensity.current
    // Wider than the screen: start with the middle (the mirror line) in view.
    LaunchedEffect(scroll.maxValue) { if (scroll.maxValue > 0 && scroll.value == 0) scroll.scrollTo(scroll.maxValue / 2) }
    fun color(ch: Char) = step.colors[ch.toString()]?.let { argb(it) }?.let { Color(it) } ?: Color.Transparent
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxWidth().horizontalScroll(scroll), contentAlignment = Alignment.Center) {
            Box(Modifier.border(3.dp, if (state.done) Correct else Ink, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)).background(Color(0xFFFFFAF0))) {
                Column {
                    for (r in step.grid.indices) Row {
                        for (c in 0 until w) {
                            val ch = ArtGames.mirrorCell(step, r, c)
                            val id = "$r-$c"
                            val m = Modifier.size(cell).border(.5.dp, Color(0x1F3B2414))
                            when {
                                c < wh || (ch != '.' && id !in targets) -> Box(m.background(if (ch == '.') Color.Transparent else color(ch)))
                                id in targets -> {
                                    val done = id in state.found
                                    val glow = state.reveal && !state.done && id == next
                                    Box(m.background(if (done) color(ch) else if (glow) Gold.copy(alpha = .6f) else Color.White)
                                        .then(if (!done) Modifier.border(1.5.dp, if (glow) Color(0xFFE0A400) else Color(0xFFC9A96A)) else Modifier)
                                        .gameClickable(enabled = !done && !state.done, role = Role.Button) { act.tap(id) }
                                        .semantics { contentDescription = "مربّع، الصفّ ${r + 1}، العمود ${c + 1}"; stateDescription = if (done) "ملوّن" else if (glow) "يلمع ✨" else "فارغ" })
                                }
                                else -> Box(m.gameClickable(enabled = !state.done, role = Role.Button) { act.tap(id) }
                                    .semantics { contentDescription = "مربّع، الصفّ ${r + 1}، العمود ${c + 1}" })
                            }
                        }
                    }
                }
                // The mirror line.
                if (!state.done) Canvas(Modifier.matchParentSize()) {
                    val x = size.width / 2
                    drawLine(Color(0xFFE8453C), androidx.compose.ui.geometry.Offset(x, 0f), androidx.compose.ui.geometry.Offset(x, size.height), with(density) { 3.dp.toPx() },
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
                }
            }
        }
    }
    Count(state.found.size, targets.size)
}

@Composable
internal fun GalleryGame(step: ArtGallery, state: StepState, act: QuestActions) {
    step.q?.let { Ask(it) }
    step.ask.getOrNull(state.part)?.takeIf { !state.done }?.let { Task(it.q) }
    val frames = ArtGames.galleryOrder(step, state)
    val plates = step.ask.filterIndexed { i, _ -> i < state.part }.associate { it.frame to (it.plate ?: "✓") }
    val want = step.ask.getOrNull(state.part)?.frame
    FlowRow(Modifier.fillMaxWidth().background(Color(0xFFEFDDB8), RoundedCornerShape(14.dp)).border(3.dp, Ink, RoundedCornerShape(14.dp)).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (frames.size <= 4) 2 else 3) {
        frames.forEachIndexed { i, f ->
            val found = f.id in plates
            val glow = state.reveal && !state.done && f.id == want
            Column(Modifier.weight(1f).gameClickable(enabled = !state.done && !found, role = Role.Button) { act.tap(f.id) }
                .semantics(mergeDescendants = true) { contentDescription = "اللوحة ${i + 1}" + (plates[f.id]?.let { "، $it" } ?: ""); if (glow) stateDescription = "يلمع ✨" },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.border(if (found || glow) 3.dp else 0.dp, if (found) Correct else if (glow) Gold else Color.Transparent, RoundedCornerShape(6.dp)).padding(2.dp)) {
                    lib.arts[f.art]?.let { Painting(it, Modifier.fillMaxWidth().aspectRatio(108f / 88f)) }
                }
                Text(rich(plates[f.id].orEmpty()), Modifier.heightIn(min = 18.dp).background(if (found) Color(0xFFDFF3D2) else Color.Transparent, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }
    }
}

private val SLAB = listOf(Shape(d = "M32 10h256a22 22 0 0 1 22 22v96a22 22 0 0 1 -22 22h-256a22 22 0 0 1 -22 -22v-96a22 22 0 0 1 22 -22Z", f = "#cdb48c"),
    Shape(d = "M34 14h252a18 18 0 0 1 18 18v92a18 18 0 0 1 -18 18h-252a18 18 0 0 1 -18 -18v-92a18 18 0 0 1 18 -18Z", f = "#dcc6a0"))

private val PRESS_SPOTS = listOf(56 to 52, 126 to 50, 196 to 54, 264 to 50, 90 to 112, 230 to 112)

@Composable
internal fun PressGame(step: ArtPress, state: StepState, act: QuestActions) {
    step.q?.let { Ask(it) }
    val task = step.tasks.getOrNull(state.part)?.takeIf { !state.done }
    task?.let { Task(it.text, lib.toolIcons[it.tool] ?: "✋") }
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val marks = state.placed.mapIndexed { i, want ->
        val t = step.tasks[i]; val (x, y) = PRESS_SPOTS[i % PRESS_SPOTS.size]
        val d = lib.marks[t.tool] ?: lib.marks.getValue("finger")
        val coil = t.tool == "coil"; val inward = want == "in"
        val m = listOf(1.5, 0.0, 0.0, 1.5, x.toDouble(), y.toDouble())
        buildList {
            // A raised mark casts a shadow; a sunken one has a dark inner edge.
            if (!inward) add(Shape(d = d, f = if (coil) null else "#6b54328c", s = if (coil) "#6b54328c" else null, w = 3.4, m = listOf(1.5, 0.0, 0.0, 1.5, x + 1.6, y + 2.2)))
            else add(Shape(d = d, f = if (coil) null else "#5a4426", s = if (coil) "#5a4426" else null, w = 3.4, m = listOf(1.5, 0.0, 0.0, 1.5, x - 1.4, y - 1.8)))
            add(Shape(d = d, f = if (coil) null else if (inward) "#b09872" else "#efe0c2", s = if (inward) "#8a7450" else "#fff6e2", w = if (coil) 3.4 else .8, m = m))
            add(Shape(t = if (inward) "غائر" else "نافر", x = x.toDouble(), y = y + 33.0, size = 13.0, bold = true, f = "#6b4a2a"))
        }
    }.flatten()
    ArtCanvas(320.0, 160.0, "لوح صلصال: " + state.placed.joinToString("، ") { if (it == "in") "أثر غائر" else "أثر نافر" }.ifEmpty { "أملس" }) {
        painter.draw(this, SLAB + marks, null)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Triple("in", "⬇️ أضغطه في السطح", "تأثير غائر"), Triple("on", "⬆️ أُلصقه فوق السطح", "تأثير نافر")).forEach { (id, label, sub) ->
            AnswerButton(label, Modifier.weight(1f), glow = state.reveal && task?.want == id, enabled = !state.done, description = "$label، $sub", onClick = { act.tap(id) }) {
                Text(sub, fontSize = 12.sp, color = Ink.copy(alpha = .7f))
            }
        }
    }
}

@Composable
internal fun CraftGame(step: ArtCraft, state: StepState, act: QuestActions, kit: ArtKit) {
    step.q?.let { Ask(it) }
    if (!state.done) step.seq.getOrNull(state.part)?.let { Task(it.text) }
    val p = lib.views.getValue(step.view)
    val font = rememberCanvasFont(); val painter = remember(font) { ArtPainter(font) }
    val stage = if (state.done) step.seq.size else state.part
    ArtCanvas(p.w, p.h, "العمل الفنّيّ: المرحلة ${minOf(stage + 1, step.seq.size)} من ${step.seq.size}") {
        painter.picture(this, p, ArtLook(stage = stage), 1f)
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val want = step.seq.getOrNull(state.part)?.tool
        ArtGames.craftTools(step, state).forEach { t ->
            AnswerButton(t.label, glow = state.reveal && !state.done && t.id == want, enabled = !state.done, description = t.label, onClick = { act.tap(t.id) }) {
                if (kit.hasArt(t.icon)) kit.Art(t.icon, Modifier.size(32.dp)) else Text(t.icon, fontSize = 26.sp)
            }
        }
    }
    Dots(step.seq.size, state.part, state.done)
}
