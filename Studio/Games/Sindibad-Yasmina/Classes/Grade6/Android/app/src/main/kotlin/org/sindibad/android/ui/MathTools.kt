package org.sindibad.android.ui

import android.graphics.Typeface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.res.ResourcesCompat
import org.sindibad.android.R
import org.sindibad.android.ui.science.Pen
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// The three maths instruments, drawn natively from the web engines' shapes (numberline, helm, fill). Each comes as
// a composable that glides to its value, and as a Pen drawing that any other picture can place.

private val Water = Color(0xFFBFE9F5)
private val Pour = Color(0xFF4FB3E8)
private val Course = Color(0xFFD0507E)
private val Wood = Color(0xFFA0602E)
private val Beam = Color(0xFF8A5A30)
private val Cloth = Color(0xFFFFF7E6)
private val Brass = Color(0xFFF2C14E)
private val Digits = Color(0xFF6B4A32)

/** A number line from [min] to [max] in [ticks] equal parts, its ends (and a whole middle) numbered. */
@Composable
fun NumberLine(min: Int, max: Int, ticks: Int, modifier: Modifier = Modifier) {
    val font = rememberDigitFont()
    Canvas(modifier.fillMaxWidth().aspectRatio(NumberLineArt.WIDTH / NumberLineArt.HEIGHT)) {
        Pen(this, font, NumberLineArt.WIDTH).numberLine(min, max, ticks)
    }
}

/** A half-circle protractor of sea with a ship steering to [degrees], 0 (right) to 180 (left). */
@Composable
fun AngleHelm(degrees: Float, modifier: Modifier = Modifier) {
    val font = rememberDigitFont()
    val shown by glide(degrees)
    Canvas(modifier.fillMaxWidth().aspectRatio(HelmArt.WIDTH / HelmArt.HEIGHT)) {
        Pen(this, font, HelmArt.WIDTH).helm(shown)
    }
}

/** A water tank beside its mill wheel, marked in [parts] equal parts and filled to [level] of them. */
@Composable
fun FractionTank(parts: Int, level: Float, modifier: Modifier = Modifier) {
    val shown by glide(level)
    Canvas(modifier.fillMaxWidth().aspectRatio(TankArt.WIDTH / TankArt.HEIGHT)) {
        Pen(this, null, TankArt.WIDTH).tank(parts, shown)
    }
}

/** Where things sit on each drawing, for touch input and overlays. All in drawing units. */
object NumberLineArt {
    const val WIDTH = 1000f; const val HEIGHT = 260f
    const val START = 60f; const val LENGTH = 880f
    /** The nearest tick to a touch at [fraction] of the width. */
    fun tick(fraction: Float, ticks: Int) = ((fraction * WIDTH - START) / LENGTH * ticks).roundToInt()
    /** The numbered values: both ends, and the middle when it is a whole number between them. */
    fun labels(min: Int, max: Int): List<Int> =
        if (max - min >= 2 && (min + max) % 2 == 0) listOf(min, (min + max) / 2, max) else listOf(min, max)
}
object HelmArt { const val WIDTH = 400f; const val HEIGHT = 250f; const val X = 200f; const val Y = 206f }
object TankArt {
    const val WIDTH = 380f; const val HEIGHT = 280f
    const val MARGIN = 8f
    const val LEFT = 34f; const val TOP = 18f; const val W = 112f; const val H = 226f
}

private const val RIPPLE = "M58 180 q14 -8 28 0 t28 0 M260 116 q14 -8 28 0 t28 0 M80 96 q14 -8 28 0 t28 0"
private val LINE_RIPPLE = "M20 100 q20 -10 40 0" + " t40 0".repeat(22)

fun Pen.numberLine(min: Int, max: Int, ticks: Int) = move(0, 40) {
    rect(0, 76, 1000, 88, Water, Ink, 3, r = 44)
    path(LINE_RIPPLE, stroke = Color.White, sw = 3, alpha = .7f)
    line(60, 120, 940, 120, Ink, 6)
    for (i in 0..ticks) {
        val x = NumberLineArt.START + NumberLineArt.LENGTH * i / ticks
        line(x, 104, x, 136, Ink, 4)
    }
    for (value in NumberLineArt.labels(min, max)) {
        val x = NumberLineArt.START + NumberLineArt.LENGTH * (value - min) / (max - min)
        circle(x, 186, 30, Color.White, Ink, 4)
        text(if (value < 0) "−${-value}" else "$value", x, 200, 44, Ink)
    }
}

fun Pen.helm(degrees: Float) {
    val cx = HelmArt.X; val cy = HelmArt.Y
    fun x(angle: Double, radius: Float) = cx + (cos(angle) * radius).toFloat()
    fun y(angle: Double, radius: Float) = cy - (sin(angle) * radius).toFloat()
    path("M28 206 A172 172 0 0 1 372 206Z", Water, Ink, 4)
    path(RIPPLE, stroke = Color.White, sw = 3, alpha = .7f)
    for (mark in 0..180 step 10) {
        val angle = Math.toRadians(mark.toDouble())
        val numbered = mark % 30 == 0
        val inner = if (numbered) 150f else 160f
        line(x(angle, 172f), y(angle, 172f), x(angle, inner), y(angle, inner), Ink, 3)
        if (numbered) text("$mark", x(angle, 130f), y(angle, 130f) + 8, 21, Digits)
    }
    val angle = Math.toRadians(degrees.toDouble())
    line(cx, cy, cx + 186, cy, Ink, 6)
    line(cx, cy, x(angle, 186f), y(angle, 186f), Course, 6)
    move(x(angle, 36f), y(angle, 36f)) {
        turn(-degrees, 0, 0) {
            path("M-24 -10 Q8 -13 28 0 Q8 13 -24 10 Q-29 0 -24 -10Z", Wood, Ink, 3)
            path("M-6 -11 Q4 0 -6 11", stroke = Cloth, sw = 5)
            circle(-6, 0, 3.5, Cloth, Ink, 2)
        }
    }
    circle(cx, cy, 7, Brass, Ink, 3)
}

fun Pen.tank(parts: Int, level: Float) = move(TankArt.MARGIN, TankArt.MARGIN) {
    val left = TankArt.LEFT; val top = TankArt.TOP; val w = TankArt.W; val h = TankArt.H
    path("M216 212 L242 122 H282 L308 212", stroke = Beam, sw = 9)
    path("M190 214 q20 -8 40 0 t40 0 t40 0 t40 0", stroke = Pour, sw = 8)
    circle(262, 128, 76, stroke = Beam, sw = 8)
    circle(262, 128, 54, stroke = Beam, sw = 4)
    for (spoke in 0 until 360 step 45) turn(spoke, 262, 128) {
        line(262, 128, 338, 128, Color(0xFF6B3F1F), 5)
        rect(329, 119, 18, 18, Color(0xFFB98A5A), Ink, 2, r = 3)
    }
    circle(262, 128, 11, Brass, Ink, 3)
    rect(left, top, w, h, Color.White, r = 14, alpha = .8f)
    clip(left, top, w, h, 14) {
        move(0, -level * h / parts) { path("M14 248 q14 -7 28 0 t28 0 t28 0 t28 0 t28 0 V480H14Z", Pour) }
    }
    for (part in 1 until parts) {
        val y = top + h - part * h / parts
        line(left, y, left + w, y, Ink, 2, floatArrayOf(6f, 6f), .5f, StrokeCap.Butt)
        line(left - 8, y, left, y, Ink, 3)
    }
    rect(left, top, w, h, stroke = Ink, sw = 4, r = 14)
}


@Composable
private fun glide(value: Float) = animateFloatAsState(value,
    if (LocalCalmMotion.current) snap() else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "instrument")

@Composable
private fun rememberDigitFont(): Typeface? {
    val context = LocalContext.current
    return remember { runCatching { ResourcesCompat.getFont(context, R.font.baloo_latin_800) }.getOrNull() }
}
