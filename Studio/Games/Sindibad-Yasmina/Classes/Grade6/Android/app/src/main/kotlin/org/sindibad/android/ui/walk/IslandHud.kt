package org.sindibad.android.ui.walk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.ui.BottomOrigin
import org.sindibad.android.ui.GameHudBottomInsets
import org.sindibad.android.ui.GameHudTopInsets
import org.sindibad.android.ui.GamePanel
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.gameEntrance
import org.sindibad.android.ui.opening.*

/**
 * What every island a child walks on has in common, so they all look and work the same: the bar at the top, the quests,
 * the joystick and the button to interact. An island brings only its own [progress] button and what its quests are.
 */
@Composable
internal fun BoxScope.IslandBar(
    title: String, pearls: Int, stars: String, goal: String,
    onHome: () -> Unit, onSea: () -> Unit, onQuests: () -> Unit, onSettings: () -> Unit,
    progress: @Composable RowScope.() -> Unit,
) {
    Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(GameHudTopInsets).padding(top = 6.dp, start = 12.dp, end = 12.dp).gameEntrance(),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Round("⌂", wc("القائمة الرئيسية", "Main menu"), onHome)
            Round("⛵", wc("إلى البحر", "To the sea"), onSea)
            OutlinedWebText(title, 19.sp, Color.White, 6.dp, Modifier.weight(1f))
            Round("📜", wc("المهمّات", "Quests"), onQuests)
            WebText("🦪 $pearls", 15.sp, Modifier.clip(CircleShape).background(Paper).padding(6.dp), bold = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            progress()
            Round("⚙", wc("الإعدادات", "Settings"), onSettings)
        }
        OutlinedWebText("★ $stars", 16.sp, Color.White, 4.dp)
        WebText(goal, 15.sp, Modifier.webPlate(radius = 100.dp, drop = 3.dp).background(Paper).padding(horizontal = 12.dp, vertical = 5.dp),
            bold = true, centered = true)
    }
}

@Composable
private fun Round(icon: String, label: String, onClick: () -> Unit) =
    WebButton(icon, Modifier.semantics { contentDescription = label }, kind = WebButtonStyle.Round, fontSize = 21.sp, onClick = onClick)

/** The joystick, and beside it the button for whatever is [near]. */
@Composable
internal fun <T : Any> BoxScope.IslandControls(canMove: Boolean, near: T?, onMotion: (Offset) -> Unit, onInteract: (T) -> Unit) {
    GamePanel(canMove, Modifier.align(Alignment.BottomStart).windowInsetsPadding(GameHudBottomInsets).padding(12.dp), BottomOrigin) {
        LettersJoystick(wc("عصا الحركة", "Movement joystick"), onMotion)
    }
    GamePanelValue(near.takeIf { canMove }, Modifier.align(Alignment.BottomEnd).windowInsetsPadding(GameHudBottomInsets).padding(20.dp), BottomOrigin) {
        WebButton(wc("تفاعل", "Interact"), enabled = canMove, fontSize = 17.sp) { onInteract(it) }
    }
}

/** The island's quests, one button each; [open] is false for the ones still closed. */
@Composable
internal fun BoxScope.IslandQuests(shown: Boolean, quests: List<Quest>, close: () -> Unit, lessons: () -> Unit) {
    GamePanel(shown, Modifier.align(Alignment.Center)) {
        Column(Modifier.padding(16.dp).widthIn(max = 480.dp).webPlate().background(Paper).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WebText(wc("المهمّات", "Quests"), 23.sp, bold = true)
            for (quest in quests) WebButton(quest.name, Modifier.fillMaxWidth(), kind = WebButtonStyle.Ghost, fontSize = 16.sp, enabled = quest.open) {
                close()
                quest.go()
            }
            WebButton(wc("إغلاق", "Close"), fontSize = 16.sp, onClick = close)
            WebButton(wc("قائمة الدروس", "Lesson list"), kind = WebButtonStyle.Ghost, fontSize = 16.sp, onClick = lessons)
        }
    }
}

internal class Quest(val name: String, val open: Boolean = true, val go: () -> Unit)
