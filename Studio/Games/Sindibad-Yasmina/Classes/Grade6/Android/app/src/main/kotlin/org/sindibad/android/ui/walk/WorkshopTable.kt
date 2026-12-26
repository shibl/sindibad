package org.sindibad.android.ui.walk

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import org.sindibad.android.ui.*
import kotlin.math.roundToInt

internal val Walnut = Color(0xFF512B20)
internal val Brass = Color(0xFFF6CC73)
internal val Vellum = Color(0xFFFFECCA)
internal val Timber = Color(0xFF9F5629)
internal val DeepWater = Color(0xFF10677C)
internal val Lacquer = listOf(Color(0xFF974036), Color(0xFF236D69), Color(0xFF365783), Color(0xFF74456D), Color(0xFF88531D))

internal enum class Prop { Book, Mail, Scrap, Chalk, Drop, Disk, Stamp, Type, Net, Pearl, Token }
internal data class Piece(val id: Int, val text: String, val prop: Prop)
internal data class Held(val piece: Piece, val point: Offset, val over: Int?)

/** All hit testing happens in one set of local coordinates, including when the stage is magnified. */
internal class Table {
    var origin: LayoutCoordinates? = null
    val targets = mutableMapOf<Int, LayoutCoordinates>()
    var held by mutableStateOf<Held?>(null)
    var selected by mutableStateOf<Piece?>(null)
    var enabled = true
    var drop: (Piece, Int) -> Unit = { _, _ -> }

    fun move(piece: Piece, node: LayoutCoordinates?, at: Offset, reach: Float) {
        val root = origin?.takeIf { it.isAttached } ?: return
        if (!enabled || node == null || !node.isAttached) return
        val point = root.localPositionOf(node, at)
        val hit = targets.entries.filter { (_, dest) ->
            dest.isAttached && Rect(root.localPositionOf(dest, Offset.Zero), dest.size.toSize()).inflate(reach).contains(point)
        }.minByOrNull { (_, dest) ->
            (root.localPositionOf(dest, dest.size.toSize().center) - point).getDistanceSquared()
        }?.key
        held = Held(piece, point, hit)
    }
    fun release() {
        val current = held
        held = null
        if (enabled && current?.over != null) {
            selected = null
            drop(current.piece, current.over)
        }
    }
}

@Composable
internal fun TableSurface(table: Table, modifier: Modifier, children: @Composable BoxScope.() -> Unit) {
    Box(modifier.onGloballyPositioned { table.origin = it }) {
        children()
        table.held?.let { drag ->
            Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset {
                IntOffset(drag.point.x.roundToInt() - 51.dp.roundToPx(), drag.point.y.roundToInt() - 62.dp.roundToPx())
            }.size(102.dp, 63.dp).graphicsLayer { rotationZ = -6f; shadowElevation = 6.dp.toPx() }
                .clearAndSetSemantics { }) { ObjectArt(drag.piece, Modifier.fillMaxSize()) }
        }
    }
}

@Composable
internal fun LooseObject(table: Table, piece: Piece, modifier: Modifier, action: (() -> Unit)? = null) {
    var node by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val selected = table.selected?.id == piece.id
    val label = if (selected) "ألغِ اختيار ${piece.text}" else "احمل ${piece.text}"
    val dragging = table.held?.piece?.id == piece.id
    Box(modifier.heightIn(min = 48.dp).onGloballyPositioned { node = it }
        .semantics { this.selected = selected }
        .pointerInput(table, piece) {
            detectDragGestures(
                onDragStart = { at -> table.selected = null; table.move(piece, node, at, 7.dp.toPx()) },
                onDragCancel = { table.held = null },
                onDragEnd = { table.release() },
            ) { change, _ ->
                change.consume()
                table.move(piece, node, change.position, 7.dp.toPx())
            }
        }.clickable(onClickLabel = label, role = Role.Button) {
            if (table.enabled) {
                if (action != null) action()
                else table.selected = if (selected) null else piece
            }
        }.graphicsLayer {
            alpha = if (dragging) .30f else 1f
            scaleX = if (selected) 1.045f else 1f
            scaleY = scaleX
        }.then(if (selected) Modifier.border(3.dp, Gold, RoundedCornerShape(9.dp)) else Modifier)) {
        ObjectArt(piece, Modifier.fillMaxSize())
    }
}

@Composable
internal fun Receiver(table: Table, id: Int, name: String, modifier: Modifier, remove: (() -> Unit)? = null,
    body: @Composable BoxScope.() -> Unit) {
    val hot = table.held?.over == id
    DisposableEffect(table, id) { onDispose { table.targets.remove(id) } }
    Box(modifier.heightIn(min = 48.dp).onGloballyPositioned { table.targets[id] = it }
        .semantics(mergeDescendants = true) { contentDescription = name }
        .clickable(role = Role.Button, onClickLabel = "ضع هنا") {
            if (table.enabled) {
                val selected = table.selected
                if (selected != null) {
                    table.selected = null
                    table.drop(selected, id)
                } else remove?.invoke()
            }
        }, contentAlignment = Alignment.Center) {
        body()
        if (hot) Box(Modifier.matchParentSize().background(Gold.copy(alpha = .16f), RoundedCornerShape(10.dp))
            .border(3.dp, Gold, RoundedCornerShape(10.dp)))
    }
}

@Composable
internal fun ObjectArt(piece: Piece, modifier: Modifier, small: Boolean = false) {
    val ink = Lacquer[Math.floorMod(piece.id, Lacquer.size)]
    val dark = piece.prop in setOf(Prop.Book, Prop.Drop, Prop.Stamp, Prop.Type)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val u = minOf(w, h)
            fun plate(color: Color, inset: Float = 0f, radius: Float = u * .11f) {
                val top = Offset(inset, inset)
                val extent = Size(w - inset * 2, h - inset * 2)
                drawRoundRect(color, top, extent, androidx.compose.ui.geometry.CornerRadius(radius))
                drawRoundRect(Walnut, top, extent, androidx.compose.ui.geometry.CornerRadius(radius), style = Stroke(1.6.dp.toPx()))
            }
            when (piece.prop) {
                Prop.Book -> {
                    plate(Color(0xFFEDD3A2), 2.dp.toPx())
                    repeat(3) { i ->
                        val y = h * (.925f + i * .024f)
                        drawLine(Timber.copy(alpha = .6f), Offset(w * .09f, y), Offset(w * .94f, y), .6.dp.toPx())
                    }
                    drawRoundRect(Brush.horizontalGradient(listOf(Walnut, ink, ink.copy(alpha = .85f), ink, Walnut)), size = Size(w, h * .92f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(u * .09f))
                    drawRoundRect(Brass, Offset(w * .165f, h * .09f), Size(w * .785f, h * .74f),
                        androidx.compose.ui.geometry.CornerRadius(u * .06f), style = Stroke(1.dp.toPx()))
                    for (y in listOf(.14f, .76f)) for (x in listOf(.21f, .9f)) {
                        drawCircle(Brass, u * .035f, Offset(w * x, h * y))
                    }
                    drawLine(Walnut, Offset(w * .12f, 0f), Offset(w * .12f, h * .92f), 3.dp.toPx())
                    drawLine(Brass, Offset(w * .2f, h * .15f), Offset(w * .9f, h * .15f), 1.3.dp.toPx())
                    drawLine(Brass, Offset(w * .2f, h * .78f), Offset(w * .9f, h * .78f), 1.3.dp.toPx())
                    drawLine(Brass, Offset(w * .04f, h * .19f), Offset(w * .09f, h * .19f), 3.dp.toPx())
                }
                Prop.Mail -> {
                    plate(Vellum)
                    drawLine(Timber, Offset(0f, 0f), Offset(w * .5f, h * .62f), 2f)
                    drawLine(Timber, Offset(w, 0f), Offset(w * .5f, h * .62f), 2f)
                    drawCircle(Color(0xFFAD3635), u * .087f, Offset(w * .5f, h * .82f))
                }
                Prop.Chalk -> {
                    plate(Color(0xFFF5EACD), u * .1f, u * .25f)
                    drawLine(Color(0xFFA69576), Offset(w * .81f, h * .16f), Offset(w * .81f, h * .84f), 3f)
                }
                Prop.Drop -> {
                    val p = Path().apply {
                        moveTo(w / 2, 0f)
                        cubicTo(w * .7f, h * .15f, w, h * .3f, w * .86f, h * .73f)
                        cubicTo(w * .71f, h * 1.06f, w * .29f, h * 1.06f, w * .14f, h * .73f)
                        cubicTo(0f, h * .3f, w * .30f, h * .15f, w / 2, 0f)
                    }
                    drawPath(p, ink)
                    drawPath(p, Brass, style = Stroke(2.dp.toPx()))
                }
                Prop.Disk, Prop.Token, Prop.Pearl -> {
                    val r = u * .46f
                    drawCircle(Walnut, r)
                    drawCircle(if (piece.prop == Prop.Pearl) Color(0xFFFFF8DD) else Brass, r - 2.dp.toPx())
                    drawCircle(Timber, r * .81f, style = Stroke(1.dp.toPx()))
                    drawCircle(Color.White.copy(alpha = .75f), r * .1f, center - Offset(r * .46f, r * .53f))
                }
                Prop.Net -> {
                    drawLine(Timber, Offset(w * .28f, h * .42f), Offset(w * .08f, h * .96f), 6.dp.toPx())
                    drawCircle(Color(0x8859CBDE), u * .4f)
                    drawCircle(Brass, u * .4f, style = Stroke(3.dp.toPx()))
                }
                Prop.Type, Prop.Stamp -> {
                    plate(if (piece.prop == Prop.Type) Color(0xFF80502D) else ink, 1.dp.toPx(), u * .09f)
                    drawRoundRect(Brass.copy(alpha = .8f), Offset(5.dp.toPx(), 5.dp.toPx()),
                        Size(w - 10.dp.toPx(), h - 10.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(5.dp.toPx()), style = Stroke(1.dp.toPx()))
                }
                Prop.Scrap -> plate(Vellum, 1.dp.toPx())
            }
        }
        Text(piece.text, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            color = if (dark) Color.White else Ink, fontFamily = ArabicFont, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, fontSize = if (small) 15.sp else 18.sp, lineHeight = if (small) 19.sp else 22.sp)
    }
}

@Composable
internal fun WorkshopLabel(text: String, modifier: Modifier = Modifier, color: Color = Vellum, size: Int = 16) {
    Text(text, modifier, fontFamily = ArabicFont, color = color, fontSize = size.sp,
        lineHeight = (size + 5).sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
}
