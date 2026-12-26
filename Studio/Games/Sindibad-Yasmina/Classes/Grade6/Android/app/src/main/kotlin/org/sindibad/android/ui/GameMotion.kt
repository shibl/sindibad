package org.sindibad.android.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer

/** The game clock also drives transitions on devices with system animator duration set to zero. */
internal suspend fun gameMotion(durationMs: Int, frame: (Float) -> Unit) {
    val start = withFrameNanos { it }
    val duration = durationMs * 1_000_000L
    var progress = 0f
    frame(progress)
    while (progress < 1f) {
        progress = withFrameNanos { ((it - start).toDouble() / duration).toFloat().coerceIn(0f, 1f) }
        frame(progress)
    }
}

internal fun smoothMotion(progress: Float): Float = FastOutSlowInEasing.transform(progress.coerceIn(0f, 1f))

internal fun Modifier.gameScale(origin: TransformOrigin, minimum: Float, progress: () -> Float): Modifier =
    graphicsLayer {
        val amount = progress().coerceIn(0f, 1f)
        transformOrigin = origin
        scaleX = minimum + (1f - minimum) * amount
        scaleY = scaleX
        alpha = amount
    }

/** For game furniture that appears with a screen or joins an existing layout. */
@Composable
internal fun Modifier.gameEntrance(origin: TransformOrigin = TransformOrigin.Center): Modifier {
    val calm = LocalCalmMotion.current
    var progress by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { gameMotion(if (calm) 200 else 320) { progress = smoothMotion(it) } }
    val ready by remember { derivedStateOf { progress >= 1f } }
    return if (ready) this else gameScale(origin, if (calm) .91f else .74f) { progress }
}
