package org.sindibad.android.ui.walk

import androidx.compose.foundation.*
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.ui.*

/** The letters have already been earned. Fitting them into the stone completes the existing monument. */
@Composable
internal fun MonumentInlay(letters: List<String>, close: () -> Unit, finish: () -> Unit) {
    val word = letters.joinToString("")
    val table = remember { Table() }
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    var installed by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var tip by rememberSaveable { mutableStateOf("ركّب الحروف الذهبية في الحَجَر من اليمين إلى اليسار لتكوّن كلمة «$word».") }
    table.drop = { piece, destination ->
        if (piece.id == destination) {
            if (piece.id !in installed) installed = installed + piece.id
            audio.answer(true)
            haptics.play(HapticCue.Success)
            tip = if (installed.size == letters.size) "توهّجت كلمة «$word»! ارفع الراية لتستلم مفتاح الجزيرة."
                else "أحسنت! ضَع الحرف التالي في مكانه."
        } else {
            audio.answer(false)
            haptics.play(HapticCue.Error)
            tip = "أعِد الحرف إلى مكانه في كلمة «$word». ابدأ من اليمين."
        }
    }
    GameDialog(true, close) {
        PaperCard(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            WorkshopLabel("نُصب العلم", Modifier.fillMaxWidth(), Ink, 22)
            TypedNarration(AnnotatedString(tip), MaterialTheme.typography.bodyLarge)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                TableSurface(table, Modifier.fillMaxWidth().height(210.dp)) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                        Row(Modifier.fillMaxWidth().height(93.dp)
                            .background(Brush.verticalGradient(listOf(Color(0xFF265561), Color(0xFF133039))), RoundedCornerShape(19.dp))
                            .border(4.dp, Timber, RoundedCornerShape(19.dp)).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            letters.forEachIndexed { i, letter ->
                                Receiver(table, i, "الفجوة ${i+1}", Modifier.weight(1f).fillMaxHeight()) {
                                    if (i in installed) ObjectArt(Piece(i, letter, Prop.Token), Modifier.fillMaxSize())
                                    else Box(Modifier.size(30.dp).background(Walnut, CircleShape).border(2.dp, Brass, CircleShape),
                                        contentAlignment = Alignment.Center) { WorkshopLabel("·", color = Brass) }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().height(76.dp)) {
                            for (i in letters.indices.sortedBy { (it * 5 + 2) % letters.size }) {
                                Box(Modifier.weight(1f).fillMaxHeight()) {
                                    if (i !in installed) LooseObject(table, Piece(i, letters[i], Prop.Token), Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
            if (installed.size == letters.size) GoldButton("ارفع الراية", onClick = finish)
            else MotionTextButton(onClick = close) { Text("أعود لاحقاً") }
        }
    }
}
