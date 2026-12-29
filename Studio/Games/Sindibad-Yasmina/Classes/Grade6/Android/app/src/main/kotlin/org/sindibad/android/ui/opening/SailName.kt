package org.sindibad.android.ui.opening

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.sindibad.android.ui.ArabicFont
import org.sindibad.android.ui.Ink

/** The paint of the name on a sail, and the cloth around it. */
internal const val SAIL_PAINT = 0xFFA92B55
internal const val SAIL_CLOTH = 0xFFFFF6E0

/**
 * The child's name on the sail of a ship picture, laid over the picture in a box of the same size. Every ship picture is
 * the same drawing (Web/art/art.js, shipSVG), so the sail is always in the same place. A [rim] in the colour of the cloth
 * keeps it readable on the striped and coloured sails of the shop.
 */
@Composable
internal fun SailName(name: String, modifier: Modifier = Modifier, rim: Boolean = false, pop: () -> Float = { 0f }) {
    if (name.isBlank()) return
    BoxWithConstraints(modifier.fillMaxSize().clearAndSetSemantics {}) {
        // The picture is fitted into its box and centred.
        val unit = minOf(maxWidth.value / 320f, maxHeight.value / 228.6f)
        val left = (maxWidth.value - 320 * unit) / 2
        val top = (maxHeight.value - 228.6f * unit) / 2
        val size = minOf(34f, 190f / name.length.coerceAtLeast(4)) * unit
        Box(Modifier.at(left + 112 * unit, top + 43 * unit, 153 * unit, 59 * unit).graphicsLayer {
            rotationZ = -13f
            scaleX = 1f + .2f * pop()
            scaleY = scaleX
        }, contentAlignment = Alignment.Center) {
            if (rim) SheetText(name, size, Color(SAIL_CLOTH), rim = 5 * unit)
            SheetText(name, size, Color(SAIL_PAINT))
        }
    }
}

/** Puts a child of exactly this size at this place, in dp. Never mirrored: the scenes are the same in both languages. */
internal fun Modifier.at(x: Float, y: Float, width: Float, height: Float): Modifier = layout { measurable, constraints ->
    val child = measurable.measure(Constraints.fixed(width.dp.roundToPx().coerceAtLeast(0), height.dp.roundToPx().coerceAtLeast(0)))
    layout(constraints.maxWidth, constraints.maxHeight) { child.place(x.dp.roundToPx(), y.dp.roundToPx()) }
}

/** Lettering that belongs to a picture: sized in dp with the picture, not by the phone's text size. */
@Composable
internal fun SheetText(text: String, size: Float, color: Color = Ink, rim: Float = 0f) {
    val density = LocalDensity.current
    val sp = with(density) { size.dp.toSp() }
    val arabic = text.any { it in '\u0600'..'\u06FF' }
    Text(text, color = color, maxLines = 1, softWrap = false, style = TextStyle(fontSize = sp, lineHeight = sp * 1.2f,
        fontWeight = FontWeight.Bold, fontFamily = if (arabic) ArabicFont else LatinFont,
        drawStyle = if (rim > 0f) Stroke(with(density) { rim.dp.toPx() }, join = StrokeJoin.Round) else null))
}
