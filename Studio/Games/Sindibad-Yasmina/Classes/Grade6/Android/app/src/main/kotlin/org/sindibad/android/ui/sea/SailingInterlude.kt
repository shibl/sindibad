package org.sindibad.android.ui.sea

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.sin
import org.sindibad.android.domain.Island
import org.sindibad.android.domain.Profile
import org.sindibad.android.ui.*
import org.sindibad.android.ui.opening.OutlinedWebText
import org.sindibad.android.ui.opening.wc

@Composable
internal fun SailingBoat(profile: Profile, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        StyledShip(profile, Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.73f))
        SharedArt("heroes/${profile.hero.asset}", profile.hero.arabic,
            // At the bow, so the name on the sail stays in view.
            Modifier.align(Alignment.Center).absoluteOffset(x = maxWidth * -.27f, y = maxHeight * -.07f)
                .size(maxWidth * .51f, maxHeight * .73f))
    }
}

/** The whole passage remains visible when the player chooses the guided map or 3D is unavailable. */
@Composable
internal fun SailingInterlude(profile: Profile, destination: Island, name: String, arrived: () -> Unit) {
    var progress by remember(destination.id) { mutableFloatStateOf(0f) }
    val done by rememberUpdatedState(arrived)
    LaunchedEffect(destination.id) {
        gameMotion(2400) { progress = it }
        done()
    }
    BackHandler { }
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(10f).pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }.background(Brush.verticalGradient(0f to Color(0xFFB1E9F5), .41f to Color(0xFF86D5EA),
        .43f to Color(0xFF449FC1), 1f to Color(0xFF216E9B)))) {
        val layoutDirectionFactor = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
        val width = maxWidth
        val horizon = maxHeight * .49f
        Canvas(Modifier.fillMaxSize()) {
            val phase = progress
            for (i in 0 until 32) {
                val y = size.height * (.47f + .53f * ((i * 17) % 43) / 43f)
                val x = size.width * (((i * 29 % 73) / 73f - phase * .26f + 1f) % 1f)
                val length = size.width * (.036f + (i % 7) * .009f)
                drawLine(Color.White.copy(alpha = .14f + (i % 3) * .034f), Offset(x, y),
                    Offset(x + length, y - length * .025f), 1.3.dp.toPx())
            }
        }
        val shoreSize = (width * .32f).coerceIn(110.dp, 285.dp)
        SharedArt("islands/${destination.art}", name,
            Modifier.align(Alignment.TopEnd).offset(x = (-14).dp, y = horizon - shoreSize * .67f)
                .size(shoreSize).graphicsLayer {
                    scaleX = .74f + progress * .26f
                    scaleY = scaleX
                    alpha = .55f + .45f * progress
                })
        val boatSize = (width * .35f).coerceIn(115.dp, 235.dp)
        SailingBoat(profile, Modifier.offset(x = 8.dp, y = horizon - boatSize * .17f)
            .size(boatSize, boatSize * .87f).graphicsLayer {
                val travel = smoothMotion(progress)
                val available = (width - boatSize - shoreSize * .34f - 14.dp).coerceAtLeast(0.dp)
                translationX = available.toPx() * travel * layoutDirectionFactor
                translationY = (5.dp.toPx() * sin(progress * 17f))
                rotationZ = -2.4f * sin(progress * 16f)
            })
        OutlinedWebText(wc("نبحر إلى $name", "Sailing to $name"), 23.sp, Color.White, 5.dp,
            Modifier.align(Alignment.TopCenter).windowInsetsPadding(GameHudTopInsets)
                .padding(horizontal = 12.dp, vertical = 36.dp).gameEntrance())
    }
}
