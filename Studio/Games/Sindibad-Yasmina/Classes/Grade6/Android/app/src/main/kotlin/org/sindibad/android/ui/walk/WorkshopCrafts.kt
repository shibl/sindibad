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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.sindibad.android.domain.Question
import org.sindibad.android.domain.walk.*
import org.sindibad.android.ui.*
import kotlin.math.abs
import kotlin.random.Random

internal typealias Delivery = (Question, List<Int>) -> Unit

@Composable
internal fun RestoreVerse(q: Question, table: Table, restored: Boolean, attempt: Delivery) {
    val target = q.answer.single()
    val inks = listOf("ـَ", "ـُ")
    var inked by rememberSaveable(q.id) { mutableStateOf(listOf(-1, -1)) }
    val calm = LocalCalmMotion.current
    var flight by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(restored) {
        if (restored) gameMotion(if (calm) 100 else 850) { flight = smoothMotion(it) }
    }
    table.drop = { piece, destination ->
        val i = destination - 1
        if (i in inked.indices && piece.id in inks.indices) {
            val next = inked.placeType(piece.id, i, inks.indices)
            inked = next
            if (-1 !in next) {
                val slot = next.indexOf(target - 1) + 1
                if (slot != target) inked = listOf(-1, -1)
                attempt(q, listOf(slot))
            }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().weight(1.1f).graphicsLayer {
            if (!calm) { rotationZ = flight * -5f; translationY = -size.height * .22f * flight }
        }.background(Vellum, RoundedCornerShape(14.dp)).border(3.dp, Brass, RoundedCornerShape(14.dp)).padding(5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WorkshopLabel(q.choices.first(), Modifier.weight(.78f), Walnut, 20)
            q.choices.drop(1).forEachIndexed { i, word ->
                val bare = word.trimEnd('َ','ُ','ً','ٌ','ِ','ٍ')
                val mark = inked[i]
                Receiver(table, i + 1, "حركة $bare", Modifier.weight(1.1f).fillMaxHeight(),
                    remove = { inked = inked.mapIndexed { j, x -> if (i == j) -1 else x } }) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        WorkshopLabel(if (restored) word else bare + when (mark) {
                            0 -> if (word.endsWith('ً')) "ً" else "َ"
                            1 -> if (word.endsWith('ٌ')) "ٌ" else "ُ"
                            else -> ""
                        }, color = if (restored) Correct else Walnut, size = 20)
                        Box(Modifier.fillMaxWidth(.84f).height(3.dp).background(
                            if (mark < 0) Brass else Lacquer[mark], CircleShape))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(.9f), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly) {
            if (restored) WorkshopLabel("✿  ${q.choices.joinToString(" ")}  ✿", color = Vellum, size = 20)
            else inks.forEachIndexed { i, mark ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (i !in inked) LooseObject(table, Piece(i, mark, Prop.Drop), Modifier.size(78.dp, 53.dp))
                    else WorkshopLabel("✓", Modifier.height(53.dp), Brass, 20)
                    WorkshopLabel(if (i == 0) "فتحة" else "ضمّة", color = Vellum, size = 15)
                }
            }
        }
    }
}

/** Repair a letter on the writing desk with one of the four physical seals in the stamp rack. */
@Composable
internal fun SealLetter(q: Question, table: Table, order: List<Int>, sealed: Boolean, attempt: Delivery) {
    var imprint by rememberSaveable(q.id) { mutableIntStateOf(-1) }
    val quiet = LocalCalmMotion.current
    var flight by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(sealed) {
        if (sealed && !quiet) gameMotion(760) { flight = smoothMotion(it) }
    }
    fun dispatch(id: Int) {
        if (table.enabled && id in q.choices.indices) {
            if (!q.accepts(listOf(id))) imprint = -1
            attempt(q, listOf(id))
        }
    }
    table.drop = { piece, target ->
        if (target == 0 && piece.prop == Prop.Stamp) imprint = piece.id
        else if (target == 1 && piece.prop == Prop.Mail && piece.id == imprint) dispatch(piece.id)
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().weight(1.08f), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (imprint < 0) Receiver(table, 0, "موضع الشمع", Modifier.weight(1f).fillMaxHeight()) {
                Column(Modifier.fillMaxSize().background(Vellum, RoundedCornerShape(8.dp))
                    .border(2.dp, Brass, RoundedCornerShape(8.dp)).padding(5.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    WorkshopLabel(q.workshopLine().replace("___", "……"), color = Walnut, size = 16)
                    WorkshopLabel("●  الشمع الساخن", color = Color(0xFF922E27), size = 14)
                }
            } else {
                Box(Modifier.weight(1f).fillMaxHeight().graphicsLayer {
                    translationX = -size.width * flight
                    rotationZ = -flight * 12f
                    alpha = 1f - flight
                }) {
                    val word = q.choices[imprint]
                    LooseObject(table, Piece(imprint, word, Prop.Mail), Modifier.fillMaxSize())
                }
                Receiver(table, 1, "حقيبة الساعي", Modifier.weight(.78f).fillMaxHeight()
                    .background(Walnut, RoundedCornerShape(15.dp)).border(2.dp, Brass, RoundedCornerShape(15.dp))) {
                    WorkshopLabel(if (sealed) "✦ أُرسلت" else "✉  حقيبة الساعي", color = Brass, size = 15)
                }
            }
        }
        if (imprint >= 0) {
            Column(Modifier.fillMaxWidth().weight(1f).background(Vellum, RoundedCornerShape(8.dp)).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val draft = q.workshopLine()
                WorkshopLabel(if ("___" in draft) draft.replace("___", q.choices[imprint]) else "ختمي: ${q.choices[imprint]}",
                    color = Walnut, size = 16)
                if (!sealed) MotionTextButton(onClick = { imprint = -1; table.selected = null }) {
                    Text("أُذيب الشمع وأغيّر الختم", color = Teal)
                }
            }
        } else Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            order.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    row.forEach { id -> LooseObject(table, Piece(id, q.choices[id], Prop.Stamp), Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

/** Build the whole line. For the word banks either requested role still requires both fragments. */
@Composable
internal fun AssembleLine(job: LettersJob, q: Question, table: Table, seed: Int, complete: Boolean, attempt: Delivery) {
    val press = job == LettersJob.Press
    val gate = job == LettersJob.Gate
    val calm = LocalCalmMotion.current
    var movement by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(complete) {
        if (complete) gameMotion(if (calm) 130 else if (gate || press) 880 else 550) { movement = smoothMotion(it) }
    }
    val labels = when (job) {
        LettersJob.Press -> q.slots
        LettersJob.Gate -> listOf("الفاعل", "المفعول به")
        else -> listOf("المبتدأ", "الخبر")
    }
    val pieces = remember(q.id, seed) {
        val available = if (gate) listOf(1, 2) else q.choices.indices.toList()
        available.shuffled(Random(seed)).map { i ->
            Piece(i, q.choices[i], when {
                press -> Prop.Type
                gate -> Prop.Disk
                else -> Prop.Scrap
            })
        }
    }
    var line by rememberSaveable(q.id) { mutableStateOf(List(labels.size) { -1 }) }
    val audio = org.sindibad.android.audio.LocalGameAudio.current
    var correction by remember { mutableIntStateOf(0) }
    var shake by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(correction) {
        if (!calm && correction > 0) gameMotion(390) { shake = kotlin.math.sin(it * 12.56f) * (1 - it) }
    }
    fun checkLine(arranged: List<Int>) {
        if (arranged.any { it < 0 } || !table.enabled) return
        val response = if (press) arranged else listOf(arranged[q.answer.single() - if (gate) 1 else 0])
        if (!q.accepts(response)) {
            correction++
            line = List(labels.size) { -1 }
        }
        attempt(q, response)
    }
    table.drop = { piece, slot ->
        if (slot in line.indices) {
            line = line.placeType(piece.id, slot, q.choices.indices)
            if (!press && !gate && -1 !in line) checkLine(line)
            else audio.playSamples(org.sindibad.android.audio.JourneySound.tap)
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (press) WorkshopLabel(q.prompt.removePrefix("ابنِ "), color = Brass, size = 15)
        if (gate) WorkshopLabel("🔐  ${q.choices.first()}  ·  قفل البوابة", color = Brass, size = 18)
        val surface = if (gate) Color(0xFF713F1F) else if (press && !complete) Color(0xFF382826) else Vellum
        Row(Modifier.fillMaxWidth().weight(1f).graphicsLayer {
            if (!calm && complete && !press && !gate) {
                rotationY = -movement * 73f
                transformOrigin = TransformOrigin(1f, .5f)
                alpha = 1f - .55f * movement
                cameraDistance = 12f * density
            }
        }.background(surface, RoundedCornerShape(12.dp))
            .border(3.dp, if (gate || press) Brass else Timber, RoundedCornerShape(12.dp)).padding(7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            line.indices.forEach { i ->
                val filled = line[i]
                val settle by animateFloatAsState(if (filled >= 0) 1f else 0f, tween(if (calm) 0 else 260), label = "settle")
                val label = labels[i]
                val page = !press && !gate
                Receiver(table, i, if (filled >= 0) "$label، ${q.choices[filled]}، أعد القطعة" else label,
                    Modifier.weight(1f).fillMaxHeight(), remove = {
                        line = line.mapIndexed { k, old -> if (k == i) -1 else old }
                    }) {
                    Column(Modifier.fillMaxSize().graphicsLayer {
                        translationY = -size.height * .1f * settle * (1f - settle) * 4
                        translationX = 9.dp.toPx() * shake
                        if (gate && complete && !calm) {
                            rotationZ = 180f * (movement * 2f).coerceAtMost(1f)
                            translationX = size.width * (if (i == 0) 1f else -1f) * ((movement - .55f) / .45f).coerceIn(0f, 1f)
                            alpha = 1f - ((movement - .55f) / .45f).coerceIn(0f, 1f)
                        }
                    }.then(when {
                        gate -> Modifier.background(Walnut, CircleShape).border(2.dp, Brass, CircleShape)
                        page -> Modifier.background(Color(0xFFFFF7DA), RoundedCornerShape(4.dp)).border(1.dp, Sand, RoundedCornerShape(4.dp))
                        else -> Modifier.background(if (complete) Vellum else Color(0xFF1F1916), RoundedCornerShape(4.dp))
                    }), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        if (!complete) WorkshopLabel(label, color = if (page) Timber else Brass, size = 14)
                        Crossfade(filled, animationSpec = tween(if (calm) 0 else 180), label = "word") { word ->
                            WorkshopLabel(if (word >= 0) q.choices[word] else "⋯",
                            color = if (page || (press && complete)) Ink else Color.White, size = if (press) 17 else 20)
                        }
                    }
                }
            }
        }
        if (complete) {
            Box(Modifier.fillMaxWidth().weight(.95f), contentAlignment = Alignment.Center) {
                when {
                    press -> Column(Modifier.fillMaxWidth(.9f).graphicsLayer {
                        translationY = if (calm) 0f else -size.height * (1f - movement)
                        alpha = movement
                    }.background(Vellum, RoundedCornerShape(5.dp)).border(2.dp, Brass, RoundedCornerShape(5.dp)).padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        WorkshopLabel(q.answerText(), color = Ink, size = 18)
                        WorkshopLabel("✦ طُبِعَت ✦", color = Teal, size = 14)
                    }
                    gate -> WorkshopLabel("🔓 انفتح القفل!", color = Brass, size = 22)
                    else -> WorkshopLabel("✦ اكتملت صفحة ✦", color = Brass, size = 19)
                }
            }
        } else {
            Column(Modifier.weight(if (press) 1.4f else .85f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pieces.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { piece ->
                            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                Crossfade(piece.id in line, animationSpec = tween(if (calm) 0 else 170), label = "return") { used ->
                                    if (!used && piece.id !in line) LooseObject(table, piece, Modifier.fillMaxSize())
                                    else WorkshopLabel("✓", color = Brass)
                                }
                            }
                        }
                    }
                }
            }
            if (press || gate) {
                val ready = -1 !in line
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    MotionTextButton(onClick = { line = List(labels.size) { -1 }; table.selected = null }) {
                        Text(if (press) "أفرغ القالب" else "أعد القرصين", color = Vellum)
                    }
                    if (press) PressHandle(ready, Modifier.weight(1f)) { checkLine(line) }
                    else TurnKey(ready, Modifier.weight(1f)) { checkLine(line) }
                }
            }
        }
    }
}

@Composable
private fun PressHandle(ready: Boolean, modifier: Modifier, printLine: () -> Unit) {
    var travel by remember { mutableFloatStateOf(0f) }
    val currentPrint by rememberUpdatedState(printLine)
    Box(modifier.height(52.dp).background(if (ready) Gold else Timber, RoundedCornerShape(12.dp))
        .pointerInput(ready) {
            if (ready) detectVerticalDragGestures(onDragEnd = {
                if (travel > .38f) currentPrint()
                travel = 0f
            }, onDragCancel = { travel = 0f }) { change, delta ->
                change.consume()
                travel = (travel + delta / size.height).coerceIn(0f, 1f)
            }
        }.clickable(enabled = ready, role = Role.Button, onClick = printLine),
        contentAlignment = Alignment.Center) {
        WorkshopLabel("↓ اسحب للطباعة", Modifier.offset(y = (travel * 12).dp), if (ready) Ink else Vellum, 16)
    }
}

/** Turn the brass key by tracing the arc. A tap provides the same action for switch access. */
@Composable
private fun TurnKey(ready: Boolean, modifier: Modifier, unlock: () -> Unit) {
    val latest by rememberUpdatedState(unlock)
    var turns by remember(ready) { mutableFloatStateOf(0f) }
    Row(modifier.height(54.dp).background(Walnut, RoundedCornerShape(14.dp))
        .border(2.dp, if (ready) Brass else Timber, RoundedCornerShape(14.dp))
        .pointerInput(ready) {
            if (!ready) return@pointerInput
            detectDragGestures(onDragEnd = {
                if (turns >= .68f) latest()
                turns = 0f
            }, onDragCancel = { turns = 0f }) { change, delta ->
                change.consume()
                turns = (turns + delta.getDistance() / (size.height * 1.65f)).coerceAtMost(1f)
            }
        }.clickable(enabled = ready, onClickLabel = "أدر المفتاح", role = Role.Button, onClick = unlock),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val tint = if (ready) Brass else Timber
        Canvas(Modifier.size(50.dp)) {
            val r = size.minDimension * .40f
            drawCircle(Color(0xFF241B17), r)
            drawArc(tint, -90f, 360f * turns, false, style = Stroke(3.dp.toPx()))
            rotate(180f * turns) {
                drawCircle(tint, r * .28f, center - Offset(r * .42f, 0f), style = Stroke(3.dp.toPx()))
                drawLine(tint, center - Offset(r * .15f, 0f), center + Offset(r * .7f, 0f), 3.dp.toPx())
                drawLine(tint, center + Offset(r * .56f, 0f), center + Offset(r * .56f, r * .29f), 3.dp.toPx())
            }
        }
        WorkshopLabel(if (ready) "أدِر المفتاح" else "أكمل القفل", color = Vellum, size = 14)
    }
}
