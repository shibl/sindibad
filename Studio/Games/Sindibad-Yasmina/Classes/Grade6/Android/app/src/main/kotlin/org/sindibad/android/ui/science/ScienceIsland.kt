@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.science

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.GameViewModel
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.quest.FinishedWords
import org.sindibad.android.ui.quest.IslandHome
import org.sindibad.android.ui.quest.unitGroups

// «جزيرة العلوم» natively (web: core/lab/lab.ts): the helper شرارة, the island's ten places grouped by the book's
// four units with their quests and stars, the lighthouse (one crystal per quest finished once; all seventeen
// light its beam), and the sticker album's science page. The 3D island of the web is not drawn; its places
// are cards.

private const val ISLAND = "science"

@Composable
internal fun ScienceIsland(profile: Profile, vm: GameViewModel) {
    val book = remember { QuestBooks.get(ISLAND) }
    val crystals = profile.crystals(ISLAND)
    val total = book.quests.size
    IslandHome(ISLAND, book, profile, vm,
        FinishedWords("أضأت المنارة كلها! اضغط 💎 لترى شعاعها.", "أضأت المنارة كلها! اضغط 💎 لترى شعاعها.",
            "💎 أنهيت دروس الجزيرة كلها! المنارة مضاءة، وكل الدروس تنتظر المراجعة 🔁"),
        book.unitGroups(), helper = { mood, m -> RobotHelper(mood, m) }, album = "العلوم",
        placeExtra = { st ->
            if (st.id == "machines") Text("⚙️ اضغط على الأرجوحة أو الرافعة أو الناعورة لتعمل!", style = MaterialTheme.typography.bodyMedium)
        },
    ) { say ->
        item {
            Lighthouse(crystals, total) {
                say(if (crystals == total) Line("المنارة مضاءة كلها! 💎 كل بلّورة فيها درس أتقنته. شعاعها يرشد السفن الآن.", Mood.Cheer)
                    else Line("في المنارة $crystals من $total بلّورات مضيئة. كل درس تُنهيه يضيء بلّورة جديدة! 💎", if (crystals > 0) Mood.Cheer else Mood.Happy))
            }
        }
    }
}

/** The lighthouse: a crystal per quest finished once; all of them light its beam (web lab.ts reward()). */
@Composable
private fun Lighthouse(n: Int, total: Int, say: () -> Unit) {
    PaperCard(Modifier.fillMaxWidth()) {
        Text("🗼 منارة العلوم", style = MaterialTheme.typography.titleMedium)
        Text("كل درس يضيء بلّورة في المنارة. 💎 $n من $total", style = MaterialTheme.typography.bodyMedium)
        FlowRow(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "$n من $total بلّورات مضيئة" },
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(total) { i ->
                Box(Modifier.size(28.dp).background(if (i < n) Color(0xFF7FD8F0) else Ink.copy(alpha = .13f), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Text(if (i < n) "💎" else "", fontSize = 14.sp)
                }
            }
        }
        if (n == total) Text("✨ شعاع المنارة يرشد السفن", color = Teal, fontWeight = FontWeight.Bold)
        MotionOutlinedButton(onClick = say, Modifier.heightIn(min = 48.dp)) { Text("💎 المنارة") }
    }
}

/** شرارة, the lab robot: a boxy head with an antenna spark; its eyes and mouth follow the mood. */
@Composable
fun RobotHelper(mood: Mood, modifier: Modifier = Modifier) {
    Canvas(modifier.padding(6.dp)) {
        val s = size.minDimension
        val ox = (size.width - s) / 2; val oy = (size.height - s) / 2
        fun o(x: Float, y: Float) = Offset(ox + x * s, oy + y * s)
        val ink = Ink; val body = Color(0xFF3F8FD6); val spark = Color(0xFFF2C14E)
        drawLine(ink, o(.5f, .3f), o(.5f, .14f), s * .04f, StrokeCap.Round)
        drawCircle(spark, s * .08f, o(.5f, .12f))
        drawRoundRect(body, o(.16f, .3f), Size(s * .68f, s * .56f), CornerRadius(s * .14f))
        drawRoundRect(Color.White, o(.24f, .4f), Size(s * .52f, s * .36f), CornerRadius(s * .1f))
        drawCircle(body, s * .05f, o(.13f, .58f)); drawCircle(body, s * .05f, o(.87f, .58f))
        val eyeY = .52f
        if (mood == Mood.Cheer) listOf(.38f, .62f).forEach { x -> drawArc(ink, 180f, 180f, false, o(x - .06f, eyeY - .03f), Size(s * .12f, s * .1f), style = Stroke(s * .03f)) }
        else listOf(.38f, .62f).forEach { x -> drawCircle(ink, s * .045f, o(x, eyeY)) }
        val mouth = Path()
        when (mood) {
            Mood.Oops -> { mouth.moveTo(ox + .4f * s, oy + .7f * s); mouth.quadraticTo(ox + .5f * s, oy + .64f * s, ox + .6f * s, oy + .7f * s) }
            Mood.Think -> { mouth.moveTo(ox + .42f * s, oy + .67f * s); mouth.lineTo(ox + .58f * s, oy + .67f * s) }
            else -> { mouth.moveTo(ox + .4f * s, oy + .64f * s); mouth.quadraticTo(ox + .5f * s, oy + .73f * s, ox + .6f * s, oy + .64f * s) }
        }
        drawPath(mouth, ink, style = Stroke(s * .03f, cap = StrokeCap.Round))
        if (mood == Mood.Cheer) drawCircle(spark, s * .14f, o(.5f, .12f), alpha = .35f)
    }
}
