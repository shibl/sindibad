@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.art

import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.MotionTextButton
import org.sindibad.android.ui.MotionButton
import org.sindibad.android.ui.PressSurface
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.art.ArtworkCodec
import org.sindibad.android.domain.art.Easel
import org.sindibad.android.domain.art.EaselMode
import org.sindibad.android.domain.art.EaselStroke
import org.sindibad.android.domain.quest.Line
import org.sindibad.android.ui.*
import org.sindibad.android.ui.quest.HelperLine
import java.util.UUID

// «مرسمي» (web: core/studio/easel.ts): a square sheet, ten colours, three brushes, an eraser, and three modes:
// free, mirror 🦋 (the line is copied across the middle) and mandala 🪷 (turned eight times round the centre).
// Unlike the web, a drawing can be kept: «احفظ في لوحاتي» saves it, compactly, in this profile on the device.
// The strokes already drawn are kept in one bitmap, released when the screen closes.

private val MODES = listOf(Triple(EaselMode.Free, "✏️", "حرّ"), Triple(EaselMode.Mirror, "🦋", "مرآة"), Triple(EaselMode.Mandala, "🪷", "ماندالا"))
private val StrokesSaver = Saver<List<EaselStroke>, String>(save = { ArtworkCodec.encode(it) }, restore = { ArtworkCodec.decode(it) })
private val GUIDE = 0x478A4FC9

/** Draws strokes on a sheet of [w] × [w] (or any size: x by width, y by height). */
fun drawStrokes(canvas: android.graphics.Canvas, strokes: List<EaselStroke>, w: Float, h: Float, paint: Paint = strokePaint()) {
    val path = Path()
    for (s in strokes) {
        paint.color = if (s.erase) Easel.PAPER.toInt() else Easel.COLORS[s.color].first.toInt()
        paint.strokeWidth = maxOf(1f, Easel.width(s.size, s.erase) * w)
        for (line in s.copies()) {
            path.reset()
            line.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x * w, y * h) else path.lineTo(x * w, y * h) }
            // A single tap is a dot.
            if (line.size == 1) path.lineTo(line[0].first * w + .01f, line[0].second * h)
            canvas.drawPath(path, paint)
        }
    }
}

fun strokePaint() = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

private fun drawGuides(canvas: android.graphics.Canvas, mode: EaselMode, w: Float, density: Float) {
    if (mode == EaselMode.Free) return
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = GUIDE; strokeWidth = 1.5f * density; pathEffect = DashPathEffect(floatArrayOf(6 * density, 5 * density), 0f) }
    if (mode == EaselMode.Mirror) { canvas.drawLine(w / 2, 0f, w / 2, w, p); return }
    val c = w / 2
    repeat(8) { i ->
        val a = i * Math.PI / 4
        canvas.drawLine(c, c, c + (c * Math.cos(a)).toFloat(), c + (c * Math.sin(a)).toFloat(), p)
    }
    for (r in listOf(.15f, .3f, .45f)) canvas.drawCircle(c, c, r * w, p)
}

@Composable
fun EaselScreen(profile: Profile, vm: GameViewModel) {
    var strokes by rememberSaveable(stateSaver = StrokesSaver) { mutableStateOf(emptyList()) }
    var color by rememberSaveable { mutableIntStateOf(1) }
    var size by rememberSaveable { mutableIntStateOf(1) }
    var erase by rememberSaveable { mutableStateOf(false) }
    var modeIndex by rememberSaveable { mutableIntStateOf(0) }
    var id by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var savedAs by rememberSaveable { mutableStateOf<String?>(null) }
    var line by rememberSaveable(stateSaver = Saver<Line, List<String>>({ listOf(it.text, it.mood.name) }, { Line(it[0], Mood.valueOf(it[1])) })) {
        mutableStateOf(Line("هذا مرسمك! 🖌️ اختر لوناً وارسم بإصبعك. جرّب «المرآة» 🦋 و«الماندالا» 🪷!", Mood.Cheer))
    }
    val mode = MODES[modeIndex].first
    val haptic = LocalHapticFeedback.current
    val code = remember(strokes) { ArtworkCodec.encode(strokes) }
    val saved = savedAs == code
    val full = Easel.points(strokes) >= Easel.MAX_POINTS
    val isNew = profile.artworks.none { it.id == id }
    val roomFull = isNew && profile.artworks.size >= Easel.MAX_WORKS
    // The strokes already finished, drawn once into a bitmap (rebuilt on undo or a new size); freed with the screen.
    val cache = remember { arrayOfNulls<Bitmap>(1) }
    var cached by remember { mutableIntStateOf(-1) }
    DisposableEffect(Unit) { onDispose { cache[0]?.recycle(); cache[0] = null } }
    var drawing by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        HelperLine("ريشة", line) { m, mod -> BrushHelper(m, mod) }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, 480.dp)
            val describe = "ورقة الرسم"
            Canvas(Modifier.size(side).clip(RoundedCornerShape(12.dp)).background(Color(Easel.PAPER)).border(3.dp, Ink, RoundedCornerShape(12.dp))
                .semantics {
                    contentDescription = describe
                    stateDescription = if (strokes.isEmpty()) "فارغة" else "عليها ${strokes.size} خطّ"
                    // TalkBack: a shape can be drawn without dragging.
                    customActions = listOf(
                        CustomAccessibilityAction("ارسم دائرة") { strokes = strokes + circleStroke(color, size, erase, mode); true },
                        CustomAccessibilityAction("ارسم خطّاً") { strokes = strokes + EaselStroke(color, size, erase, mode, listOf(.3f to .25f, .45f to .5f, .3f to .75f)); true },
                    )
                }
                .pointerInput(color, size, erase, mode) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val w = this.size.width.toFloat()
                        drawing = true
                        strokes = strokes + EaselStroke(color, size, erase, mode, listOf((down.position.x / w).coerceIn(0f, 1f) to (down.position.y / w).coerceIn(0f, 1f)))
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            change.consume()
                            strokes = Easel.extend(strokes, change.position.x / w, change.position.y / w)
                        }
                        drawing = false
                    }
                }) {
                val w = this.size.width
                val done = if (drawing) strokes.dropLast(1) else strokes
                var bmp = cache[0]
                if (bmp == null || bmp.width != w.toInt() || cached != done.hashCode()) {
                    if (bmp == null || bmp.width != w.toInt()) { bmp?.recycle(); bmp = createBitmap(w.toInt().coerceAtLeast(1), w.toInt().coerceAtLeast(1)); cache[0] = bmp }
                    bmp.eraseColor(Easel.PAPER.toInt())
                    drawStrokes(android.graphics.Canvas(bmp), done, w, w)
                    cached = done.hashCode()
                }
                drawIntoCanvas { c ->
                    c.nativeCanvas.drawBitmap(bmp, 0f, 0f, null)
                    if (drawing) strokes.lastOrNull()?.let { drawStrokes(c.nativeCanvas, listOf(it), w, w) }
                    drawGuides(c.nativeCanvas, mode, w, density)
                }
            }
        }
        if (full) Text("امتلأت الورقة بالخطوط ✋ احفظها أو ابدأ ورقة جديدة.", color = Color.White, style = MaterialTheme.typography.bodyMedium)
        PaperCard(Modifier.fillMaxWidth()) {
            Text("الألوان", fontWeight = FontWeight.Bold)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Easel.COLORS.forEachIndexed { i, (c, name) ->
                    val on = !erase && color == i
                    PressSurface(onClick = { color = i; erase = false }, shape = CircleShape, color = Color(c),
                        border = BorderStroke(if (on) 4.dp else 2.dp, if (on) Gold else Ink),
                        modifier = Modifier.size(48.dp).semantics { contentDescription = "فرشاة $name"; selected = on }) {}
                }
                PressSurface(onClick = { erase = true }, shape = CircleShape, color = Color(Easel.PAPER),
                    border = BorderStroke(if (erase) 4.dp else 2.dp, if (erase) Gold else Ink),
                    modifier = Modifier.size(48.dp).semantics { contentDescription = "ممحاة"; selected = erase }) {
                    Box(contentAlignment = Alignment.Center) { Text("🧽", fontSize = 22.sp) }
                }
            }
            Text("الفرشاة", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Easel.SIZES.forEachIndexed { i, (_, name) ->
                    Choice(name, size == i, Modifier.weight(1f)) { size = i }
                }
            }
            Text("طريقة الرسم", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MODES.forEachIndexed { i, (_, icon, name) -> Choice("$icon $name", modeIndex == i, Modifier.weight(1f)) { modeIndex = i } }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MotionOutlinedButton(onClick = { strokes = strokes.dropLast(1) }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = strokes.isNotEmpty()) { Text("↩️ تراجع") }
                MotionOutlinedButton(onClick = {
                    strokes = emptyList(); id = UUID.randomUUID().toString(); savedAs = null
                    line = Line("لوحة جميلة! 🎨 كل فنّان يبدأ بخطّ ودائرة.", Mood.Happy)
                }, Modifier.weight(1f).heightIn(min = 48.dp), enabled = strokes.isNotEmpty()) { Text("📄 ورقة جديدة") }
            }
            MotionButton(onClick = {
                if (roomFull) { line = Line("في «لوحاتي» ${Easel.MAX_WORKS} لوحة، وهذا أكثر ما يتّسع له. احذف لوحة من رواق اللوحات لتحفظ هذه. 🖼️", Mood.Think); return@MotionButton }
                vm.saveArtwork(id, code); savedAs = code
                if (profile.preferences.haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                line = Line("حفظنا لوحتك في «لوحاتي»! 🖼️ تجدها في رواق اللوحات.", Mood.Cheer)
            }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = strokes.isNotEmpty() && !saved,
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) {
                Text(if (saved) "✓ محفوظة في لوحاتي" else "💾 احفظ في لوحاتي", style = MaterialTheme.typography.titleMedium)
            }
            MotionTextButton(onClick = { vm.navigate(Screen.ArtGallery) }, Modifier.heightIn(min = 48.dp)) { Text("🖼️ رواق اللوحات (${profile.artworks.size + profile.gallery.size})") }
        }
    }
}

@Composable
private fun Choice(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    PressSurface(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).semantics { selected = on; role = Role.RadioButton },
        shape = RoundedCornerShape(12.dp), color = if (on) Gold.copy(alpha = .35f) else Color.White, border = BorderStroke(if (on) 3.dp else 1.dp, if (on) Ink else Sand)) {
        Box(contentAlignment = Alignment.Center) { Text(label, Modifier.padding(6.dp), textAlign = TextAlign.Center, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
    }
}

private fun circleStroke(color: Int, size: Int, erase: Boolean, mode: EaselMode) =
    EaselStroke(color, size, erase, mode, List(33) { i -> val a = i / 32.0 * 2 * Math.PI; (.5f + .2f * Math.cos(a).toFloat()) to (.5f + .2f * Math.sin(a).toFloat()) })
