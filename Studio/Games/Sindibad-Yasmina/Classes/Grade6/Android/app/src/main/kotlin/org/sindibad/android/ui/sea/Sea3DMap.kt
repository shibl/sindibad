package org.sindibad.android.ui.sea

import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.roundToInt
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.domain.Island
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.domain.sailingIslands
import org.sindibad.android.ui.BottomOrigin
import org.sindibad.android.ui.GameHudBottomInsets
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.HapticCue
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.LocalGameHaptics
import org.sindibad.android.ui.gameClickable
import org.sindibad.android.ui.gameEntrance
import org.sindibad.android.ui.opening.*

/**
 * The sea map in 3D: the shared island models on the water, the ship with the hero aboard,
 * the whale, the haze far out. Island names are ordinary buttons on top (TalkBack reads them),
 * placed with [SeaLayout]'s projection. A tap sails to the island
 * and calls [onIsland]. A drag moves the chart, two fingers enlarge it. [onFailed] is called if this
 * phone cannot draw in 3D; the flat map takes over.
 */
@Composable
fun Sea3DMap(
    profile: Profile, calm: Boolean, quality: Quality, shipAt: String,
    onIsland: (Island) -> Unit, onFailed: () -> Unit, modifier: Modifier = Modifier,
    topHudPx: Int = 0, bottomInsetPx: Int = 0,
    onPort: () -> Unit,
    onSailFallback: (Island) -> Unit,
) {
    var frame by remember { mutableStateOf<SeaLayout.Frame?>(null) }
    var renderer by remember { mutableStateOf<SeaRenderer?>(null) }
    val audio = LocalGameAudio.current
    val haptics by rememberUpdatedState(LocalGameHaptics.current)
    val enter by rememberUpdatedState(onIsland)
    val sailFallback by rememberUpdatedState(onSailFallback)
    var selected by remember { mutableStateOf<Island?>(null) }
    var sailing by remember { mutableStateOf(false) }
    val failed by rememberUpdatedState(onFailed)
    val language = LocalWebLanguage.current
    val chart = openingChart
    fun name(island: Island) = chart.stops[island.id]?.name?.local(language) ?: island.name
    SideEffect { renderer?.setHudClearance(topHudPx, bottomInsetPx) }

    /** A touch on an island is the choice: the ship sails there at once. */
    fun sail(island: Island) {
        if (sailing) return
        sailing = true
        selected = island
        haptics.play(HapticCue.Success)
        audio.playSamples(JourneySound.tap)
        val started = renderer?.sail(island.id, onAbort = { sailFallback(island) }) { enter(island) } == true
        if (!started) sailFallback(island)
    }

    val tap by rememberUpdatedState<(Offset) -> Unit> { point ->
        if (!sailing) when (val hit = frame?.let { SeaLayout.hit(it, point.x.toDouble(), point.y.toDouble()) }) {
            null -> Unit
            "home" -> onPort()
            else -> sailingIslands.firstOrNull { it.id == hit }?.let(::sail)
        }
    }
    BackHandler(enabled = sailing) { }

    Box(modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var dragging = false
            var travelled = Offset.Zero
            do {
                val event = awaitPointerEvent()
                val pan = event.calculatePan()
                travelled += pan
                if (event.changes.count { it.pressed } > 1 || travelled.getDistance() > viewConfiguration.touchSlop)
                    dragging = true
                val centre = event.calculateCentroid()
                if (dragging && centre.isSpecified) {
                    val zoom = event.calculateZoom()
                    if (zoom != 1f || pan != Offset.Zero)
                        renderer?.moveCamera(pan.x, pan.y, zoom, centre.x, centre.y)
                    event.changes.filter { it.pressed }.forEach { it.consume() }
                } else if (!dragging && event.changes.none { it.pressed } &&
                    event.changes.none { it.isConsumed } && event.changes.first().uptimeMillis - down.uptimeMillis < 450) {
                    tap(event.changes.first().position)
                }
            } while (event.changes.any { it.pressed })
        }
    }) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view ->
                    try {
                        val models = mapOf("home" to "port") + sailingIslands.associate { it.id to it.art }
                        renderer = SeaRenderer(ctx, view, models, emptySet(), quality, shipAt, profile.hero.asset,
                            onView = { fr -> frame = fr }, onError = {
                                if (sailing) selected?.let(sailFallback)
                                failed()
                            },
                            topHudPx = topHudPx, bottomInsetPx = bottomInsetPx)
                    } catch (_: Throwable) {
                        // No OpenGL ES 3 or no room for it: the flat map instead.
                        failed()
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
            // The view is gone for good: free every Filament object, once.
            onRelease = { renderer?.destroy() },
        )
        frame?.let { fr ->
            Label(fr, "home", chart.port.local(language), null) { if (!sailing) onPort() }
            for (island in sailingIslands) {
                val status = when {
                    !island.nativeReady -> wc("قريباً", "Coming soon")
                    else -> "★ ${island.bestStars(profile)}/${island.maxStars()}"
                }
                Label(fr, island.id, name(island), status, selected?.id == island.id) { sail(island) }
            }
        }
        GamePanelValue(selected.takeIf { sailing },
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(GameHudBottomInsets).padding(16.dp), BottomOrigin) {
            val destination = name(it)
            OutlinedWebText(wc("نبحر إلى $destination", "Sailing to $destination"), 21.sp, Color.White, 5.dp)
        }
    }

    RunWhileResumed(renderer, { it.resume() }, { it.pause() })
}

/** Puts [content] with its middle at a point of the picture, in pixels. */
@Composable
private fun CentredAt(position: Density.() -> Offset, content: @Composable () -> Unit) {
    Box(Modifier.layout { measurable, constraints ->
        val label = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            val anchor = position()
            if (anchor.isSpecified) {
                label.place((anchor.x - label.width / 2.0).roundToInt(), (anchor.y - label.height / 2.0).roundToInt())
            }
        }
    }) { content() }
}

@Composable
internal fun MapLabel(
    text: String, position: () -> Offset, selected: Boolean = false,
    status: String? = null, onClick: () -> Unit,
) {
    CentredAt({ position() }) {
        Column(Modifier.widthIn(max = 126.dp).heightIn(min = 36.dp)
            .background(Ink.copy(alpha = if (selected) .25f else .11f), RoundedCornerShape(12.dp)).gameEntrance()
            .semantics { this.selected = selected }
            .gameClickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            OutlinedWebText(text, 12.sp, if (selected) Color(0xFF8A4A00) else Ink, 4.dp,
                strokeColor = Color.White, maxLines = 2)
            if (status != null) OutlinedWebText(status, 11.sp, Ink, 3.2.dp,
                strokeColor = Color.White, maxLines = 1)
        }
    }
}

@Composable
private fun Label(frame: SeaLayout.Frame, id: String, name: String, status: String?, selected: Boolean = false, onClick: () -> Unit) {
    val p = frame.islands.getValue(id)
    val point = frame.project(SeaLayout.V3(p.x, 0.0, p.z + SeaLayout.RR * .75))
    if (!point.ahead || point.x !in 0.0..frame.width || point.y !in 0.0..frame.height) return
    MapLabel(name, position = { Offset(point.x.toFloat(), point.y.toFloat()) },
        selected = selected, status = status, onClick = onClick)
}
