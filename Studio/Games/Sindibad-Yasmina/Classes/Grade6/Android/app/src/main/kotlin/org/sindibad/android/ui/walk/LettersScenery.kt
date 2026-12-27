package org.sindibad.android.ui.walk

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import org.sindibad.android.domain.walk.*
import org.sindibad.android.ui.opening.*
import org.sindibad.android.ui.smoothMotion

// Drawing for the walkable Letters Island: its camera, the extended sea, sprites and gulls.

internal data class Camera(val center: Spot, val tile: Float, val bounds: Size) {
    fun world(at: Offset) = Spot(center.x + (at.x - bounds.width / 2) / tile, center.y + (at.y - bounds.height / 2) / tile)
    fun point(at: Spot) = Offset(((at.x - center.x) * tile + bounds.width / 2).toFloat(),
        ((at.y - center.y) * tile + bounds.height / 2).toFloat())
}

// Expand the sea once on the asset loader thread. Only repeat the outermost water
// texel, so the beach, dock and bridge can never be reflected beyond the map.
internal const val SEA_MARGIN = 192

internal fun extendSea(source: Bitmap): Bitmap {
    val pad = SEA_MARGIN.toFloat()
    val wide = source.width + SEA_MARGIN * 2
    val high = source.height + SEA_MARGIN * 2
    val ocean = Bitmap.createBitmap(wide, high, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(ocean)
    val brush = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    brush.shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        setLocalMatrix(android.graphics.Matrix().apply { setTranslate(pad, pad) })
    }
    canvas.drawPaint(brush)
    brush.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    // Multiplying the two smooth ramps softens the corners as well as all four sides.
    val shades = intArrayOf(0, 0x22000000, 0xB9000000.toInt(), android.graphics.Color.BLACK)
    val stops = floatArrayOf(0f, .25f, .69f, 1f)
    fun fade(x: Float, y: Float, dx: Float, dy: Float) {
        brush.shader = LinearGradient(x, y, x + dx, y + dy, shades, stops, Shader.TileMode.CLAMP)
        canvas.drawRect(minOf(x, x + dx), minOf(y, y + dy),
            if (dx == 0f) wide.toFloat() else maxOf(x, x + dx),
            if (dy == 0f) high.toFloat() else maxOf(y, y + dy), brush)
    }
    fade(0f, 0f, pad, 0f)
    fade(wide.toFloat(), 0f, -pad, 0f)
    fade(0f, 0f, 0f, pad)
    fade(0f, high.toFloat(), 0f, -pad)
    source.recycle()
    // The finished map is 13 MB: keep it in graphics memory only.
    val drawable = ocean.copy(Bitmap.Config.HARDWARE, false) ?: return ocean
    ocean.recycle()
    return drawable
}

internal fun camera(at: Spot, size: Size, tile: Float, island: WalkIsland): Camera {
    // Allow the coastline itself, and the pennant above it, to reach the viewport centre.
    val center = Spot(at.x.coerceIn(0.0, island.columns.toDouble()),
        (at.y - .5).coerceIn(-4.0, island.rows.toDouble()))
    return Camera(center, tile, size)
}

internal fun Offset.rounded() = IntOffset(x.roundToInt(), y.roundToInt())

internal fun DrawScope.sprite(bitmap: ImageBitmap, cam: Camera, spec: WalkSprite, at: Spot, bob: Float) {
    val h = (spec.height * cam.tile).toFloat()
    val w = (h * spec.w / spec.h).toFloat()
    val base = cam.point(at)
    val x = base.x - (w * spec.ax / spec.w).toFloat()
    val y = base.y - (h * spec.ay / spec.h).toFloat() + bob
    if (base.x < -w || base.x > size.width + w || y > size.height || y + h < 0f) return
    drawImage(bitmap, dstOffset = Offset(x, y).rounded(), dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
}

internal fun treeSway(time: Double, base: Spot, strength: Double) =
    (3.0 * strength * sin(time * 1.4 + base.x * .8 + base.y)).toFloat()

private fun DrawScope.wings(center: Offset, span: Float, phase: Double, flight: Float, dark: Color, light: Color) {
    if (flight < .04f) return
    val reach = span * (.42f + flight * .58f)
    val flap = cos(phase).toFloat()
    for (side in listOf(-1f, 1f)) {
        val tip = center + Offset(side * reach, reach * (.64f * flap - .13f))
        val bend = center + Offset(side * reach * .60f, reach * (.42f * flap - .27f))
        val wing = Path().apply {
            moveTo(center.x, center.y)
            quadraticTo(bend.x, bend.y, tip.x, tip.y)
            quadraticTo(bend.x, bend.y + span * .47f, center.x, center.y + span * .23f)
            close()
        }
        drawPath(wing, light)
        drawPath(wing, dark, style = Stroke(span * .067f))
    }
}

internal fun DrawScope.gull(cam: Camera, tree: Spot, time: Double, index: Int, strength: Double) {
    val base = cam.point(tree)
    val sway = treeSway(time, tree, strength) * PI / 180
    val crown = base + Offset((sin(sway) * cam.tile * 2.52).toFloat(), (-cos(sway) * cam.tile * 2.52).toFloat())
    val age = (time + index * 4.7) % 14.0
    val flight = smoothMotion((minOf(age, (8.0 - age).coerceAtLeast(0.0)) / 1.4).toFloat())
    val angle = age / 8 * 2 * PI
    val center = crown + Offset(
        (cam.tile * 2.35 * sin(angle) * flight).toFloat(),
        -cam.tile * (.078f + (1.55 - cos(angle) * .63).toFloat() * flight),
    )
    if (center.x < -cam.tile || center.x > size.width + cam.tile || center.y < -cam.tile || center.y > size.height + cam.tile) return
    val unit = cam.tile * .23f
    val side = if (flight == 0f || cos(angle) >= 0) 1f else -1f
    wings(center, unit * 1.55f, time * 20, flight, Color(0xFF566476), Color(0xFFEAF5FF))
    drawOval(Color(0xFF727F8F), center - Offset(unit * .47f, unit * .24f), Size(unit, unit * .49f))
    drawOval(Color.White, center - Offset(unit * .44f, unit * .25f), Size(unit * .89f, unit * .42f))
    val head = center + Offset(unit * .34f * side, -unit * .18f)
    drawCircle(Color.White, unit * .21f, head)
    drawCircle(Color(0xFF253545), unit * .051f, head + Offset(unit * .065f * side, -unit * .035f))
    drawLine(Color(0xFFFFB956), head + Offset(unit * .16f * side, 0f), head + Offset(unit * .36f * side, unit * .06f), unit * .075f)
}
