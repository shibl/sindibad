package org.sindibad.android.ui.isle

import android.app.ActivityManager
import android.content.Context
import android.view.TextureView
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.sindibad.android.GameViewModel
import org.sindibad.android.content.Places
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.FarmBook
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.isle.IsleMap
import org.sindibad.android.domain.isle.IsleWorld
import org.sindibad.android.domain.isle.P3
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.domain.quest.questDone
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.Sand
import org.sindibad.android.ui.SharedArt
import org.sindibad.android.ui.Stars
import org.sindibad.android.ui.Teal
import kotlin.math.hypot
import kotlin.math.roundToInt

/** This phone's drawing budget (budget phones: Android's low-RAM flag or a small memory class), and calm. */
@Composable
fun rememberQuality(calm: Boolean): Quality {
    val context = LocalContext.current
    return remember(calm) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        Quality.of(Quality.lowRam(am.isLowRamDevice, am.memoryClass), calm)
    }
}

/** TalkBack (or another touch-exploration service) is on: the island's labelled list serves better than 3D. */
@Composable
fun rememberTouchExploration(): Boolean {
    val context = LocalContext.current
    return remember { (context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).isTouchExplorationEnabled }
}

/**
 * A quest island in 3D (issue #8): walk the paths to its landmarks; reaching one (or tapping
 * it, or its name) opens its card with the place's quests, which open in the shared quest
 * screen. Drag pans, pinch zooms. Buttons lead back to the sea and to the island's own list
 * screen (the accessible and low-power way). If this phone cannot draw in 3D, [onFailed].
 */
@Composable
fun Isle3D(region: String, profile: Profile, vm: GameViewModel, onFailed: () -> Unit) {
    val isle = remember(region) { Places.of(region) } ?: run { LaunchedEffect(Unit) { onFailed() }; return }
    val calm = profile.preferences.calm
    val quality = rememberQuality(calm)
    val world = remember(region, calm) { IsleWorld(isle, calm) }
    var tick by remember { mutableIntStateOf(0) }
    var open by rememberSaveable(region) { mutableStateOf<String?>(null) }
    var renderer by remember { mutableStateOf<IsleRenderer?>(null) }
    val failed by rememberUpdatedState(onFailed)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val slop = LocalViewConfiguration.current.touchSlop

    // Which lessons are done, and where the next one is (the web's golden arrow).
    val done: Set<String> = if (region == "farm") profile.topics.keys
        else QuestBooks.get(region).quests.filter { profile.questDone(region, it.id) }.map { it.topic }.toSet()
    val order = if (region == "farm") FarmBook.book.quests.map { it.topic } else QuestBooks.get(region).quests.map { it.topic }
    val next = IsleMap.next(isle, order, done)

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view ->
                    try {
                        renderer = IsleRenderer(ctx, view, world, quality, onMoved = { tick++ }, onArrive = { open = it }, onError = { failed() })
                    } catch (_: Throwable) { failed() }
                }
            },
            modifier = Modifier.fillMaxSize(),
            // The view is gone for good: free every Filament object, once.
            onRelease = { renderer?.destroy() },
        )
        // Touch: a tap walks (to a landmark, or along the path); a drag pans; a pinch zooms.
        Box(Modifier.fillMaxSize().pointerInput(world) {
            awaitEachGesture {
                val down = awaitFirstDown()
                world.rig.held = true
                world.rig.stop()
                var travelled = 0f
                var many = false
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.size > 1) many = true
                    val zoom = event.calculateZoom()
                    if (zoom != 1f) world.pinch(zoom.toDouble())
                    val pan = event.calculatePan()
                    val c = event.calculateCentroid()
                    if (pan != Offset.Zero && c.isSpecified) {
                        travelled += hypot(pan.x, pan.y)
                        if (travelled > slop || many) {
                            val lens = world.lens()
                            val a = lens.ground((c.x - pan.x).toDouble(), (c.y - pan.y).toDouble())
                            val b = lens.ground(c.x.toDouble(), c.y.toDouble())
                            if (a != null && b != null) world.pan(a.x - b.x, a.z - b.z)
                        }
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                } while (event.changes.any { it.pressed })
                world.rig.held = false
                val quick = since(down.uptimeMillis) < 450
                if (!many && travelled <= slop && quick) world.tap(down.position.x.toDouble(), down.position.y.toDouble())?.let { open = it }
                tick++
            }
        })

        // Re-placed whenever the view or the hero moved (tick).
        val lens = remember(tick) { world.lens() }
        // The landmarks' names: real buttons (TalkBack reads them; ≥ 48 dp).
        for (p in isle.places) {
            val at = lens.project(P3(p.x, p.y + p.height + 0.3, p.z))
            if (!lens.onScreen(at)) continue
            val (d, n) = IsleMap.progress(p, done)
            val status = when { n == 0 -> null; d == n -> "✔"; else -> "$d/$n" }
            val isNext = next?.id == p.id
            Surface(
                onClick = { world.walkTo(p.id)?.let { open = it }; tick++ },
                color = if (isNext) Gold else Paper, shape = RoundedCornerShape(14.dp), shadowElevation = 2.dp,
                border = BorderStroke(1.dp, if (isNext) Ink.copy(alpha = .5f) else Sand),
                modifier = Modifier.semantics {
                    contentDescription = listOfNotNull(p.name, status?.let { if (it == "✔") "أنهيت دروسه" else "$d من $n دروس" }, if (isNext) "الدرس التالي هنا" else null).joinToString("، ")
                }.layout { m, c ->
                    val pl = m.measure(c.copy(minWidth = 0, minHeight = 0))
                    layout(c.maxWidth, c.maxHeight) { pl.place((at.x - pl.width / 2.0).roundToInt(), (at.y - pl.height).roundToInt()) }
                },
            ) {
                Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text((if (isNext) "⬇ " else "") + p.icon, fontSize = 16.sp)
                    Text(p.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (status != null) Text(status, style = MaterialTheme.typography.labelMedium, color = Teal)
                }
            }
        }
        // The hero, standing where the world says (a picture, kept upright like the web's sprites).
        val feet = lens.project(world.hero)
        if (lens.onScreen(feet)) SharedArt("heroes/${profile.hero.asset}", profile.hero.arabic,
            Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset {
                IntOffset(feet.x.roundToInt() - 22.dp.roundToPx(), feet.y.roundToInt() - 58.dp.roundToPx())
            }.size(44.dp, 58.dp))

        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OverlayButton("⛵ البحر", Modifier.weight(1f)) { vm.back() }
            OverlayButton("📋 قائمة الأماكن", Modifier.weight(1f)) { vm.openIslandScreen(region) }
        }
        if (open == null) Surface(color = Paper.copy(alpha = .92f), shape = RoundedCornerShape(16.dp),
            modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
            Text(next?.let { "اضغط على مكان ليمشي إليه البطل. الدرس التالي في ${it.icon} ${it.name} ✨" }
                ?: "أنهيت دروس الجزيرة كلها! زُر أيّ مكان لتراجع. 🌟",
                Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        open?.let { id -> isle.place(id)?.let { p -> PlaceCard(region, p, profile, done, vm) { open = null } } }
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

private fun since(downAt: Long) = android.os.SystemClock.uptimeMillis() - downAt

@Composable
private fun OverlayButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, color = Paper, shape = RoundedCornerShape(50), shadowElevation = 2.dp, modifier = modifier.heightIn(min = 48.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 12.dp)) {
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}

/** A place's card: its lessons, each opening in the quest screen (island → place → quest). */
@Composable
private fun PlaceCard(region: String, place: Places.Place, profile: Profile, done: Set<String>, vm: GameViewModel, close: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Surface(color = Paper, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp), shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${place.icon} ${place.name}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) { Text("✕ إغلاق") }
                }
                if (region == "farm") {
                    val quests = FarmBook.book.quests.filter { it.topic in place.topics }
                    quests.forEach { q ->
                        Text("${q.icon} ${q.title}${if (q.topic in done) "  ✔" else ""}", style = MaterialTheme.typography.titleMedium)
                    }
                    if (place.workshop) Text(if (place.id == "barn") "هنا تخزّن محاصيلك ومنتجاتك." else "هنا طلبات السفينة من منتجات مزرعتك.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { vm.openFarmPlace(IsleMap.farmPlace(place.id)) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text("ادخل ${place.name} ▶") }
                    return@Column
                }
                val book = QuestBooks.get(region)
                book.questsAt(place.id).forEach { q ->
                    val finished = q.topic in done
                    Surface(color = if (finished) Color(0xFFF3EEDF) else Color.White, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, Sand)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("${q.icon} ${q.title}", style = MaterialTheme.typography.titleMedium)
                            if (finished) Stars(profile.topics[q.topic]?.stars ?: 0)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { vm.startQuest(region, q.id) }, Modifier.heightIn(min = 48.dp).weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(if (finished) "↻ العب مجدداً" else "ابدأ ▶") }
                                if (finished) OutlinedButton(onClick = { vm.startTopic(q.topic) }, Modifier.heightIn(min = 48.dp).weight(1f)) { Text("🔁 راجع") }
                            }
                        }
                    }
                }
                Text("مسودة محتوى، بانتظار مراجعة معلّمين سوريين", color = Ink.copy(alpha = .6f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
