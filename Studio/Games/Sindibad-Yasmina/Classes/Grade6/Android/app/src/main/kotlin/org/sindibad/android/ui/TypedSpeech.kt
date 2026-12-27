package org.sindibad.android.ui

import android.icu.text.BreakIterator
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio

/** Keep the complete paragraph in layout so Arabic shaping and line breaks stay stable. */
@Composable
internal fun TypedSpeech(
    text: AnnotatedString, style: TextStyle, revealAll: Boolean = false, maxDurationMs: Int? = null,
    modifier: Modifier = Modifier, onFinished: () -> Unit = {},
) {
    val finished by rememberUpdatedState(onFinished)
    val boundaries = remember(text.text) {
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text.text)
        buildList {
            var end = iterator.next()
            while (end != BreakIterator.DONE) {
                add(end)
                end = iterator.next()
            }
        }
    }
    var visibleEnd by remember(text.text) { mutableIntStateOf(0) }
    LaunchedEffect(text.text, revealAll) {
        if (!revealAll) {
            val batch = maxDurationMs?.let { (boundaries.size * 26 / it + 1).coerceAtLeast(1) } ?: 1
            boundaries.chunked(batch).forEach { group ->
                val end = group.last()
                delay(if (maxDurationMs == null && text.text[end - 1] in ".،؟!?") 85L else 26L)
                visibleEnd = end
            }
        }
        finished()
    }
    val shown = if (revealAll || visibleEnd == text.length) text else buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(color = Color.Transparent), visibleEnd, text.length)
    }
    Text(shown, modifier.clearAndSetSemantics {
        contentDescription = text.text
        liveRegion = LiveRegionMode.Polite
    }, style = style)
}

/** A short, readable reveal for changing lesson instructions and feedback. */
@Composable
internal fun TypedNarration(text: AnnotatedString, style: TextStyle, modifier: Modifier = Modifier) {
    TypedSpeech(text, style, revealAll = LocalCalmMotion.current, maxDurationMs = 2200, modifier = modifier)
}

@Composable
internal fun SpeechTrail(modifier: Modifier = Modifier, vertical: Boolean = false) {
    val calm = LocalCalmMotion.current
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { gameMotion(if (calm) 180 else 280) { progress = it } }
    Canvas(modifier.size(if (vertical) 25.dp else 26.dp, if (vertical) 24.dp else 26.dp)) {
        repeat(3) { i ->
            val age = smoothMotion((progress - i * .18f) / .57f)
            val position = .16f + i * .31f
            val center = if (vertical) Offset(size.width * .55f, size.height * position)
                else Offset(size.width * position, size.height * .57f)
            val radius = (2.2f + 1f * i).dp.toPx() * age
            if (radius > 0f) {
                drawCircle(Ink.copy(alpha = age * .72f), radius + .8.dp.toPx() * age, center)
                drawCircle(Paper.copy(alpha = age), radius, center)
            }
        }
    }
}

@Composable
internal fun Modifier.speechEntrance(origin: TransformOrigin): Modifier {
    val calm = LocalCalmMotion.current
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        gameMotion(if (calm) 200 else 320) { progress = smoothMotion((it - .43f) / .57f) }
    }
    val ready by remember { derivedStateOf { progress >= 1f } }
    return if (ready) this else gameScale(origin, if (calm) .92f else .78f) { progress }
}

@Composable
internal fun DialogueHum(speaker: String?, text: String, active: Boolean = true, greeting: Boolean = false) {
    val audio = LocalGameAudio.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(audio, speaker, text, active, greeting) {
        if (speaker != null) {
            audio.stopSpeaking()
            if (active && text.isNotBlank()) {
                val score = withContext(Dispatchers.Default) { JourneySound.voice(speaker, text, greeting) }
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) audio.speak(score)
            }
        }
    }
    val ownsSpeech = speaker != null
    DisposableEffect(audio, ownsSpeech) {
        onDispose { if (ownsSpeech) audio.stopSpeaking() }
    }
}

@Composable
internal fun Modifier.dialogueBreath(): Modifier {
    val calm = LocalCalmMotion.current
    var breath by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        if (!calm) {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { breath = sin((it - start) / 540_000_000.0).toFloat() }
        }
    }
    return if (calm) this else graphicsLayer {
        transformOrigin = TransformOrigin(.5f, .88f)
        scaleY = 1f + .023f * breath
        rotationZ = 1.35f * breath
    }
}
