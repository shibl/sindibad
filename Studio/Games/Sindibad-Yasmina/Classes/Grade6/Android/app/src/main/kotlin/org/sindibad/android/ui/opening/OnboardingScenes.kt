package org.sindibad.android.ui.opening

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sindibad.android.GameViewModel
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.audio.OpeningSound
import org.sindibad.android.domain.FogSweep
import org.sindibad.android.domain.GRADES
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.StoryStep
import org.sindibad.android.domain.missingLetters
import org.sindibad.android.ui.ArabicFont
import org.sindibad.android.ui.GamePanel
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.HapticCue
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.LocalCalmMotion
import org.sindibad.android.ui.LocalGameHaptics
import org.sindibad.android.ui.LocalPictureZoom
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.Rose
import org.sindibad.android.ui.SharedArt
import org.sindibad.android.ui.gameClickable
import org.sindibad.android.ui.gameEntrance
import org.sindibad.android.ui.gameMotion
import org.sindibad.android.ui.smoothMotion

// The scenes of the playable opening. Places are on the 390 × 844 sheet of OnboardingKit.kt.

/** A moment to see the harbour, and for the clouds to part when the player came from the title. */
internal const val LETTER_WAIT = 900L
private val gold = Brush.verticalGradient(0f to Color(0xFFFFE58A), .55f to Gold, 1f to Color(0xFFEAA92A))
private val parchment = Brush.verticalGradient(listOf(Color(0xFFFFFAF0), Color(0xFFF3DFB0)))
private fun wave(turns: Float) = sin(turns * 2 * PI.toFloat())

// ---------- What stays through the scenes: the island and the ship ----------

/** Letters Island and three of its people: grey until they are [found], with a question over each head while they are [asking]. */
@Composable
internal fun LettersIsland(step: StoryStep, stage: OnboardingStage, found: List<Boolean>, asking: Boolean, happy: Boolean, lit: Boolean) {
    val sheet = stage.sheet
    val u = sheet.unit
    val pose = glide(when (step) {
        StoryStep.Letter -> Pose(sheet.x(100f), sheet.y(360f), .5f, 0f)
        StoryStep.Fog -> Pose(sheet.x(5f), sheet.y(300f), 1f)
        StoryStep.Hero, StoryStep.Language, StoryStep.Grade -> Pose(sheet.x(-11f), sheet.y(318f), .27f)
        StoryStep.Name -> Pose(sheet.x(-11f), sheet.y(318f), .27f, 0f)
        StoryStep.Star -> Pose(sheet.x(69f), sheet.y(378f), .8f)
    })
    val rays = glide(if (lit) 1f else 0f, 900)
    Box(Modifier.at(0f, 0f, 380 * u, 317 * u).stand(pose)) {
        Canvas(Modifier.at(-60 * u, -110 * u, 500 * u, 500 * u)) {
            if (rays.floatValue > 0f) rotate(stage.clock.floatValue * 9f) {
                val light = Brush.radialGradient(0f to Color(0xFFFFF2A8), .55f to Color(0xFFFFF2A8), 1f to Color(0x00FFF2A8), center = center, radius = size.width / 2)
                repeat(15) { i -> drawArc(light, i * 24f, 9f, useCenter = true, alpha = rays.floatValue * .8f) }
            }
        }
        SharedArt("opening/island-letters", null, Modifier.at(0f, 0f, 380 * u, 316.7f * u))
        listOf(Triple("kid", 62f, 142f), Triple("teacher", 252f, 136f), Triple("calligrapher", 158f, 178f)).forEachIndexed { i, (who, x, y) ->
            Islander(who, i, Modifier.at(x * u, y * u, 66 * u, 99 * u), stage, found[i], asking, happy, lit)
        }
    }
}

@Composable
private fun Islander(who: String, index: Int, modifier: Modifier, stage: OnboardingStage, found: Boolean, asking: Boolean, happy: Boolean, lit: Boolean) {
    val calm = LocalCalmMotion.current
    val u = stage.sheet.unit
    val colour = glide(if (found) 1f else 0f, 700)
    val joy = glide(if (happy) 1f else 0f, 300)
    Box(modifier.graphicsLayer {
        if (!calm) translationY = -13f * u * joy.floatValue * abs(wave(stage.clock.floatValue * .9f + index * .16f)) * density
    }) {
        SharedArt("opening/npc-$who", null, Modifier.fillMaxSize().drawWithContent {
            val amount = colour.floatValue
            if (amount >= 1f) drawContent() else drawIntoCanvas { canvas ->
                val paint = androidx.compose.ui.graphics.Paint().apply {
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(amount) })
                }
                canvas.saveLayer(Rect(Offset.Zero, size), paint)
                drawContent()
                canvas.restore()
            }
        })
        GamePanel(asking, Modifier.at(17 * u, -32 * u, 32 * u, 32 * u)) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(if (lit) Gold else Color.White).border((3 * u).dp, Ink, CircleShape),
                contentAlignment = Alignment.Center) { SheetText(if (lit) "!" else wc("؟", "?"), 19 * u) }
        }
    }
}

/** The ship of the voyage. Its sail carries the child's name, its bow the grade, and the hero stands on its deck. */
@Composable
internal fun Ship(step: StoryStep, stage: OnboardingStage, name: String, grade: Int?, aboard: Hero?, dip: FloatState) {
    val sheet = stage.sheet
    val u = sheet.unit
    val pose = glide(when (step) {
        StoryStep.Letter -> Pose(sheet.x(45f), sheet.y(462f), .94f)
        StoryStep.Fog -> Pose(sheet.x(21f), sheet.y(662f), .48f)
        StoryStep.Hero, StoryStep.Language, StoryStep.Grade -> Pose(sheet.x(35f), sheet.y(270f), 1f)
        StoryStep.Name -> Pose(sheet.x(-77f), sheet.nameShipTop, NAME_SHIP)
        StoryStep.Star -> Pose(sheet.x(9f), sheet.y(578f), .46f)
    })
    val pop = remember { mutableFloatStateOf(0f) }
    val calm = LocalCalmMotion.current
    LaunchedEffect(name) { if (name.isNotEmpty() && !calm) gameMotion(260) { pop.floatValue = 1f - it } }
    Box(Modifier.at(0f, 0f, 320 * u, 228.6f * u).stand(pose)) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val swell = wave(stage.clock.floatValue / 6.8f)
            transformOrigin = TransformOrigin(.5f, .9f)
            rotationZ = 1.6f * swell + 3f * dip.floatValue
            translationY = (14f * dip.floatValue - 3f * (1f + swell)) * u * density
        }) {
            SharedArt("opening/ship-rig", null, Modifier.fillMaxSize())
            SailName(name) { pop.floatValue }
            // Drawn small here but magnified with the ship.
            CompositionLocalProvider(LocalPictureZoom provides 2f) {
                if (aboard != null) key(aboard) { SharedArt("heroes/${aboard.asset}", null, Modifier.at(DECK_X * u, DECK_Y * u, 67.7f * u, 101.6f * u)) }
            }
            SharedArt("opening/ship-hull", null, Modifier.fillMaxSize())
            GamePanelValue(grade, Modifier.at(62 * u, 172 * u, 34 * u, 30 * u)) { SheetText(it.toString(), 25 * u, Color(SAIL_CLOTH)) }
        }
    }
}

// Where the crew stands in the ship's picture (Web/art/art.js, shipSVG), on the sheet.
private const val DECK_X = 84.7f
private const val DECK_Y = 93.1f
private const val NAME_SHIP = 1.69f
/** With the name being painted the ship is close: its sail starts right under Hudhud's words. */
private val Sheet.nameShipTop get() = maxOf(y(142f), clear - 40 * unit)

private fun Modifier.stand(pose: State<Pose>) = graphicsLayer {
    val now = pose.value
    transformOrigin = TransformOrigin(0f, 0f)
    translationX = now.x * density
    translationY = now.y * density
    scaleX = now.scale
    scaleY = now.scale
    alpha = now.alpha
}

// ---------- 1. The letter ----------

@Composable
internal fun LetterScene(stage: OnboardingStage, done: () -> Unit) {
    val here = StoryStep.Letter
    val sheet = stage.sheet
    val u = sheet.unit
    val calm = LocalCalmMotion.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val scope = rememberCoroutineScope()
    val side = if (LocalLayoutDirection.current == LayoutDirection.Rtl) 1f else -1f
    val arrival = remember { mutableFloatStateOf(if (calm) 1f else 0f) }
    val opening = remember { mutableFloatStateOf(0f) }
    val leaving = remember { mutableFloatStateOf(0f) }
    var landed by remember { mutableStateOf(calm) }
    var opened by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    val path = remember { listOf(Key(0f, 260f, 130f, .25f), Key(.52f, 30f, -60f, .35f, 10f), Key(.84f, 0f, 14f, 1.04f), Key(1f, 0f, 0f)) }
    LaunchedEffect(Unit) {
        stage.takeOff.await()
        var down = false
        if (!calm) gameMotion(2400) {
            arrival.floatValue = it
            if (it >= .84f && !down) { down = true; audio.play(OpeningSound.land) }
        } else audio.play(OpeningSound.land)
        landed = true
        stage.say(here, Words("مرحباً! أنا هُدهُد. معي رسالة لك… افتح الختم!", "Hello! I'm Hudhud. I have a letter for you… Break the seal!"))
    }
    val middle = maxOf(sheet.y(332f), sheet.clear + 90 * u)
    val label = wc("افتح الرسالة", "Open the letter")
    if (leaving.floatValue < 1f) Canvas(Modifier.at(sheet.x(80f), middle - 77 * u, 230 * u, 154 * u)
        .graphicsLayer {
            val key = path.at(arrival.floatValue)
            val shake = (stage.clock.floatValue % 1.9f / 1.9f - .6f) / .4f
            val wiggle = if (landed && !opened && shake > 0f) wave(shake) * 4f * (1f - shake * .5f) else 0f
            translationX = key.x * side * density
            translationY = (key.y + 90f * leaving.floatValue) * density
            scaleX = key.scale * (1f - .2f * leaving.floatValue)
            scaleY = scaleX
            rotationZ = key.turn * side + wiggle
            alpha = 1f - leaving.floatValue
        }
        .semantics { contentDescription = label }
        .gameClickable(remember { MutableInteractionSource() }, null, enabled = landed && !opened, role = Role.Button) {
            opened = true
            audio.play(OpeningSound.seal)
            haptics.play(HapticCue.Success)
            stage.sparks.burst(sheet.width / 2, middle)
            scope.launch {
                gameMotion(if (calm) 180 else 460) { opening.floatValue = smoothMotion(it) }
                reading = true
                gameMotion(if (calm) 180 else 420) { leaving.floatValue = smoothMotion(it) }
                stage.say(here, Words("أهل الجزر ينتظروننا!", "The islands are waiting for us!"))
                delay(900)
                stage.offer(here, Words("هيّا نساعدهم!", "Let's help them!"), go = done)
            }
        }) { envelope(opening.floatValue) }
    if (reading) Box(Modifier.fillMaxWidth().padding(top = maxOf(sheet.y(200f), sheet.clear + 10f).dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.width((324 * u).coerceAtLeast(280f).dp).gameEntrance().webPlate(radius = 20.dp, drop = 7.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFFFFF0C5), Color(0xFFE8C786)))).padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WebText(wc("من الحكيم لقمان", "From Luqman the Wise"), 23.sp, bold = true, centered = true)
            WebText(wc("هبط ضباب النسيان على جزر المعرفة، فنسي أهلها كل شيء. نحتاج إلى مساعدتك!",
                "The Fog of Forgetfulness fell on the islands of knowledge, and their people forgot everything. We need your help!"),
                19.sp, centered = true, line = 1.55f)
        }
    }
}

private fun DrawScope.envelope(open: Float) = scale(size.width / 230f, Offset.Zero) {
    val line = Stroke(4f, join = StrokeJoin.Round, cap = StrokeCap.Round)
    drawRoundRect(Color(0x55000000), Offset(2f, 9f), Size(226f, 150f), CornerRadius(14f))
    drawRoundRect(Color(0xFFF3DFB0), Offset(2f, 2f), Size(226f, 150f), CornerRadius(14f))
    drawRoundRect(Ink, Offset(2f, 2f), Size(226f, 150f), CornerRadius(14f), line)
    drawLine(Ink, Offset(6f, 147f), Offset(92f, 78f), 4f, StrokeCap.Round)
    drawLine(Ink, Offset(224f, 147f), Offset(138f, 78f), 4f, StrokeCap.Round)
    val flap = Path().apply { moveTo(5f, 6f); lineTo(115f, 92f); lineTo(225f, 6f); close() }
    withTransform({ scale(1f, 1f - 1.8f * open, Offset(115f, 6f)) }) {
        drawPath(flap, Color(0xFFFFF3CF))
        drawPath(flap, Ink, style = line)
    }
    if (open < 1f) withTransform({ scale(1f + .9f * open, 1f + .9f * open, Offset(115f, 86f)) }) {
        drawCircle(Rose, 27f, Offset(115f, 86f), 1f - open)
        drawCircle(Ink, 27f, Offset(115f, 86f), 1f - open, line)
        goldStar(Offset(115f, 85f), 32f, 25f * open, 1f - open)
    }
}

// ---------- 2. The fog ----------

@Composable
internal fun FogScene(stage: OnboardingStage, clear: Boolean, onFound: (Int) -> Unit, onClear: () -> Unit, done: () -> Unit) {
    val here = StoryStep.Fog
    val sheet = stage.sheet
    val u = sheet.unit
    val density = LocalDensity.current.density
    val calm = LocalCalmMotion.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val scope = rememberCoroutineScope()
    val fog by produceState<FogBank?>(null, sheet) { value = withContext(Dispatchers.Default) { FogBank(sheet.width, sheet.height) } }
    val left = sheet.x(20f)
    val upper = sheet.y(300f)
    val sweep = remember(sheet) { FogSweep(350 * u, 300 * u) }
    val people = remember(sheet) { listOf(Offset(95f, 187f), Offset(285f, 181f), Offset(191f, 223f)).map { Offset(sheet.x(5f) + it.x * u, upper + it.y * u) } }
    val seen = remember { mutableStateListOf(false, false, false) }
    val veil = glide(if (clear) 0f else 1f, 1100)
    var frame by remember { mutableIntStateOf(0) }
    var touches by remember { mutableIntStateOf(0) }
    var hint by remember { mutableStateOf(false) }
    var halfway by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        delay(700)
        stage.say(here, Words("لا أرى شيئاً! امسح الضباب بإصبعك.", "I can't see a thing! Wipe the fog with your finger."))
    }
    // The ring shows the way at the start, and again when the finger rests.
    LaunchedEffect(touches) {
        hint = false
        delay(if (touches == 0) 1100 else 4000)
        hint = true
    }
    fun find(i: Int) {
        if (seen[i]) return
        seen[i] = true
        onFound(i)
        audio.play(OpeningSound.found(seen.count { it }))
        stage.sparks.burst(people[i].x, people[i].y - 20 * u, 7)
    }
    fun finish() {
        if (finished) return
        finished = true
        onClear()
        people.indices.forEach(::find)
        audio.playOutcome(JourneySound.win)
        haptics.play(HapticCue.Success)
        stage.sparks.burst(sheet.width / 2, sheet.y(430f), 24)
        scope.launch {
            delay(900)
            audio.play(OpeningSound.questions)
            delay(200)
            stage.say(here, Words("ها هم! لكنهم نسوا الحروف. نحتاج إلى سفينة وبحّار.", "There they are! But they forgot their letters. We need a ship and a sailor."))
            delay(1300)
            stage.offer(here, Words("إلى السفينة!", "To the ship!"), go = done)
        }
    }
    val last = remember { floatArrayOf(Float.NaN, 0f, 0f) } // x, y, and how far since the last sound
    fun wipe(x: Float, y: Float) {
        val bank = fog ?: return
        if (finished) return
        val fromX = if (last[0].isNaN()) x else last[0]
        val fromY = if (last[0].isNaN()) y else last[1]
        val far = hypot(x - fromX, y - fromY)
        val parts = ceil(far / 12f).toInt().coerceAtLeast(1)
        for (i in 1..parts) {
            val px = fromX + (x - fromX) * i / parts
            val py = fromY + (y - fromY) * i / parts
            bank.wipe(px, py)
            sweep.wipe(px - left, py - upper, 34f)
        }
        last[0] = x
        last[1] = y
        last[2] += far
        frame++
        if (last[2] > 90f) {
            last[2] = 0f
            audio.play(OpeningSound.wipe)
        }
        people.forEachIndexed { i, at ->
            if (!seen[i] && sweep.isClear(at.x - left, at.y - upper)) {
                find(i)
                haptics.play(HapticCue.Move)
            }
        }
        if (sweep.share > .35f && !halfway) {
            halfway = true
            stage.say(here, Words("أرى أحداً هناك… أكمل!", "I see someone there… keep going!"))
        }
        if (sweep.share > .62f) finish()
    }
    val label = wc("ضباب كثيف يغطّي جزيرة", "Thick fog covers an island")
    val action = wc("امسح الضباب", "Wipe the fog")
    Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = veil.floatValue }
        .semantics {
            contentDescription = label
            onClick(action) { finish(); true }
        }
        .pointerInput(sheet) {
            awaitEachGesture {
                val down = awaitFirstDown()
                touches++
                last[0] = Float.NaN
                wipe(down.position.x / density, down.position.y / density)
                down.consume()
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    change.historical.forEach { wipe(it.position.x / density, it.position.y / density) }
                    wipe(change.position.x / density, change.position.y / density)
                    change.consume()
                }
                touches++
            }
        }) {
        frame // Redrawn after every wipe.
        val bank = fog
        if (bank == null) drawRect(Color(0xFFEAF0F5))
        else drawImage(bank.image, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
    }
    val ring = glide(if (hint && !finished) 1f else 0f, 350, from = 0f)
    Canvas(Modifier.fillMaxSize()) {
        if (ring.floatValue <= 0f) return@Canvas
        val t = if (calm) .5f else stage.clock.floatValue % 2.6f / 2.6f
        val a = Offset(sheet.x(80f), sheet.y(390f))
        val b = Offset(sheet.x(300f), sheet.y(440f))
        val c = Offset(sheet.x(100f), sheet.y(510f))
        val at = if (t < .5f) lerp(a, b, smoothMotion(t * 2)) else lerp(b, c, smoothMotion(t * 2 - 1))
        val fade = ring.floatValue * if (calm) 1f else minOf(1f, t / .12f, (1f - t) / .12f)
        val center = Offset(at.x * density, at.y * density)
        drawCircle(Color(0xFF3B7FA8), 31.dp.toPx(), center, .28f * fade)
        drawCircle(Color.White, 29.dp.toPx(), center, fade, Stroke(6.dp.toPx()))
        drawCircle(Ink, 33.dp.toPx(), center, .55f * fade, Stroke(2.dp.toPx()))
    }
}

private fun lerp(a: Offset, b: Offset, t: Float) = a + (b - a) * t

/** A sheet of cloud that can be rubbed out. One point per dp: fog is soft, and the upload stays small. */
private class FogBank(width: Float, height: Float) {
    private val bitmap = Bitmap.createBitmap(ceil(width).toInt(), ceil(height).toInt(), Bitmap.Config.ARGB_8888)
    private val canvas = android.graphics.Canvas(bitmap)
    private val rubber = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = RadialGradient(0f, 0f, REACH, intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0xCC000000.toInt(), 0), floatArrayOf(0f, .16f, .55f, 1f), Shader.TileMode.CLAMP)
    }
    val image = bitmap.asImageBitmap()

    init {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        canvas.drawPaint(Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 0f, h, intArrayOf(0xFFC9D5E0.toInt(), 0xFFEAF0F5.toInt(), 0xFFB4C5D4.toInt()), null, Shader.TileMode.CLAMP)
        })
        val puff = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(90) { i ->
            val x = i * 137 % 430 / 430f * (w + 40f) - 20f
            val y = i * 211 % 880 / 880f * (h + 40f) - 20f
            val r = 45f + i * 29 % 60
            puff.shader = RadialGradient(x, y - r * .3f, r, intArrayOf(0xCCFFFFFF.toInt(), 0x80F3F7FA.toInt(), 0x00DFE8EF), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(x, y - r * .3f, r, puff)
        }
    }

    fun wipe(x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.drawCircle(0f, 0f, REACH, rubber)
        canvas.restore()
    }

    private companion object { const val REACH = 50f }
}

// ---------- 3. The hero ----------

/** Clear of the button, also on a short phone. */
private val Sheet.heroFeet get() = minOf(y(735f), height - bottom - 128f)
/** How near the beach has to come for its sand to reach a little above their feet. */
internal val Sheet.heroBeach get() = ((height - heroFeet + 14f) / PortGeometry(width, height).sand).coerceAtLeast(1f)

@Composable
internal fun HeroScene(stage: OnboardingStage, choose: (Hero) -> Unit, leaveDeck: () -> Unit, land: (Hero) -> Unit, done: () -> Unit) {
    val here = StoryStep.Hero
    val sheet = stage.sheet
    val u = sheet.unit
    val calm = LocalCalmMotion.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<Hero?>(null) }
    var moving by remember { mutableStateOf(false) }
    val jumps = remember { Hero.entries.map { mutableFloatStateOf(0f) } }
    val crouches = remember { Hero.entries.map { mutableFloatStateOf(0f) } }
    val feet = sheet.heroFeet
    val deck = Offset(sheet.x(35f) + (DECK_X + 33.9f) * u, sheet.y(270f) + (DECK_Y + 50.8f) * u)
    LaunchedEffect(Unit) {
        delay(900)
        if (chosen == null) stage.say(here, Words("مَن سيبحر معي اليوم؟", "Who will sail with me today?"))
    }
    fun pick(hero: Hero) {
        if (moving || chosen == hero) return
        moving = true
        stage.next = null
        val before = chosen
        chosen = hero
        choose(hero)
        scope.launch {
            if (before != null) {
                leaveDeck()
                launch { gameMotion(if (calm) 200 else 700) { jumps[before.ordinal].floatValue = 1f - smoothMotion(it) } }
            }
            audio.play(OpeningSound.choose)
            haptics.play(HapticCue.Move)
            if (!calm) gameMotion(260) { crouches[hero.ordinal].floatValue = wave(it / 2) }
            audio.play(OpeningSound.jump)
            gameMotion(if (calm) 220 else 820) { jumps[hero.ordinal].floatValue = smoothMotion(it) }
            land(hero)
            audio.play(OpeningSound.splash)
            haptics.play(HapticCue.Success)
            stage.sparks.burst(deck.x, deck.y + 62 * u, 14, drops = true)
            stage.say(here, if (hero == Hero.Sindbad) Words("سندباد البحّار الشجاع! لا يخاف الموج.", "Sindbad the brave sailor! No wave scares him.")
                else Words("ياسمينة المستكشفة الذكية! لا يفوتها سرّ.", "Yasmina the clever explorer! She misses no secret."))
            moving = false
            delay(500)
            if (!moving) stage.offer(here, Words("هيّا بنا!", "Let's go!"), OpeningSound.choose, done)
        }
    }
    Hero.entries.forEach { hero ->
        val center = Offset(sheet.x(if (hero == Hero.Sindbad) 298f else 92f), feet - 105 * u)
        val jump = jumps[hero.ordinal]
        val label = hero.name(LocalWebLanguage.current)
        Box(Modifier.at(center.x - 70 * u, center.y - 105 * u, 140 * u, 210 * u)
            .semantics { contentDescription = label; selected = chosen == hero }
            .gameClickable(remember { MutableInteractionSource() }, null, enabled = !moving && chosen != hero, role = Role.RadioButton) { pick(hero) }
            .graphicsLayer {
                val p = jump.floatValue
                val size = 1f + (.484f - 1f) * p
                val breath = if (calm) 0f else wave(stage.clock.floatValue / 3f + hero.ordinal * .27f) * .014f
                val crouch = crouches[hero.ordinal].floatValue
                val high = if (calm) 0f else 130f * 4f * p * (1f - p)
                // Anchored at the feet on the beach, and at the middle on deck.
                transformOrigin = TransformOrigin(.5f, 1f - .5f * p)
                scaleX = size * (1f - breath + .12f * crouch)
                scaleY = size * (1f + breath - .16f * crouch)
                translationX = (deck.x - center.x) * p * density
                translationY = ((deck.y - center.y) * p - high * u) * density
                alpha = if (p >= 1f) 0f else 1f
            }.gameEntrance()) { SharedArt("heroes/${hero.asset}", null, Modifier.fillMaxSize()) }
        Scene(chosen != hero) {
            Box(Modifier.at(center.x - 80 * u, feet + 4f, 160 * u, 40f), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.webPlate(radius = 20.dp, drop = 3.dp).background(Paper).padding(horizontal = 16.dp, vertical = 2.dp)) {
                    WebText(label, 18.sp, bold = true)
                }
            }
        }
    }
}

// ---------- 4. The language ----------

/** Asked once; after this the language is changed in the settings. Each choice is written in its own language. */
@Composable
internal fun LanguageScene(stage: OnboardingStage, language: GameLanguage?, choose: (GameLanguage) -> Unit, done: () -> Unit) {
    val here = StoryStep.Language
    val sheet = stage.sheet
    val u = sheet.unit
    val calm = LocalCalmMotion.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val next by rememberUpdatedState(done)
    var picks by remember { mutableIntStateOf(0) }
    val width = 158 * u
    val height = maxOf(96 * u, 64f)
    val top = sheet.height - sheet.bottom - 16f - 58f - 34f - height
    LaunchedEffect(Unit) {
        delay(700)
        val both = "بأيّ لغة تحبّ أن نلعب؟\n\u2066Which language do you prefer?\u2069"
        if (picks == 0) stage.say(here, Words(both, both))
    }
    LaunchedEffect(picks) {
        if (picks == 0) return@LaunchedEffect
        delay(700)
        stage.offer(here, Words("هيّا نكمل", "Let's go on")) { next() }
    }
    listOf(GameLanguage.Arabic to "العربية", GameLanguage.English to "English").forEachIndexed { i, (item, label) ->
        val chosen = language == item
        val x = sheet.width / 2 + if (i == 0) 10 * u else -10 * u - width
        val size = glide(if (chosen) 1.08f else if (language == null) 1f else .94f, 260, from = 1f)
        Box(Modifier.at(x, top, width, height)
            .graphicsLayer {
                scaleX = size.floatValue
                scaleY = scaleX
                if (!calm) translationY = wave(stage.clock.floatValue / 3.1f + i * .3f) * 4f * density
            }
            .semantics { contentDescription = label; selected = chosen }
            .gameClickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                audio.play(OpeningSound.choose)
                haptics.play(HapticCue.Move)
                stage.sparks.burst(x + width / 2, top + height / 2, 9)
                choose(item)
                picks++
                stage.say(here, Words("رائع! سنلعب بالعربية.", "Great! We'll play in English."))
            }
            .gameEntrance().webPlate(radius = 26.dp, drop = 6.dp).background(if (chosen) gold else parchment), contentAlignment = Alignment.Center) {
            SheetText(label, 33 * u)
        }
    }
}

// ---------- 5. The grade ----------

/** Six stones float beside the ship, one for each grade. Each has its own note, and the chosen number goes on the bow. */
@Composable
internal fun GradeScene(stage: OnboardingStage, grade: Int?, choose: (Int) -> Unit, done: () -> Unit) {
    val here = StoryStep.Grade
    val sheet = stage.sheet
    val u = sheet.unit
    val calm = LocalCalmMotion.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val language = LocalWebLanguage.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val next by rememberUpdatedState(done)
    var picks by remember { mutableIntStateOf(0) }
    val stone = maxOf(84 * u, 56f)
    val space = maxOf(22 * u, 12f)
    // Two rows between the ship and the button.
    val top = sheet.height - sheet.bottom - 16f - 58f - 18f - 2 * stone - space
    fun middle(i: Int) = Offset(sheet.width / 2 + (i % 3 - 1) * (stone + space) * if (rtl) -1 else 1, top + stone / 2 + i / 3 * (stone + space))
    LaunchedEffect(Unit) {
        delay(700)
        if (picks == 0) stage.say(here, Words("في أيّ صفّ أنت؟", "What grade are you in?"))
    }
    LaunchedEffect(picks) {
        if (picks == 0) return@LaunchedEffect
        delay(500)
        stage.offer(here, Words("هذا صفّي", "That's my grade"), OpeningSound.choose) { next() }
    }
    GRADES.forEachIndexed { i, number ->
        val chosen = grade == number
        val at = middle(i)
        val label = gradeName(number, language)
        val size = glide(if (chosen) 1.14f else if (grade == null) 1f else .92f, 260, from = 1f)
        Box(Modifier.at(at.x - stone / 2, at.y - stone / 2, stone, stone)
            .graphicsLayer {
                scaleX = size.floatValue
                scaleY = scaleX
                if (!calm) translationY = wave(stage.clock.floatValue / 3.1f + i * .17f) * 4f * density
            }
            .semantics { contentDescription = label; selected = chosen }
            .gameClickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) {
                audio.play(OpeningSound.grade(number))
                haptics.play(HapticCue.Move)
                stage.sparks.burst(at.x, at.y, 9)
                choose(number)
                picks++
                stage.say(here, Words("${gradeName(number, GameLanguage.Arabic)}! أهلاً بك على متن السفينة.",
                    "${gradeName(number, GameLanguage.English)}! Welcome aboard."))
            }
            .gameEntrance().webPlate(radius = 24.dp, drop = 6.dp).background(if (chosen) gold else parchment), contentAlignment = Alignment.Center) {
            SheetText(number.toString(), stone * .52f)
        }
    }
}

// ---------- 6. The name ----------

@Composable
internal fun NameScene(stage: OnboardingStage, name: String, busy: Boolean, failed: Boolean, change: (String) -> Unit, save: () -> Unit) {
    val here = StoryStep.Name
    val sheet = stage.sheet
    val density = LocalDensity.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var sent by remember { mutableStateOf(false) }
    var idea by remember { mutableIntStateOf(0) }
    var formHeight by remember { mutableIntStateOf(0) }
    val ideas = LocalWebLanguage.current.let { language -> if (language == GameLanguage.English)
        listOf("Sea Star", "Captain Wave", "Seagull", "Pearl", "North Wind") else listOf("نجم البحر", "قبطان موج", "نورس", "لؤلؤة", "ريح الشمال") }
    LaunchedEffect(Unit) {
        delay(900)
        stage.say(here, Words("كل سفينة لها قبطان. ما اسمك المستعار؟", "Every ship has a captain. What's your nickname?"))
    }
    // The profile could not be saved: the message says so, and the form is back for another try.
    LaunchedEffect(failed) { if (failed) sent = false }
    val submit = {
        if (name.isNotBlank() && !busy && !sent) {
            sent = true
            focus.clearFocus()
            audio.playOutcome(JourneySound.win)
            haptics.play(HapticCue.Success)
            stage.sparks.burst(sheet.x(200f), sheet.nameShipTop + 130 * sheet.unit, 20)
            val nice = name.trim()
            stage.say(here, Words("يا له من اسم جميل يا $nice!", "What a lovely name, $nice!"))
            scope.launch {
                delay(1700)
                save()
            }
        }
        Unit
    }
    val ime = WindowInsets.ime
    // Under the sail, and always above the keyboard.
    val top = maxOf(sheet.y(500f), sheet.nameShipTop + 228.6f * NAME_SHIP * sheet.unit * .73f)
    Box(Modifier.fillMaxWidth().offset {
        val room = sheet.height.dp.roundToPx() - ime.getBottom(density) - 12.dp.roundToPx()
        IntOffset(0, minOf(top.dp.roundToPx(), room - formHeight))
    }, contentAlignment = Alignment.TopCenter) {
        GamePanel(!sent) {
            Column(Modifier.widthIn(max = 460.dp).padding(horizontal = 24.dp).onSizeChanged { formHeight = it.height },
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WebInput(name, { typed ->
                    if (typed != name) audio.play(OpeningSound.type)
                    change(typed.take(GameViewModel.MAX_NAME))
                }, wc("اسمك المستعار", "Your nickname"), submit = submit)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    WebButton(wc("اقترح لي اسماً", "Suggest one"), Modifier.weight(1f), kind = WebButtonStyle.Ghost, fontSize = 17.sp,
                        sound = OpeningSound.shuffle) {
                        change(ideas[idea++ % ideas.size])
                    }
                    WebButton(wc("هذا اسمي", "That's me"), Modifier.weight(1f), enabled = name.isNotBlank() && !busy, fontSize = 18.sp,
                        sound = OpeningSound.press, onClick = submit)
                }
            }
        }
    }
}

// ---------- 7. The first star ----------

/** A letter is a little larger while a finger holds it. */
private const val HELD = 1.08f

@Composable
internal fun StarScene(stage: OnboardingStage, won: () -> Unit, light: () -> Unit, done: () -> Unit) {
    val here = StoryStep.Star
    val sheet = stage.sheet
    val u = sheet.unit
    val calm = LocalCalmMotion.current
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val puzzle = missingLetters.getValue(LocalWebLanguage.current)
    var solved by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var near by remember { mutableStateOf(false) }
    var root by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var gap by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val flight = remember { mutableFloatStateOf(-1f) }
    val drags = remember { List(3) { mutableStateOf(Offset.Zero) } }
    val wordTop = maxOf(sheet.y(196f), sheet.clear + 6f)
    val wordMiddle = wordTop + 66 * u
    val stone = maxOf(86 * u, 56f)
    val stoneTop = sheet.height - sheet.bottom - 22f - stone
    fun home(i: Int) = Offset(sheet.x(89f + 106f * i), stoneTop + stone / 2)
    /** The middle of the gap, in dp on the sheet. */
    fun gapAt(): Offset? {
        val area = root?.takeIf { it.isAttached } ?: return null
        val hole = gap?.takeIf { it.isAttached } ?: return null
        return area.localPositionOf(hole, Offset(hole.size.width / 2f, hole.size.height / 2f)) / density
    }
    LaunchedEffect(Unit) {
        delay(900)
        stage.say(here, Words("ضاع حرف من الكلمة! ما الذي نركبه في البحر؟", "A letter is missing! What do we sail on?"))
    }
    suspend fun slide(i: Int, to: Offset, ms: Int) {
        val from = drags[i].value
        gameMotion(if (calm) 120 else ms) { drags[i].value = lerp(from, to, smoothMotion(it)) }
    }
    fun win() {
        solved = true
        won()
        audio.playOutcome(JourneySound.win)
        haptics.play(HapticCue.Success)
        stage.sparks.burst(sheet.width / 2, wordMiddle, 20)
        scope.launch {
            launch {
                delay(300)
                audio.play(OpeningSound.twinkle)
                stage.say(here, Words("أحسنت! تذكّروا الكلمة، وهذه نجمتك الأولى!", "Well done! They remember, and this is your first star!"))
            }
            if (calm) flight.floatValue = 1f else gameMotion(2000) { flight.floatValue = it }
            light()
            audio.play(OpeningSound.arrive)
            stage.sparks.burst(sheet.x(221f), sheet.y(378f) + 30 * u, 24)
            delay(1300)
            stage.say(here, Words("والآن لنبحر إلى ميناء أرواد!", "Now let's sail to the port of Arwad!"))
            delay(500)
            stage.offer(here, Words("هيّا نبحر!", "Set sail!"), OpeningSound.shipBell, done)
        }
    }
    fun drop(i: Int) {
        if (busy || solved) return
        val target = gapAt() ?: return
        busy = true
        scope.launch {
            slide(i, target - home(i), 230)
            audio.play(OpeningSound.drop)
            if (puzzle.choices[i] == puzzle.answer) win() else {
                audio.playSamples(JourneySound.bad)
                haptics.play(HapticCue.Error)
                stage.say(here, Words("اقتربنا! لنجرّب حرفاً آخر.", "Close! Let's try another letter."))
                val at = drags[i].value
                if (!calm) gameMotion(420) { drags[i].value = at + Offset(wave(it * 2.5f) * 9f * (1f - it), 0f) }
                slide(i, Offset.Zero, 360)
            }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize().onGloballyPositioned { root = it }) {
        val spoken = if (solved) puzzle.whole else wc("كلمة ينقصها حرف: ", "A word with a missing letter: ") + puzzle.before + " … " + puzzle.after
        Box(Modifier.at(sheet.x(45f), wordTop, 300 * u, 132 * u)) {
            Row(Modifier.fillMaxSize().gameEntrance().webPlate(radius = 26.dp, drop = 7.dp).background(parchment)
                .semantics(mergeDescendants = true) { contentDescription = spoken },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (solved) Box(Modifier.gameEntrance()) { SheetText(puzzle.whole, 66 * u) } else {
                    SheetText(puzzle.before, 66 * u)
                    Box(Modifier.padding(horizontal = (6 * u).dp).size((62 * u).dp, (74 * u).dp).onGloballyPositioned { gap = it }
                        .drawBehind {
                            drawRoundRect(if (near) Gold else Color.White.copy(alpha = .55f), cornerRadius = CornerRadius(16.dp.toPx()))
                            drawRoundRect(GoldDeep, cornerRadius = CornerRadius(16.dp.toPx()), style = Stroke(4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx()))))
                        })
                    SheetText(puzzle.after, 66 * u)
                }
            }
        }
        puzzle.choices.forEachIndexed { i, letter ->
            key(i) {
                Scene(!solved, 260) {
                    val label = wc("حرف ", "Letter ") + letter
                    var held by remember { mutableStateOf(false) }
                    Box(Modifier.at(home(i).x - stone / 2, stoneTop, stone, stone)
                        .graphicsLayer {
                            translationX = drags[i].value.x * density
                            translationY = drags[i].value.y * density
                            scaleX = if (held) HELD else 1f
                            scaleY = scaleX
                        }
                        .semantics(mergeDescendants = true) {
                            contentDescription = label
                            role = Role.Button
                            onClick { drop(i); true }
                        }
                        // Drag it into the word, or just tap it.
                        .pointerInput(i, puzzle, sheet) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                if (busy || solved) return@awaitEachGesture
                                down.consume()
                                held = true
                                audio.play(OpeningSound.pick)
                                haptics.play()
                                var far = 0f
                                var up = false
                                try {
                                    while (true) {
                                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                        if (!change.pressed) { up = true; break }
                                        drags[i].value += change.positionChange() * HELD / density
                                        far = maxOf(far, drags[i].value.getDistance())
                                        val target = gapAt()
                                        val over = target != null && (home(i) + drags[i].value - target).getDistance() < 78 * u
                                        if (over && !near) audio.play(OpeningSound.near)
                                        near = over
                                        change.consume()
                                    }
                                } finally {
                                    held = false
                                    val into = up && (near || far < 8f)
                                    near = false
                                    if (into) drop(i) else scope.launch { slide(i, Offset.Zero, 300) }
                                }
                            }
                        }
                        .gameEntrance().webPlate(radius = 24.dp, drop = 6.dp).background(gold), contentAlignment = Alignment.Center) {
                        SheetText(letter, stone * .5f)
                    }
                }
            }
        }
        val path = remember(sheet) {
            listOf(Key(0f, sheet.width / 2, wordMiddle, 0f, -90f), Key(.28f, sheet.width / 2, wordMiddle, 1.9f), Key(.58f, sheet.width / 2, wordMiddle, 1.7f, 8f),
                Key(1f, sheet.x(221f), sheet.y(378f) + 24 * u, .75f, 360f))
        }
        Canvas(Modifier.fillMaxSize()) {
            if (flight.floatValue >= 0f) path.at(flight.floatValue).let {
                goldStar(Offset(it.x, it.y) * density, 80 * u * it.scale * density, it.turn)
            }
        }
    }
}
