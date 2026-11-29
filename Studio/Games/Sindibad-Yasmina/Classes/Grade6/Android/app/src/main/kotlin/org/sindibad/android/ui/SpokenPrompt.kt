package org.sindibad.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextDirection
import org.sindibad.android.ui.english.rememberEnglishVoice

/**
 * An English sentence on a practice card, read aloud by the phone's own offline voice. It shares the English
 * island's voice (ui/english/EnglishVoice.kt, domain VoicePick): only an installed voice that needs no network, and
 * it is shut down whenever the screen stops (#15: it used to accept a voice not yet installed, and stayed open in
 * the background). Without a voice, or with sound off, the text is shown.
 */
@Composable
internal fun SpokenPrompt(text: String, sound: Boolean) {
    val voice = rememberEnglishVoice(sound)
    var showText by rememberSaveable(text) { mutableStateOf(false) }
    if (voice.ready) {
        TextButton(onClick = { voice.say(text) }) { Text("استمع") }
        TextButton(onClick = { showText = !showText }) { Text("النصّ") }
    }
    if (!voice.ready || showText) Text(text, style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr))
}
