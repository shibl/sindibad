@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.atlas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.quest.*
import org.sindibad.android.ui.*
import org.sindibad.android.ui.MotionButton
import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.quest.FinishedWords
import org.sindibad.android.ui.quest.IslandHome
import org.sindibad.android.ui.quest.unitGroups

// «جزيرة الأطلس» natively (web: core/atlas/atlas.ts, worlds/grade6/atlas.ts): the helper سهيل (a little star the
// Arab travellers steered by), the thirteen places grouped by the book's five units with their quests and stars,
// the travellers' compass (one ray per quest finished once; all 25 light Suhail's star above it), the atlas globe
// in the observatory, and the album's social studies page. The web's walkable 3D island is not drawn; its places
// are cards.

private const val ISLAND = "social"
private const val GLOBE_LINE = "🌍 في المرصد كرة أرضية: كل دول العالم بأعلامها وعواصمها وعملاتها."

@Composable
internal fun AtlasIsland(profile: Profile, vm: GameViewModel) {
    val book = remember { QuestBooks.get(ISLAND) }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { AtlasKit.warm() } }
    val rays = profile.compassRays(ISLAND)
    val total = book.quests.size
    IslandHome(ISLAND, book, profile, vm,
        FinishedWords("أضأت البوصلة كلها! 🧭 افتح الأطلس 🌍 وتجوّل في دول العالم.", "أضأت البوصلة كلها! 🧭 افتح الأطلس 🌍 وتجوّل في دول العالم.",
            "🧭 أنهيت دروس الجزيرة كلها! افتح الأطلس 🌍، وراجع الدروس متى شئت 🔁"),
        book.unitGroups(), helper = { mood, m -> StarHelper(mood, m) }, album = "الدراسات الاجتماعية",
        placeExtra = { st ->
            if (st.id == "atlas") {
                Text(GLOBE_LINE, style = MaterialTheme.typography.bodyMedium)
                MotionOutlinedButton(onClick = { vm.navigate(Screen.Globe) }, Modifier.heightIn(min = 48.dp)) { Text("افتح الأطلس 🌍") }
            }
        },
    ) { say ->
        item {
            MotionButton(onClick = { vm.navigate(Screen.Globe) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("افتح الأطلس 🌍") }
        }
        item {
            Compass(rays, total) {
                say(if (rays == total) Line("بوصلة الرحّالة مضاءة كلها، ونجمة سهيل فوقها! 🧭✨ كل شعاع درس أتقنته.", Mood.Cheer)
                    else Line("في البوصلة $rays من $total أشعّة مضيئة. كل درس تُنهيه يضيء شعاعاً! 🧭", if (rays > 0) Mood.Cheer else Mood.Happy))
            }
        }
    }
}

/** The travellers' compass: a ray per quest finished once; all of them light Suhail's star (web atlas.ts reward()). */
@Composable
private fun Compass(n: Int, total: Int, say: () -> Unit) {
    PaperCard(Modifier.fillMaxWidth()) {
        Text("🧭 بوصلة الرحّالة", style = MaterialTheme.typography.titleMedium)
        Text("كل درس يضيء شعاعاً في بوصلة الرحّالة. 🧭 $n من $total", style = MaterialTheme.typography.bodyMedium)
        Canvas(Modifier.fillMaxWidth().height(150.dp).semantics { contentDescription = "$n من $total أشعّة مضيئة" + if (n == total) "، ونجمة سهيل مضيئة" else "" }) {
            val c = Offset(size.width / 2, size.height * .56f)
            val r = size.height * .4f
            drawCircle(Color(0xFFF3E6C8), r * 1.02f, c)
            drawCircle(Color(0xFF8A6A3A), r * 1.02f, c, style = Stroke(3f))
            repeat(total) { i ->
                val a = -PI / 2 + 2 * PI * i / total
                val tip = Offset(c.x + (cos(a) * r * .95f).toFloat(), c.y + (sin(a) * r * .95f).toFloat())
                val lit = i < n
                drawLine(if (lit) Color(0xFFFF9A20) else Color(0xFFA89878), Offset(c.x + (cos(a) * r * .25f).toFloat(), c.y + (sin(a) * r * .25f).toFloat()), tip,
                    if (lit) 5f else 3f, StrokeCap.Round)
            }
            drawCircle(Ink, r * .12f, c)
            // Suhail's star above the compass: lit when every ray is.
            val sc = Offset(c.x, size.height * .1f)
            val star = Path()
            for (i in 0 until 10) {
                val a = -PI / 2 + PI * i / 5
                val rr = if (i % 2 == 0) size.height * .09f else size.height * .04f
                val p = Offset(sc.x + (cos(a) * rr).toFloat(), sc.y + (sin(a) * rr).toFloat())
                if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
            }
            star.close()
            drawPath(star, if (n == total) Color(0xFFFFD36B) else Color(0xFFD8CCB4))
        }
        if (n == total) Text("✨ نجمة سهيل فوق البوصلة", color = Teal, fontWeight = FontWeight.Bold)
        MotionOutlinedButton(onClick = say, Modifier.heightIn(min = 48.dp)) { Text("🧭 البوصلة") }
    }
}

/** سهيل, the little star explorer: a golden five-pointed star with a face that follows the mood. */
@Composable
fun StarHelper(mood: Mood, modifier: Modifier = Modifier) {
    Canvas(modifier.padding(5.dp)) {
        val s = size.minDimension
        val c = Offset(size.width / 2, size.height / 2 + s * .04f)
        val star = Path()
        for (i in 0 until 10) {
            val a = -PI / 2 + PI * i / 5
            val rr = if (i % 2 == 0) s * .5f else s * .24f
            val p = Offset(c.x + (cos(a) * rr).toFloat(), c.y + (sin(a) * rr).toFloat())
            if (i == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
        }
        star.close()
        drawPath(star, Color(0xFFFFD36B))
        drawPath(star, Color(0xFFC98A1A), style = Stroke(s * .03f))
        val ink = Ink
        val eyeY = c.y - s * .02f
        if (mood == Mood.Cheer) listOf(-.09f, .09f).forEach { dx ->
            drawArc(ink, 180f, 180f, false, Offset(c.x + dx * s - s * .05f, eyeY - s * .03f), Size(s * .1f, s * .08f), style = Stroke(s * .028f))
        } else listOf(-.09f, .09f).forEach { dx -> drawCircle(ink, s * .035f, Offset(c.x + dx * s, eyeY)) }
        val mouth = Path()
        when (mood) {
            Mood.Oops -> { mouth.moveTo(c.x - s * .07f, c.y + s * .12f); mouth.quadraticTo(c.x, c.y + s * .07f, c.x + s * .07f, c.y + s * .12f) }
            Mood.Think -> { mouth.moveTo(c.x - s * .06f, c.y + s * .1f); mouth.lineTo(c.x + s * .06f, c.y + s * .1f) }
            else -> { mouth.moveTo(c.x - s * .08f, c.y + s * .07f); mouth.quadraticTo(c.x, c.y + s * .15f, c.x + s * .08f, c.y + s * .07f) }
        }
        drawPath(mouth, ink, style = Stroke(s * .028f, cap = StrokeCap.Round))
        if (mood == Mood.Cheer) drawCircle(Color(0xFFFFE9A8), s * .07f, Offset(c.x + s * .32f, c.y - s * .32f), alpha = .8f)
    }
}
