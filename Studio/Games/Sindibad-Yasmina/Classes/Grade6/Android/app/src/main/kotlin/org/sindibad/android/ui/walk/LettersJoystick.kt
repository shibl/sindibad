package org.sindibad.android.ui.walk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.sindibad.android.ui.HapticCue
import org.sindibad.android.ui.LocalGameHaptics

@Composable
internal fun LettersJoystick(label: String, onMotion: (Offset) -> Unit) {
    var thumb by remember { mutableStateOf(Offset.Zero) }
    val move by rememberUpdatedState(onMotion)
    val haptics by rememberUpdatedState(LocalGameHaptics.current)
    Canvas(Modifier.size(112.dp).semantics { contentDescription = label }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val origin = Offset(size.width * .5f, size.height * .5f)
            val reach = size.width * .30f
            var started = false

            fun update(point: Offset) {
                val vector = (point - origin) / reach
                val length = vector.getDistance()
                thumb = vector / maxOf(1f, length)
                val strength = ((length.coerceAtMost(1f) - .12f) / .88f).coerceAtLeast(0f)
                if (strength > 0f && !started) {
                    started = true
                    haptics.play(HapticCue.Move)
                }
                move(if (strength > 0f) vector * (strength / length) else Offset.Zero)
            }

            down.consume()
            try {
                update(down.position)
                while (true) {
                    val pointer = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!pointer.pressed || pointer.isConsumed) break
                    update(pointer.position)
                    pointer.consume()
                }
            } finally {
                thumb = Offset.Zero
                move(Offset.Zero)
            }
        }
    }) {
        val radius = size.minDimension / 2f - 2.dp.toPx()
        val grip = center + thumb * (size.width * .30f)
        drawCircle(Color(0xBA152F46), radius)
        drawCircle(Color(0xEDA2DDF2), radius, style = Stroke(2.dp.toPx()))
        for (direction in listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, -1f), Offset(0f, 1f))) {
            drawCircle(Color(0xFF9CC9D9), 2.dp.toPx(), center + direction * (.84f * radius))
        }
        drawCircle(Color(0xA6001520), 20.dp.toPx(), grip + Offset(0f, 2.dp.toPx()))
        drawCircle(Color(0xFFE9F9FF), 19.dp.toPx(), grip)
        drawCircle(Color(0xFF255C70), 19.dp.toPx(), grip, style = Stroke(2.dp.toPx()))
    }
}
