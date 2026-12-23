@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.art

import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.MotionButton
import org.sindibad.android.ui.PressSurface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.art.ArtLibrary
import org.sindibad.android.domain.islands
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.quest.HelperLine
import org.sindibad.android.ui.science.StickerBook
import org.sindibad.android.ui.science.hex

// «جزيرة الألوان» (web: core/studio/studio.ts): the book's fifteen places by unit, the gallery wall that each
// finished quest hangs a painting on, the free easel «مرسمي», the stickers, and the old lessons as each
// quest's review «🔁 راجع».

const val ART = "art"

/** The web's extra line under two places (studio.ts stationExtra). */
private val STATION_EXTRA = mapOf(
    "circles" to "🖼️ رواق اللوحات على الشاطئ: كل درس تُنهيه يعلّق لوحته فيه.",
    "expo" to "🖌️ وفي «مرسمي» ترسم وتلوّن بحرّية: اضغط «🖌️ مرسمي» أعلى الصفحة.",
)

/** Paintings on the gallery wall: one for each quest finished at least once. */
fun wallCount(profile: Profile) = QuestBooks.get(ART).quests.count { profile.questDone(ART, it.id) }

fun wallLine(n: Int, total: Int) =
    if (n >= total) "رواق اللوحات ممتلئ: خمس وعشرون لوحة من كتابك! 🖼️✨ أنت فنّان حقيقيّ."
    else "في رواق اللوحات $n من $total لوحة. كل درس تُنهيه يعلّق لوحته هنا! 🖼️"

private val LineSaver = Saver<Line, List<String>>(save = { listOf(it.text, it.mood.name) }, restore = { Line(it[0], Mood.valueOf(it[1])) })

@Composable
fun ArtIsland(profile: Profile, vm: GameViewModel) {
    val book = remember { QuestBooks.get(ART) }
    val total = book.quests.size
    val done = wallCount(profile)
    val next = book.quests.firstOrNull { !profile.questDone(ART, it.id) }
    val station: (String) -> Station? = { id -> book.stations.firstOrNull { it.id == id } }
    val firstVisit = rememberSaveable { ART !in profile.helpersMet }
    LaunchedEffect(Unit) { if (ART !in profile.helpersMet) vm.meetHelper(ART) }
    var line by rememberSaveable(stateSaver = LineSaver) {
        mutableStateOf(when {
            firstVisit -> Line(book.helper.hello, Mood.Cheer)
            next != null -> Line("${book.helper.back} الدرس التالي: **${next.title}** في ${station(next.station)?.name.orEmpty()}. اتبع السهم الذهبي! ✨", Mood.Happy)
            else -> Line("${book.helper.back} أنهيت دروس الجزيرة كلها! ارسم في «مرسمي» 🖌️، وراجع الدروس متى شئت 🔁", Mood.Happy)
        })
    }
    val island = islands.first { it.id == ART }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                SharedArt("islands/${island.art}", null, Modifier.height(120.dp))
                Text(island.subject, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        }
        item {
            PressSurface(onClick = {
                line = next?.let { Line("الدرس التالي: **${it.title}** في ${station(it.station)?.name.orEmpty()}. اضغط على اسم المكان فوقه السهم الذهبي! ✨", Mood.Think) }
                    ?: Line("علّقت لوحات الكتاب كلّها في الرواق! 🖼️ افتح «مرسمي» 🖌️ وارسم ما تحبّ.", Mood.Think)
            }, color = Color.Transparent) { HelperLine(book.helper.name, line) { mood, m -> BrushHelper(mood, m) } }
        }
        item { WallCard(done, total) { line = Line(wallLine(done, total), if (done > 0) Mood.Cheer else Mood.Happy) } }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MotionButton(onClick = { vm.navigate(Screen.Easel) }, Modifier.weight(1f).heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink), shape = RoundedCornerShape(16.dp)) {
                    Text("🖌️ مرسمي", style = MaterialTheme.typography.titleMedium)
                }
                MotionButton(onClick = { vm.navigate(Screen.ArtGallery) }, Modifier.weight(1f).heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Paper, contentColor = Ink), shape = RoundedCornerShape(16.dp)) {
                    Text("🖼️ رواق اللوحات", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        if (next == null) item {
            Surface(color = Gold.copy(alpha = .25f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Text("🎉 أنهيت دروس الجزيرة كلها! ارسم في «مرسمي» 🖌️، وراجع الدروس متى شئت 🔁", Modifier.padding(12.dp), color = Color.White, style = MaterialTheme.typography.bodyLarge)
            }
        }
        book.units.forEach { unit ->
            item(key = "unit${unit.n}") {
                Surface(color = hex(unit.color), shape = RoundedCornerShape(12.dp)) {
                    Text("الوحدة ${unit.n}: ${unit.name}", Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
            }
            items(book.stations.filter { (it.unit ?: 1) == unit.n }, key = { it.id }) { st -> StationCard(st, book, profile, next, vm) }
        }
        item { StickerBook(book.stickers, profile.stickers, "📒 ألبوم الملصقات: الفنون") }
        item { Text("مسودة محتوى، بانتظار مراجعة معلّمين سوريين", color = Paper.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall) }
    }
}

/** The gallery wall: a little frame per quest, lit with its painting once the quest is finished (web studio.ts reward()). */
@Composable
private fun WallCard(n: Int, total: Int, say: () -> Unit) {
    val lib = ArtLibrary.get
    PaperCard(Modifier.fillMaxWidth()) {
        Text("🖼️ رواق اللوحات", style = MaterialTheme.typography.titleMedium)
        Text("كل درس يعلّق لوحته في رواق اللوحات. 🖼️ $n من $total", style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$n من $total لوحة في الرواق" },
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(total) { i ->
                val art = lib.lessonArt.getOrNull(i)?.let { lib.arts[it] }
                Box(Modifier.size(30.dp, 26.dp).background(Color(0xFFC98A4A), RoundedCornerShape(3.dp)).padding(2.dp)) {
                    if (i < n && art != null) ArtThumb(art, 100.0, 80.0, Modifier.fillMaxSize().background(Color.White))
                    else Box(Modifier.fillMaxSize().background(Color(0x223B2414)))
                }
            }
        }
        if (n == total) Text("✨ امتلأ رواق اللوحات", color = Teal, fontWeight = FontWeight.Bold)
        MotionOutlinedButton(onClick = say, Modifier.heightIn(min = 48.dp)) { Text("🖼️ الرواق") }
    }
}

@Composable
private fun StationCard(st: Station, book: QuestBook, profile: Profile, next: Quest?, vm: GameViewModel) {
    val isNext = next?.station == st.id
    Surface(color = Paper, shape = RoundedCornerShape(20.dp), border = BorderStroke(if (isNext) 3.dp else 1.dp, if (isNext) Gold else Sand)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(st.icon, fontSize = 28.sp)
                Text(st.name, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                if (isNext) Text("⬅ السهم الذهبي", color = Color(0xFFAE7308), fontWeight = FontWeight.Bold)
            }
            STATION_EXTRA[st.id]?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            book.questsAt(st.id).forEach { q ->
                val done = profile.questDone(ART, q.id)
                val stars = profile.topics[q.topic]?.stars ?: 0
                Surface(color = if (done) Color(0xFFF3EEDF) else Color.White, shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(if (q == next) 2.dp else 1.dp, if (q == next) Gold else Sand)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(q.icon, fontSize = 24.sp)
                            Column(Modifier.weight(1f)) {
                                Text(q.title, style = MaterialTheme.typography.titleMedium)
                                if (q.book.isNotEmpty()) Text("من الكتاب: ${q.book.joinToString("، ") { "«$it»" }}", style = MaterialTheme.typography.bodySmall)
                            }
                            book.sticker(q.sticker)?.let { s -> Text(if (profile.hasSticker(s.id)) s.icon else "📒", fontSize = 20.sp,
                                modifier = Modifier.semantics { contentDescription = if (profile.hasSticker(s.id)) "ملصق ${s.name}" else "في هذا الدرس ملصق" }) }
                        }
                        if (done) Stars(stars)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MotionButton(onClick = { vm.startQuest(ART, q.id) }, Modifier.heightIn(min = 48.dp).weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(if (done) "↻ العب مجدداً" else "ابدأ ▶") }
                            if (done) MotionOutlinedButton(onClick = { vm.startTopic(q.topic) }, Modifier.heightIn(min = 48.dp).weight(1f)) { Text("🔁 راجع") }
                        }
                    }
                }
            }
        }
    }
}
