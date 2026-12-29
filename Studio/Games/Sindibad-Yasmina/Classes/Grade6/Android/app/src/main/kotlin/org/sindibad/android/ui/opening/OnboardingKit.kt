package org.sindibad.android.ui.opening

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.LocalCalmMotion
import org.sindibad.android.ui.gameMotion
import org.sindibad.android.ui.smoothMotion

// Layout and motion shared by the scenes of the playable opening (Onboarding.kt).

/**
 * The opening is drawn on a 390 × 844 sheet, like the web's phone layout. Heights follow the screen, widths and picture
 * sizes keep their shape, and the horizon stays where [PortScenery] draws it.
 */
internal class Sheet(val width: Float, val height: Float, val top: Float, val bottom: Float) {
    val unit = minOf(width / 390f, height / 844f)
    /** Below the buttons at the top and Hudhud's words. */
    val clear = top + 160f
    fun x(at: Float) = width / 2 + (at - 195f) * unit
    fun y(at: Float) = height * at / 844f
}

private val Settle = CubicBezierEasing(.3f, .9f, .3f, 1f)

/** Seconds since the opening began, for everything that keeps moving. Stands still in calm mode. */
@Composable
internal fun rememberSceneClock(): FloatState {
    val calm = LocalCalmMotion.current
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(calm) {
        if (calm) clock.floatValue = 0f else {
            val start = withFrameNanos { it }
            while (true) withFrameNanos { clock.floatValue = (it - start) / 1e9f }
        }
    }
    return clock
}

/** Follows [target] smoothly. */
@Composable
internal fun glide(target: Float, durationMs: Int = 1100, from: Float = target): FloatState {
    val calm = LocalCalmMotion.current
    val value = remember { mutableFloatStateOf(from) }
    LaunchedEffect(target) {
        val start = value.floatValue
        if (start != target) gameMotion(if (calm) 220 else durationMs) {
            value.floatValue = start + (target - start) * Settle.transform(it)
        }
    }
    return value
}

/** Where a part of the scene stands on the sheet: its top left corner, size and opacity. */
internal data class Pose(val x: Float, val y: Float, val scale: Float, val alpha: Float = 1f)

@Composable
internal fun glide(target: Pose, durationMs: Int = 1200): State<Pose> {
    val calm = LocalCalmMotion.current
    val value = remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val a = value.value
        if (a != target) gameMotion(if (calm) 220 else durationMs) {
            val t = Settle.transform(it)
            fun mix(from: Float, to: Float) = from + (to - from) * t
            value.value = Pose(mix(a.x, target.x), mix(a.y, target.y), mix(a.scale, target.scale), mix(a.alpha, target.alpha))
        }
    }
    return value
}

/** One moment of a hand-made movement, in sheet units. */
internal class Key(val at: Float, val x: Float, val y: Float, val scale: Float = 1f, val turn: Float = 0f)

internal fun List<Key>.at(time: Float): Key {
    val next = indexOfFirst { it.at >= time }
    if (next == -1) return last()
    if (next == 0) return first()
    val a = this[next - 1]
    val b = this[next]
    val t = smoothMotion((time - a.at) / (b.at - a.at))
    return Key(time, a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.scale + (b.scale - a.scale) * t, a.turn + (b.turn - a.turn) * t)
}

/** Shows a whole scene, and keeps it until it has faded out. */
@Composable
internal fun Scene(shown: Boolean, durationMs: Int = 420, content: @Composable () -> Unit) {
    val alpha = glide(if (shown) 1f else 0f, durationMs, from = 0f)
    val present by remember { derivedStateOf { alpha.floatValue > 0f } }
    if (!shown && !present) return
    // While it leaves, its buttons are no longer for pressing.
    val leaving = if (shown) Modifier else Modifier.pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
    }
    Box(Modifier.fillMaxSize().then(leaving).graphicsLayer { this.alpha = alpha.floatValue }) { content() }
}

private val starShape = Path().apply {
    moveTo(24f, 3f)
    listOf(30.3f to 16.2f, 45f to 18.1f, 34.2f to 28.2f, 36.9f to 42.7f, 24f to 35.6f, 11.1f to 42.7f, 13.8f to 28.2f, 3f to 18.1f, 17.7f to 16.2f)
        .forEach { (x, y) -> lineTo(x, y) }
    close()
}

/** The gold star of the lessons, filling a box [size] pixels wide. */
internal fun DrawScope.goldStar(center: Offset, size: Float, turn: Float = 0f, alpha: Float = 1f) {
    val scale = size / 48f
    drawContext.canvas.save()
    drawContext.transform.translate(center.x, center.y)
    rotate(turn, Offset.Zero) {
        drawContext.transform.scale(scale, scale, Offset.Zero)
        drawContext.transform.translate(-24f, -24f)
        drawPath(starShape, Color(0xFFFFD23F), alpha)
        drawPath(starShape, Ink, alpha, Stroke(3.5f, join = StrokeJoin.Round))
    }
    drawContext.canvas.restore()
}


private class Bit(val angle: Float, val reach: Float, val size: Float)
private class Burst(val at: Offset, val bits: List<Bit>, val drops: Boolean) { var progress by mutableFloatStateOf(0f) }

/** Little stars, or drops of water, that jump out of a place on the sheet. None in calm mode. */
internal class Sparks(private val scope: CoroutineScope) {
    private val bursts = mutableStateListOf<Burst>()
    var calm = false

    fun burst(x: Float, y: Float, count: Int = 14, drops: Boolean = false) {
        if (calm) return
        val burst = Burst(Offset(x, y), List(count) {
            Bit(if (drops) -PI.toFloat() * Random.nextFloat() else 2 * PI.toFloat() * Random.nextFloat(),
                40f + Random.nextFloat() * if (drops) 50f else 110f, if (drops) 6f + Random.nextFloat() * 8f else 12f + Random.nextFloat() * 16f)
        }, drops)
        scope.launch {
            bursts += burst
            try { gameMotion(1150) { burst.progress = it } } finally { bursts -= burst }
        }
    }

    @Composable
    fun Draw() = Canvas(Modifier.fillMaxSize()) {
        for (burst in bursts) {
            val t = burst.progress
            val out = 1f - (1f - t) * (1f - t)
            for (bit in burst.bits) {
                val at = burst.at + Offset(cos(bit.angle) * bit.reach * out, sin(bit.angle) * bit.reach * out + 70f * t * t)
                val fade = ((1f - t) / .4f).coerceIn(0f, 1f)
                val center = Offset(at.x.dp.toPx(), at.y.dp.toPx())
                if (burst.drops) drawCircle(Color.White, bit.size.dp.toPx() / 2 * fade, center, fade)
                else goldStar(center, bit.size.dp.toPx() * (.4f + .6f * fade), bit.reach * 2 * out, fade)
            }
        }
    }
}
