@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui.art

import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.MotionTextButton
import org.sindibad.android.ui.MotionButton
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.art.ArtLibrary
import org.sindibad.android.domain.art.ArtworkCodec
import org.sindibad.android.domain.art.Easel
import org.sindibad.android.domain.quest.questDone
import org.sindibad.android.ui.*

// «رواق اللوحات»: the wall of the book's paintings (one hung by each quest finished, web studio.ts reward()),
// and «لوحاتي», the child's own drawings from «مرسمي» (and the 8 × 8 paintings of earlier versions), each
// with a delete button that asks first.

/** The 8 × 8 paintings of the earlier easel: their twelve colours (kept so old saves still show). */
private val PIXELS = listOf(Color.White, Color.Black, Color.Red, Color.Blue, Color.Green, Color.Yellow, Color.Magenta, Color.Cyan,
    Color(0xFFEE8833), Color(0xFF9164B2), Color(0xFFA76E41), Color.Gray)

@Composable
fun ArtGalleryScreen(profile: Profile, vm: GameViewModel) {
    val book = remember { QuestBooks.get(ART) }
    val lib = ArtLibrary.get
    val total = book.quests.size
    val n = wallCount(profile)
    var asking by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            PaperCard(Modifier.fillMaxWidth()) {
                Text("🖼️ رواق اللوحات", style = MaterialTheme.typography.titleLarge)
                Text(wallLine(n, total), style = MaterialTheme.typography.bodyMedium)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 3) {
                    book.quests.forEachIndexed { i, q ->
                        val done = profile.questDone(ART, q.id)
                        val art = lib.lessonArt.getOrNull(i)?.let { lib.arts[it] }
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = if (done) "لوحة درس ${q.title}" else "إطار فارغ: درس ${q.title}" },
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            if (done && art != null) Painting(art, Modifier.fillMaxWidth().aspectRatio(108f / 88f))
                            else Box(Modifier.fillMaxWidth().aspectRatio(108f / 88f).background(Color(0x33C98A4A), RoundedCornerShape(4.dp))
                                .border(2.dp, Color(0xFFC98A4A), RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) { Text(q.icon) }
                        }
                    }
                }
            }
        }
        item {
            PaperCard(Modifier.fillMaxWidth()) {
                Text("🖌️ لوحاتي", style = MaterialTheme.typography.titleLarge)
                val count = profile.artworks.size + profile.gallery.size
                if (count == 0) Text("لم تحفظ لوحة بعد. ارسم في «مرسمي» ثم اضغط «احفظ في لوحاتي».", style = MaterialTheme.typography.bodyMedium)
                else Text("$count لوحة محفوظة على هذا الجهاز (تتّسع «لوحاتي» لـ${Easel.MAX_WORKS} من لوحات «مرسمي»).", style = MaterialTheme.typography.bodyMedium)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 2) {
                    profile.artworks.forEachIndexed { i, work ->
                        val strokes = remember(work.data) { ArtworkCodec.decode(work.data).orEmpty() }
                        Work("لوحتي ${i + 1}", Modifier.weight(1f), onDelete = { asking = work.id }) {
                            Canvas(Modifier.fillMaxSize()) { drawIntoCanvas { drawStrokes(it.nativeCanvas, strokes, size.width, size.height) } }
                        }
                    }
                    profile.gallery.entries.forEachIndexed { i, (key, pixels) ->
                        Work("لوحة المربّعات ${i + 1}", Modifier.weight(1f), onDelete = { asking = key }) {
                            Canvas(Modifier.fillMaxSize()) {
                                val c = size.width / 8
                                pixels.forEachIndexed { k, p -> drawRect(PIXELS.getOrElse(p) { Color.White }, androidx.compose.ui.geometry.Offset(k % 8 * c, k / 8 * c), androidx.compose.ui.geometry.Size(c + .5f, c + .5f)) }
                            }
                        }
                    }
                }
                MotionButton(onClick = { vm.navigate(Screen.Easel) }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("🖌️ مرسمي") }
            }
        }
    }
    GameAlert(shown = asking != null, onDismissRequest = { asking = null },
            title = { Text("نحذف هذه اللوحة؟") },
            text = { Text("لن تعود بعد الحذف.") },
            confirmButton = { MotionTextButton(onClick = { asking?.let(vm::deleteArtwork); asking = null }, Modifier.heightIn(min = 48.dp)) { Text("🗑️ احذفها") } },
            dismissButton = { MotionTextButton(onClick = { asking = null }, Modifier.heightIn(min = 48.dp)) { Text("أبقِها") } })
}

@Composable
private fun Work(title: String, modifier: Modifier, onDelete: () -> Unit, picture: @Composable () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFFC98A4A), RoundedCornerShape(6.dp)).padding(5.dp)
            .background(Color(Easel.PAPER)).semantics { contentDescription = title }) { picture() }
        Text(title, fontWeight = FontWeight.Bold)
        MotionOutlinedButton(onClick = onDelete, Modifier.heightIn(min = 48.dp).semantics { contentDescription = "احذف $title" }) { Text("🗑️ احذف") }
    }
}
