package org.sindibad.android.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import org.sindibad.android.Screen

internal val Screen.stageZoom: Boolean
    get() = this in setOf(Screen.Lesson, Screen.Quest, Screen.Arabic, Screen.Math, Screen.Music,
        Screen.Farm, Screen.Science, Screen.Art, Screen.Atlas, Screen.English, Screen.Treasure,
        Screen.Review, Screen.WordBook, Screen.ArtGallery, Screen.Easel)

private const val MAX_ZOOM = 2.25f

/** Pinch to magnify a stage, two fingers to pan, and keep ordinary lesson taps and scrolling. */
@Composable
internal fun StageViewport(screen: Screen, modifier: Modifier, content: @Composable () -> Unit) {
    if (!screen.stageZoom) {
        Box(modifier) { content() }
        return
    }
    var zoom by rememberSaveable(screen) { mutableFloatStateOf(1f) }
    var panX by rememberSaveable(screen) { mutableFloatStateOf(0f) }
    var panY by rememberSaveable(screen) { mutableFloatStateOf(0f) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    fun transform(requested: Float, anchor: Offset, drag: Offset = Offset.Zero) {
        val next = requested.coerceIn(1f, MAX_ZOOM)
        val factor = next / zoom
        val center = Offset(bounds.width / 2f, bounds.height / 2f)
        val point = if (anchor.isSpecified) anchor - center else Offset.Zero
        val offset = Offset(panX, panY) * factor + point * (1 - factor) + drag
        val maxX = center.x * (next - 1)
        val maxY = center.y * (next - 1)
        panX = offset.x.coerceIn(-maxX, maxX)
        panY = offset.y.coerceIn(-maxY, maxY)
        zoom = next
    }
    Box(modifier.clipToBounds().onSizeChanged {
            bounds = it
            transform(zoom, Offset.Unspecified)
        }.pointerInput(screen) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var transforming = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) {
                        transforming = true
                        transform(zoom * event.calculateZoom(), event.calculateCentroid(useCurrent = false), event.calculatePan())
                    }
                    if (transforming) event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = panX
                translationY = panY
            }) { CompositionLocalProvider(LocalPictureZoom provides MAX_ZOOM, content) }
        }
}
