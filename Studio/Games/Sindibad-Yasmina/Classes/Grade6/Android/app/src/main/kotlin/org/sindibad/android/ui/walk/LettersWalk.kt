package org.sindibad.android.ui.walk

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.graphics.LinearGradient
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.runtime.saveable.rememberSaveable
import org.sindibad.android.ui.StageViewport
import org.sindibad.android.ui.Sea
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import org.sindibad.android.ui.GameAlert
import org.sindibad.android.ui.MotionTextButton
import org.sindibad.android.ui.TypedNarration
import org.sindibad.android.ui.gameMotion
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.walk.*
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.ui.ArabicFont
import org.sindibad.android.ui.TypedSpeech
import org.sindibad.android.ui.DialogueHum
import org.sindibad.android.ui.SpeechTrail
import org.sindibad.android.ui.smoothMotion
import org.sindibad.android.ui.speechEntrance
import androidx.compose.ui.graphics.TransformOrigin
import org.sindibad.android.ui.GameHudBottomInsets
import org.sindibad.android.ui.GamePanel
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.BottomOrigin
import org.sindibad.android.ui.gameEntrance
import org.sindibad.android.ui.HapticCue
import org.sindibad.android.ui.LocalGameHaptics
import org.sindibad.android.ui.sea.bestStars
import org.sindibad.android.ui.sea.maxStars
import org.sindibad.android.domain.islands
import org.sindibad.android.ui.GameHudTopInsets
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.opening.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.roundToInt

private data class Camera(val center: Spot, val tile: Float, val bounds: Size) {
    fun world(at: Offset) = Spot(center.x + (at.x - bounds.width / 2) / tile, center.y + (at.y - bounds.height / 2) / tile)
    fun point(at: Spot) = Offset(((at.x - center.x) * tile + bounds.width / 2).toFloat(),
        ((at.y - center.y) * tile + bounds.height / 2).toFloat())
}

// Expand the sea once on the asset loader thread. Only repeat the outermost water
// texel, so the beach, dock and bridge can never be reflected beyond the map.
private const val SEA_MARGIN = 192
private fun extendSea(source: Bitmap): Bitmap {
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
    return ocean
}

private fun camera(at: Spot, size: Size, tile: Float, island: WalkIsland): Camera {
    // Allow the coastline itself, and the pennant above it, to reach the viewport centre.
    val center = Spot(at.x.coerceIn(0.0, island.columns.toDouble()),
        (at.y - .5).coerceIn(-4.0, island.rows.toDouble()))
    return Camera(center, tile, size)
}

private sealed interface Target {
    val pos: Spot
    data class Person(val p: WalkPerson) : Target { override val pos get() = p.at.spot() }
    data class Sign(val p: WalkSign) : Target { override val pos get() = p.at.spot() }
    data class Find(val p: WalkFind) : Target { override val pos get() = p.at.spot() }
    data class Chest(val p: WalkChest) : Target { override val pos get() = p.at.spot() }
    data class Monument(override val pos: Spot) : Target
}
private data class Dialogue(val speaker: String, val lines: List<String>, val yes: String? = null, val no: String? = null,
                            val actor: String? = null, val done: (() -> Unit)? = null)
private data class FrameSprite(val name: String, val at: Spot, val person: WalkPerson? = null, val pose: ResidentPose? = null)
private data class KeyAward(val glyph: String, val origin: Spot, val title: String, val message: String)
private const val INTERACT_DISTANCE = 1.8
private const val WALK_SPEED = 3.2

@Composable
internal fun LettersWalk(profile: Profile, vm: GameViewModel, onSettings: () -> Unit) {
    val island = remember { lettersIsland }
    val context = LocalContext.current.applicationContext
    val bitmaps by produceState<Map<String, ImageBitmap>>(emptyMap(), island.id) {
        val names = island.artwork.keys + "ground-arabic"
        value = withContext(Dispatchers.IO) {
            names.associateWith { name ->
                val bitmap = requireNotNull(context.assets.open("png/walk/$name.png").use(BitmapFactory::decodeStream))
                if (name == "ground-arabic") extendSea(bitmap).asImageBitmap() else bitmap.asImageBitmap()
            }
        }
    }
    val progress by rememberUpdatedState(island.restored(profile.lettersWalk))
    val currentProfile by rememberUpdatedState(profile)
    val audio = LocalGameAudio.current
    val haptics by rememberUpdatedState(LocalGameHaptics.current)
    val measurer = rememberTextMeasurer(cacheSize = 32)
    var stick by remember { mutableStateOf(Offset.Zero) }
    var position by remember { mutableStateOf(vm.lettersPosition() ?: island.spawn.spot()) }
    val residents = remember(island) { ResidentWalks(island).also { it.makeRoom(position, progress) } }
    var residentPoses by remember(residents) { mutableStateOf(residents.snapshot()) }
    var direction by remember { mutableStateOf(1) }
    var facing by remember { mutableStateOf(WalkFacing.Front) }
    var step by remember { mutableDoubleStateOf(0.0) }
    var walking by remember { mutableStateOf(false) }
    var flightTime by remember { mutableDoubleStateOf(0.0) }
    var stride by remember { mutableDoubleStateOf(0.0) }
    var velocity by remember { mutableStateOf(Spot(0.0, 0.0)) }
    var axis by remember { mutableStateOf(Offset(1f, 0f)) }
    var cameraAt by remember { mutableStateOf(position) }
    var manualCamera by remember { mutableStateOf(false) }
    var counterCenter by remember { mutableStateOf(Offset.Unspecified) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    val bird = remember { HudhudMotion(position) }
    var birdPose by remember { mutableStateOf(bird.pose) }
    val calm = profile.preferences.calm
    val language = LocalWebLanguage.current
    val monumentAt = remember(island) { island.objects.first { it.kind == "monument" }.at.spot() }
    // The flag is above the sprite's foot. The camera also lifts its target by half a tile.
    val flagFocus = monumentAt + Spot(0.0, .5 - island.artwork.getValue("prop-monument").height * 1.16)
    var previousLetters by remember { mutableStateOf(progress.letters) }
    var previousMonument by remember { mutableStateOf(progress.monument) }
    var flagProgress by remember { mutableFloatStateOf(if (progress.monument) 1f else 0f) }
    var award by remember { mutableStateOf<KeyAward?>(null) }
    var awardFlight by remember { mutableFloatStateOf(1f) }
    var keyTip by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun keyExplanation(): Pair<String, String> {
        val earned = island.tokens.count { it in progress.letters }
        return if (progress.monument) language.copy("🗝️ مفتاح الحروف", "🗝️ Letters key") to
            language.copy("أكملتَ جزيرة الحروف! عُد إلى السفينة لتبحر إلى جزيرة جديدة.", "Letters Island is complete! Return to your ship to visit another island.")
        else language.copy("🗝️ مفتاح الحروف", "🗝️ Letters key") to
            language.copy("جمعتَ $earned من ${island.tokens.size} أحرف ذهبية. كل حرف جزء من المفتاح. اجمعها من أهل الجزيرة، ثم ضعها على نُصب العلم في الشمال لتحصل على المفتاح.", "You have $earned of ${island.tokens.size} golden letters. Each is part of the key. Earn them from the villagers, then place all eight in the monument to the north to receive the key.")
    }
    LaunchedEffect(progress.letters, progress.monument) {
        val gained = island.tokens.firstOrNull { it in progress.letters && it !in previousLetters }
        val completed = progress.monument && !previousMonument
        previousLetters = progress.letters
        previousMonument = progress.monument
        if (completed) {
            val info = keyExplanation()
            val authored = island.monument.reward
            award = KeyAward(authored?.icon ?: "🗝️", monumentAt + Spot(0.0, -1.4),
                language.copy(authored?.title ?: info.first, "Letters key"), language.copy(authored?.text ?: info.second, info.second))
            awardFlight = 0f
            audio.celebrate()
            haptics.play(HapticCue.Success)
            gameMotion(if (calm) 650 else 1600) { flagProgress = it }
            gameMotion(if (calm) 500 else 1000) { awardFlight = it }
            award?.let { keyTip = it.title to it.message }
            award = null
        } else if (gained != null) {
            val giver = island.people.firstOrNull { it.quest?.letter == gained }
            val from = giver?.let { residentPoses[it.id]?.at } ?: position
            val info = keyExplanation()
            award = KeyAward(gained, from + Spot(0.0, -1.0),
                language.copy("حرف ذهبي «$gained»", "Golden letter $gained"), info.second)
            awardFlight = 0f
            audio.answer(true)
            haptics.play(HapticCue.Success)
            gameMotion(if (calm) 450 else 1150) { awardFlight = it }
            award?.let { keyTip = it.title to it.message }
            award = null
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var dialogue by remember { mutableStateOf<Dialogue?>(null) }
    var line by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var lineDone by remember { mutableStateOf(false) }
    val nickname = profile.name
    val message = remember(dialogue, line, nickname) {
        dialogue?.lines?.getOrNull(line)?.replace("{name}", nickname)?.replace("<br>", "\n")
            ?.replace(Regex("<[^>]+>"), "").orEmpty()
    }
    val speaker = dialogue?.takeIf { it.actor != null || it.speaker == "هُدهُد" }?.speaker
    key(dialogue, line) {
        DialogueHum(speaker, message, active = !revealed, greeting = line == 0 && dialogue?.actor != null)
    }
    var log by remember { mutableStateOf(false) }
    var fitting by rememberSaveable { mutableStateOf(false) }
    var visiting by rememberSaveable(profile.id) { mutableStateOf<String?>(null) }
    val sideJob = LettersJob.entries.firstOrNull { it.resident == visiting && it.host.quest == null }
    if (sideJob != null) {
        BackHandler { visiting = null }
        Box(Modifier.fillMaxSize().background(Sea).safeDrawingPadding()) {
            StageViewport(Screen.Lesson, Modifier.fillMaxSize()) {
                ShoreVisit(sideJob, profile.hero, onSettings) { visiting = null }
            }
        }
        return
    }
    BackHandler(log || dialogue != null) { if (log) log = false else dialogue = null }
    val bridge = remember(island) { island.puzzles.single { it.id == "word-bridge" } }
    var stones by remember(bridge) { mutableStateOf(bridge.deal()) }
    var bridgeStep by remember(bridge) { mutableIntStateOf(0) }
    var touchedStone by remember(bridge) { mutableStateOf<WalkStone?>(null) }
    var bridgeWon by remember(bridge) { mutableStateOf(false) }
    val bridgeSolved = bridgeWon || bridge.id in progress.puzzles
    val arrivedPearls = remember(profile.id) { mutableSetOf<Int>() }
    val nextPerson = remember(progress.rewarded) { island.nextPerson(progress) }
    val targets = remember(island, progress.items, progress.chests, nextPerson) {
        island.people.filter { island.canTalk(it, progress) }.map { Target.Person(it) } + island.signs.map { Target.Sign(it) } +
            island.finds.filterNot { it.id in progress.items }.map { Target.Find(it) } +
            island.chests.filterNot { it.id in progress.chests }.map { Target.Chest(it) } +
            island.objects.filter { it.kind == "monument" }.map { Target.Monument(it.at.spot()) }
    }
    fun targetPosition(target: Target): Spot =
        if (target is Target.Person) residentPoses.getValue(target.p.id).at else target.pos

    val nearby by remember(targets) { derivedStateOf {
        targets.minByOrNull { targetPosition(it).distance(position) }
            ?.takeIf { targetPosition(it).distance(position) < INTERACT_DISTANCE }
    } }

    fun show(dialog: Dialogue) {
        stick = Offset.Zero
        line = 0
        revealed = false
        lineDone = false
        dialogue = dialog
    }
    fun advance(accept: Boolean = true) {
        val current = dialogue ?: return
        if (accept && !lineDone && !revealed) {
            revealed = true
        } else if (accept && line < current.lines.lastIndex) {
            revealed = false
            lineDone = false
            line++
        } else {
            dialogue = null
            if (accept) current.done?.invoke()
        }
    }
    fun collected() {
        island.pearls.forEachIndexed { i, pearl ->
            if (i !in progress.pearls && i !in arrivedPearls && pearl.spot().distance(position) < .55) {
                arrivedPearls += i; vm.collectLettersPearl(i)
                haptics.play(HapticCue.Success)
                audio.playSamples(JourneySound.tap)
            }
        }
    }
    var bridgeReady by rememberSaveable(profile.id) { mutableStateOf(false) }
    var bridgePreview by rememberSaveable(profile.id) { mutableStateOf(false) }
    fun stepOnBridge(): Boolean {
        if (bridgeWon || bridge.id in progress.puzzles) return true
        val stone = stones.firstOrNull { it.enteredFrom(position) }
        if (stone == touchedStone) return true
        touchedStone = stone
        if (stone == null || (stone.correct && stone.row < bridgeStep)) return true
        if (!bridgeReady) {
            position = bridge.reset.spot()
            touchedStone = null
            stick = Offset.Zero
            velocity = Spot(0.0, 0.0)
            bridgePreview = true
            return false
        }
        if (!stone.correct || stone.row != bridgeStep) {
            position = bridge.reset.spot()
            touchedStone = null
            bridgeStep = 0
            stones = bridge.deal()
            vm.saveLettersPosition(position)
            haptics.play(HapticCue.Error)
            show(Dialogue("هُدهُد", listOf(bridge.fail)))
            return false
        }
        bridgeStep++
        if (bridgeStep == bridge.rows.size) {
            bridgeWon = true
            vm.solveLettersPuzzle(bridge.id)
            vm.saveLettersPosition(position)
            haptics.play(HapticCue.Success)
            show(Dialogue("هُدهُد", listOf(bridge.done)))
            return false
        }
        return true
    }
    fun collectReward(person: WalkPerson, quest: WalkQuest) {
        show(Dialogue(person.name, quest.done, actor = person.id, done = { vm.claimLettersQuest(person.id) }))
    }
    fun interact(target: Target) {
        when (target) {
            is Target.Person -> {
                val p = target.p
                if (!island.canTalk(p, progress) || targetPosition(target).distance(position) >= INTERACT_DISTANCE) return
                val q = p.quest
                if (q == null) {
                    show(Dialogue(p.name, p.talk + LettersJob.entries.first { it.resident == p.id }.invitation, "هيّا بنا!", "لاحقاً", p.id) {
                        stick = Offset.Zero
                        velocity = Spot(0.0, 0.0)
                        vm.saveLettersPosition(position)
                        visiting = p.id
                    })
                }
                else if (p.id !in progress.rewarded && (currentProfile.topics[q.topic]?.stars ?: 0) > 0) collectReward(p, q)
                else if (q.fetch != null && q.fetch !in progress.items) show(Dialogue(p.name, q.intro, actor = p.id))
                else show(Dialogue(p.name, if (p.id in progress.rewarded) q.after else listOf(LettersJob.forTopic(q.topic)?.invitation ?: q.intro.last()), q.accept, q.decline, p.id) {
                    vm.saveLettersPosition(position)
                    vm.startLettersLesson(p.id, q.topic)
                })
            }
            is Target.Sign -> {
                val lines = island.puzzles.firstOrNull { it.id == target.p.puzzle }?.intro ?: listOf(target.p.text)
                show(Dialogue("📜 لافتة", lines))
            }
            is Target.Find -> show(Dialogue("${target.p.icon} ${target.p.name}", target.p.lines, done = { vm.collectLettersFind(target.p.id) }))
            is Target.Chest -> if (target.p.id != "garden-chest" || bridgeWon || bridge.id in progress.puzzles)
                show(Dialogue("🦪 ${target.p.pearls} لؤلؤات!", listOf("كنز صغير مخبّأ! اللآلئ تُزيّن سفينتك."), done = { vm.openLettersChest(target.p.id) }))
            else show(Dialogue(bridge.title, bridge.intro))
            is Target.Monument -> when {
                progress.monument -> show(Dialogue(island.monument.name, listOf(island.monument.complete)))
                island.tokens.all { it in progress.letters } ->
                    show(Dialogue(island.monument.name, listOf("عُد إلى النقش. هل تُثبّت الحروف الثمانية في الحجر وترفع الراية؟"),
                        "أركّب الحروف", "لاحقاً", done = { fitting = true }))
                else -> show(Dialogue(island.monument.name, listOf(island.monument.partial.replace("{n}", progress.letters.size.toString()), island.monument.hint)))
            }
        }
    }
    LaunchedEffect(profile.topics, profile.completedSessions) {
        val who = vm.returnedLettersNpc()?.let { id -> island.people.firstOrNull { it.id == id } }
        val quest = who?.quest
        if (who != null && quest != null && island.canTalk(who, progress)) {
            if ((profile.topics[quest.topic]?.stars ?: 0) > 0 && who.id !in progress.rewarded) collectReward(who, quest)
            else if ((profile.topics[quest.topic]?.plays ?: 0) > 0 && (profile.topics[quest.topic]?.stars ?: 0) == 0)
                show(Dialogue(who.name, quest.retry, actor = who.id))
        }
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var needsSave = false
            try {
                var previous = withFrameNanos { it }
                while (true) withFrameNanos { now ->
                    val dt = ((now - previous) / 1e9).coerceIn(0.0, .05)
                    previous = now
                    val input = if (dialogue == null && !log && !fitting && !bridgePreview && keyTip == null) stick else Offset.Zero
                    if (input != Offset.Zero) manualCamera = false
                    val target = Spot(input.x * WALK_SPEED, input.y * WALK_SPEED)
                    velocity = if (dialogue != null || log || fitting || bridgePreview || keyTip != null) Spot(0.0, 0.0)
                    else smoothSpot(velocity, target, dt, if (input == Offset.Zero) 15.0 else 9.0)
                    val from = position
                    val x = Spot(from.x + velocity.x * dt, from.y)
                    val horizontal = if (residents.canWalk(x, progress)) x else from
                    val y = Spot(horizontal.x, horizontal.y + velocity.y * dt)
                    val to = if (residents.canWalk(y, progress)) y else horizontal
                    val distance = from.distance(to)
                    walking = distance > .00025 && dt > 0
                    val actual = if (walking) Spot((to.x - from.x) / dt, (to.y - from.y) / dt) else Spot(0.0, 0.0)
                    if (walking) {
                        position = to
                        if (abs(to.x - from.x) > .0001) direction = if (to.x > from.x) -1 else 1
                        facing = facing.fromMovement(to.x - from.x, to.y - from.y)
                        axis = Offset(((to.x - from.x) / distance).toFloat(), ((to.y - from.y) / distance).toFloat())
                        step += distance * 3.7
                        needsSave = true
                        collected()
                        if (!stepOnBridge()) {
                            walking = false
                            velocity = Spot(0.0, 0.0)
                        }
                    } else if (needsSave) {
                        vm.saveLettersPosition(position)
                        needsSave = false
                    }
                    if (residents.advance(dt, progress, position, dialogue != null || log || fitting || bridgePreview || keyTip != null, calm)) {
                        residentPoses = residents.snapshot()
                    }
                    flightTime += dt
                    stride += ((if (walking) (distance / dt / WALK_SPEED).coerceIn(0.0, 1.0) else 0.0) - stride) * (1 - exp(-dt * 10))
                    if (!manualCamera) cameraAt = smoothSpot(cameraAt, position, dt, 4.5)
                    birdPose = bird.advance(dt, position, actual, direction) { at ->
                        island.tile(at) !in "~w" && residents.canWalk(at, progress)
                    }
                }
            } finally {
                if (needsSave) vm.saveLettersPosition(position)
                stick = Offset.Zero
                velocity = Spot(0.0, 0.0)
                walking = false
            }
        }
    }
    val onTap by rememberUpdatedState<(Spot) -> Unit> { at ->
        if (dialogue == null && !log) {
            targets.minByOrNull { targetPosition(it).distance(at) }
                ?.takeIf { targetPosition(it).distance(at) < .85 && targetPosition(it).distance(position) < INTERACT_DISTANCE }
                ?.let(::interact)
        }
    }

    val fixed = remember(island) {
        island.objects.map { FrameSprite("prop-${it.kind}", it.at.spot()) } +
            island.signs.map { FrameSprite("prop-sign", it.at.spot()) }
    }
    val floor = remember(fixed) { fixed.filter { island.artwork.getValue(it.name).flat } }
    val upright = remember(fixed, profile.lettersWalk.chests) {
        val chests = island.chests.map {
            FrameSprite(if (it.id in profile.lettersWalk.chests) "prop-chestOpen" else "prop-chest", it.at.spot())
        }
        (fixed.filterNot { island.artwork.getValue(it.name).flat } + chests).sortedBy { it.at.y }
    }
    val movingUpright by remember(upright) { derivedStateOf {
        (upright + island.people.map { person ->
            val pose = residentPoses.getValue(person.id)
            FrameSprite("npc-${person.id}", pose.at, person, pose)
        }).sortedBy { it.at.y }
    } }
    val hero = remember(profile.hero) { "hero-${profile.hero.asset}" }
    val heroRig = remember(profile.hero) { HumanRig.hero(profile.hero.asset) }
    val residentRigs = remember(island) { island.people.associate { it.id to HumanRig.resident(it) } }
    val rigArt = rememberRigArt(listOf(hero, "hudhud", "prop-fountain-base") + residentRigs.values.map { it.name })
    val roosts = remember(fixed) {
        val palms = fixed.filter { it.name == "prop-palm" }
        palms.filterIndexed { i, _ -> i % 4 == 0 }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF2B8FBF)).clipToBounds()) {
        val baseTileDp = (maxWidth.value / 9).coerceIn(40f, 64f).dp
        val tileDp = baseTileDp * zoom
        val density = androidx.compose.ui.platform.LocalDensity.current
        val baseTile = with(density) { baseTileDp.toPx() }
        val tile = baseTile * zoom
        if (bitmaps.isEmpty()) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Gold)
        else Canvas(Modifier.fillMaxSize().pointerInput(island, baseTile) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var dragging = false
                var multiple = false
                val viewport = Size(size.width.toFloat(), size.height.toFloat())
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val fingers = event.changes.count { it.pressed }
                    if (fingers >= 2) multiple = true
                    if (event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop }) dragging = true
                    if ((dragging || multiple) && fingers > 0 && dialogue == null && !log && !fitting && !bridgePreview && keyTip == null) {
                        val centroid = event.calculateCentroid(useCurrent = false)
                        if (centroid.isSpecified) {
                            val old = camera(cameraAt, viewport, baseTile * zoom, island)
                            val focus = old.world(centroid)
                            val pan = event.calculatePan()
                            if (fingers >= 2) zoom = (zoom * event.calculateZoom()).coerceIn(.72f, 1.8f)
                            val nextTile = baseTile * zoom
                            val pixel = centroid + pan
                            val goal = Spot(focus.x - (pixel.x - viewport.width / 2) / nextTile,
                                focus.y - (pixel.y - viewport.height / 2) / nextTile + .5)
                            val clamped = camera(goal, viewport, nextTile, island)
                            cameraAt = clamped.center + Spot(0.0, .5)
                            manualCamera = true
                        }
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
                if (!multiple && !dragging) onTap(camera(cameraAt, viewport, baseTile * zoom, island).world(down.position))

            }
        }) {
            val at = position
            val cam = camera(cameraAt, size, tile, island)
            val sprites = bitmaps
            val ground = sprites.getValue("ground-arabic")
            val origin = cam.point(Spot(0.0, 0.0))
            val margin = tile * island.columns * SEA_MARGIN / (ground.width - SEA_MARGIN * 2)
            drawImage(ground, dstOffset = (origin - Offset(margin, margin)).rounded(), dstSize =
                IntSize((island.columns * tile + 2 * margin).roundToInt(), (island.rows * tile + 2 * margin).roundToInt()))
            for (stone in stones) {
                val p = cam.point(stone.at)
                if (p.x < -tile || p.x > size.width + tile || p.y < -tile || p.y > size.height + tile) continue
                val top = p - Offset(.46f * tile, .32f * tile)
                val extent = Size(.92f * tile, .64f * tile)
                drawOval(Color(0x40002846), top + Offset(0f, .12f * tile), extent)
                drawOval(if (bridgeSolved || (stone.correct && stone.row < bridgeStep)) Color(0xFFFFE28A) else Color(0xFFD8CDB8), top, extent)
                drawOval(Ink, top, extent, style = Stroke(2.5.dp.toPx()))
                if (!bridgeSolved) {
                    val layout = measurer.measure(stone.word, TextStyle(fontFamily = ArabicFont, fontWeight = FontWeight.Bold, fontSize = (tileDp.value * .24f).sp))
                    drawText(layout, color = Ink, topLeft = p - Offset(layout.size.width / 2f, layout.size.height / 2f))
                }
            }
            val gate = island.objects.firstOrNull { it.kind == "gate" }
            val open = gate != null && island.gateOpen(gate, progress)
            val time = flightTime
            val rhythm = if (calm) .48 else 1.0
            val actor = dialogue?.actor
            val talking = dialogue != null && !lineDone && !revealed
            fun draw(entry: FrameSprite) {
                if (entry.name == "prop-gate" && open) return
                val spec = island.artwork.getValue(entry.name)
                val anchor = cam.point(entry.at)
                if (anchor.x < -4 * tile || anchor.x > size.width + 4 * tile ||
                    anchor.y < -tile || anchor.y > size.height + 5 * tile) return
                val phase = time * 2.1 + entry.at.x * .8 + entry.at.y
                val npc = entry.person
                val pose = entry.pose
                val speaking = npc != null && npc.id == actor && talking
                if (npc != null && entry.name in rigArt) {
                    val style = residentRigs.getValue(npc.id)
                    drawHumanRig(rigArt, style, anchor, (spec.height * tile).toFloat(),
                        pose?.direction ?: 1, pose?.stride ?: 0.0, if (pose?.moving == true) .78 else 0.0,
                        time + npc.id.hashCode() % 17, talking = speaking, calm = calm)
                } else {
                    val tilt = when (entry.name) {
                        "prop-palm" -> treeSway(time, entry.at, rhythm)
                        "prop-bush" -> (2.2 * rhythm * sin(phase)).toFloat()
                        else -> 0f
                    }
                    withTransform({ if (tilt != 0f) rotate(tilt, anchor) }) {
                        val art = if (entry.name == "prop-fountain") rigArt["prop-fountain-base"] ?: sprites.getValue(entry.name)
                            else sprites.getValue(entry.name)
                        sprite(art, cam, spec, entry.at, 0f)
                    }
                    if (entry.name == "prop-fountain" && "prop-fountain-base" in rigArt)
                        fountainWater(anchor, (spec.height * tile).toFloat(), time, calm)
                    if (entry.name == "prop-monument")
                        monumentReward(anchor, (spec.height * tile).toFloat(), island.tokens, flagProgress, time, measurer, calm)
                }
                if (npc != null) {
                    val person = npc
                    if (person.quest != null && person.id !in progress.rewarded && island.canTalk(person, progress)) {
                        val mark = cam.point(Spot(entry.at.x, entry.at.y - 1.9)) - Offset(0f, (tile * .037 * sin(phase)).toFloat())
                        drawCircle(Ink, 8.dp.toPx(), mark)
                        drawCircle(Gold, 6.5.dp.toPx(), mark)
                        drawLine(Ink, mark - Offset(0f, 4.dp.toPx()), mark, strokeWidth = 2.dp.toPx())
                        drawCircle(Ink, 1.dp.toPx(), mark + Offset(0f, 3.dp.toPx()))
                    }
                }
            }
            floor.forEach(::draw)
            island.pearls.forEachIndexed { i, p ->
                if (i !in progress.pearls && i !in arrivedPearls) {
                    val center = cam.point(p.spot())
                    drawCircle(Color(0xCC564039), tile * .12f, center)
                    drawCircle(Color(0xFFFFEBC2), tile * .095f, center - Offset(1f, 1f))
                }
            }
            fun drawHero() {
                val anchor = cam.point(at)
                val spec = island.artwork.getValue(hero)
                if (hero in rigArt) {
                    drawHumanRig(rigArt, heroRig, anchor, (spec.height * tile).toFloat(),
                        direction, step, stride, time, axis = axis, calm = calm, facing = facing)
                } else sprite(sprites.getValue(hero), cam, spec, at, 0f)
            }
            var drewHero = false
            for (entry in movingUpright) {
                if (!drewHero && entry.at.y > at.y) { drawHero(); drewHero = true }
                draw(entry)
            }
            if (!drewHero) drawHero()
            roosts.forEachIndexed { i, tree -> gull(cam, tree.at, time, i, rhythm) }
            val helper = birdPose
            if ("hudhud" in rigArt && "hudhud-wing" in rigArt) {
                drawHudhudRig(rigArt, cam.point(helper.at), (helper.altitude * tile).toFloat(),
                    tile * .57f, helper.direction, helper.flight, time, helper.bank, helper.hop * tile)
            } else sprite(sprites.getValue("hudhud"), cam, island.artwork.getValue("hudhud"),
                Spot(helper.at.x, helper.at.y - helper.altitude), 0f)
            // During the flag raising, let the player see the flag first, then send the key to its counter.
            award?.takeIf { !progress.monument || flagProgress >= 1f }?.let { token ->
                goldenTokenFlight(token.glyph, cam.point(token.origin), counterCenter, awardFlight, measurer, calm)
            }
        }
        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(GameHudTopInsets).padding(top = 54.dp, start = 12.dp, end = 12.dp).gameEntrance(),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val home = wc("القائمة الرئيسية", "Main menu")
                WebButton("⌂", Modifier.semantics { contentDescription = home }, kind = WebButtonStyle.Round,
                    fontSize = 21.sp, onClick = vm::goHome)
                WebButton("⛵", kind = WebButtonStyle.Round, fontSize = 21.sp, onClick = vm::back)
                OutlinedWebText(wc("جزيرة الحروف", "Letters Island"), 19.sp, Color.White, 6.dp, Modifier.weight(1f))
                WebButton("📜", kind = WebButtonStyle.Round, fontSize = 21.sp) {
                    stick = Offset.Zero
                    log = !log
                }
                WebText("🦪 ${profile.pearls}", 15.sp, Modifier.clip(CircleShape).background(Paper).padding(6.dp), bold = true)
            }
            val letters = remember { islands.first { it.id == "arabic" } }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val have = island.tokens.count { it in progress.letters }
                val slots = island.tokens.joinToString("") { if (it in progress.letters) it else "○" }
                val label = wc("مفتاح الحروف: $have من ${island.tokens.size}", "Letters key: $have of ${island.tokens.size}")
                WebButton(if (progress.monument) "🗝️ ✔  $slots" else "🗝️ $have/${island.tokens.size}  $slots",
                    Modifier.weight(1f).onGloballyPositioned { coords ->
                        counterCenter = coords.positionInRoot() + Offset(coords.size.width / 2f, coords.size.height / 2f)
                    }.semantics { contentDescription = label }, fontSize = 17.sp) {
                    stick = Offset.Zero
                    keyTip = keyExplanation()
                }
                val settingsLabel = wc("الإعدادات", "Settings")
                WebButton("⚙", Modifier.semantics { contentDescription = settingsLabel }, kind = WebButtonStyle.Round, fontSize = 22.sp) {
                    stick = Offset.Zero
                    onSettings()
                }
            }
            OutlinedWebText("★ ${letters.bestStars(profile)}/${letters.maxStars()}", 16.sp, Color.White, 4.dp)
            val next = nextPerson
            val goal = when {
                progress.monument -> wc("أكملتَ جزيرة الحروف!", "You completed Letters Island!")
                next != null -> "تحدّث إلى ${next.name}"
                else -> "ركّب الحروف الثمانية على 🏛️ نُصب العلم"
            }
            WebText(goal, 15.sp, Modifier.webPlate(radius = 100.dp, drop = 3.dp).background(Paper).padding(horizontal = 12.dp, vertical = 5.dp),
                bold = true, centered = true)
        }
        val canMove = bitmaps.isNotEmpty() && dialogue == null && !log && !fitting && !bridgePreview && keyTip == null && award == null
        GamePanel(canMove, Modifier.align(Alignment.BottomStart)
            .windowInsetsPadding(GameHudBottomInsets).padding(12.dp), BottomOrigin) {
            LettersJoystick(wc("عصا الحركة", "Movement joystick")) { input ->
                stick = if (dialogue == null && !log) input else Offset.Zero
            }
        }
        GamePanelValue(nearby.takeIf { dialogue == null && !log && !fitting && !bridgePreview && keyTip == null && award == null },
            Modifier.align(Alignment.BottomEnd).windowInsetsPadding(GameHudBottomInsets).padding(20.dp), BottomOrigin) { current ->
            WebButton(wc("تفاعل", "Interact"), enabled = dialogue == null && !log && nearby != null, fontSize = 17.sp) {
                interact(current)
            }
        }
        GamePanel(log, Modifier.align(Alignment.Center)) {
            Column(Modifier.padding(16.dp).widthIn(max = 480.dp)
                .webPlate().background(Paper).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                WebText(wc("المهمّات", "Quests"), 23.sp, bold = true)
                island.people.filter { it.quest != null }.forEach { person ->
                    val canTalk = island.canTalk(person, progress)
                    WebButton(person.name, Modifier.fillMaxWidth(), kind = WebButtonStyle.Ghost,
                        fontSize = 16.sp, enabled = canTalk) {
                        log = false
                        if (residentPoses.getValue(person.id).at.distance(position) < INTERACT_DISTANCE) {
                            interact(Target.Person(person))
                        }
                    }
                }
                WebButton(wc("إغلاق", "Close"), fontSize = 16.sp) { log = false }
                WebButton(wc("قائمة الدروس", "Lesson list"), kind = WebButtonStyle.Ghost, fontSize = 16.sp) { vm.navigate(Screen.Arabic) }
            }
        }
        if (bridgePreview) {
            BackHandler { bridgePreview = false }
            ResidentPreview(LettersJob.Gate, org.sindibad.android.domain.LearnCard(
                "جسر الكلمات", "نبدأ بالفعل، ثمّ نبحث عمّن قام به، ثمّ عمّا وقع عليه. اعبر حجراً واحداً في كلّ صفّ بهذا الترتيب.",
                listOf("رسمَ", "الطفلُ", "السفينةَ"), listOf("فعل", "فاعل", "مفعول به")), 1, 1) {
                bridgeReady = true
                bridgePreview = false
            }
        }
        if (fitting && !progress.monument) MonumentInlay(island.tokens, { fitting = false }) {
            fitting = false
            manualCamera = true
            cameraAt = flagFocus
            vm.finishLettersMonument()
        }
        GameAlert(shown = keyTip != null, onDismissRequest = { keyTip = null },
            title = { Text(keyTip?.first.orEmpty(), color = Ink) },
            text = { TypedNarration(AnnotatedString(keyTip?.second.orEmpty()), MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                MotionTextButton(onClick = { keyTip = null }) { Text(wc("تابع", "Continue")) }
            },
            dismissButton = {
                MotionTextButton(onClick = {
                    keyTip = null
                    manualCamera = true
                    cameraAt = flagFocus
                }) { Text(wc("عرض النُّصب", "Show monument")) }
            })
        val speech = dialogue?.let { it to message }
        GamePanelValue(speech, Modifier.align(Alignment.BottomCenter), BottomOrigin) { (current, visibleMessage) ->
            Column(Modifier.windowInsetsPadding(GameHudBottomInsets).padding(12.dp).widthIn(max = 620.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally) {
                SpeechTrail(vertical = true)
                Column(Modifier.fillMaxWidth().speechEntrance(TransformOrigin(.5f, 0f)).webPlate().background(Paper).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    WebText(current.speaker, 20.sp, bold = true)
                    key(current, line) {
                        TypedSpeech(AnnotatedString(visibleMessage),
                            TextStyle(color = Ink, fontFamily = ArabicFont, fontSize = 17.sp, lineHeight = 25.5.sp),
                            revealAll = dialogue == null || revealed, onFinished = { lineDone = true })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if ((lineDone || revealed) && line == current.lines.lastIndex && current.no != null)
                            WebButton(current.no, kind = WebButtonStyle.Ghost, fontSize = 16.sp) { advance(false) }
                        WebButton(
                            if (!lineDone && !revealed) wc("أظهر النص", "Show text")
                            else if (line == current.lines.lastIndex && current.yes != null) current.yes
                            else wc("تابِع", "Continue"),
                            fontSize = 16.sp, onClick = { advance() },
                        )
                    }
                }
            }
        }
    }
}

private fun Offset.rounded() = IntOffset(x.roundToInt(), y.roundToInt())

private fun DrawScope.sprite(bitmap: ImageBitmap, cam: Camera, spec: WalkSprite, at: Spot, bob: Float) {
    val h = (spec.height * cam.tile).toFloat()
    val w = (h * spec.w / spec.h).toFloat()
    val base = cam.point(at)
    val x = base.x - (w * spec.ax / spec.w).toFloat()
    val y = base.y - (h * spec.ay / spec.h).toFloat() + bob
    if (base.x < -w || base.x > size.width + w || y > size.height || y + h < 0f) return
    drawImage(bitmap, dstOffset = Offset(x, y).rounded(), dstSize = IntSize(w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1)))
}

private fun treeSway(time: Double, base: Spot, strength: Double) =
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

private fun DrawScope.gull(cam: Camera, tree: Spot, time: Double, index: Int, strength: Double) {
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
