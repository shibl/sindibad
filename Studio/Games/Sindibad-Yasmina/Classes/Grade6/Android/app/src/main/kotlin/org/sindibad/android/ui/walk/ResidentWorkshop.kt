package org.sindibad.android.ui.walk

import android.graphics.BitmapFactory
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.sindibad.android.GameViewModel
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.content.ArabicTopics
import org.sindibad.android.domain.*
import org.sindibad.android.domain.walk.*
import org.sindibad.android.ui.*


internal val LettersJob.workplace: String get() = when (this) {
    LettersJob.Books -> "مكتبة سلمى"
    LettersJob.Story -> "مسرح الحكواتي"
    LettersJob.Gate -> "بوّابة الخطّاط"
    LettersJob.Class -> "صفّ المعلّمة هدى"
    LettersJob.Verse -> "شرفة الشاعرة وداد"
    LettersJob.Mail -> "دار البريد"
    LettersJob.Letters -> "ديوان الكاتب"
    LettersJob.Press -> "مطبعة جميل"
    LettersJob.Fishing -> "رصيف الصيّاد"
    LettersJob.Necklace -> "شاطئ اللآلئ"
}

internal val LettersJob.invitation: String get() = when (this) {
    LettersJob.Books -> "وصلت شحنة كتب إلى مكتبتي، لكنّ عناوينها اختلطت. تعال إلى الداخل وساعدني في تعبئة الصناديق!"
    LettersJob.Story -> "تمزّقت صفحات حكايتي قبل أن يصل الأطفال. تعال إلى المسرح نلصق شطري كل سطر."
    LettersJob.Gate -> "عبثت الريح بأقراص البوّابة. تعال نُعد كلّ كلمة إلى قفلها حتى يمرّ أهل الجزيرة."
    LettersJob.Class -> "جلست الكلمات في المقاعد الخطأ! تعال نوزّع بطاقات الجملة على تلاميذي ونملأ لوح الصفّ قبل أن يرنّ الجرس."
    LettersJob.Verse -> "تناثرت حركات قصيدتي مع الياسمين. تعال إلى الشرفة نعيدها بالحبر!"
    LettersJob.Mail -> "سقطت الرسائل من حقيبتي! تعال إلى دار البريد لنرتّبها قبل إبحار السفينة."
    LettersJob.Letters -> "بقيت رسائل كثيرة بلا أختام. ادخل ديواني وساعدني على إتمامها."
    LettersJob.Press -> "سقطت قطع الطباعة من القالب! ساعدني في صفّ الحروف وطباعة كتاب جديد."
    LettersJob.Fishing -> "تعال إلى الرصيف. سأعلّمك كيف نصطاد السمك الكبير ونترك الصغير يكبر."
    LettersJob.Necklace -> "جمعتُ أصدافاً كثيرة. تعال نصنع عقداً من لآلئ الحركات!"
}

private val LettersJob.outcome get() = when (this) {
    LettersJob.Books -> "كلُّ كتابٍ في صندوقه! أصبحت المكتبة جاهزةً للقرّاء."
    LettersJob.Story -> "عادت صفحات الحكاية إلى مكانها. أستطيع الآن أن أرويها لأطفال الساحة!"
    LettersJob.Gate -> "دارت الأقفال وانفتحت البوّابة! الطريق إلى نُصب العلم سالك."
    LettersJob.Class -> "أصبح اللوح جاهزاً، وسيجد التلاميذ الاسم والخبر بسهولة."
    LettersJob.Verse -> "عادت الحركات إلى أبياتي. سأقرأ القصيدة الليلة على السطح."
    LettersJob.Mail -> "امتلأت حقائب البريد بالرسائل المرتّبة. حان وقت التوصيل!"
    LettersJob.Letters -> "جفّ الحبر على الرسائل الصحيحة. حان وقت إرسالها!"
    LettersJob.Press -> "نجحت الطباعة! هذه أوّل نسخة من كتاب الجزيرة الجديد."
    LettersJob.Fishing -> "شكراً لإنقاذ الأسماك الصغيرة! اتبع الطريق شمالاً إلى الساحة."
    LettersJob.Necklace -> "اكتمل عقدي! ستجد صندوق اللآلئ المخفيّ في الحديقة بعد جسر الكلمات."
}

@Composable
internal fun locationImage(file: String): ImageBitmap? {
    val app = LocalContext.current.applicationContext
    return produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            app.assets.open("png/walk/$file.png").use { requireNotNull(BitmapFactory.decodeStream(it)).asImageBitmap() }
        }
    }.value
}

/** Illustrated interiors, with the same inhabitants and chosen sailor as the walking scene. */
@Composable
internal fun Room(job: LettersJob, hero: Hero, count: Int, total: Int, speech: String, help: (() -> Unit)?, picture: Int? = null,
    work: @Composable () -> Unit) {
    val atlas = if (job == LettersJob.Class && help != null) null else locationImage("letters-rooms")
    val host = remember(job) { HumanRig.resident(job.host) }
    val sailor = remember(hero) { HumanRig.hero(hero.asset) }
    val costumes = rememberRigArt(listOf(host.name, sailor.name))
    val quiet = LocalCalmMotion.current
    var seconds by remember { mutableFloatStateOf(0f) }
    var talking by remember(speech) { mutableStateOf(true) }
    LaunchedEffect(speech) {
        delay((speech.length * 26L).coerceIn(400L, 2200L))
        talking = false
    }
    LaunchedEffect(quiet) {
        if (!quiet) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { seconds = (it - start) / 1e9f }
        }
    }
    val wall = when (job) {
        LettersJob.Class -> Color(0xFF204A41)
        LettersJob.Verse, LettersJob.Story -> Color(0xFF263048)
        LettersJob.Gate -> Color(0xFF663A28)
        LettersJob.Fishing -> Sea
        LettersJob.Necklace -> Color(0xFF976536)
        else -> Color(0xFF6A3724)
    }
    @Composable fun roomView(modifier: Modifier) {
        Box(modifier.clipToBounds()) {
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x55000000), Color.Transparent, Color(0x77281407)))))
            Canvas(Modifier.fillMaxSize()) {
                val height = minOf(size.height * .83f, size.width * .46f)
                drawHumanRig(costumes, host, Offset(size.width * .82f, size.height * .96f), height,
                    1, 0.0, 0.0, seconds.toDouble(), talking = talking && !quiet, calm = quiet)
                drawHumanRig(costumes, sailor, Offset(size.width * .16f, size.height * .96f), height * .87f,
                    -1, 0.0, 0.0, seconds.toDouble() + .85, calm = quiet)
            }
            Surface(Modifier.align(Alignment.TopStart).padding(8.dp), shape = CircleShape, color = Walnut, border = BorderStroke(1.dp, Brass)) {
                WorkshopLabel("✦  $count / $total", Modifier.padding(horizontal = 12.dp, vertical = 4.dp), Brass, 15)
            }
            if (picture != null) {
                val sheet = locationImage("sentences")
                if (sheet != null) Canvas(Modifier.align(Alignment.Center).fillMaxWidth(.48f).aspectRatio(1f)
                    .border(2.dp, Brass, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))) {
                    val side = sheet.width / 2
                    drawImage(sheet, srcOffset = IntOffset(picture % 2 * side + 6, picture / 2 * side + 6),
                        srcSize = IntSize(side - 12, side - 12), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                }
            }
            if (help != null) Surface(onClick = help, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                .size(48.dp).semantics { contentDescription = "تلميح من ${job.host.name}" },
                shape = CircleShape, color = Vellum, border = BorderStroke(2.dp, Walnut)) {
                Box(contentAlignment = Alignment.Center) { WorkshopLabel("؟", color = Walnut, size = 23) }
            }
        }
    }
    @Composable fun task(modifier: Modifier) {
        Column(modifier.background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xA5201009)))),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(12.dp)).background(Vellum)
                    .padding(horizontal = 12.dp, vertical = 7.dp)) {
                    WorkshopLabel(job.host.name, color = Teal, size = 13)
                    key(speech) {
                        Text(speech, Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                            .semantics { liveRegion = LiveRegionMode.Polite },
                            color = Ink, fontFamily = ArabicFont, fontSize = 16.sp, lineHeight = 21.sp)
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 5.dp)) { work() }
        }
    }
    if (job == LettersJob.Class && help != null) {
        HudaRoom(speech, count, total, help, {
            Canvas(Modifier.fillMaxSize()) {
                drawHumanRig(costumes, host, Offset(size.width * .104f, size.height * .42f),
                    minOf(size.width * .18f, size.height * .32f), 1, 0.0, 0.0, seconds.toDouble(),
                    talking = talking && !quiet, calm = quiet)
            }
        }, work)
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(wall)) {
        if (atlas != null) Canvas(Modifier.fillMaxSize()) {
            val width = atlas.width / 3
            val height = atlas.height / 3
            drawImage(atlas, srcOffset = IntOffset(job.cell % 3 * width + 4, job.cell / 3 * height + 4),
                srcSize = IntSize(width - 8, height - 8), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            drawRect(Brush.verticalGradient(listOf(Color(0x160E0C13),Color(0x350E0C13),Color(0x74150C0A))))
        }
        val wide = maxWidth > maxHeight * 1.2f
        if (wide) Row(Modifier.fillMaxSize()) {
            roomView(Modifier.weight(.34f).fillMaxHeight())
            val desk = this@BoxWithConstraints.maxHeight.coerceAtLeast(if (job == LettersJob.Press) 375.dp else 320.dp)
            Column(Modifier.weight(.66f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                task(Modifier.fillMaxWidth().height(desk))
            }
        } else {
            val deskHeight = if (job == LettersJob.Press || job == LettersJob.Letters) 380.dp else 326.dp
            val required = deskHeight + 144.dp
            val h = maxHeight.coerceAtLeast(required)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                val roomHeight = minOf(h * .43f, h - deskHeight)
                roomView(Modifier.fillMaxWidth().height(roomHeight))
                task(Modifier.fillMaxWidth().height(h - roomHeight))
            }
        }
    }
}

private fun LettersJob.instruction(q: Question): String = when (this) {
    LettersJob.Books -> "اسحب كلّ كتاب من الطاولة إلى صندوق الجمع المكتوب على غلافه."
    LettersJob.Mail -> "أبحِر بالبريد! اسحب كلّ ظرف إلى سفينة زمنه: الماضي أو المضارع أو الأمر."
    LettersJob.Story -> "مزّقت الريح الصفحة! أَلصِق أوّلاً ما نتحدّث عنه ثم ما نُخبر به عنه."
    LettersJob.Class -> "وزّع بطاقات التلاميذ على المقاعد. ضع «${q.choices.first()}» عند الفعل، ثمّ ابحث عن الاسم المرفوع والخبر المنصوب."
    LettersJob.Verse -> "لوّن بيتي بقطرتين: فتحة لاسم «${q.choices.first()}» المنصوب، وضمّة لخبرها المرفوع. اسحب كلّ قطرة إلى كلمتها."
    LettersJob.Gate -> "أعد قرصَي الشيفرة إلى القفلين. من قام بالفعل؟ وعلى ماذا وقع؟ ثم أدر المفتاح."
    LettersJob.Letters -> "اختم الرّسالة بالشمع، واقرأها قبل أن تسحب الظرف إلى حقيبة الساعي. يمكنك إذابة الشمع لتغيّر الختم."
    LettersJob.Press -> "صُفَّ قِطع الحروف في القالب من اليمين إلى اليسار، ثم اسحب ذراع المطبعة."
    else -> ""
}

@Composable
internal fun ResidentWorkshop(job: LettersJob, session: LessonSession, profile: Profile, vm: GameViewModel) {
    val topic = remember(session.topicId, session.seed) { org.sindibad.android.content.Topics.get(session.topicId, session.seed) }
    // Guardian questions preserve the resident's ID and answer indices, but the review
    // bank strips the object labels. Recover the authored props before building the scene.
    val lesson = remember(job) { ArabicTopics.get(requireNotNull(job.host.quest).topic) }
    val bank = remember(topic) {
        if (session.guardian) ArabicTopics.all.flatMap { it.questions }.associateBy { it.id }
        else topic.questions.associateBy { it.id }
    }
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    var help by rememberSaveable(session.id) { mutableStateOf(false) }
    val q = bank.getValue(session.questionIds[session.index.coerceAtMost(session.questionIds.lastIndex)])
    val tray = session.questionIds.drop(session.index).take(if (session.guardian) 1 else 3).map(bank::getValue)
    val completed = session.finished
    var remark by rememberSaveable(session.id, session.index) { mutableStateOf("") }
    var pendingItem by rememberSaveable(session.id, session.index) { mutableStateOf<String?>(null) }
    var sent by rememberSaveable(session.id, session.index) { mutableStateOf(emptyList<Int>()) }
    val placing = pendingItem?.let { bank[it] }?.let { Placement(it.id, sent) }
    val landed = placing?.let { bank.getValue(it.id).accepts(it.answer) } == true
    val total = session.questionIds.size
    val stars = if (session.guardian) { if (session.guardianHealth == 0) 3 else 0 } else starsFor(session.correct, total)
    val text = when {
        completed && session.guardian -> if (stars > 0) "أعدتَ ضوء الحروف إلى الجزيرة وصادقتَ الحارس!" else "تدرّب مع الأصدقاء ثم عُد لإنقاذ الحروف."
        completed && stars > 0 -> job.outcome
        completed -> "أتممتَ العمل بمساعدتي. جرّب مرّة ثانية بنفسك لتحصل على النجوم."
        remark.isNotEmpty() -> remark
        else -> job.instruction(q)
    }
    val allowed = if (job == LettersJob.Books || job == LettersJob.Mail) tray else listOf(q)
    fun attempt(item: Question, answer: List<Int>) {
        if (placing != null || completed || item !in allowed || !item.valid(answer)) return
        val ok = item.accepts(answer)
        haptics.play(if (ok) HapticCue.Success else HapticCue.Error)
        if (!ok || session.index != total - 1 || starsFor(session.correct + 1, total) == 0) audio.answer(ok)
        if (ok) {
            remark = when (job) {
                LettersJob.Class -> "رنّ الجرس! ${item.choices.joinToString(" ")}. الاسم مرفوع والخبر منصوب."
                LettersJob.Letters -> "حمل الساعي الرسالة. ${item.explanation}"
                LettersJob.Books -> "أحسنت! «${item.stimulus}» من نوع ${item.choices[item.answer.single()]}."
                LettersJob.Mail -> "حملت السفينة رسالة «${item.stimulus}» إلى مرفأ ${item.choices[item.answer.single()]}!"
                LettersJob.Gate -> "دارت حلقة القفل! ${item.choices.joinToString(" ")}."
                LettersJob.Press -> "طُبعت الصفحة: ${item.answerText()}."
                LettersJob.Story -> "وعاد سطر الحكاية: ${item.choices.joinToString(" ")}."
                else -> item.explanation
            }
            sent = answer
            pendingItem = item.id
        } else {
            remark = when (job) {
                LettersJob.Class -> "احتفظتُ بالبطاقات الصحيحة. ${item.hint}"
                LettersJob.Verse -> "امسح الحبر: اسم إنّ منصوب وخبرها مرفوع. جرّب من جديد."
                else -> item.hint
            }
            if (session.guardian) {
                sent = answer
                pendingItem = item.id
                remark = item.explanation
            } else vm.placeLettersObject(session.id, item.id, answer)
        }
    }
    // Keep the completed object in view long enough to see it land before changing the workbench.
    LaunchedEffect(placing) {
        val placement = placing ?: return@LaunchedEffect
        delay((1600L + text.length * 30L).coerceAtMost(4800L))
        vm.placeLettersObject(session.id, placement.id, placement.answer)
    }
    val guard = if (session.guardian && !completed) "♥ ${session.hearts}  ·  الحارس ${session.guardianHealth}   " else ""
    Room(job, profile.hero, if (completed) total else session.index, total, guard + text,
        if (completed) null else ({ help = true }), if (completed || session.guardian || session.index > 1) null else when (job) {
            LettersJob.Gate -> session.index
            LettersJob.Story -> session.index + 2
            else -> null
        }) {
        if (completed) {
            val saved = session.id in profile.completedSessions
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)) {
                if (!session.guardian) ResultStars(stars)
                if (session.guardian) SharedArt("guardians/arabic/${if (stars > 0) "happy" else "ok"}",
                    null, Modifier.height(106.dp).fillMaxWidth())
                else FinishedWork(job, session.questionIds.map(bank::getValue))
                WorkshopLabel(if (session.guardian) "✦ ${session.correct}  ·  ♥ ${session.hearts}" else "أتممتَ $total من $total  ·  ${session.correct} من أوّل محاولة")
                if (saved) {
                    GoldButton("عُد إلى الساحة", onClick = vm::back)
                    MotionTextButton(onClick = { vm.startTopic(topic.id) }) { Text("أعمل مرّة أخرى", color = Vellum) }
                } else {
                    Text("جارٍ حفظ التقدّم…", color = Vellum)
                    MotionTextButton(onClick = vm::saveResult) { Text("إعادة الحفظ", color = Vellum) }
                }
            }
        } else key(session.id, session.index) {
            val table = remember { Table() }
            table.enabled = placing == null && !help
            TableSurface(table, Modifier.fillMaxSize()) {
                when (job) {
                    LettersJob.Books, LettersJob.Mail -> SortDeliveries(job, table, tray, session.questionIds.take(session.index).map(bank::getValue).filter { it.choices == q.choices }, placing?.takeIf { landed }, ::attempt)
                    LettersJob.Class -> Classroom(q, table, session.seed + session.index, landed, ::attempt)
                    LettersJob.Verse -> RestoreVerse(q, table, landed, ::attempt)
                    LettersJob.Letters -> SealLetter(q, table, session.choiceOrder(topic), landed, ::attempt)
                    LettersJob.Story, LettersJob.Gate, LettersJob.Press ->
                        AssembleLine(job, q, table, session.seed + session.index, landed, ::attempt)
                    else -> error("Only scored residents enter a lesson")
                }
            }
        }
    }
    GameDialog(help, { help = false }) {
        PaperCard(Modifier.fillMaxWidth().heightIn(max = 570.dp)) {
            Text(lesson.title, style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TypedNarration(AnnotatedString(q.hint), MaterialTheme.typography.bodyLarge.copy(color = Teal))
                lesson.cards.forEach { card ->
                    Text(card.title, fontWeight = FontWeight.Bold)
                    Text(card.text)
                    if (card.example.isNotEmpty()) Text(card.example.joinToString("  ·  "), color = Teal)
                }
            }
            GoldButton("أعود إلى العمل") { help = false }
        }
    }
}

internal data class Placement(val id: String, val answer: List<Int>)

@Composable
private fun SortDeliveries(job: LettersJob, table: Table, tray: List<Question>, done: List<Question>,
    placement: Placement?, attempt: (Question, List<Int>) -> Unit) {
    val books = job == LettersJob.Books
    var arrival by remember { mutableFloatStateOf(0f) }
    val quiet = LocalCalmMotion.current
    LaunchedEffect(placement) {
        if (placement != null) gameMotion(if (quiet) 140 else 460) { arrival = smoothMotion(it) }
    }
    table.drop = { item, destination -> tray.getOrNull(item.id)?.let { attempt(it, listOf(destination)) } }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(Modifier.fillMaxWidth().weight(1.18f), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            tray.first().choices.forEachIndexed { index, label ->
                val contents = done.filter { it.answer.single() == index }
                val landed = placement?.answer?.singleOrNull() == index && arrival >= .68f
                Receiver(table, index, label, Modifier.weight(1f).fillMaxHeight()) {
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width; val h = size.height
                        val color = if (landed) Correct else if (books) Timber else Lacquer[index]
                        if (books) {
                            drawRoundRect(Color(0xFF341A15), cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx()))
                            val count = (contents.size + if (landed) 1 else 0).coerceAtMost(7)
                            repeat(count) { i ->
                                val width = (w * .84f) / 7
                                drawRect(Lacquer[(i + index) % 5], Offset(w * .08f + i * width, h * .12f), Size(width - 1f, h * .44f))
                                drawRect(Brass, Offset(w * .08f + i * width, h * .2f), Size(width - 1f, 2.dp.toPx()))
                            }
                            val front = Offset(0f, h * .44f)
                            val panel = Size(w, h * .56f)
                            val edge = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx())
                            drawRoundRect(Brush.verticalGradient(listOf(color, color.copy(alpha = .74f), Walnut)), front, panel, edge)
                            for (y in listOf(.46f, .94f)) {
                                drawLine(Brass, Offset(w * .04f, h * y), Offset(w * .96f, h * y), 1.dp.toPx())
                            }
                            for (x in listOf(.03f, .88f)) {
                                drawRect(Walnut, Offset(w * x, h * .45f), Size(w * .09f, h * .52f))
                                drawCircle(Brass, 1.8.dp.toPx(), Offset(w * (x + .045f), h * .52f))
                            }
                            for (x in listOf(.08f, .92f)) drawCircle(Brass, 2.dp.toPx(), Offset(w * x, h * .84f))
                        } else {
                            // Carved hull, mast and a sail on each of the three postal boats.
                            drawLine(Walnut, Offset(w * .5f, h * .04f), Offset(w * .5f, h * .68f), 4.dp.toPx())
                            val sail = Path().apply {
                                moveTo(w * .49f, h * .04f)
                                quadraticTo(w * .26f, h * .32f, w * .12f, h * .50f)
                                lineTo(w * .49f, h * .53f); close()
                            }
                            drawPath(sail, Vellum)
                            val jib = Path().apply {
                                moveTo(w * .54f, h * .1f); lineTo(w * .88f, h * .48f); lineTo(w * .54f, h * .50f); close()
                            }
                            drawPath(jib, color)
                            val hull = Path().apply {
                                moveTo(0f, h * .51f); lineTo(w, h * .51f)
                                quadraticTo(w * .94f, h, w * .76f, h * .98f)
                                lineTo(w * .2f, h * .98f); close()
                            }
                            drawPath(hull, color)
                            drawPath(hull, Brass, style = Stroke(2.dp.toPx()))
                            for (n in 0 until (contents.size + if (landed) 1 else 0).coerceAtMost(8)) {
                                drawCircle(Brass, 2.dp.toPx(), Offset(w * (.18f + n * .09f), h * .59f))
                            }
                        }
                        if (books) {
                            drawOval(Walnut, Offset(w * .07f, h * .08f), Size(w * .86f, h * .18f))
                            drawOval(Brass, Offset(w * .07f, h * .08f), Size(w * .86f, h * .18f), style = Stroke(2.dp.toPx()))
                        }
                    }
                    val amount = contents.size + if (landed) 1 else 0
                    WorkshopLabel(if (amount == 0) "↓" else "$amount", Modifier.align(Alignment.TopCenter)
                        .background(Walnut, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp), Brass, 15)
                    WorkshopLabel(label, Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.55f)
                        .wrapContentHeight().padding(horizontal = 3.dp), size = 15)
                }
            }
        }
        Row(Modifier.weight(.87f).fillMaxWidth().background(Brush.verticalGradient(listOf(Timber, Walnut)), RoundedCornerShape(11.dp))
            .padding(8.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                val entry = tray.getOrNull(i)
                val prop = if (books) Prop.Book else Prop.Mail
                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    if (entry != null && placement?.id != entry.id) LooseObject(table, Piece(i, entry.stimulus, prop),
                        Modifier.widthIn(max = 142.dp).fillMaxWidth().heightIn(max = 96.dp).fillMaxHeight().graphicsLayer { rotationZ = (i - 1) * 3f })
                }
            }
        }
    }
    placement?.let { move ->
        val item = tray.indexOfFirst { it.id == move.id }
        val receiver = move.answer.single()
        if (item >= 0 && arrival < 1f) {
            BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                val startX = maxWidth * ((item + .5f) / 3)
                val endX = maxWidth * ((receiver + .5f) / tray.first().choices.size)
                val x = startX + (endX - startX) * arrival
                val y = maxHeight * (.77f - arrival * .57f)
                ObjectArt(Piece(item, tray[item].stimulus, if (books) Prop.Book else Prop.Mail),
                    Modifier.offset(x = x - 46.dp, y = y - 24.dp).size(92.dp, 48.dp).graphicsLayer {
                        scaleX = 1f - .74f * arrival
                        scaleY = scaleX
                        rotationZ = arrival * 8
                        alpha = 1f - arrival * arrival
                    })
            }
        }
    }
}


/** The player leaves with the actual organised shelves, typeset pages or repaired letter, not a quiz transcript. */
@Composable
private fun FinishedWork(job: LettersJob, objects: List<Question>) {
    when (job) {
        LettersJob.Books, LettersJob.Mail -> objects.first().choices.forEachIndexed { i, name ->
            val kept = objects.filter { it.answer.single() == i }.joinToString("  •  ") { it.stimulus }
            if (kept.isNotEmpty()) Column(Modifier.fillMaxWidth().background(Lacquer[i], RoundedCornerShape(9.dp)).padding(7.dp)) {
                WorkshopLabel(name, color = Brass, size = 14)
                WorkshopLabel(kept, size = 16)
            }
        }
        LettersJob.Class, LettersJob.Verse, LettersJob.Letters, LettersJob.Story, LettersJob.Press -> {
            var page by rememberSaveable { mutableIntStateOf(0) }
            Column(Modifier.fillMaxWidth().background(Vellum, RoundedCornerShape(11.dp)).padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                WorkshopLabel(when (job) {
                    LettersJob.Class -> "دفتر الصفّ  ★  توقيع المعلّمة هدى"
                    LettersJob.Verse -> "ديوان الشاعرة"
                    LettersJob.Letters -> "دفتر الرسائل المختومة"
                    LettersJob.Story -> "كتاب الحكايات"
                    else -> "نسختي المطبوعة"
                }, color = Timber, size = 15)
                val entry = objects[page]
                val line = when (job) {
                    LettersJob.Press -> entry.answerText()
                    LettersJob.Letters -> entry.explanation
                    else -> entry.choices.joinToString(" ")
                }
                TypedNarration(AnnotatedString("$line."), MaterialTheme.typography.titleLarge.copy(color = Walnut))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    MotionTextButton(onClick = { page-- }, enabled = page > 0) { Text("السابق") }
                    WorkshopLabel("${page + 1} / ${objects.size}", color = Walnut, size = 14)
                    MotionTextButton(onClick = { page++ }, enabled = page < objects.lastIndex) { Text("التالي") }
                }
            }
        }
        LettersJob.Gate -> WorkshopLabel("🔓  باب الحروف مفتوح", color = Brass, size = 20)
        else -> WorkshopLabel("✦  " + objects.last().explanation, color = Vellum, size = 16)
    }
}

/** Printed folios in the Syrian grade-six pupil books, not PDF viewer offsets. */
internal fun LettersJob.reading(): String = when (this) {
    LettersJob.Books -> "ج٢، ص ٦٤ و١٣٣ · الجمع السالم وجمع التكسير"
    LettersJob.Story -> "ج٢، ص ٦٣–٦٥ · المبتدأ والخبر"
    LettersJob.Gate -> "ج١، ص ٣٧ و٦٠–٦٢ · الفاعل والفعل المتعدّي"
    LettersJob.Class -> "ج٢، ص ٧٦–٧٨ · كان وأخواتها"
    LettersJob.Verse -> "ج٢، ص ٩٢–٩٤ · الأحرف المشبّهة بالفعل"
    LettersJob.Mail -> "ج١، ص ٢٤ و٦١ · الماضي والمضارع والأمر"
    LettersJob.Letters -> "ج١، ص ٥٤ · مراجعة المضارع. إثراء: وزارة التربية الفلسطينية، اللغة العربية، الصف الثامن، ص ٦١، الأفعال الخمسة."
    LettersJob.Press -> "ج١، ص ٨٦ · الجملة الفعليّة، وج٢، ص ٦٣ و٧٧ و٩٤ · الجملة الاسميّة والنواسخ"
    LettersJob.Fishing -> "ج٢، ص ٦٣ · وصف السمكة بجملة اسميّة"
    LettersJob.Necklace -> "ج١، ص ٨٦ · رفع الفاعل ونصب المفعول به"
}

@Composable
internal fun ResidentPreview(job: LettersJob, card: LearnCard, number: Int, total: Int, next: () -> Unit) {
    var ready by remember(job, number) { mutableStateOf(false) }
    var revealed by rememberSaveable(job, number) { mutableStateOf(false) }
    LaunchedEffect(job, number) {
        delay((card.text.length * 40L).coerceIn(3000L, 7000L))
        ready = true
    }
    // Preview the room and practise dragging its tool without spending a heart.
    val school = job == LettersJob.Class
    val scene = locationImage(if (school) "classroom" else "letters-rooms")
    val actor = remember(job) { HumanRig.resident(job.host) }
    val rig = rememberRigArt(listOf(actor.name))
    val calm = LocalCalmMotion.current
    val tool = when (job) {
        LettersJob.Class -> Prop.Chalk
        LettersJob.Books -> Prop.Book
        LettersJob.Mail, LettersJob.Letters -> Prop.Mail
        LettersJob.Story -> Prop.Scrap
        LettersJob.Press -> Prop.Type
        LettersJob.Gate -> Prop.Disk
        LettersJob.Verse -> Prop.Drop
        LettersJob.Fishing -> Prop.Net
        LettersJob.Necklace -> Prop.Pearl
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF143F42)), contentAlignment = Alignment.Center) {
        val wide = maxWidth > maxHeight * 1.14f
        val w = maxWidth
        val h = maxHeight
        Canvas(Modifier.fillMaxSize()) {
            if (scene != null) {
                val cols = if (school) 1 else 3
                val sw = scene.width / cols
                val sh = scene.height / cols
                drawImage(scene, srcOffset = IntOffset(job.cell % cols * sw + 4, job.cell / cols % cols * sh + 4),
                    srcSize = IntSize(sw - 8, sh - 8), dstSize = IntSize(size.width.toInt(), size.height.toInt()))
            }
            drawRect(Color(0x480F1420))
            val base = if (wide) Offset(size.width * .17f, size.height * .96f) else Offset(size.width * .5f, size.height * .33f)
            val tall = if (wide) minOf(size.width * .29f, size.height * .89f) else minOf(size.width * .54f, size.height * .30f)
            drawHumanRig(rig, actor, base, tall, 1, 0.0, 0.0, 0.0, talking = !ready && !calm, calm = calm)
        }
        Column(Modifier.align(if (wide) AbsoluteAlignment.CenterRight else Alignment.BottomCenter)
            .padding(10.dp).widthIn(max = if (wide) w * .67f else w).fillMaxWidth().heightIn(max = if (wide) h else h * .67f)
            .background(Vellum, RoundedCornerShape(16.dp)).border(2.dp, Brass, RoundedCornerShape(16.dp)).padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            WorkshopLabel("${job.workplace}   ·   $number / $total", color = Teal, size = 15)
            key(number) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(card.title, color = Walnut, style = MaterialTheme.typography.headlineSmall)
                    Text(card.text, color = Ink, style = MaterialTheme.typography.bodyLarge)
                    if (card.example.isNotEmpty() && !revealed) {
                        val desk = remember { Table() }
                        desk.drop = { _, _ -> revealed = true }
                        TableSurface(desk, Modifier.fillMaxWidth().height(80.dp)) {
                            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                LooseObject(desk, Piece(0, card.example.first(), tool), Modifier.weight(1f).height(62.dp))
                                Receiver(desk, 0, "افتح المثال", Modifier.weight(1.25f).height(70.dp)
                                    .background(Teal, RoundedCornerShape(10.dp)).border(2.dp, Brass, RoundedCornerShape(10.dp))) {
                                    WorkshopLabel("اسحب هنا للمثال", color = Vellum, size = 15)
                                }
                            }
                        }
                    }
                    if (revealed) card.example.forEachIndexed { i, word ->
                        Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .64f), RoundedCornerShape(10.dp))
                            .padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(word, Modifier.weight(1f), color = Ink, fontSize = 19.sp)
                            card.labels.getOrNull(i)?.let { Text(it, color = Teal) }
                        }
                    }
                    Text("العربية لغتي · الصف السادس الأساسي · ${job.reading()}", color = Teal,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            GoldButton(if (number < total) "المثال التالي" else "فهمتُ، سأجرّب", enabled = ready && (card.example.isEmpty() || revealed), onClick = next)
        }
    }
}
