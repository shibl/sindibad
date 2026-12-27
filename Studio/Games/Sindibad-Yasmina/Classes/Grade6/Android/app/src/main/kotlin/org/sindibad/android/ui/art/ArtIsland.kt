@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.art

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.art.ArtLibrary
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.MotionButton
import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.quest.FinishedWords
import org.sindibad.android.ui.quest.IslandHome
import org.sindibad.android.ui.quest.unitGroups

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

@Composable
fun ArtIsland(profile: Profile, vm: GameViewModel) {
    val book = remember { QuestBooks.get(ART) }
    val total = book.quests.size
    val done = wallCount(profile)
    IslandHome(ART, book, profile, vm,
        FinishedWords("أنهيت دروس الجزيرة كلها! ارسم في «مرسمي» 🖌️، وراجع الدروس متى شئت 🔁",
            "علّقت لوحات الكتاب كلّها في الرواق! 🖼️ افتح «مرسمي» 🖌️ وارسم ما تحبّ.",
            "🎉 أنهيت دروس الجزيرة كلها! ارسم في «مرسمي» 🖌️، وراجع الدروس متى شئت 🔁", Color.White),
        book.unitGroups(), helper = { mood, m -> BrushHelper(mood, m) }, album = "الفنون",
        placeExtra = { st -> STATION_EXTRA[st.id]?.let { Text(it, style = MaterialTheme.typography.bodyMedium) } },
    ) { say ->
        item { WallCard(done, total) { say(Line(wallLine(done, total), if (done > 0) Mood.Cheer else Mood.Happy)) } }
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
                    else Box(Modifier.fillMaxSize().background(Ink.copy(alpha = .13f)))
                }
            }
        }
        if (n == total) Text("✨ امتلأ رواق اللوحات", color = Teal, fontWeight = FontWeight.Bold)
        MotionOutlinedButton(onClick = say, Modifier.heightIn(min = 48.dp)) { Text("🖼️ الرواق") }
    }
}
