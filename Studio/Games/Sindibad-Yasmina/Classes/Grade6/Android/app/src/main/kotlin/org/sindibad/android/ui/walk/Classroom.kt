package org.sindibad.android.ui.walk

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.sindibad.android.domain.Question
import org.sindibad.android.domain.walk.classDelivery
import org.sindibad.android.domain.walk.*
import org.sindibad.android.ui.*
import kotlin.math.abs
import kotlin.random.Random

import androidx.compose.material3.TextButton


/** The board, children's desks and teacher's tray use fractions of the painted classroom.
 * Keep them on a single canvas in either orientation, including during a drag. */
@Composable
internal fun HudaRoom(speech: String, count: Int, total: Int, help: () -> Unit, teacher: @Composable () -> Unit, play: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Walnut)) {
        Row(Modifier.fillMaxWidth().padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            WorkshopLabel("صفّ هدى   ★ $count/$total", Modifier.weight(1f), Brass, 16)
            TextButton(onClick = help) { Text("دفتر هدى  ؟", color = Vellum) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val classroom = locationImage("classroom")
            if (classroom != null) Canvas(Modifier.fillMaxSize()) {
                drawImage(classroom, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            }
            teacher()
            play()
            key(speech) {
                Text(speech, Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .10f)
                    .fillMaxWidth(.62f).height(maxHeight * .17f).verticalScroll(rememberScrollState()),
                    color = Color.White, fontFamily = ArabicFont, fontSize = 16.sp, lineHeight = 22.sp,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun Classroom(q: Question, table: Table, seed: Int, done: Boolean, attempt: Delivery) {
    val calm = LocalCalmMotion.current
    val cards = remember(q.id, seed) { q.choices.indices.shuffled(Random(seed)) }
    val roles = listOf("الفعل الناسخ", "اسمه المرفوع", "خبره المنصوب")
    var desks by rememberSaveable(q.id) { mutableStateOf(listOf(-1, -1, -1)) }
    var misses by remember { mutableIntStateOf(0) }
    var wobble by remember { mutableFloatStateOf(0f) }
    val audio = org.sindibad.android.audio.LocalGameAudio.current
    LaunchedEffect(misses) {
        if (!calm && misses > 0) gameMotion(380) { wobble = kotlin.math.sin(it * 12.56f) * (1f - it) }
    }
    table.drop = { card, seat ->
        val next = desks.placeType(card.id, seat, q.choices.indices)
        desks = next
        val delivery = q.classDelivery(next)
        if (delivery != null) {
            if (!q.accepts(delivery)) {
                misses++
                // Keep every correctly seated word in the room for the next attempt.
                desks = next.mapIndexed { role, word -> if (role == word) word else -1 }
            }
            attempt(q, delivery)
        } else audio.playSamples(org.sindibad.android.audio.JourneySound.tap)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        val w = maxWidth
        val page = remember(q.id) { mutableFloatStateOf(if (calm) 1f else 0f) }
        LaunchedEffect(q.id) { if (!calm) gameMotion(360) { page.floatValue = smoothMotion(it) } }
        Row(Modifier.align(Alignment.TopCenter).padding(top = h * .276f).fillMaxWidth(.63f).height(h * .125f),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceEvenly) {
            desks.forEachIndexed { role, id ->
                Crossfade(id, animationSpec = tween(if (calm) 0 else 160), label = "chalk") { word ->
                    WorkshopLabel(if (word < 0) "ــــــ" else q.choices[word],
                        color = if (done) Brass else Color.White, size = 19)
                }
            }
        }
        // Absolute coordinates follow the physical desks. Arabic reads from the right.
        roles.forEachIndexed { role, title ->
            val placed = desks[role]
            val rise by animateFloatAsState(if (placed >= 0) 1f else 0f, tween(if (calm) 0 else 300), label = "pupil")
            val center = listOf(.777f, .505f, .224f)[role]
            Receiver(table, role, title, Modifier.align(AbsoluteAlignment.TopLeft)
                .absoluteOffset(x = w * (center - .13f), y = h * .62f).width(w * .26f).height(h * .19f),
                remove = { desks = desks.mapIndexed { i, old -> if (i == role) -1 else old } }) {
                Column(Modifier.fillMaxWidth(.92f).graphicsLayer {
                    rotationZ = wobble * 5f
                    translationY = -rise * 4.dp.toPx()
                }.background(if (done) Teal else Walnut, RoundedCornerShape(7.dp))
                    .border(1.dp, Brass, RoundedCornerShape(7.dp)).padding(3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    WorkshopLabel(title, color = Brass, size = 14)
                    if (placed >= 0) WorkshopLabel(q.choices[placed], size = 17)
                }
            }
            if (done) WorkshopLabel("★", Modifier.align(AbsoluteAlignment.TopLeft)
                .absoluteOffset(w * (center - .04f), h * .37f).width(w * .08f), Brass, 25)
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth(.96f).height((h * .155f).coerceAtLeast(50.dp))
            .graphicsLayer { alpha = page.floatValue; translationY = (1f - alpha) * size.height }
            .padding(bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            cards.forEach { word ->
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (word !in desks) LooseObject(table, Piece(word, q.choices[word], Prop.Scrap), Modifier.fillMaxSize())
                    else WorkshopLabel(if (done) "★" else "✓", color = Brass, size = 21)
                }
            }
        }
    }
}
