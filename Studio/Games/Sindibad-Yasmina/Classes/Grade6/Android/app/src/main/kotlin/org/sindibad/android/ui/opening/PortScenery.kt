package org.sindibad.android.ui.opening

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import org.sindibad.android.ui.SharedArt

internal enum class PortTime(val asset: String, val sky: List<Color>, val sea: List<Color>) {
    Day("day", listOf(Color(0xFF6CC4EC), Color(0xFFB9E3F0), Color(0xFFFFE2B4), Color(0xFFFFC79A)),
        listOf(Color(0xFF45B8D4), Color(0xFF1F86B0), Color(0xFF0F4F7A))),
    Sunset("sunset", listOf(Color(0xFF5A66B8), Color(0xFFC883A8), Color(0xFFFFAB7A), Color(0xFFFF8C5A)),
        listOf(Color(0xFFD58A7A), Color(0xFF5A6FA6), Color(0xFF2A3A6E))),
    Night("night", listOf(Color(0xFF081634), Color(0xFF16275C), Color(0xFF2E3470), Color(0xFF4A3F78)),
        listOf(Color(0xFF1D3D74), Color(0xFF122C5A), Color(0xFF081A3A)));

    companion object {
        fun forHour(hour: Int): PortTime = when (hour) { in 6..15 -> Day; in 16..18 -> Sunset; else -> Night }
    }
}

/** CSS coordinates from the browser backdrop. Kept in dp until drawn. */
internal data class PortGeometry(val w: Float, val h: Float) {
    val vmin = minOf(w, h)
    val horizon = h * .48f
    val skyline = minOf(w * .19f, h * .20f)
    val shore = h * .17f
    /** The dry sand in the picture of the shore, below its waves. */
    val sand = shore * .73f
    val boatWidth = minOf(.86f * w, .46f * h, 540f)
}

private data class SkyDot(val x: Float, val y: Float, val size: Float)
private val skyDots = run {
    var seed = 11L
    fun next(): Float { seed = seed * 16807 % 2147483647; return seed / 2147483647f }
    List(70) { SkyDot(next(), next(), 1f + next() * 2.2f).also { next() } }
}

@Composable
private fun phase(duration: Int, elapsed: Int, animate: Boolean): State<Float> {
    if (!animate) return remember(duration, elapsed) { mutableFloatStateOf((elapsed % duration) / duration.toFloat()) }
    val transition = rememberInfiniteTransition(label = "port")
    return transition.animateFloat(0f, 1f, infiniteRepeatable(tween(duration, easing = LinearEasing),
        initialStartOffset = StartOffset(elapsed, StartOffsetType.FastForward)), label = "phase")
}

/** Original SVG exports, cached gradients and native composited motion. No HTML or browser runtime. */
@Composable
internal fun PortScenery(calm: Boolean, modifier: Modifier = Modifier, time: PortTime = remember { PortTime.forHour(LocalTime.now().hour) },
    /** 0: the beach is in view. 1: it has slid out below, and the scene is out at sea. */
    beachGone: () -> Float = { 0f },
    /** How much nearer than usual the beach is: at 2 its sand reaches twice as high. */
    beachNear: () -> Float = { 1f }) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(modifier.clipToBounds()) {
        val geo = PortGeometry(maxWidth.value, maxHeight.value)
        val skyH = geo.horizon.dp
        val slide = with(LocalDensity.current) { (geo.shore + geo.vmin * .31f).dp.toPx() }
        val rise = with(LocalDensity.current) { geo.sand.dp.toPx() }
        val palms = { beachGone() * slide - (beachNear() - 1f) * rise }
        Canvas(Modifier.fillMaxSize().drawWithCache {
            val horizon = size.height * .48f
            val sky = Brush.verticalGradient(0f to time.sky[0], .45f to time.sky[1], .82f to time.sky[2], 1f to time.sky[3], endY = horizon)
            val sea = Brush.verticalGradient(0f to time.sea[0], .40f to time.sea[1], 1f to time.sea[2], startY = horizon, endY = size.height)
            val haze = Brush.verticalGradient(listOf(Color(0xB3FFE2B4), Color.Transparent), startY = horizon, endY = horizon + 18.dp.toPx())
            val stars = skyDots.map { (x, y, width) -> Offset(x * size.width, y * horizon) to (width.dp.toPx() / 2) }
            val sunSize = minOf(size.minDimension * (if (time == PortTime.Night) .15f else .22f), 150.dp.toPx())
            val top = horizon - size.minDimension * when (time) { PortTime.Day -> .26f; PortTime.Sunset -> .16f; PortTime.Night -> .34f }
            val sun = Offset(if (rtl) size.width * .88f - sunSize / 2 else size.width * .12f + sunSize / 2, top + sunSize / 2)
            val light = when (time) {
                PortTime.Day -> listOf(Color(0xFFFFFBE6), Color(0xFFFFE27A), Color(0xFFFFB648))
                PortTime.Sunset -> listOf(Color(0xFFFFF4D0), Color(0xFFFFB35A), Color(0xFFFF6A3A))
                PortTime.Night -> listOf(Color(0xFFFFFEF5), Color(0xFFF1ECD2), Color(0xFFD9D2B0))
            }
            val glow = Brush.radialGradient(listOf(light[1].copy(alpha = .5f), Color.Transparent), sun, sunSize * 1.45f)
            val disk = Brush.radialGradient(light, sun + Offset(-sunSize * .10f, -sunSize * .12f), sunSize * .64f)
            val reflectionX = if (rtl) size.width * .88f - size.minDimension * .19f else size.width * .12f + size.minDimension * .05f
            val reflectionWidth = size.minDimension * .14f
            val stripes = (0 until ((size.height - horizon) * .7f / 12.dp.toPx()).toInt()).map { i ->
                val y = horizon + i * 12.dp.toPx()
                val opacity = .8f * (1f - (y - horizon) / ((size.height - horizon) * .7f)).coerceIn(0f, 1f)
                y to opacity
            }
            onDrawBehind {
                drawRect(sky, size = Size(size.width, horizon))
                if (time == PortTime.Night) stars.forEachIndexed { index, (at, radius) ->
                    drawCircle(Color.White.copy(alpha = .46f + index % 5 * .10f), radius, at)
                }
                drawCircle(glow, sunSize * 1.45f, sun)
                drawCircle(disk, sunSize / 2, sun)
                drawRect(sea, topLeft = Offset(0f, horizon), size = Size(size.width, size.height - horizon))
                drawRect(haze, topLeft = Offset(0f, horizon), size = Size(size.width, 18.dp.toPx()))
                stripes.forEach { (y, opacity) ->
                    drawRect((if (time == PortTime.Night) Color(0xFFE6F0FF) else Color(0xFFFFF4C8)).copy(alpha = opacity),
                        Offset(reflectionX, y), Size(reflectionWidth, 3.dp.toPx()))
                }
            }
        }) {}
        SharedArt("opening/skyline-${time.asset}", null,
            Modifier.offset(y = (geo.horizon - geo.skyline + 1).dp).fillMaxWidth().height(geo.skyline.dp)
                .graphicsLayer { alpha = .92f }, ContentScale.Crop)
        PortWave(Modifier.offset(y = skyH + (geo.h - geo.horizon).dp * .08f).fillMaxWidth().height(10.dp), 90, 2, .45f, calm, 40_000)
        PortWave(Modifier.offset(y = skyH + (geo.h - geo.horizon).dp * .26f).fillMaxWidth().height(16.dp), 140, 3, .50f, calm, 26_000)
        PortWave(Modifier.offset(y = skyH + (geo.h - geo.horizon).dp * .48f).fillMaxWidth().height(24.dp), 200, 4, .55f, calm, 16_000)
        for ((index, width) in listOf(.30f, .20f, .24f).withIndex()) {
            val travel = phase(listOf(90_000, 120_000, 105_000)[index], listOf(20_000, 70_000, 45_000)[index], !calm)
            val widthPx = geo.w
            SharedArt("scenery/cloud", null, Modifier
                .offset(y = skyH * listOf(.06f, .22f, .14f)[index])
                .size((geo.vmin * width).dp, (geo.vmin * width * .46f).dp)
                .graphicsLayer {
                    translationX = ((-0.3f + 1.4f * travel.value) * widthPx).dp.toPx()
                    alpha = if (time == PortTime.Night) .35f else .95f
                })
        }
        if (time != PortTime.Night && !calm) repeat(3) { index ->
            val travel = phase(16_000, listOf(0, 9000, 4000)[index], true)
            SharedArt("scenery/gull", null, Modifier.offset(y = skyH * (.34f + .04f * index)).size(22.dp, 12.dp)
                .graphicsLayer { translationX = ((-40f + (geo.w * 1.1f + 40f) * travel.value)).dp.toPx() })
        }
        SharedArt("scenery/shore", null, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(geo.shore.dp).graphicsLayer {
            translationY = beachGone() * slide * beachNear()
            transformOrigin = TransformOrigin(.5f, 1f)
            scaleX = beachNear()
            scaleY = scaleX
        },
            ContentScale.FillBounds)
        SharedArt("scenery/palm", null, Modifier.align(Alignment.BottomStart).offset(x = (-geo.vmin * .05f).dp, y = (-geo.h * .05f).dp)
            .width(minOf(170f, geo.vmin * .24f).dp).height((geo.vmin * .31f).dp).graphicsLayer { translationY = palms() })
        SharedArt("scenery/palm", null, Modifier.align(Alignment.BottomEnd).offset(x = (geo.vmin * .03f).dp, y = (-geo.h * .03f).dp)
            .width((geo.vmin * .19f).dp).height((geo.vmin * .25f).dp).graphicsLayer { translationY = palms() })
        Canvas(Modifier.fillMaxSize().drawWithCache {
            val vignette = Brush.radialGradient(0f to Color.Transparent, .53f to Color.Transparent,
                1f to if (time == PortTime.Night) Color(0x8000051E) else Color(0x47280F00),
                center = Offset(size.width / 2, size.height * .45f), radius = size.height * .59f)
            onDrawBehind { drawRect(vignette) }
        }) {}
    }
}

@Composable
private fun PortWave(modifier: Modifier, period: Int, stroke: Int, opacity: Float, calm: Boolean, duration: Int) {
    val travel = phase(duration, 0, !calm)
    Canvas(modifier.drawWithCache {
        val cell = period.dp.toPx()
        val line = Path()
        val baseline = size.height - stroke.dp.toPx()
        fun crest(x: Float, w: Float, rise: Float) {
            line.moveTo(x, baseline)
            line.quadraticTo(x + w / 2, baseline - rise, x + w, baseline)
        }
        crest(0f, cell * .25f, size.height * .72f)
        if (period > 90) crest(cell * .55f, cell * .18f, size.height * .48f)
        val count = (size.width / cell).toInt() + 2
        val pen = Stroke(stroke.dp.toPx(), cap = StrokeCap.Round)
        onDrawBehind {
            val shift = travel.value * cell
            repeat(count) { i -> translate(i * cell - shift, 0f) { drawPath(line, Color.White, alpha = opacity, style = pen) } }
        }
    }) {}
}
