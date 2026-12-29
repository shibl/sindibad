package org.sindibad.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import org.sindibad.android.AppUiState
import org.sindibad.android.Screen

@Composable
internal fun CloudTransition(state: AppUiState, calm: Boolean, content: @Composable (AppUiState) -> Unit) {
    var presented by remember { mutableStateOf(state) }
    val latest by rememberUpdatedState(state)
    var covering by remember { mutableFloatStateOf(0f) }
    var menu by remember { mutableFloatStateOf(1f) }
    // The first scene after loading is simply there. The clouds are only for going from one scene to another.
    var first by remember { mutableStateOf(true) }
    val visible = if (state.screen == presented.screen || state.loading || first) state else presented
    SideEffect { if (state.screen == presented.screen || state.loading) presented = state }

    LaunchedEffect(state.screen, state.loading) {
        if (state.loading) {
            presented = latest
            covering = 0f
            menu = 1f
            first = true
            return@LaunchedEffect
        }
        if (first) {
            presented = latest
            first = false
            return@LaunchedEffect
        }
        if (latest.screen != presented.screen) {
            val startCover = covering
            val startMenu = menu
            gameMotion(if (calm) 370 else 490) { elapsed ->
                menu = startMenu * (1f - smoothMotion(elapsed / .62f))
                covering = startCover + (1f - startCover) * smoothMotion((elapsed - .14f) / .86f)
            }
            presented = latest
            // Let the new scene mount before lifting the curtain.
            gameMotion(95) { covering = 1f }
        }
        val startCover = covering
        val startMenu = menu
        gameMotion(if (calm) 430 else 560) { elapsed ->
            covering = startCover * (1f - smoothMotion(elapsed / .78f))
            menu = startMenu + (1f - startMenu) * smoothMotion((elapsed - .05f) / .95f)
        }
    }
    Box(Modifier.fillMaxSize()) {
        val world = visible.screen == Screen.Sea || visible.screen == Screen.Isle || visible.screen == Screen.LettersWalk
        val scene = if (world) Modifier else Modifier.graphicsLayer {
            val base = if (calm) .89f else .73f
            scaleX = base + (1f - base) * menu
            scaleY = scaleX
            alpha = .48f + .52f * menu
        }
        Box(Modifier.fillMaxSize().then(scene)) {
            key(visible.screen) { content(visible) }
        }
        if (!first && state.screen != presented.screen || covering > .001f) {
            BackHandler { }
            Canvas(Modifier.fillMaxSize().zIndex(30f).pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }) { clouds(covering) }
        }
    }
}

private data class CloudLobe(val x: Float, val y: Float, val radius: Float)

private fun DrawScope.clouds(fraction: Float) {
    val width = size.width
    val height = size.height
    val unit = minOf(width, height)
    if (unit <= 0f || fraction <= 0f) return

    val count = (height / (.205f * unit)).toInt() + 3
    val banks = List(2) { side ->
        val direction = if (side == 0) 1f else -1f
        List(count) { i ->
            val stagger = ((i * 7 + side * 3) % 6) * .022f
            val progress = ((fraction - stagger) / (1f - stagger)).coerceIn(0f, 1f)
            val front = -.31f * unit + (width * .57f + .33f * unit) * progress
            val irregular = ((i * 13 + side * 5) % 7 - 3) * .036f * unit
            CloudLobe(
                if (side == 0) front + irregular else width - front - irregular,
                (i - .35f + side * .51f) * .205f * unit,
                (.135f + (i * 11 % 5) * .016f) * unit,
            )
        }.map { lobe -> lobe.copy(x = lobe.x + direction * .025f * unit) }
    }

    fun drawBank(lobes: List<CloudLobe>, side: Int, color: Color, shadow: Boolean) {
        val direction = if (side == 0) 1f else -1f
        val dx = if (shadow) direction * .034f * unit else 0f
        val dy = if (shadow) .035f * unit else 0f
        val outsideX = if (side == 0) -unit else width + unit
        val shape = Path().apply {
            moveTo(outsideX, -unit)
            lineTo(lobes.first().x + dx, -unit)
            for (i in 0 until lobes.lastIndex) {
                val lobe = lobes[i]
                val next = lobes[i + 1]
                quadraticTo(lobe.x + dx, lobe.y + dy,
                    (lobe.x + next.x) / 2f + dx, (lobe.y + next.y) / 2f + dy)
            }
            lineTo(lobes.last().x + dx, height + unit)
            lineTo(outsideX, height + unit)
            close()
        }
        drawPath(shape, color)
        for (lobe in lobes) drawCircle(color, lobe.radius, Offset(lobe.x + dx, lobe.y + dy))
    }

    // Lay down both shadows before either cloud body, so no edge crosses the middle at full cover.
    for ((side, bank) in banks.withIndex()) drawBank(bank, side, Color(0xFFBFDDEC), shadow = true)
    for ((side, bank) in banks.withIndex()) drawBank(bank, side, Color(0xFFEDF8FF), shadow = false)
    for ((side, bank) in banks.withIndex()) {
        val direction = if (side == 0) 1f else -1f
        for ((i, lobe) in bank.withIndex()) if (i % 2 == 0) {
            drawCircle(Color(0xA0FFFFFF), lobe.radius * .64f,
                Offset(lobe.x - direction * lobe.radius * .32f, lobe.y - lobe.radius * .26f))
        }
    }
}
