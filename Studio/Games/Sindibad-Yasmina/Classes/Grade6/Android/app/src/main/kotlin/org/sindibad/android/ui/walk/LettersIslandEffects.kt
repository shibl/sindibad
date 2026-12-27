package org.sindibad.android.ui.walk

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.sindibad.android.ui.ArabicFont
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.Ink

/** Water arcs, falling droplets and ripples on the original fountain basin. */
internal fun DrawScope.fountainWater(anchor: Offset, height: Float, time: Double, calm: Boolean) {
    val unit = height / 130f
    val clock = time * if (calm) .45 else 1.0
    withTransform({
        translate(anchor.x, anchor.y)
        scale(unit, unit, Offset.Zero)
        translate(-80f, -118f)
    }) {
        repeat(3) { i ->
            val age = ((clock * .8 + i / 3.0) % 1).toFloat()
            for (side in listOf(-1, 1)) {
                val center = Offset(80f + side * 30, 88f)
                val radius = 3f + age * 19f
                drawOval(Color.White.copy(alpha = (1 - age) * .48f),
                    center - Offset(radius, radius * .30f), Size(2 * radius, radius * .60f),
                    style = Stroke(1.5f))
            }
        }
        for (side in listOf(-1, 1)) {
            val bend = (3 * sin(clock * 4 + side)).toFloat()
            val jet = Path().apply {
                moveTo(80f, 43f)
                quadraticTo(80f + side * (33 + bend), 5f, 80f + side * 42, 83f)
            }
            drawPath(jet, Color(0xFF2F90B7), style = Stroke(5f, cap = StrokeCap.Round))
            drawPath(jet, Color(0xFFDCF7FF), style = Stroke(3f, cap = StrokeCap.Round))
            repeat(9) { i ->
                val t = ((clock * .85 + i / 9.0 + if (side == 1) .07 else 0.0) % 1).toFloat()
                val x = 80 + side * (2 * (1 - t) * t * (33 + bend) + t * t * 42)
                val y = (1 - t) * (1 - t) * 43 + 2 * (1 - t) * t * 5 + t * t * 83
                drawCircle(Color.White.copy(alpha = .65f), 1.8f + t, Offset(x, y))
            }
        }
        drawCircle(Color(0xFFE0F9FF), 4.5f + 1.2f * sin(clock * 7).toFloat(), Offset(80f, 40f))
    }
}

/** Light up the letter slots, then raise the golden pennant above the monument. */
internal fun DrawScope.monumentReward(anchor: Offset, height: Float, tokens: List<String>, progress: Float,
    time: Double, measurer: TextMeasurer, calm: Boolean) {
    if (progress <= 0f) return
    val unit = height / 200f
    for ((i, token) in tokens.withIndex()) {
        val reveal = ((progress - i * .05f) / .05f).coerceIn(0f, 1f)
        if (reveal == 0f) continue
        val center = anchor + Offset((1.5f - i % 4) * 23f, -122f + (i / 4) * 28f) * unit
        drawCircle(Gold.copy(alpha = reveal * .23f), 11f * unit, center)
        drawCircle(Gold.copy(alpha = reveal), 10.5f * unit, center)
        val layout = measurer.measure(token, TextStyle(fontFamily = ArabicFont, fontWeight = FontWeight.Bold,
            fontSize = (15f * unit).toSp()))
        drawText(layout, color = Ink.copy(alpha = reveal), topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
    }
    val raise = ((progress - .42f) / .58f).coerceIn(0f, 1f)
    if (raise == 0f) return
    val base = anchor - Offset(0f, 181f * unit)
    val upper = base - Offset(0f, 65f * unit)
    drawLine(Ink, base, upper, 4.5f * unit, StrokeCap.Round)
    drawLine(Color(0xFFB98025), base, upper, 2.5f * unit, StrokeCap.Round)
    drawCircle(Gold, 4.5f * unit, upper)
    val flagTop = base - Offset(0f, (12f + 53f * raise) * unit)
    val flutter = if (calm) 1.5f else 4f
    val wave = (sin(time * 5) * flutter).toFloat() * unit
    val tip = flagTop + Offset(51f * unit, (11f * unit) + wave)
    val shape = Path().apply {
        moveTo(flagTop.x, flagTop.y)
        quadraticTo(flagTop.x + 24 * unit, flagTop.y + wave, tip.x, tip.y)
        quadraticTo(flagTop.x + 24 * unit, flagTop.y + 23 * unit + wave, flagTop.x, flagTop.y + 24 * unit)
        close()
    }
    drawPath(shape, Gold)
    drawPath(shape, Ink, style = Stroke(2f * unit))
    drawCircle(Color(0xFFFFF0AE), 4f * unit, flagTop + Offset(14 * unit, 12 * unit + wave * .4f))
    if (progress < 1f) {
        repeat(8) { i ->
            val angle = i * PI / 4 + time
            val radius = (13 + 30 * progress) * unit
            val center = flagTop + Offset(cos(angle).toFloat() * radius, sin(angle).toFloat() * radius)
            drawCircle(Gold.copy(alpha = (1 - progress) * .9f), 3f * unit, center)
        }
    }
}

/** Fly a golden token from the resident or monument into the counter. */
internal fun DrawScope.goldenTokenFlight(glyph: String, origin: Offset, destination: Offset, progress: Float,
    measurer: TextMeasurer, calm: Boolean) {
    if (progress !in 0f..0.999f) return
    val t = progress * progress * (3 - 2 * progress)
    val start = if (origin.x in 0f..size.width && origin.y in 0f..size.height) origin else Offset(size.width / 2, size.height / 2)
    val end = if (destination.x in 0f..size.width && destination.y in 0f..size.height) destination else Offset(size.width / 2, size.height * .23f)
    val arc = if (calm) 0f else -sin(PI * t).toFloat() * 70f * density
    val center = start + (end - start) * t + Offset(0f, arc)
    val radius = (17f + 12f * sin(PI * t).toFloat()) * density
    drawCircle(Gold.copy(alpha = .22f), radius * 1.65f, center)
    drawCircle(Ink, radius + 2f * density, center)
    drawCircle(Gold, radius, center)
    drawCircle(Color(0xFFFFF0B0), radius * .82f, center, style = Stroke(2f * density))
    val layout = measurer.measure(glyph, TextStyle(fontFamily = ArabicFont, fontWeight = FontWeight.Bold,
        fontSize = (radius * 1.04f).toSp()))
    drawText(layout, color = Ink, topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f))
    repeat(6) { i ->
        val angle = i * PI / 3 + progress * 4
        val spark = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius * 1.5f
        drawCircle(Color(0xFFFFF4BE).copy(alpha = 1 - t), 2.5f * density, spark)
    }
}
