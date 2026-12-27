package org.sindibad.android.ui.walk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.walk.LettersJob
import org.sindibad.android.ui.*

/** The two guides offer optional hands-on play. Neither visit mints stars or repeatable pearls. */
@Composable
internal fun ShoreVisit(job: LettersJob, hero: Hero, settings: () -> Unit, leave: () -> Unit) {
    val fisher = job == LettersJob.Fishing
    var introduced by rememberSaveable(job) { mutableStateOf(false) }
    if (!introduced) {
        val card = if (fisher) org.sindibad.android.domain.LearnCard("كيف أصف السمكة؟",
            "السمكةُ كبيرةٌ. نتحدّث عن السمكة، ونخبر عن حجمها. اصطد الكبيرة ودَع الصغيرة تكبر.",
            listOf("السمكةُ", "كبيرةٌ"), listOf("مبتدأ", "خبر"))
        else org.sindibad.android.domain.LearnCard("حركة آخر الكلمة",
            "في «جمعَ الولدُ اللؤلؤَ» نرى ضمّة على الفاعل وفتحة على المفعول به. انظر إلى الحركة الأخيرة قبل أن تختار.",
            listOf("الولدُ", "اللؤلؤَ"), listOf("ضمّة", "فتحة"))
        ResidentPreview(job, card, 1, 1) { introduced = true }
        return
    }
    val total = if (fisher) 3 else 6
    var kept by rememberSaveable(job) { mutableStateOf(emptyList<Int>()) }
    var tip by rememberSaveable(job) { mutableStateOf("") }
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val round = kept.size / 3
    val note = when {
        kept.size >= total -> if (fisher) "امتلأت السلّة! اتبع الطريق شمالاً إلى الساحة، واسأل الحكواتي عن الحروف الذهبية."
            else "اكتمل العقد! تذكّر: الضمّة للرفع والفتحة للنصب. ابحث عن صندوق الحديقة خلف جسر الكلمات."
        tip.isNotEmpty() -> tip
        fisher -> "اسحب الشبكة إلى السمكات الكبيرة الثلاث. دع الصغار تكبر في البحر."
        round == 0 -> "افتح الأصداف واسحب اللآلئ التي تنتهي كلماتها بضمّة إلى خيط العقد."
        else -> "والآن اجمع اللآلئ الثلاث التي تنتهي كلماتها بفتحة."
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            MotionTextButton(onClick = leave) { Text("عودة", color = Color.White) }
            WorkshopLabel(job.workplace, Modifier.weight(1f), size = 18)
            MotionTextButton(onClick = settings, modifier = Modifier.semantics { contentDescription = "الإعدادات" }) {
                Text("⚙", fontSize = 22.sp, color = Color.White)
            }
        }
        Room(job, hero, kept.size, total, note, null) {
            if (kept.size == total) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    WorkshopLabel(if (fisher) "🐟   🐟   🐟" else "●  ◉  ●  ◉  ●  ◉", color = Brass, size = 28)
                    GoldButton("نعود إلى الجزيرة", onClick = leave)
                }
            } else {
                val table = remember(job, round) { Table() }
                fun gather(id: Int, correct: Boolean) {
                    if (id in kept) return
                    audio.answer(correct)
                    haptics.play(if (correct) HapticCue.Success else HapticCue.Error)
                    tip = if (correct) "" else when {
                        fisher -> "هذه السمكة صغيرة، أَعِدها إلى الماء وابحث عن سمكة أكبر."
                        round == 0 -> "تأمّل آخر الكلمة. نحتاج إلى ضمّة مثل ضمّة «البحرُ»."
                        else -> "ابحث عن فتحة في آخر الكلمة مثل «الشاطئَ»."
                    }
                    if (correct) kept = kept + id
                }
                TableSurface(table, Modifier.fillMaxSize()) {
                    if (fisher) FishingNet(table, kept, ::gather)
                    else PearlString(table, kept, round, ::gather)
                }
            }
        }
    }
}

@Composable
private fun FishingNet(table: Table, caught: List<Int>, take: (Int, Boolean) -> Unit) {
    val calm = LocalCalmMotion.current
    var clock by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        if (!calm) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { clock = (it - start) / 1e9f }
        }
    }
    val net = Piece(0, "شبكة", Prop.Net)
    table.drop = { _, index -> take(index, index % 2 == 0) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).background(DeepWater, RoundedCornerShape(13.dp))) {
            val wide = maxWidth
            val high = maxHeight
            Canvas(Modifier.fillMaxSize()) {
                repeat(12) { i ->
                    val t = clock * .5 + i
                    val x = size.width * ((i * 37) % 100) / 100 + 5 * sin(t).toFloat()
                    val y = size.height * ((i * 29 + 13) % 100) / 100
                    drawCircle(Color.White.copy(alpha = .32f), (i % 4 + 1).dp.toPx(), Offset(x, y), style = Stroke(1.dp.toPx()))
                }
            }
            for (i in 0 until 5) if (i !in caught) {
                val big = i % 2 == 0
                val width = if (big) 80.dp else 54.dp
                val col = if (big) i / 2 else (i - 1) / 2
                val x = ((wide - width) * (if (big) col * .5f else col * .56f + .22f))
                val y = ((high - 52.dp) * if (big) .15f else .84f)
                Receiver(table, i, if (big) "سمكة كبيرة" else "سمكة صغيرة", Modifier.absoluteOffset {
                    IntOffset(x.roundToPx() + (sin(clock * 1.15 + i) * 6.dp.toPx()).toInt(),
                        y.roundToPx() + (sin(clock * 2.0 + i) * 3.dp.toPx()).toInt())
                }.size(width, 52.dp), remove = { take(i, big) }) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width; val h = size.height
                        val body = if (big) Color(0xFFFFC457) else Color(0xFFAFE8E8)
                        val tail = Path().apply {
                            moveTo(w * .69f, h * .5f)
                            lineTo(w * .99f, h * .18f); lineTo(w * .99f, h * .82f); close()
                        }
                        drawPath(tail, body)
                        drawPath(tail, Walnut, style = Stroke(1.5.dp.toPx()))
                        val r = h * if (big) .32f else .21f
                        drawOval(body, Offset(w * .04f, h / 2 - r), Size(w * .76f, 2 * r))
                        drawOval(Walnut, Offset(w * .04f, h / 2 - r), Size(w * .76f, 2 * r), style = Stroke(1.5.dp.toPx()))
                        drawCircle(Ink, 3.dp.toPx(), Offset(w * .21f, h * .46f))
                        drawCircle(Color.White, 1.dp.toPx(), Offset(w * .20f, h * .44f))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(62.dp), horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically) {
            LooseObject(table, net, Modifier.width(100.dp).height(59.dp))
            WorkshopLabel("سلّة الصيد  " + "🐟".repeat(caught.size), size = 16)
        }
    }
}

@Composable
private fun PearlString(table: Table, collected: List<Int>, round: Int, take: (Int, Boolean) -> Unit) {
    val words = listOf("البحرُ", "السفينةَ", "القمرُ", "الشمسَ", "الكتابُ", "الشاطئَ")
    var opened by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    table.drop = { item, _ -> take(item.id, item.id % 2 == round) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Receiver(table, 0, "خيط العقد", Modifier.fillMaxWidth().weight(.76f)) {
            Canvas(Modifier.fillMaxSize()) {
                drawLine(Brass, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx())
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                repeat(6) { i ->
                    val filled = i < collected.size
                    Box(Modifier.size(36.dp).background(if (filled) Vellum else Walnut, CircleShape)
                        .border(2.dp, Brass, CircleShape), contentAlignment = Alignment.Center) {
                        WorkshopLabel(if (!filled) "○" else if (i < 3) "ـُ" else "ـَ", color = if (filled) Ink else Gold, size = 19)
                    }
                }
            }
        }
        listOf(listOf(1, 4, 0), listOf(2, 5, 3)).forEach { ids ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ids.forEach { i ->
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        when (i) {
                            in collected -> WorkshopLabel("✓", color = Brass)
                            in opened -> LooseObject(table, Piece(i, words[i], Prop.Scrap), Modifier.fillMaxSize())
                            else -> Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClickLabel = "افتح الصدفة") {
                                opened = opened + i
                            }, contentAlignment = Alignment.Center) { WorkshopLabel("🐚", size = 37) }
                        }
                    }
                }
            }
        }
    }
}
