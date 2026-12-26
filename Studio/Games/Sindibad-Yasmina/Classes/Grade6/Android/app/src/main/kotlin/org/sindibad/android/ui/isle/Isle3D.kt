package org.sindibad.android.ui.isle

import org.sindibad.android.ui.MotionOutlinedButton
import org.sindibad.android.ui.MotionTextButton
import org.sindibad.android.ui.MotionButton
import org.sindibad.android.ui.PressSurface
import android.app.ActivityManager
import android.content.Context
import android.view.TextureView
import androidx.activity.compose.BackHandler
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import org.sindibad.android.ui.walk.HumanRig
import org.sindibad.android.ui.walk.drawHumanRig
import org.sindibad.android.ui.walk.rememberRigArt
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.draw.clipToBounds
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
import androidx.compose.ui.zIndex
import org.sindibad.android.ui.sea.MapLabel
import org.sindibad.android.ui.HapticCue
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.BottomOrigin
import org.sindibad.android.ui.gameEntrance
import org.sindibad.android.ui.LocalGameHaptics
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.content.Places
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.domain.FarmBook
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.islands
import org.sindibad.android.domain.isle.IsleMap
import org.sindibad.android.ui.sea.bestStars
import org.sindibad.android.ui.sea.maxStars
import org.sindibad.android.ui.opening.OutlinedWebText
import org.sindibad.android.domain.isle.IsleWorld
import org.sindibad.android.domain.isle.P3
import org.sindibad.android.domain.isle.Quality
import org.sindibad.android.domain.quest.questDone
import org.sindibad.android.ui.GameHudBottomInsets
import org.sindibad.android.ui.GameHudTopInsets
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
 * Tap to walk. Drag and pinch move the camera.
 * The lesson list provides direct access on devices using touch exploration.
 */
@Composable
fun Isle3D(region: String, profile: Profile, vm: GameViewModel, onSettings: () -> Unit, onFailed: () -> Unit) {
    val isle = remember(region) { Places.of(region) } ?: run { LaunchedEffect(Unit) { onFailed() }; return }
    val calm = profile.preferences.calm
    val quality = rememberQuality(calm)
    val world = remember(region, calm) { IsleWorld(isle, calm) }
    var lens by remember(world) { mutableStateOf(world.lens()) }
    var hero by remember(world) { mutableStateOf(world.hero) }
    var gait by remember(world) { mutableDoubleStateOf(0.0) }
    var strideWeight by remember(world) { mutableDoubleStateOf(0.0) }
    var elapsed by remember(world) { mutableDoubleStateOf(0.0) }
    val heroRig = remember(profile.hero) { HumanRig.hero(profile.hero.asset) }
    val rigArt = rememberRigArt(listOf(heroRig.name))
    var nearby by remember(world) { mutableStateOf(world.nearestInteraction()) }
    fun refreshView() {
        lens = world.lens()
        hero = world.hero
        nearby = world.nearestInteraction()
        gait = world.stride
    }
    var open by rememberSaveable(region) { mutableStateOf<String?>(null) }
    val haptics by rememberUpdatedState(LocalGameHaptics.current)
    fun arrive(id: String) {
        haptics.play(HapticCue.Success)
        open = id
    }
    var renderer by remember { mutableStateOf<IsleRenderer?>(null) }
    val failed by rememberUpdatedState(onFailed)
    BackHandler(open != null) { open = null }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val slop = LocalViewConfiguration.current.touchSlop

    // Which lessons are done, and where the next one is (the web's golden arrow).
    val done: Set<String> = if (region == "farm") profile.topics.keys
        else QuestBooks.get(region).quests.filter { profile.questDone(region, it.id) }.map { it.topic }.toSet()
    val order = if (region == "farm") FarmBook.book.quests.map { it.topic } else QuestBooks.get(region).quests.map { it.topic }
    val next = IsleMap.next(isle, order, done)
    val island = islands.first { it.id == region }

    Box(Modifier.fillMaxSize().clipToBounds()) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { view ->
                    try {
                        renderer = IsleRenderer(ctx, view, world, quality, onMoved = { time, blend ->
                            refreshView()
                            elapsed = time
                            strideWeight = blend
                        }, onArrive = ::arrive, onError = { failed() })
                    } catch (_: Throwable) { failed() }
                }
            },
            modifier = Modifier.fillMaxSize(),
            // The view is gone for good: free every Filament object, once.
            onRelease = { renderer?.destroy() },
        )
        // A short tap sets a destination. Only a drag or pinch moves the camera.
        Box(Modifier.fillMaxSize().pointerInput(world) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val rig = world.rig
                rig.beginDrag()
                var travelled = 0f
                var many = false
                var lastMotion = down.uptimeMillis
                var endTime = lastMotion
                try {
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1) many = true
                        endTime = event.changes.maxOfOrNull { it.uptimeMillis } ?: endTime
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
                                if (a != null && b != null)
                                    world.pan(a.x - b.x, a.z - b.z, (endTime - lastMotion) / 1000.0)
                            }
                            lastMotion = endTime
                        }
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    } while (event.changes.any { it.pressed })
                } finally {
                    rig.endDrag(if (many) 1.0 else (endTime - lastMotion) / 1000.0)
                }
                val quick = since(down.uptimeMillis) < 450
                if (!many && travelled <= slop && quick && open == null) {
                    val place = world.tap(down.position.x.toDouble(), down.position.y.toDouble())
                    haptics.play(HapticCue.Move)
                    place?.let(::arrive)
                    refreshView()
                }
            }
        })

        // Read the animated projection during placement so the HUD stays out of the frame loop.
        for (place in isle.places) {
            val (completed, count) = IsleMap.progress(place, done)
            val earned = place.topics.sumOf { profile.topics[it]?.stars ?: 0 }
            val label = buildString {
                if (next?.id == place.id) append("↓ ")
                append(place.name)
                if (count > 0) append("  ★ $earned/${count * 3}")
                if (count > 0 && completed == count) append(" ✓")
            }
            MapLabel(label, position = {
                val current = lens
                val projected = current.project(P3(place.x, place.y + place.height + .3, place.z))
                if (current.onScreen(projected)) Offset(projected.x.toFloat(), projected.y.toFloat()) else Offset.Unspecified
            }, selected = next?.id == place.id) {
                if (open == null) {
                    haptics.play(HapticCue.Move)
                    world.walkTo(place.id)?.let(::arrive)
                    refreshView()
                }
            }
        }

        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsPadding(GameHudTopInsets).padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OverlayButton("⌂", Modifier.semantics { contentDescription = "القائمة الرئيسية" }, vm::goHome)
                OverlayButton("⛵ البحر", Modifier.weight(1f), vm::back)
                OverlayButton("📋 الدروس", Modifier.weight(1f)) { vm.openIslandScreen(region) }
                OverlayButton("⚙", Modifier.semantics { contentDescription = "الإعدادات" }, onSettings)
            }
            OutlinedWebText("${isle.title}  ★ ${island.bestStars(profile)}/${island.maxStars()}", 16.sp, Color.White, 5.dp)
        }
        if (open == null) {
            Column(Modifier.align(Alignment.BottomEnd).windowInsetsPadding(GameHudBottomInsets).padding(12.dp),
                horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val place = nearby
                if (place != null) OverlayButton("تفاعل · ${place.name}") {
                    world.cancelRoute()
                    arrive(place.id)
                }
                else if (next != null) OutlinedWebText("${next.icon} ${next.name}", 14.sp, Color.White, 4.dp)
            }
        }
        GamePanelValue(open, Modifier.align(Alignment.BottomCenter).zIndex(4f), BottomOrigin) { id ->
            isle.place(id)?.let { PlaceCard(region, it, profile, done, vm) { open = null } }
        }
        val heroModifier = Modifier.zIndex(3f).align(AbsoluteAlignment.TopLeft).absoluteOffset {
            val current = lens
            val feet = current.project(hero)
            if (!current.onScreen(feet)) IntOffset(-256.dp.roundToPx(), -256.dp.roundToPx())
            else IntOffset(feet.x.roundToInt() - 36.dp.roundToPx(), feet.y.roundToInt() - 65.dp.roundToPx())
        }.size(72.dp, 70.dp)
        if (heroRig.name in rigArt) Canvas(heroModifier) {
            val feet = lens.project(hero)
            val ahead = lens.project(hero + P3(kotlin.math.sin(world.heading), 0.0, kotlin.math.cos(world.heading)))
            val dx = (ahead.x - feet.x).toFloat()
            val dy = (ahead.y - feet.y).toFloat()
            val length = hypot(dx, dy).coerceAtLeast(.01f)
            drawHumanRig(rigArt, heroRig, Offset(size.width / 2, size.height - 5.dp.toPx()),
                64.dp.toPx(), if (dx > 0) -1 else 1, gait, strideWeight, elapsed,
                axis = Offset(dx / length, dy / length), calm = calm)
        } else SharedArt("heroes/${profile.hero.asset}", profile.hero.arabic, heroModifier)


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
    PressSurface(onClick = onClick, color = Paper, shape = RoundedCornerShape(50), shadowElevation = 2.dp, modifier = modifier.heightIn(min = 48.dp).gameEntrance()) {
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
                    MotionTextButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) { Text("✕ إغلاق") }
                }
                if (region == "farm") {
                    val quests = FarmBook.book.quests.filter { it.topic in place.topics }
                    quests.forEach { q ->
                        Text("${q.icon} ${q.title}${if (q.topic in done) "  ✔" else ""}", style = MaterialTheme.typography.titleMedium)
                    }
                    if (place.workshop) Text(if (place.id == "barn") "هنا تخزّن محاصيلك ومنتجاتك." else "هنا طلبات السفينة من منتجات مزرعتك.", style = MaterialTheme.typography.bodyMedium)
                    MotionButton(onClick = { vm.openFarmPlace(IsleMap.farmPlace(place.id)) }, Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
                                MotionButton(onClick = { vm.startQuest(region, q.id) }, Modifier.heightIn(min = 48.dp).weight(1f),
                                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)) { Text(if (finished) "↻ العب مجدداً" else "ابدأ ▶") }
                                if (finished) MotionOutlinedButton(onClick = { vm.startTopic(q.topic) }, Modifier.heightIn(min = 48.dp).weight(1f)) { Text("🔁 راجع") }
                            }
                        }
                    }
                }
                Text("مسودة محتوى، بانتظار مراجعة معلّمين سوريين", color = Ink.copy(alpha = .6f), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
