package org.sindibad.android.ui.sea

import android.view.TextureView
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.Island
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.domain.islands
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.SharedArt
import org.sindibad.android.ui.Teal
import kotlin.math.roundToInt

/**
 * The sea map in 3D: the shared island models on the water, the ship with the hero aboard,
 * the whale, the haze far out. Island names are ordinary buttons on top (TalkBack reads them),
 * placed with [SeaLayout]'s projection. A tap on an island or its name sails the ship there,
 * then [onIsland] enters it. A drag turns the view a little. [onFailed] is called if this
 * phone cannot draw in 3D; the flat map takes over.
 */
@Composable
fun Sea3DMap(
    profile: Profile, calm: Boolean, quality: Quality, shipAt: String,
    onIsland: (Island) -> Unit, onFailed: () -> Unit, modifier: Modifier = Modifier,
) {
    var frame by remember { mutableStateOf<SeaLayout.Frame?>(null) }
    var ship by remember { mutableStateOf<SeaLayout.V3?>(null) }
    var renderer by remember { mutableStateOf<SeaRenderer?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enter by rememberUpdatedState(onIsland)
    val failed by rememberUpdatedState(onFailed)

    fun go(island: Island) {
        val r = renderer ?: return enter(island)
        if (!r.sailing) r.sail(island.id) { enter(island) }
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view ->
                    try {
                        val models = mapOf("home" to "port") + islands.associate { it.id to it.art }
                        renderer = SeaRenderer(ctx, view, models, emptySet(), calm, quality, shipAt,
                            onView = { fr, at -> frame = fr; ship = at }, onError = { failed() })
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
            // Taps on an island itself; drags turn the view.
            Box(Modifier.fillMaxSize()
                .pointerInput(fr) {
                    detectTapGestures { at ->
                        val id = SeaLayout.hit(fr, at.x.toDouble(), at.y.toDouble())
                        islands.firstOrNull { it.id == id }?.let(::go)
                    }
                }
                .pointerInput(calm) {
                    if (!calm) detectDragGestures(onDragEnd = { renderer?.letGo() }, onDragCancel = { renderer?.letGo() }) { change, drag ->
                        change.consume()
                        renderer?.nudge(drag.x, drag.y)
                    }
                })
            ship?.let { s ->
                val at = fr.project(SeaLayout.V3(s.x, 2.2, s.z))
                if (at.ahead) SharedArt("heroes/${profile.hero.asset}", null, Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset {
                    IntOffset(at.x.roundToInt() - 14.dp.roundToPx(), at.y.roundToInt() - 36.dp.roundToPx())
                }.size(28.dp, 36.dp))
            }
            Label(fr, "home", "ميناء أرواد", null) {}
            for (island in islands) {
                val status = when {
                    !island.nativeReady -> "قريباً"
                    else -> "${profile.starsIn(island.id)} / ${if (island.id == "treasure") 3 else Topics.inRegion(island.id).size * 3} ★"
                }
                Label(fr, island.id, island.name, status) { go(island) }
            }
        }
    }

    val current = renderer
    DisposableEffect(lifecycle, current) {
        val r = current
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> r?.resume()
                Lifecycle.Event.ON_PAUSE -> r?.pause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) r?.resume()
        onDispose {
            lifecycle.removeObserver(observer)
            // Only pause: this also runs when `renderer` is first set (the key changes),
            // so destroying here killed the live renderer. AndroidView's onRelease destroys it.
            r?.pause()
        }
    }
}

/** An island's name (and its stars), centred just below the island: a button of at least 48 dp. */
@Composable
private fun Label(frame: SeaLayout.Frame, id: String, name: String, status: String?, onClick: () -> Unit) {
    val p = frame.islands.getValue(id)
    val at = frame.project(SeaLayout.V3(p.x, 0.0, p.z + SeaLayout.RR * 0.8))
    if (!at.ahead) return
    Surface(
        onClick = onClick,
        color = Paper,
        shape = RoundedCornerShape(12.dp),
        shadowElevation = 2.dp,
        modifier = Modifier.semantics { contentDescription = listOfNotNull(name, status).joinToString("، ") }.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place((at.x - placeable.width / 2.0).roundToInt(), (at.y - placeable.height / 2.0).roundToInt())
            }
        },
    ) {
        Column(Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            if (status != null) Text(status, style = MaterialTheme.typography.labelSmall, color = Teal)
        }
    }
}
