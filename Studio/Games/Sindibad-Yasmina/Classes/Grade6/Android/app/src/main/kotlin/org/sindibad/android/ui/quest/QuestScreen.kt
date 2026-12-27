@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.quest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Preferences
import org.sindibad.android.domain.english.Bidi
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.MotionTextButton

// The native quest player, shared by every island: the header with the steps, the helper's line, the step
// (shared kinds here, the island's own games from its QuestKit), «تابِع ◀» with the explanation, and the
// result card. Rules live in domain/quest (StepMachine): the UI only draws a state and reports taps.

/** What a step's UI may do. Values are those of [StepMachine.expected]. */
class QuestActions(val tap: (String) -> Unit, val drum: (List<Long>) -> Unit, val undo: () -> Unit)

/**
 * An island's part of the quest player: its own step kinds, its «أتعلّم» pictures, its art and sounds.
 * The `label` step's pictures are an island's too ([labelPicture]): science's cell, the atlas's map…
 */
interface QuestKit {
    /** Draws an island-only step kind; false when the kind is not the island's. */
    @Composable fun game(step: Step, state: StepState, act: QuestActions): Boolean
    /** The spots an «أتعلّم» picture draws itself (the rest become cards). */
    fun pictureSpots(step: Explore): Set<String>
    /** The «أتعلّم» picture: `glow` = spots that may be tapped now. */
    @Composable fun Picture(step: Explore, state: StepState, glow: Set<String>, act: QuestActions)
    /** A spot opened: its sound, lights… */
    fun onSpot(step: Explore, spot: Spot)
    fun hasArt(name: String): Boolean
    @Composable fun Art(name: String, modifier: Modifier)
    /** A picture card above a question or a short card (`show`). */
    @Composable fun Show(name: String)
    /** Plays a step's `listen` / `play` sound. */
    fun play(sound: Sound)
    /** Called when a step opens (fresh, not on restoration): its automatic sound. */
    fun stepOpened(step: Step)
    /** The picture of a `label` step: false if the island has none for this view. */
    @Composable fun labelPicture(step: LabelStep, state: StepState, act: QuestActions): Boolean = false
    /** A picture on an `order` chip (the glasses' fractions); nothing by default. */
    @Composable fun OrderChip(step: Order, k: Int) {}
    /** An `order` item was put in its place (its sound; the whole tune once finished). */
    fun orderPlaced(step: Order, k: Int, finished: Boolean) {}
    /** A right / wrong / finished sound (respecting the sound preference). */
    fun feedback(good: Boolean, finished: Boolean)
    /** Stops every sound (leaving a step). */
    fun silence()
    /** A question's picture (`pic`: science's force vector…); nothing by default. */
    @Composable fun QuestionPicture(name: String) {}
    /** A question's picture that depends on the step (the atlas's map with its area and marked places). */
    @Composable fun QuestionPicture(step: Step, name: String) = QuestionPicture(name)
    /** The result card's words: the book the quest comes from, the first-finish chip, the line once all are done. */
    val bookName: String get() = "التربية الموسيقية"
    val gainChip: String get() = "🎵 نوتة ذهبية"
    val allDoneNext: String get() = "🎉 جمعت النوتات الذهبية كلها!"
    /** English island: mostly-English text in the shared steps reads left to right (web: fixDir). */
    val ltrEnglish: Boolean get() = false
    /** The line under an «أتعلّم» picture before a spot is open (null: the step's own or the default). */
    fun tapLine(step: Explore): String? = null
    /** Draws the card of an opened «أتعلّم» spot itself (the English word cards); false: the shared card. */
    @Composable fun openSpot(step: Explore, spot: Spot): Boolean = false
    /** A part of a step was answered right, or the step finished (not on restoration): the English is read aloud. */
    fun answered(step: Step, before: StepState, after: StepState) {}
}

/** True inside the English island's quests: English text in the shared steps is laid out left to right. */
val LocalEnglishLtr = staticCompositionLocalOf { false }

/** [style] for [text]: left to right, in English, when the island asks for it and the text is mostly English. */
@Composable
fun dirStyle(text: String, style: TextStyle): TextStyle =
    if (LocalEnglishLtr.current && Bidi.isEnglish(text)) style.copy(textDirection = TextDirection.Ltr, localeList = LocaleList("en")) else style

/** **bold** → bold spans. */
fun rich(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { i, part -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part) }
}
private val LATIN = Regex("^[A-Za-z0-9/ .+×=−-]+$")
fun isLatin(text: String) = LATIN.matches(text)

@Composable
fun QuestScreen(
    run: QuestRun, book: QuestBook, kit: QuestKit, prefs: Preferences, reward: QuestReward?, nextQuest: Quest?,
    helperFace: @Composable (Mood, Modifier) -> Unit, act: QuestActions, next: () -> Unit, close: () -> Unit, saveAgain: () -> Unit,
    busy: Boolean, saved: Boolean, openQuest: (String) -> Unit,
) {
    val quest = run.quest(book)
    val scroll = rememberScrollState()
    var review by rememberSaveable(run.id, run.index) { mutableStateOf(false) }
    var hint by rememberSaveable(run.id, run.index) { mutableStateOf(false) }
    LaunchedEffect(run.index, run.finished) { scroll.scrollTo(0); kit.silence() }
    QuestFeedback(run, kit)
    // A fresh step plays its own sound once (not again after rotation or process death).
    var opened by rememberSaveable { mutableStateOf("") }
    val key = "${run.id}:${run.index}"
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(key) {
        if (opened != key && !run.finished && !run.state.done && lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) kit.stepOpened(run.step(book))
        opened = key
    }
    // A part answered right (same step, more parts, or done): the island may read it aloud. Not on restoration.
    var last by remember { mutableStateOf(run) }
    LaunchedEffect(run) {
        val before = last
        last = run
        if (before.id == run.id && before.index == run.index && !before.finished && !run.finished &&
            (run.state.part > before.state.part || (run.state.done && !before.state.done)))
            kit.answered(run.step(book), before.state, run.state)
    }
    CompositionLocalProvider(LocalEnglishLtr provides kit.ltrEnglish) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        QuestHeader(quest, run)
        if (run.finished) {
            ResultCard(quest, run, book, kit, reward, nextQuest, busy, saved, saveAgain, close, openQuest) { review = true }
            return@Column
        }
        val step = run.step(book)
        val line = run.state.line ?: Line(step.say ?: step.hint ?: quest.goal, Mood.Happy)
        HelperLine(book.helper.name, line, speak = false, face = helperFace)
        key(run.id, run.index) {
            PaperCard(Modifier.fillMaxWidth()) {
                Text(if (step.teaches) "أتعلّم" else "أطبّق ما تعلّمته", color = Teal, style = MaterialTheme.typography.labelLarge)
                StepView(step, run.state, kit, act)
                if (run.state.done) {
                    step.explain?.takeIf { it != run.state.note && it != line.text }?.let {
                        TypedNarration(rich(it), dirStyle(it, MaterialTheme.typography.bodyLarge))
                    }
                    GoldButton(if (step is Explore) "فهمت! ◀" else "تابِع ◀", true, next)
                } else if (!step.teaches) {
                    step.hint?.let { help ->
                        MotionTextButton(onClick = { hint = !hint }) { Text(if (hint) "أخفِ التلميح" else "أحتاج إلى تلميح") }
                        GamePanel(hint) { TypedNarration(rich(help), dirStyle(help, MaterialTheme.typography.bodyLarge).copy(color = Teal)) }
                    }
                }
                if (!step.teaches && (quest.steps.take(run.index).any { it.teaches } || quest.learned.isNotEmpty())) {
                    MotionOutlinedButton(onClick = { review = true }) { Text("راجع الشرح") }
                }
            }
        }
        Text("مسودة محتوى، بانتظار مراجعة معلّمين سوريين", color = Paper.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall)
    }
    QuestStudyGuide(quest, run, kit, review) {
        kit.silence()
        review = false
    }
    }

}

@Composable
private fun QuestStudyGuide(quest: Quest, run: QuestRun, kit: QuestKit, shown: Boolean, dismiss: () -> Unit) {
    val cards = remember(quest, run.index, run.finished) {
        quest.steps.take(if (run.finished) quest.steps.size else run.index).filter { it.teaches }
    }
    var index by remember(quest.id, run.index) { mutableIntStateOf(0) }
    GameDialog(shown, dismiss) {
        PaperCard(Modifier.fillMaxWidth().heightIn(max = 565.dp)) {
            Text("مراجعة الدرس", style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val step = cards.getOrNull(index)
                if (step == null) {
                    Text(rich(quest.goal), style = MaterialTheme.typography.bodyLarge)
                    quest.learned.forEach { Text(rich(it), style = MaterialTheme.typography.bodyLarge) }
                } else key(step) {
                    var preview by remember { mutableStateOf(StepMachine.start(step, run.state.seed)) }
                    val actions = QuestActions(
                        tap = { preview = StepMachine.tap(step, preview, it) },
                        drum = {},
                        undo = { preview = StepMachine.undo(step, preview) },
                    )
                    StepView(step, preview, kit, actions)
                }
            }
            if (cards.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                MotionTextButton(onClick = { kit.silence(); index-- }, enabled = index > 0) { Text("السابق") }
                Text("${index + 1} / ${cards.size}")
                MotionTextButton(onClick = { kit.silence(); index++ }, enabled = index < cards.lastIndex) { Text("التالي") }
            }
            GoldButton("العودة إلى الدرس", true, dismiss)
        }
    }
}

@Composable
private fun QuestHeader(quest: Quest, run: QuestRun) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(quest.icon, fontSize = 30.sp)
        Column(Modifier.weight(1f)) {
            Text(quest.title, color = Color.White, style = MaterialTheme.typography.titleLarge)
            Text(rich(quest.goal), color = Paper, style = dirStyle(quest.goal, MaterialTheme.typography.bodyMedium))
            val n = quest.steps.size
            val at = if (run.finished) n else run.index
            FlowRow(Modifier.semantics(mergeDescendants = true) { contentDescription = if (run.finished) "اكتمل الدرس" else "الخطوة ${at + 1} من $n" },
                horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                quest.steps.forEachIndexed { i, s ->
                    Canvas(Modifier.size(if (s.teaches) 14.dp else 11.dp)) {
                        val fill = when { i < at -> Correct; i == at -> Gold; else -> Color.White }
                        if (s.teaches) drawRect(fill) else drawCircle(fill)
                        if (s.teaches) drawRect(Ink, style = Stroke(2f)) else drawCircle(Ink, style = Stroke(2f))
                    }
                }
            }
        }
    }
}

@Composable
fun HelperLine(name: String, line: Line, speak: Boolean = true, face: @Composable (Mood, Modifier) -> Unit) {
    DialogueHum(name.takeIf { speak }, line.text)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(shape = CircleShape, color = Paper, border = BorderStroke(2.dp, Gold),
            modifier = Modifier.size(56.dp).dialogueBreath()) {
            face(line.mood, Modifier.fillMaxSize().clearAndSetSemantics { })
        }
        SpeechTrail()
        Surface(Modifier.weight(1f).speechEntrance(TransformOrigin(.5f, .5f)), color = if (line.mood == Mood.Oops) Color(0xFFFFF0E0) else Paper, shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, if (line.mood == Mood.Oops) Rose else Sand)) {
            GamePanelSwap(line.text, Modifier.padding(12.dp)) { message ->
                Column {
                    Text(name, style = MaterialTheme.typography.labelLarge, color = Teal)
                    TypedSpeech(rich(message), style = dirStyle(message, MaterialTheme.typography.bodyLarge))
                }
            }
        }
    }
}

/** Answer sounds and haptics on each miss and each finished step; nothing plays on restoration. */
@Composable
private fun QuestFeedback(run: QuestRun, kit: QuestKit) {
    val haptics = LocalGameHaptics.current
    var previous by remember { mutableStateOf(run) }
    LaunchedEffect(run) {
        val before = previous
        previous = run
        if (run.id == before.id && run.index == before.index && !before.state.done) {
            val bad = run.state.wrongTick > before.state.wrongTick
            val correct = run.state.done || run.state.part > before.state.part ||
                run.state.okParts > before.state.okParts || run.state.found.size > before.state.found.size
            if (bad || correct) haptics.play(if (bad) HapticCue.Error else HapticCue.Success)
            if (bad || (correct && (kit !is MusicKit || run.state.done))) kit.feedback(!bad, run.state.done)
        }
    }
}

@Composable
private fun ResultCard(
    quest: Quest, run: QuestRun, book: QuestBook, kit: QuestKit, reward: QuestReward?, next: Quest?,
    busy: Boolean, saved: Boolean, saveAgain: () -> Unit, close: () -> Unit, openQuest: (String) -> Unit, review: () -> Unit,
) {
    PaperCard(Modifier.fillMaxWidth()) {
        Text("درس مكتمل!", color = Teal, style = MaterialTheme.typography.labelLarge)
        Text("${quest.icon} ${quest.title}", style = MaterialTheme.typography.headlineSmall)
        ResultStars(run.stars)
        Text("📖 تعلّمنا من كتاب «${kit.bookName}»:", fontWeight = FontWeight.Bold)
        quest.learned.forEach { Text("• ${it}", style = MaterialTheme.typography.bodyLarge) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (saved && reward?.first == true) Chip("+1 ${kit.gainChip}")
            if (saved && reward != null && reward.pearls > 0) Chip("+${reward.pearls} 🦪")
            Chip("✔ ${fmt(run.ok)}/${fmt(run.total)}")
        }
        book.sticker(reward?.sticker)?.takeIf { saved }?.let { StickerCard(it, "📒 ملصق جديد في ألبومك!") }
        if (!saved) {
            Text(if (busy) "نحفظ النتيجة…" else "لم تُحفظ النتيجة بعد.", style = MaterialTheme.typography.bodyMedium)
            if (!busy) MotionTextButton(onClick = saveAgain, modifier = Modifier.heightIn(min = 48.dp)) { Text("احفظ النتيجة") }
        }
        Text(if (next != null) "الدرس التالي: ${next.icon} ${next.title}" else kit.allDoneNext, fontWeight = FontWeight.Bold)
        if (next != null) GoldButton("ابدأ الدرس التالي", saved && !busy) { openQuest(next.id) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MotionOutlinedButton(onClick = review) { Text("راجع الشرح") }
            MotionOutlinedButton(onClick = { openQuest(quest.id) }, enabled = saved && !busy) { Text("جرّب مجدداً") }
        }
        GoldButton("العودة إلى الجزيرة", saved && !busy, close)
    }
}

/** A sticker with its name and fact (the result card's new sticker, the sticker book's picked one). */
@Composable
fun StickerCard(sticker: Sticker, kicker: String? = null) {
    Surface(color = Gold.copy(alpha = .22f), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Gold),
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(sticker.icon, fontSize = 40.sp)
            Column(Modifier.weight(1f)) {
                kicker?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = Teal) }
                Text(sticker.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(rich(sticker.fact), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** 2.5 → "2.5", 3.0 → "3" (the web's num()). */
fun fmt(x: Double): String = if (x == Math.floor(x)) x.toInt().toString() else "%.1f".format(java.util.Locale.ROOT, x)

@Composable
fun Chip(text: String) {
    Surface(color = Sand.copy(alpha = .6f), shape = RoundedCornerShape(12.dp)) { Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) }
}

// ---------- Steps ----------

// ---------- «أتعلّم» ----------
