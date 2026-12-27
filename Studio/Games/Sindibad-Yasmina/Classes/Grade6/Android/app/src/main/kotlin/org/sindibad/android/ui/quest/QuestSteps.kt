@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.quest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.domain.english.Bidi
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.PressSurface

// The step kinds every island shares: choose, sort, order, match, true or false, number, explore.

@Composable
internal fun StepView(step: Step, state: StepState, kit: QuestKit, act: QuestActions) {
    when (step) {
        is Explore -> ExploreView(step, state, kit, act)
        is Learn -> {
            Text(step.title, style = MaterialTheme.typography.titleLarge)
            step.show?.let { kit.Show(it) }
            TypedNarration(rich(step.html), MaterialTheme.typography.bodyLarge)
            step.play?.let { p -> MotionOutlinedButton(onClick = { kit.play(p) }, Modifier.heightIn(min = 48.dp)) { Text("▶ اسمع") } }
            if (!state.done) GoldButton("فهمت ✓", true) { act.tap("next") }
        }
        is Choice -> {
            Ask(step.q)
            step.pic?.let { kit.QuestionPicture(step, it) }
            step.show?.let { kit.Show(it) }
            step.listen?.let { p -> MotionOutlinedButton(onClick = { kit.play(p) }, Modifier.heightIn(min = 48.dp)) { Text(if (p.tempo != null) "▶ اسمع السرعة" else "▶ اسمع") } }
            Options(step.options, state, art = step.art?.takeIf { a -> a.all(kit::hasArt) }, kit = kit, act = act)
        }
        is TwoWay -> { TwoWayView(step, state, act) { step.pic?.let { kit.QuestionPicture(step, it) } } }
        is Sort -> SortView(step, state, act) { step.pic?.let { kit.QuestionPicture(step, it) } }
        is Order -> OrderView(step, state, kit, act)
        is Match -> MatchView(step, state, act) { step.pic?.let { kit.QuestionPicture(step, it) } }
        is TrueOrFalse -> TrueFalseView(step, state, act) { step.pic?.let { kit.QuestionPicture(step, it) } }
        is NumberStep -> NumberView(step, state, act) { step.pic?.let { kit.QuestionPicture(step, it) } }
        is LabelStep -> {
            Ask(step.q)
            if (!state.done) TypedNarration(AnnotatedString("👆 ${step.ask[state.part].name}"), MaterialTheme.typography.titleMedium)
            if (!kit.labelPicture(step, state, act)) Text("هذه الصورة غير متوفرة في التطبيق بعد.", color = Rose)
        }
        else -> if (!kit.game(step, state, act)) Text("هذه الخطوة غير متوفرة في التطبيق بعد.", color = Rose)
    }
    state.note?.let { TypedNarration(rich(it), dirStyle(it, MaterialTheme.typography.bodyLarge).copy(color = Teal)) }
}

@Composable
fun Ask(q: String) = TypedNarration(rich(q), dirStyle(q, MaterialTheme.typography.titleMedium))

/** A big answer button: glows (gold) when revealed, green once right, faded once tried wrong. */
@Composable
fun AnswerButton(
    label: String, modifier: Modifier = Modifier, glow: Boolean = false, right: Boolean = false, tried: Boolean = false,
    enabled: Boolean = true, description: String? = null, onClick: () -> Unit, content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val border = when { right -> BorderStroke(3.dp, Correct); glow -> BorderStroke(4.dp, Gold); else -> BorderStroke(1.dp, Sand) }
    PressSurface(onClick = onClick, enabled = enabled && !tried, shape = RoundedCornerShape(16.dp), border = border,
        color = when { right -> Correct.copy(alpha = .14f); tried -> Color(0xFFEDE6DA); glow -> Gold.copy(alpha = .25f); else -> Color.White },
        modifier = modifier.heightIn(min = 52.dp).semantics {
            description?.let { contentDescription = it }
            if (glow) stateDescription = "يلمع ✨"
            if (right) stateDescription = "صحيح"
        }) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            content?.invoke(this)
            if (label.isNotEmpty()) Text(label, textAlign = TextAlign.Center, style = dirStyle(label, MaterialTheme.typography.titleMedium),
                color = if (tried) Ink.copy(alpha = .45f) else Ink,
                modifier = if (isLatin(label)) Modifier.semantics { } else Modifier)
        }
    }
}

/** Options where "0" is right, shown in the step's fixed shuffle. */
@Composable
fun Options(options: List<String>, state: StepState, art: List<String>? = null, kit: QuestKit? = null, act: QuestActions, salt: Int = 0) {
    val order = StepMachine.permutation(state, options.size, salt)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (art != null) 3 else Int.MAX_VALUE) {
        order.forEach { i ->
            val value = i.toString()
            AnswerButton(options[i], Modifier.then(if (art != null) Modifier.weight(1f) else Modifier.fillMaxWidth()),
                glow = state.reveal && i == 0 && !state.done, right = state.done && i == 0, tried = value in state.wrong,
                enabled = !state.done, onClick = { act.tap(value) }) {
                if (art != null && kit != null) kit.Art(art[i], Modifier.size(72.dp))
            }
        }
    }
}

@Composable
private fun TwoWayView(step: TwoWay, state: StepState, act: QuestActions, picture: @Composable () -> Unit = {}) {
    Ask(step.q)
    picture()
    step.lines.forEachIndexed { k, line ->
        val filled = if (k < state.part) line.text.replace("___", "«${line.right}»") else line.text.replace("___", "…")
        Text(filled, style = dirStyle(filled, MaterialTheme.typography.bodyLarge), fontWeight = if (k == state.part && !state.done) FontWeight.Bold else FontWeight.Normal,
            color = if (k < state.part) Correct else Ink)
    }
    if (!state.done) {
        val line = step.lines[state.part]
        Options(listOf(line.right, line.wrong), state, act = act, salt = state.part)
    }
}

@Composable
private fun SortView(step: Sort, state: StepState, act: QuestActions, picture: @Composable () -> Unit = {}) {
    Ask(step.q)
    picture()
    val order = StepMachine.permutation(state, step.items.size)
    val placed = order.take(state.part).map { step.items[it] }
    if (!state.done) {
        val item = StepMachine.sortItem(step, state)
        Surface(color = Sand.copy(alpha = .5f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
            Column(Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${item.icon.orEmpty()} ${item.text}".trim(), style = dirStyle(item.text, MaterialTheme.typography.titleLarge), textAlign = TextAlign.Center)
                Text("${state.part + 1} / ${step.items.size}", style = MaterialTheme.typography.bodySmall)
            }
        }
    } else Text("✔", style = MaterialTheme.typography.titleLarge, color = Correct)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
        step.bins.forEach { bin ->
            val glow = state.reveal && !state.done && StepMachine.sortItem(step, state).bin == bin.id
            AnswerButton("${bin.icon.orEmpty()} ${bin.label}".trim(), Modifier.weight(1f), glow = glow, enabled = !state.done, onClick = { act.tap(bin.id) }) {
                val inside = placed.filter { it.bin == bin.id }.joinToString("، ") { it.text }
                if (inside.isNotEmpty()) Text(inside, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun OrderView(step: Order, state: StepState, kit: QuestKit, act: QuestActions) {
    Ask(step.q)
    step.pic?.let { kit.QuestionPicture(step, it) }
    step.show?.let { kit.Show(it) }
    // The slots: filled in order.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        step.items.forEachIndexed { k, t ->
            Surface(color = if (k < state.part) Correct.copy(alpha = .15f) else Color.White, shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (k < state.part) Correct else Sand), modifier = Modifier.heightIn(min = 40.dp).widthIn(min = 40.dp)) {
                Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) { Text(if (k < state.part) t else "${k + 1}", color = if (k < state.part) Ink else Ink.copy(alpha = .35f), style = dirStyle(t, LocalTextStyle.current)) }
            }
        }
    }
    val order = StepMachine.permutation(state, step.items.size)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        order.forEach { k ->
            val used = k < state.part
            AnswerButton(step.items[k], glow = state.reveal && k == state.part && !state.done, right = used, enabled = !used && !state.done,
                description = step.items[k], onClick = {
                    if (k == state.part && !state.done) kit.orderPlaced(step, k, k == step.items.lastIndex)
                    act.tap(k.toString())
                }) {
                step.icons?.getOrNull(k)?.let { if (kit.hasArt(it)) kit.Art(it, Modifier.size(36.dp)) else Text(it, fontSize = 26.sp) }
                kit.OrderChip(step, k)
            }
        }
    }
}

@Composable
private fun MatchView(step: Match, state: StepState, act: QuestActions, picture: @Composable () -> Unit = {}) {
    Ask(step.q)
    picture()
    step.pairs.take(state.part).forEach {
        val en = LocalEnglishLtr.current && Bidi.isEnglish(it.left + it.right)
        val line = if (en) "${it.left} → ${it.right}" else "${it.left} ← ${it.right}"
        Text(line, color = Correct, style = dirStyle(line, MaterialTheme.typography.bodyLarge))
    }
    if (!state.done) {
        Text("👉 ${step.pairs[state.part].left}", style = dirStyle(step.pairs[state.part].left, MaterialTheme.typography.titleMedium))
        val order = StepMachine.permutation(state, step.pairs.size)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            order.filter { it >= state.part }.forEach { k ->
                AnswerButton(step.pairs[k].right, glow = state.reveal && k == state.part, onClick = { act.tap(k.toString()) })
            }
        }
    }
}

@Composable
private fun TrueFalseView(step: TrueOrFalse, state: StepState, act: QuestActions, picture: @Composable () -> Unit = {}) {
    Ask(step.q)
    picture()
    step.items.take(state.part).forEach { Text("${if (it.truth) "✓" else "✗"} ${it.text}", color = Correct, style = dirStyle(it.text, LocalTextStyle.current)) }
    if (!state.done) {
        val item = step.items[state.part]
        Text(item.text, style = dirStyle(item.text, MaterialTheme.typography.titleMedium))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnswerButton("صح ✓", Modifier.weight(1f), glow = state.reveal && item.truth, tried = "1" in state.wrong, onClick = { act.tap("1") })
            AnswerButton("خطأ ✗", Modifier.weight(1f), glow = state.reveal && !item.truth, tried = "0" in state.wrong, onClick = { act.tap("0") })
        }
    }
}

@Composable
private fun NumberView(step: NumberStep, state: StepState, act: QuestActions, picture: @Composable () -> Unit = {}) {
    Ask(step.q)
    picture()
    Surface(color = Color.White, shape = RoundedCornerShape(14.dp), border = BorderStroke(2.dp, if (state.done) Correct else Sand),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(listOf(state.typed.ifEmpty { "؟" }, step.unit.orEmpty()).joinToString(" ").trim(), Modifier.padding(14.dp),
            style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    }
    if (state.done) return
    val rows = listOf(listOf("7", "8", "9"), listOf("4", "5", "6"), listOf("1", "2", "3"), listOf("⌫", "0", "✓"))
    CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { k ->
                        AnswerButton(k, Modifier.weight(1f), description = when (k) { "⌫" -> "امسح"; "✓" -> "تحقّق"; else -> k },
                            glow = state.reveal && k == StepMachine.expected(step, state), onClick = { act.tap(k) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ExploreView(step: Explore, state: StepState, kit: QuestKit, act: QuestActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Chip("📖 أتعلّم")
        Text(step.title, style = MaterialTheme.typography.titleLarge)
    }
    val next = StepMachine.expected(step, state)
    val glow = step.spots.map { it.id }.filter { it !in state.found && (!step.guided || it == next) }.toSet()
    val drawn = kit.pictureSpots(step)
    val tapSpot: (String) -> Unit = { id ->
        val spot = step.spots.first { it.id == id }
        if (id in state.found || !step.guided || id == next) kit.onSpot(step, spot)
        act.tap(id)
    }
    val spotActs = QuestActions(tapSpot, act.drum, act.undo)
    if (step.view != null) kit.Picture(step, state, glow, spotActs)
    val loose = step.spots.filter { it.id !in drawn }
    if (loose.isNotEmpty()) {
        val cols = step.cols ?: if (loose.size <= 4) 2 else 3
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = cols) {
            loose.forEach { s -> SpotCard(s, s.id in state.found, s.id in glow, s.id == state.open, kit, Modifier.weight(1f)) { tapSpot(s.id) } }
            repeat((cols - loose.size % cols) % cols) { Spacer(Modifier.weight(1f)) }
        }
    }
    val open = step.spots.firstOrNull { it.id == state.open }
    GamePanelSwap(open) { spot ->
        if (spot == null) {
            Text("👆 ${step.tap ?: kit.tapLine(step) ?: if (step.guided) "اضغط على ما يلمع" else "اضغط على كل ما يلمع لتكتشفه"}",
                style = MaterialTheme.typography.bodyLarge)
        } else if (!kit.openSpot(step, spot)) {
            Surface(color = Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Gold),
                modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    when {
                        spot.art != null && kit.hasArt(spot.art) -> kit.Art(spot.art, Modifier.size(64.dp))
                        spot.icon != null -> Text(spot.icon, fontSize = 34.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(rich(spot.title), fontWeight = FontWeight.Bold, style = dirStyle(spot.title, MaterialTheme.typography.titleMedium))
                        Text(rich(spot.text), style = dirStyle(spot.text, MaterialTheme.typography.bodyLarge))
                    }
                }
            }
        }
    }
    GamePanelValue(step.sum?.takeIf { state.done }) { summary ->
        Surface(color = Gold.copy(alpha = .2f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text("✨ الخلاصة", fontWeight = FontWeight.Bold)
                Text(rich(summary), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    Text("🔍 ${state.found.size} / ${step.spots.size}", style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SpotCard(s: Spot, found: Boolean, glow: Boolean, open: Boolean, kit: QuestKit, modifier: Modifier, tap: () -> Unit) {
    AnswerButton(s.name + if (found) " ✓" else "", modifier, glow = glow, right = found && !open,
        description = s.name + if (found) "، اكتُشف" else "", onClick = tap) {
        when {
            s.art != null && kit.hasArt(s.art) -> kit.Art(s.art, Modifier.size(56.dp))
            s.icon != null -> Text(s.icon, fontSize = 28.sp)
        }
    }
}
