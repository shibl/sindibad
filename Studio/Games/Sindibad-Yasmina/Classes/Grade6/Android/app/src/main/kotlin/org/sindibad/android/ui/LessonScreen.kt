@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.sindibad.android.*
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.*
import org.sindibad.android.domain.english.hasWord
import org.sindibad.android.ui.opening.*

// An Arabic or maths lesson: teaching cards, the question with its answers, feedback and the result.

@Composable
internal fun Lesson(session: LessonSession, state: AppUiState, vm: GameViewModel) {
    val topic = remember(session.topicId, session.seed) { Topics.get(session.topicId, session.seed) }
    val saved = state.store.profiles.find { it.id == session.profileId }?.completedSessions?.contains(session.id) == true
    val scroll = rememberScrollState()
    LaunchedEffect(session.phase, session.index, session.cardIndex) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(topic.title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
        when (session.phase) {
            Phase.Learn -> {
                val card = topic.cards[session.cardIndex]
                Text("أتعلّم  •  ${session.cardIndex + 1} / ${topic.cards.size}", color = Paper)
                PaperCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SharedArt("cosmetics/hudhud/${state.store.active?.variant("hat") ?: "original"}", "هُدهُد", Modifier.size(80.dp).dialogueBreath())
                        Text(card.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    }
                    if (card.spoken.isNotBlank()) SpokenPrompt(card.spoken, state.store.active?.preferences?.sound == true)
                    else TypedNarration(AnnotatedString(card.text), MaterialTheme.typography.bodyLarge)
                    card.art.forEach { id -> SharedArt(id, card.title, Modifier.fillMaxWidth().height(150.dp)) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        card.example.forEachIndexed { i, example ->
                            Surface(color = listOf(Rose, Teal, Color(0xFF8360A5))[i % 3].copy(alpha = .12f), shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(example, style = MaterialTheme.typography.titleLarge)
                                    card.labels.getOrNull(i)?.let { Text(it, color = Teal, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                    card.words.forEach { word ->
                        Text(word.en + " — " + word.ar)
                        Text(word.sentence)
                        val added = state.store.active?.hasWord(word.en) == true
                        MotionTextButton(enabled = !added, onClick = { vm.bookmarkWord(word) }) { Text(if (added) "✓" else "أضف إلى دفتر كلماتي") }
                    }
                    var practiceDone by rememberSaveable(session.id, session.cardIndex) { mutableStateOf(false) }
                    val hasPractice = card.response.isNotEmpty() || card.sequence.isNotEmpty()
                    if (hasPractice) key(session.id, session.cardIndex) { PracticeCard(card, session.seed, practiceDone) { practiceDone = true } }
                    var usedTools by rememberSaveable(session.id, session.cardIndex) { mutableStateOf<List<String>>(emptyList()) }
                    var toolHint by rememberSaveable(session.id, session.cardIndex) { mutableStateOf("") }
                    if (card.tools.isNotEmpty()) {
                        FlowRow {
                            card.tools.forEach { tool ->
                                MotionTextButton(enabled = tool !in usedTools, onClick = {
                                    if (tool in card.requiredTools) {
                                        usedTools = usedTools + tool
                                        toolHint = tool + " ✓"
                                    } else toolHint = "حاول بأداة أخرى"
                                }) { Text(tool) }
                            }
                        }
                        Text(toolHint)
                    }
                    var noteIndex by rememberSaveable(session.id, session.cardIndex) { mutableIntStateOf(0) }
                    if (card.notes.isNotEmpty()) PracticeKeyboard(card.notes, noteIndex) { noteIndex++ }
                    GoldButton(if (session.cardIndex == topic.cards.lastIndex) "فهمت، لنجرّب!" else "التالي", enabled = (!hasPractice || practiceDone) && usedTools.containsAll(card.requiredTools) && noteIndex >= card.notes.size, onClick = vm::nextCard)
                    if (session.cardIndex > 0) MotionTextButton(onClick = vm::previousCard) { Text("السابق") }
                    if (session.reviewing) MotionTextButton(onClick = vm::returnToQuestion) { Text("العودة إلى السؤال") }
                }
            }
            Phase.Question -> QuestionPanel(session, topic, vm)
            Phase.Result -> {
                PaperCard(Modifier.fillMaxWidth()) {
                    StyledShip(state.store.active, Modifier.fillMaxWidth().height(150.dp))
                    if (session.guardian) {
                        SharedArt("guardians/${session.topicId.removePrefix("guardian-")}/${if (session.guardianHealth == 0) "happy" else "ok"}", null, Modifier.height(130.dp).fillMaxWidth())
                        Text(if (session.guardianHealth == 0) "أحسنت! كسبت صداقة الحارس" else "راجع دروسك ثم عُد للتحدّي")
                    }
                    if (!session.guardian) Text(if (session.correct.toFloat() / session.questionIds.size >= .7f) "أحسنت يا مغامر!" else "كل محاولة تعلّمك شيئاً", style = MaterialTheme.typography.headlineSmall)
                    if (!session.guardian) ResultStars(starsFor(session.correct, session.questionIds.size))
                    Text("${session.correct} إجابات صحيحة من المحاولة الأولى")
                    if (session.topicId == "review-treasure") {
                        val stars = starsFor(session.correct, session.questionIds.size)
                        Text(if (stars > 0) "فتحت صندوق الكنز! عُد إلى الجزيرة لتستلم شهادتك."
                            else "اقتربت من الكنز! راجع التلميحات ثم جرّب مرّة أخرى.", color = Teal)
                    }
                    Text(if (saved) "حُفظ تقدّمك على هذا الجهاز" else "جارٍ حفظ التقدّم…", color = Teal)
                    GoldButton("العودة إلى الجزيرة", saved && !state.busy, vm::back)
                    MotionOutlinedButton(enabled = saved && !state.busy, onClick = { vm.startTopic(session.topicId) }) {
                        Text("أراجع وأجرّب مجدداً")
                    }
                    if (!saved && !state.busy) MotionTextButton(onClick = vm::saveResult) { Text("إعادة الحفظ") }
                }
            }
        }
    }
}

@Composable
private fun QuestionPanel(session: LessonSession, topic: Topic, vm: GameViewModel) {
    val question = session.currentQuestion(topic)
    var hint by rememberSaveable(session.id, session.index) { mutableStateOf(false) }
    Text("السؤال ${session.index + 1} من ${session.questionIds.size}", color = Paper)
    if (session.topicId == "review-treasure") {
        val goal = (session.questionIds.size + 1) / 2
        Text("لفتح الصندوق: ${session.correct} من $goal إجابات صحيحة من المحاولة الأولى", color = Paper)
    }
    LinearProgressIndicator(progress = { session.index.toFloat() / session.questionIds.size }, modifier = Modifier.fillMaxWidth(),
        color = Gold, trackColor = Color.White.copy(alpha = .2f))
    PaperCard(Modifier.fillMaxWidth()) {
        if (session.guardian) {
            val region = session.topicId.removePrefix("guardian-")
            SharedArt("guardians/$region/${if (session.guardianHealth == 0) "happy" else if (session.lastCorrect == true) "hit" else "ok"}", null, Modifier.fillMaxWidth().height(100.dp))
            Text("قوة الحارس: ${session.guardianHealth}  •  القلوب: ${session.hearts} / 3",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        TypedNarration(AnnotatedString(question.prompt), MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.ContentOrLtr))
        question.art.forEach { id -> SharedArt(id, "رسم السؤال: ${question.prompt}", Modifier.fillMaxWidth().height(150.dp)) }
        if (question.stimulus.isNotEmpty()) {
            Text(question.stimulus, Modifier.fillMaxWidth().padding(vertical = 14.dp), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        }
        if (topic.kind == ActivityKind.Build) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.slots.forEachIndexed { slot, label ->
                    val chosen = session.selection.getOrNull(slot)
                    MotionOutlinedButton(onClick = { chosen?.let(vm::choose) }, enabled = chosen != null && !session.resolved,
                        modifier = Modifier.heightIn(min = 60.dp), shape = RoundedCornerShape(12.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(chosen?.let { question.choices[it] } ?: "…", style = MaterialTheme.typography.titleMedium)
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            HorizontalDivider(color = Sand)
        }
        if (question.number != null) {
            MathControl(session, topic, vm)
        } else if (topic.kind == ActivityKind.Word || topic.kind == ActivityKind.Build) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.choiceOrder(topic).forEach { i ->
                    AnswerChip(question.choices[i], session, question, i, topic.kind == ActivityKind.Build && i in session.selection) { vm.choose(i) }
                }
            }
        } else {
            session.choiceOrder(topic).forEach { i ->
                AnswerChip(question.choices[i], session, question, i, false, Modifier.fillMaxWidth()) { vm.choose(i) }
            }
        }
        if (topic.kind == ActivityKind.Build && !session.resolved) GoldButton("تحقّق", session.selection.size == question.answer.size, vm::submit)
        key(session.id, session.index) {
            GamePanelValue(session.lastCorrect) { correct ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val explanation = if (correct || session.resolved) question.explanation else "ليس تماماً… ${question.hint}"
                    TypedNarration(AnnotatedString(explanation), MaterialTheme.typography.bodyLarge.copy(color = if (correct) Correct else Ink))
                    if (session.resolved) {
                        Text("${if (question.number?.acceptable != null) "مثال صحيح" else "الإجابة"}: ${question.answerText()}", fontWeight = FontWeight.Bold)
                        val finished = session.index == session.questionIds.lastIndex ||
                            (session.guardian && (session.guardianHealth == 0 || session.hearts == 0))
                        GoldButton(if (finished) "نتيجة الرحلة" else "السؤال التالي", onClick = vm::nextQuestion)
                    }
                }
            }
        }
        GamePanel(hint && !session.resolved) {
            TypedNarration(AnnotatedString(question.hint), MaterialTheme.typography.bodyLarge.copy(color = Teal))
        }
        FlowRow {
            MotionTextButton(onClick = { hint = !hint }) { Text(if (hint) "إخفاء التلميح" else "تلميح من هُدهُد") }
            MotionTextButton(onClick = vm::review) { Text("أراجع الشرح") }
        }
    }
}

@Composable
private fun AnswerChip(text: String, session: LessonSession, question: Question, index: Int, inTraySelection: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit) {
    val isAnswer = session.resolved && index in question.answer
    MotionOutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled = !session.resolved && !inTraySelection,
        border = BorderStroke(if (isAnswer) 2.dp else 1.dp, if (isAnswer) Correct else Sand),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink, containerColor = Color.White,
            disabledContainerColor = if (isAnswer) Correct.copy(alpha = .12f) else Paper,
            disabledContentColor = if (isAnswer) Correct else Ink.copy(alpha = .5f))) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.ContentOrLtr), textAlign = TextAlign.Center)
    }
}

@Composable
internal fun Feedback(session: LessonSession?) {
    val haptics = LocalGameHaptics.current
    val audio = LocalGameAudio.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Only feedback for answers submitted during this composition, not restoration.
    var previous by remember { mutableStateOf(session?.let { "${it.id}:${it.index}:${it.attempts}:${it.finished}" }) }
    LaunchedEffect(session?.id, session?.index, session?.attempts, session?.finished) {
        val key = session?.let { "${it.id}:${it.index}:${it.attempts}:${it.finished}" }
        if (previous != key && session != null && session.attempts > 0 && session.lastCorrect != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            haptics.play(if (session.lastCorrect == true) HapticCue.Success else HapticCue.Error)
            JourneySound.feedback(audio, session.lastCorrect == true)
        }
        previous = key
    }
}
