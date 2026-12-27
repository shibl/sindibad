@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import org.sindibad.android.*
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.domain.*
import org.sindibad.android.ui.opening.*

// Settings (also shown over a game) and the About page.

@Composable
internal fun Settings(prefs: Preferences, busy: Boolean, change: (Preferences) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        PaperCard(Modifier.fillMaxWidth()) {
            Text(wc("رحلة تناسبك", "Your voyage"), style = MaterialTheme.typography.headlineSmall)
            SettingsControls(prefs, busy, change)
        }
    }
}

@Composable
internal fun SettingsControls(prefs: Preferences, busy: Boolean, change: (Preferences) -> Unit) {
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    Toggle(wc("الصوت", "Sound"), prefs.sound, !busy) { change(prefs.copy(sound = it)) }
    VolumeSetting(wc("مستوى المؤثرات الصوتية", "Sound effects volume"), prefs.soundVolume, prefs.sound && !busy,
        preview = { audio.setVolumes(it, prefs.musicVolume) },
        commit = { change(prefs.copy(soundVolume = it)); audio.answer(true) })
    Toggle(wc("الموسيقى", "Music"), prefs.music, prefs.sound && !busy) { change(prefs.copy(music = it)) }
    VolumeSetting(wc("مستوى الموسيقى", "Music volume"), prefs.musicVolume, prefs.sound && prefs.music && !busy,
        preview = { audio.setVolumes(prefs.soundVolume, it) },
        commit = { change(prefs.copy(musicVolume = it)) })
    Toggle(wc("الاهتزاز", "Vibration"), prefs.haptics, !busy) {
        if (it) haptics.play(HapticCue.Success, preview = true)
        change(prefs.copy(haptics = it))
    }
    Toggle(wc("حركة هادئة", "Reduced motion"), prefs.calm, !busy) { change(prefs.copy(calm = it)) }
    Toggle(wc("خط أكبر", "Larger text"), prefs.largeText, !busy) { change(prefs.copy(largeText = it)) }
}

@Composable
private fun VolumeSetting(label: String, saved: Float, enabled: Boolean,
    preview: (Float) -> Unit, commit: (Float) -> Unit) {
    var level by remember(saved) { mutableFloatStateOf(saved.coerceIn(0f, 1f)) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("${(level * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        }
        Slider(value = level, onValueChange = {
            level = it
            preview(it)
        }, onValueChangeFinished = { commit(level) }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                stateDescription = "${(level * 100).roundToInt()}%"
            }, colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Teal))
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    // One TalkBack stop for the whole row: the label is read once with the switch's state (#15).
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).gameToggleable(value, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun About() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PaperCard(Modifier.fillMaxWidth()) {
            Text("رحلات سندباد وياسمينة", style = MaterialTheme.typography.headlineSmall)
            Text("مغامرة تعليمية مجانية مستوحاة من المنهاج السوري. تعمل دون إنترنت، ويحفظ هذا الجهاز تقدّم كل مغامر.")
            Text("المحتوى التعليمي مسوّدة بانتظار مراجعة معلّمين سوريين.")
            Text("الإصدار التجريبي $version لتطبيق أندرويد. ما زال بعض ما في نسخة الويب غير منقول إلى هذا التطبيق.")
        }
    }
}
