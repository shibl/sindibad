package org.sindibad.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class Spark(val angle: Double, val speed: Float, val delay: Float, val spin: Float, val color: Color)

@Composable
internal fun StageCelebration(id: String?, calm: Boolean) {
    var progress by remember(id) { mutableFloatStateOf(1f) }
    val sparks = remember(id) {
        val random = Random(id?.hashCode() ?: 0)
        val palette = listOf(Gold, Color(0xFFFFE9A2), Teal, Color(0xFFFF9E76), Color.White)
        List(54) { Spark(random.nextDouble(PI, 2 * PI), random.nextFloat() * .55f + .35f,
            random.nextFloat() * .16f, random.nextFloat() * 360 - 180, palette[it % palette.size]) }
    }
    LaunchedEffect(id) {
        if (id != null) gameMotion(if (calm) 1400 else 2600) { progress = it }
    }
    if (id == null || progress >= 1f) return
    Canvas(Modifier.fillMaxSize()) {
        val unit = minOf(size.width, size.height)
        val alpha = (1 - ((progress - .62f) / .38f).coerceIn(0f, 1f))
        val count = if (calm) 18 else sparks.size
        for (i in 0 until count) {
            val spark = sparks[i]
            val t = ((progress - spark.delay) / (1 - spark.delay)).coerceIn(0f, 1f)
            if (t == 0f) continue
            val left = i % 2 == 0
            val origin = Offset(size.width * if (left) .24f else .76f, size.height * .48f)
            val direction = if (left) 1 else -1
            val center = origin + Offset(
                (cos(spark.angle) * direction * spark.speed * unit * t).toFloat(),
                (sin(spark.angle) * spark.speed * unit * t + unit * .84 * t * t).toFloat()
            )
            val radius = unit * (.007f + .006f * (i % 3))
            val color = spark.color.copy(alpha = alpha * (t * 18).coerceAtMost(1f))
            rotate(spark.spin * t, center) {
                if (i % 4 == 0) {
                    val star = Path().apply {
                        for (j in 0 until 10) {
                            val angle = -PI / 2 + j * PI / 5
                            val r = radius * if (j % 2 == 0) 1.6f else .65f
                            val x = center.x + cos(angle).toFloat() * r
                            val y = center.y + sin(angle).toFloat() * r
                            if (j == 0) moveTo(x, y) else lineTo(x, y)
                        }
                        close()
                    }
                    drawPath(star, color)
                } else drawRoundRect(color, center - Offset(radius / 2, radius), Size(radius, radius * 2))
            }
        }
    }
}
