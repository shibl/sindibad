@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.quest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.PressSurface
import org.sindibad.android.ui.gameClickable

// The music island's instruments and score lines: hymn, staff, piano, counters.

@Composable
internal fun IconTextButton(text: String, description: String, onClick: () -> Unit) {
    PressSurface(onClick = onClick, shape = CircleShape, color = Sand, modifier = Modifier.size(48.dp).semantics { contentDescription = description }) {
        Box(contentAlignment = Alignment.Center) { Text(text, fontSize = 20.sp) }
    }
}

@Composable
internal fun SequenceDots(n: Int, done: Int, labels: List<String>?) {
    Ltr {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$done من $n" }, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            repeat(n) { k ->
                Box(Modifier.size(22.dp).background(if (k < done) Correct else Color.White, CircleShape).border(2.dp, if (k == done) Gold else Ink, CircleShape),
                    contentAlignment = Alignment.Center) { labels?.getOrNull(k)?.let { Text(it, fontSize = 10.sp, color = if (k < done) Color.White else Ink) } }
            }
        }
    }
}

@Composable
internal fun TimeSignature(top: Int) {
    Column(Modifier.width(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$top", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 20.sp)
        Text("4", fontWeight = FontWeight.Black, fontSize = 20.sp, lineHeight = 20.sp)
    }
}

internal val HYMN = listOf(
    "Ut" to listOf("Ut", " queant laxis"), "Re" to listOf("Re", "sonare fibris"), "Mi" to listOf("Mi", "ra gestorum"), "Fa" to listOf("Fa", "muli tuorum"),
    "Sol" to listOf("Sol", "ve polluti"), "La" to listOf("La", "bii reatum"), "Si" to listOf("S", "ancte ", "I", "oannes"))

/** The hymn of St John (web LX_VIEWS.hymn): each line's first syllable became a note's name. */
@Composable
internal fun Hymn(glow: Set<String>, found: Set<String>, label: ((String) -> String?)?, tap: ((String) -> Unit)? = null) {
    Ltr {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            HYMN.forEach { (id, parts) ->
                val text = androidx.compose.ui.text.buildAnnotatedString {
                    parts.forEachIndexed { i, p -> if (i % 2 == 0) pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Black, color = Rose)); append(p); if (i % 2 == 0) pop() }
                }
                val on = id in glow
                val row: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        label?.invoke(id)?.let { Text(it, color = Teal, fontWeight = FontWeight.Bold) }
                    }
                }
                if (tap == null) row() else PressSurface(onClick = { tap(id) }, shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (on) 3.dp else 1.dp, if (on) Gold else if (id in found) Correct else Sand),
                    color = if (on) Gold.copy(alpha = .2f) else Color.White, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { row() }
            }
        }
    }
}

/** A note to draw on the staff. */
data class PlacedNote(val d: Int, val x: Float, val label: String? = null, val lit: Boolean = false, val ghost: Boolean = false)

/**
 * The grand staff, scaled to the width. `onStep`: tapping it gives a step (−11…11) as the web's staff game;
 * `regions` are tappable parts («أتعلّم»); `reveal` glows a row (the answer after a second miss).
 */
@Composable
fun StaffCanvas(
    notes: List<PlacedNote>, description: String, regions: Map<String, Rect> = emptyMap(), glow: Set<String> = emptySet(), found: Set<String> = emptySet(),
    open: String? = null, onRegion: ((String) -> Unit)? = null, reveal: Int? = null, onStep: ((Int) -> Unit)? = null, labelsAbove: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    var mod = Modifier.fillMaxWidth().widthIn(max = 520.dp).aspectRatio(Staff.W / Staff.H).semantics { contentDescription = description }
    if (onStep != null || onRegion != null) mod = mod.pointerInput(regions, onStep) {
        detectTapGestures { o ->
            val k = size.width / Staff.W
            val p = o / k
            if (onRegion != null) regions.entries.firstOrNull { it.value.inflate(4f).contains(p) }?.let { onRegion(it.key) }
            if (onStep != null && p.x > 50f) onStep(Staff.stepAt(p.y))
        }
    }
    Ltr {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(mod.background(Color.White, RoundedCornerShape(12.dp))) {
                val k = size.width / Staff.W
                scale(k, k, Offset.Zero) {
                    if (reveal != null) glowRect(Rect(56f, Staff.y(reveal) - Staff.HALF / 2, Staff.W - 8, Staff.y(reveal) + Staff.HALF / 2), Gold, true)
                    grandStaff()
                    regions.forEach { (id, r) -> if (id in glow || id == open) glowRect(r, if (id in glow) Gold else Teal, id in glow) else if (id in found) glowRect(r, Correct.copy(alpha = .5f), false) }
                    for (n in notes) {
                        noteHead(n.d, n.x, if (n.ghost) Ink.copy(alpha = .35f) else if (n.lit) Gold else Ink, hollow = n.ghost)
                        n.label?.let {
                            val y = Staff.y(n.d)
                            drawText(measurer, it, Offset(if (labelsAbove) n.x - 14 else n.x + 14, if (labelsAbove) (if (n.d >= 0) y - 30 else y + 8) else y - 9),
                                TextStyle(fontSize = 11.sp / k, color = Teal, fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.rotateOval(x: Float, y: Float) =
    rotate(-18f, Offset(x, y)) { drawOval(Ink, Offset(x - 8f, y - 5.8f), Size(16f, 11.6f)) }

/** The gaps between white keys (the half steps game, the scale pattern, «أتعلّم» gaps). */
class GapRow(val marks: (Int) -> String, val glow: Set<Int>, val found: Set<Int>, val enabled: Boolean = true, val onGap: (Int) -> Unit)

/**
 * A piano, low → high from left to right like a real one. White keys are at least 48dp wide (the keyboard scrolls
 * sideways on a narrow phone); every key is a button with its name for TalkBack.
 */
@Composable
fun Piano(
    from: String, to: String, labels: String, lit: Set<String>, glow: Set<String> = emptySet(), found: Set<String> = emptySet(),
    keyLabel: ((String) -> String?)? = null, onKey: (String) -> Unit, enabled: Boolean = true, gaps: GapRow? = null,
) {
    val whites = MusicTheory.whitesBetween(from, to)
    val n = whites.size
    Ltr {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val keyW: Dp = maxOf(48.dp, maxWidth / n)
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
                Column {
                    Box(Modifier.width(keyW * n).height(160.dp)) {
                        Row {
                            whites.forEach { w ->
                                val on = w in lit; val g = w in glow
                                val name = MusicTheory.nameOf(w) + if (w == "C4") " الوسطى" else ""
                                // The whole key width is the touch target (≥ 48 dp); the 1 dp gap is only drawn (#15).
                                Box(Modifier.width(keyW).fillMaxHeight()
                                    .gameClickable(enabled = enabled, onClickLabel = "اعزف") { onKey(w) }
                                    .semantics { contentDescription = name; if (g) stateDescription = "يلمع ✨" }
                                    .padding(1.dp)
                                    .background(when { on -> Gold; g -> Color(0xFFFFF1C4); w in found -> Color(0xFFE7F4EC); else -> Color.White }, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                                    .border(if (g) 4.dp else 1.dp, if (g) Gold else Ink, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)),
                                    contentAlignment = Alignment.BottomCenter) {
                                    val text = keyLabel?.invoke(w) ?: when (labels) { "names" -> MusicTheory.SOLFEGE[w[0]].orEmpty(); "letters" -> w[0].toString(); else -> "" }
                                    Text(text, Modifier.padding(bottom = 8.dp).clearAndSetSemantics { }, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Ink, textAlign = TextAlign.Center, maxLines = 1)
                                }
                            }
                        }
                        whites.forEachIndexed { i, w ->
                            val b = MusicTheory.blackAfter(w) ?: return@forEachIndexed
                            if (i == n - 1) return@forEachIndexed
                            val on = b in lit; val g = b in glow; val mark = "mark:$b" in lit
                            val bw = keyW * .66f
                            Box(Modifier.offset(x = keyW * (i + 1) - bw / 2).width(bw).height(98.dp)
                                .background(when { on -> Gold; mark -> Rose; g -> Color(0xFF6B5A2A); b in found -> Correct; else -> Ink }, RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                .border(if (g) 4.dp else 0.dp, if (g) Gold else Color.Transparent, RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                                .gameClickable(enabled = enabled, onClickLabel = "اعزف") { onKey(b) }
                                .semantics { contentDescription = "ملمس أسود بين ${MusicTheory.nameOf(w)} و${MusicTheory.nameOf(whites[i + 1])}"; if (g) stateDescription = "يلمع ✨" },
                                contentAlignment = Alignment.BottomCenter) {
                                keyLabel?.invoke(b)?.let { Text(it, Modifier.padding(bottom = 4.dp), color = Color.White, fontSize = 10.sp, maxLines = 1) }
                            }
                        }
                    }
                    if (gaps != null) Box(Modifier.width(keyW * n).height(52.dp)) {
                        (0 until n - 1).forEach { i ->
                            val g = i in gaps.glow; val done = i in gaps.found
                            Box(Modifier.offset(x = keyW * (i + 1) - keyW / 2).width(keyW).fillMaxHeight()
                                .gameClickable(enabled = gaps.enabled) { gaps.onGap(i) }
                                .semantics { contentDescription = "بين ${MusicTheory.nameOf(whites[i])} و${MusicTheory.nameOf(whites[i + 1])}" + gaps.marks(i).let { if (it.isBlank() || it == "·") "" else "، $it" } }
                                .padding(2.dp)
                                .background(when { g -> Gold.copy(alpha = .4f); done -> Correct.copy(alpha = .15f); else -> Color.White.copy(alpha = .8f) }, RoundedCornerShape(10.dp))
                                .border(if (g) 3.dp else 1.dp, if (g) Gold else Sand, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center) { Text(gaps.marks(i), fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, textAlign = TextAlign.Center) }
                        }
                    }
                }
            }
        }
    }
}
