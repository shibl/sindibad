@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.quest

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.GameViewModel
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.islands
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*

// The home screen every quest island shares: its picture, the helper who points at the next quest, the island's
// own cards, the places with their quests, the sticker page. An island brings only what is its own.

/** What a helper says; saved over rotation and process death. */
private val LineSaver = Saver<Line, List<String>>(save = { listOf(it.text, it.mood.name) }, restore = { Line(it[0], Mood.valueOf(it[1])) })

/** Places under one coloured heading (a unit of the book); no [title], no heading. */
class PlaceGroup(val title: String?, val color: String, val stations: List<Station>, val english: Boolean = false)

/** The book's units as headings. */
fun QuestBook.unitGroups() = units.map { unit ->
    PlaceGroup("الوحدة ${unit.n}: ${unit.name}", unit.color, stations.filter { (it.unit ?: 1) == unit.n })
}

/** The island's words once every quest is finished. */
class FinishedWords(val back: String, val hint: String, val banner: String? = null, val bannerColor: Color = Color.Unspecified)

/**
 * @param album the sticker page's title, if the island has one
 * @param bookLine how a book lesson's title is written (the English island isolates Latin text)
 * @param placeExtra an island's own line or toy inside a place's card
 * @param cards the island's own cards, under the helper; `say` changes the helper's words
 */
@Composable
fun IslandHome(
    id: String, book: QuestBook, profile: Profile, vm: GameViewModel, finished: FinishedWords, groups: List<PlaceGroup>,
    helper: @Composable (Mood, Modifier) -> Unit, album: String? = null, bookLine: (String) -> String = { it },
    placeExtra: @Composable ColumnScope.(Station) -> Unit = {},
    cards: LazyListScope.(say: (Line) -> Unit) -> Unit,
) {
    val next = book.quests.firstOrNull { !profile.questDone(id, it.id) }
    val nextLine = next?.let { "الدرس التالي: **${it.title}** في ${book.stations.firstOrNull { s -> s.id == it.station }?.name.orEmpty()}." }
    // The helper says hello the first time, then «back» and where the next quest is.
    val firstVisit = rememberSaveable { id !in profile.helpersMet }
    LaunchedEffect(Unit) { if (id !in profile.helpersMet) vm.meetHelper(id) }
    var line by rememberSaveable(stateSaver = LineSaver) {
        mutableStateOf(when {
            firstVisit -> Line(book.helper.hello, Mood.Cheer)
            nextLine != null -> Line("${book.helper.back} $nextLine اتبع السهم الذهبي! ✨", Mood.Happy)
            else -> Line("${book.helper.back} ${finished.back}", Mood.Happy)
        })
    }
    val island = islands.first { it.id == id }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                SharedArt("islands/${island.art}", null, Modifier.height(120.dp))
                Text(island.subject, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        }
        item {
            PressSurface(onClick = {
                line = Line(nextLine?.let { "$it اضغط على اسم المكان فوقه السهم الذهبي! ✨" } ?: finished.hint, Mood.Think)
            }, color = Color.Transparent) { HelperLine(book.helper.name, line, face = helper) }
        }
        cards { line = it }
        if (next == null && finished.banner != null) item {
            Surface(color = Gold.copy(alpha = .25f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Text(finished.banner, Modifier.padding(12.dp), color = finished.bannerColor, style = MaterialTheme.typography.bodyLarge)
            }
        }
        for (group in groups) {
            if (group.title != null) item(key = "group ${group.title}") {
                Surface(color = hex(group.color), shape = RoundedCornerShape(12.dp)) {
                    Text(group.title, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), color = Color.White,
                        fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium.let { if (group.english) enStyle(it) else it })
                }
            }
            items(group.stations, key = { it.id }) { StationCard(id, it, book, profile, next, vm, bookLine, placeExtra) }
        }
        if (album != null) item { StickerBook(book.stickers, profile.stickers, "📒 ألبوم الملصقات: $album") }
        item { DraftNote(Paper.copy(alpha = .8f)) }
    }
}

@Composable
fun DraftNote(color: Color) = Text("مسودة محتوى، بانتظار مراجعة معلّمين سوريين", color = color, style = MaterialTheme.typography.bodySmall)

/** One place: its name, the golden arrow when the next quest is here, and its quests. */
@Composable
private fun StationCard(id: String, st: Station, book: QuestBook, profile: Profile, next: Quest?, vm: GameViewModel,
                        bookLine: (String) -> String, extra: @Composable ColumnScope.(Station) -> Unit) {
    val isNext = next?.station == st.id
    Surface(color = Paper, shape = RoundedCornerShape(20.dp), border = BorderStroke(if (isNext) 3.dp else 1.dp, if (isNext) Gold else Sand)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(st.icon, fontSize = 28.sp)
                Text(st.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (isNext) Text("⬅ السهم الذهبي", color = Color(0xFFAE7308), fontWeight = FontWeight.Bold)
            }
            extra(st)
            book.questsAt(st.id).forEach { q ->
                QuestCard(profile.questDone(id, q.id), highlighted = q == next) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(q.icon, fontSize = 24.sp)
                        Column(Modifier.weight(1f)) {
                            Text(q.title, style = MaterialTheme.typography.titleMedium)
                            if (q.book.isNotEmpty()) Text("من الكتاب: ${q.book.joinToString("، ") { "«${bookLine(it)}»" }}", style = MaterialTheme.typography.bodySmall)
                        }
                        book.sticker(q.sticker)?.let { s ->
                            val owned = profile.hasSticker(s.id)
                            Text(if (owned) s.icon else "📒", fontSize = 20.sp,
                                modifier = Modifier.semantics { contentDescription = if (owned) "ملصق ${s.name}" else "في هذا الدرس ملصق" })
                        }
                    }
                    QuestActionsRow(id, q, profile.questDone(id, q.id), profile, vm)
                }
            }
        }
    }
}

/** A quest's card: tinted once finished, gold-edged when it is the next one. */
@Composable
fun QuestCard(done: Boolean, highlighted: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = if (done) Color(0xFFF3EEDF) else Color.White, shape = RoundedCornerShape(16.dp),
        border = BorderStroke(if (highlighted) 2.dp else 1.dp, if (highlighted) Gold else Sand)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

/** Its stars, «ابدأ» or «العب مجدداً», and «راجع» once finished. */
@Composable
fun QuestActionsRow(island: String, q: Quest, done: Boolean, profile: Profile, vm: GameViewModel) {
    if (done) Stars(profile.topics[q.topic]?.stars ?: 0)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MotionButton(onClick = { vm.startQuest(island, q.id) }, Modifier.heightIn(min = 48.dp).weight(1f),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(if (done) "↻ العب مجدداً" else "ابدأ ▶") }
        if (done) MotionOutlinedButton(onClick = { vm.startTopic(q.topic) }, Modifier.heightIn(min = 48.dp).weight(1f)) { Text("🔁 راجع") }
    }
}

/**
 * An island's page of the sticker album (web core/stickers.ts): stickers earned in colour, tap one to read its
 * fact; the others are «؟؟؟». Any island with `stickers` in its book can show its page.
 */
@Composable
fun StickerBook(stickers: List<Sticker>, owned: List<String>, title: String) {
    if (stickers.isEmpty()) return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    PaperCard(Modifier.fillMaxWidth()) {
        Text("$title  ${stickers.count { it.id in owned }} / ${stickers.size}", style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stickers.forEach { s ->
                val have = s.id in owned
                PressSurface(onClick = { if (have) open = if (open == s.id) null else s.id }, enabled = have, shape = RoundedCornerShape(14.dp),
                    color = if (have) Color.White else Color(0xFFEDE6DA), border = BorderStroke(if (open == s.id) 3.dp else 1.dp, if (open == s.id) Gold else Sand),
                    modifier = Modifier.width(96.dp).heightIn(min = 88.dp).semantics { contentDescription = if (have) "ملصق ${s.name}" else "ملصق لم تجمعه بعد" }) {
                    Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Text(if (have) s.icon else "❔", fontSize = 32.sp)
                        Text(if (have) s.name else "؟؟؟", style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        GamePanelSwap(stickers.firstOrNull { it.id == open && it.id in owned }) { sticker ->
            if (sticker == null) Text("اضغط على ملصق لتقرأ معلومته.", style = MaterialTheme.typography.bodySmall)
            else StickerCard(sticker)
        }
    }
}
