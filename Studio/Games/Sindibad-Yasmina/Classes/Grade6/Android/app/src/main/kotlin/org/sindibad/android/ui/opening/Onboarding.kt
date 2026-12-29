package org.sindibad.android.ui.opening

import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Job
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.sindibad.android.AppUiState
import org.sindibad.android.GameViewModel
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.audio.OpeningSound
import org.sindibad.android.audio.Score
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.StoryStep
import org.sindibad.android.domain.firstStoryStep
import org.sindibad.android.domain.storySteps
import org.sindibad.android.ui.GameHudBottomInsets
import org.sindibad.android.ui.GameHudTopInsets
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.LocalCalmMotion
import org.sindibad.android.ui.GamePanel
import org.sindibad.android.ui.SharedArt
import org.sindibad.android.ui.awaitPictures
import org.sindibad.android.ui.dialogueBreath
import org.sindibad.android.ui.gameClickable
import org.sindibad.android.ui.gameMotion

// The playable opening for a new child: open Hudhud's letter, wipe the fog off an island, choose who jumps aboard and the
// grade, see the name painted on the sail, win the first star, and look at the map. One scene that never cuts: the sky, the island
// and the ship stay, and glide to their next place. The parts are in OnboardingScenes.kt, the tools in OnboardingKit.kt.

/** A sentence in both languages, so it follows the language button while it is on screen. */
internal class Words(val ar: String, val en: String)

/** The button at the foot of a scene. */
internal class NextStep(val label: Words, val sound: Score, val go: () -> Unit)

/** What the scenes share: who speaks, what the button says, and the sparks. */
internal class OnboardingStage(sheet: Sheet, step: StoryStep, val sparks: Sparks, val clock: FloatState) {
    var sheet by mutableStateOf(sheet)
    var step by mutableStateOf(step)
        private set
    var line by mutableStateOf<Words?>(null)
        private set
    var next by mutableStateOf<NextStep?>(null)
    /** Hudhud sets off with the letter. */
    val takeOff = CompletableDeferred<Unit>()

    fun open(to: StoryStep) {
        step = to
        line = null
        next = null
    }
    /** A scene that is already fading out has nothing more to say. */
    fun say(from: StoryStep, words: Words) { if (step == from) line = words }
    fun offer(from: StoryStep, label: Words, sound: Score = OpeningSound.press, go: () -> Unit) {
        if (step == from) next = NextStep(label, sound, go)
    }
}

@Composable
internal fun Onboarding(state: AppUiState, vm: GameViewModel, calm: Boolean) {
    val density = LocalDensity.current
    val top = with(density) { GameHudTopInsets.getTop(this).toDp().value }
    val bottom = with(density) { GameHudBottomInsets.getBottom(this).toDp().value }
    val steps = rememberSaveable { ArrayList(storySteps(state.store, state.newChild)) }
    var step by rememberSaveable { mutableStateOf(firstStoryStep(state.store, state.newChild)) }
    // Who is already saved: the child who comes back to the star, or a player who only has the grade left to choose.
    val player = state.store.active.takeUnless { state.newChild }
    var hero by rememberSaveable { mutableStateOf(player?.hero) }
    var grade by rememberSaveable { mutableStateOf(player?.grade) }
    var name by rememberSaveable { mutableStateOf(player?.name.orEmpty()) }
    var star by rememberSaveable { mutableStateOf(false) }
    var language by rememberSaveable { mutableStateOf<GameLanguage?>(null) }
    val scope = rememberCoroutineScope()
    // The other language is read from the other side: Hudhud and his words fade out, change sides and fade in.
    val spoken by rememberUpdatedState(state.store.language)
    val words = remember { Animatable(1f) }
    var turning by remember { mutableStateOf<Job?>(null) }
    fun speak(chosen: GameLanguage) {
        language = chosen
        turning?.cancel()
        turning = scope.launch {
            if (spoken != chosen) {
                words.animateTo(0f, tween(180))
                vm.chooseLanguage(chosen)
                withTimeoutOrNull(1500) { snapshotFlow { spoken }.first { it == chosen } }
            }
            words.animateTo(1f, tween(280))
        }
    }
    val audio = LocalGameAudio.current
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { OpeningSound.warmUp() } }
    val clock = rememberSceneClock()
    val sparks = remember { Sparks(scope) }.also { it.calm = calm }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val sheet = remember(maxWidth, maxHeight, top, bottom) { Sheet(maxWidth.value, maxHeight.value, top, bottom) }
        val stage = remember { OnboardingStage(sheet, step, sparks, clock) }
        if (stage.sheet !== sheet) stage.sheet = sheet
        fun move(to: StoryStep) {
            stage.open(to)
            step = to
            audio.play(OpeningSound.glide)
        }
        var clear by remember { mutableStateOf(step != StoryStep.Letter && step != StoryStep.Fog) }
        var aboard by remember { mutableStateOf(if (step > StoryStep.Hero) hero else null) }
        var lit by remember { mutableStateOf(false) }
        val found = remember { mutableStateListOf(clear, clear, clear) }
        val dip = remember { mutableFloatStateOf(0f) }

        fun rock() {
            scope.launch {
                if (!calm) gameMotion(700) { t -> dip.floatValue = sin(t * 2 * PI.toFloat()) * (1f - t) }
                dip.floatValue = 0f
            }
        }

        // The harbour stays as it is when the words change to the other side.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Backdrop(sheet, step, clear, calm) }
        val awake = step == StoryStep.Fog && clear
        LettersIsland(step, stage, found, asking = awake || step == StoryStep.Star, happy = awake || lit, lit = lit)
        Ship(step, stage, name, grade, aboard, dip)

        Scene(step == StoryStep.Letter) {
            LetterScene(stage) { move(StoryStep.Fog) }
        }
        Scene(step == StoryStep.Fog) {
            FogScene(stage, clear, onFound = { found[it] = true }, onClear = { clear = true }) { move(StoryStep.Hero) }
        }
        Scene(step == StoryStep.Hero) {
            HeroScene(stage, choose = { hero = it }, leaveDeck = { aboard = null }, land = {
                aboard = it
                rock()
            }) { move(if (StoryStep.Language in steps) StoryStep.Language else StoryStep.Grade) }
        }
        Scene(step == StoryStep.Language) {
            LanguageScene(stage, language, choose = { speak(it) }) { move(StoryStep.Grade) }
        }
        Scene(step == StoryStep.Grade) {
            GradeScene(stage, grade, choose = { grade = it; rock() }) {
                if (player == null) move(StoryStep.Name) else grade?.let(vm::chooseGrade)
            }
        }
        Scene(step == StoryStep.Name) {
            NameScene(stage, name, state.busy, state.error != null, change = { name = it }) {
                hero?.let { who -> grade?.let { vm.createProfile(name, who, it) } }
            }
        }
        Scene(step == StoryStep.Star) {
            StarScene(stage, won = { star = true }, light = { lit = true }) { vm.finishIntro(star) }
        }
        // The name is saved: on to the first star. (Another child on the phone sails off from createProfile instead.)
        val saved = state.store.active?.takeIf { !it.introSeen && !state.newChild }
        LaunchedEffect(saved, step) { if (saved?.grade != null && (step == StoryStep.Name || step == StoryStep.Grade)) move(StoryStep.Star) }

        Box(Modifier.fillMaxSize().graphicsLayer { alpha = words.value }) {
        Hudhud(step, stage)
        if (steps.size > 1) Route(steps.indexOf(step).coerceAtLeast(0), steps.size, Modifier.align(Alignment.TopCenter)
            .padding(start = 44.dp, end = 44.dp, top = (sheet.top + 6f).dp).widthIn(max = 420.dp).fillMaxWidth().height(54.dp))
        }
        GamePanelValue(stage.next, Modifier.align(Alignment.BottomCenter).padding(bottom = (sheet.bottom + 16f).dp)) { next ->
            WebButton(wc(next.label.ar, next.label.en), enabled = !state.busy, sound = next.sound) { stage.next = null; next.go() }
        }
        sparks.Draw()
    }
}

/** Night, then fog, then day over the harbour. */
@Composable
private fun Backdrop(sheet: Sheet, step: StoryStep, clear: Boolean, calm: Boolean) {
    val night = glide(if (step == StoryStep.Letter) 1f else 0f, 1400)
    val fog = glide(if (step == StoryStep.Fog && !clear) 1f else 0f, 1400)
    val beach = glide(if (step in setOf(StoryStep.Fog, StoryStep.Star)) 1f else 0f, 1200)
    // The heroes stand on the sand, however short the phone is.
    val near = glide(if (step == StoryStep.Hero) sheet.heroBeach else 1f, 1200)
    val day by remember { derivedStateOf { night.floatValue < 1f } }
    val dark by remember { derivedStateOf { night.floatValue > 0f } }
    if (day) PortScenery(calm, Modifier.fillMaxSize(), PortTime.Day, { beach.floatValue }, { near.floatValue })
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = fog.floatValue }.background(Brush.verticalGradient(
        0f to Color(0xFF8FA5BD), .40f to Color(0xFFB5C5D4), .48f to Color(0xFFC6D2DC), .4801f to Color(0xFF8CA7BC), 1f to Color(0xFF5B7896))))
    if (dark) PortScenery(calm, Modifier.fillMaxSize().graphicsLayer { alpha = night.floatValue }, PortTime.Night)
}

private const val FLIGHT = 2200

/** The guide: he flies in with the letter, then stays beside his words. Tap him and he hops. */
@Composable
private fun BoxScope.Hudhud(step: StoryStep, stage: OnboardingStage) {
    val calm = LocalCalmMotion.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val audio = LocalGameAudio.current
    val scope = rememberCoroutineScope()
    val flight = remember { mutableFloatStateOf(if (step == StoryStep.Letter && !calm) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (flight.floatValue < 1f) {
            // The sound is made first, and he sets off when it is heard.
            withContext(Dispatchers.Default) { OpeningSound.wings }
            awaitPictures()
            delay(LETTER_WAIT)
            audio.playHeard(OpeningSound.wings)
            stage.takeOff.complete(Unit)
            gameMotion(FLIGHT) { flight.floatValue = it }
        } else {
            delay(LETTER_WAIT)
            stage.takeOff.complete(Unit)
        }
    }
    val hop = remember { mutableFloatStateOf(0f) }
    val path = remember { listOf(Key(0f, 170f, 330f), Key(.55f, -60f, 130f, turn = -8f), Key(1f, 0f, 0f)) }
    val greet = wc("هُدهُد", "Hudhud")
    Row(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxWidth()
        .padding(start = 8.dp, end = 14.dp, top = (stage.sheet.top + 66f).dp).heightIn(min = 88.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val wing = { if (flight.floatValue < 1f) OpeningSound.wingAt(flight.floatValue * FLIGHT / 1000.0) else 0f }
        Box(Modifier.size(92.dp, 81.dp)
            .graphicsLayer {
                val key = path.at(flight.floatValue)
                val side = if (rtl) 1f else -1f
                translationX = key.x.dp.toPx() * side
                // Each stroke of the wing lifts him.
                translationY = key.y.dp.toPx() - hop.floatValue * 26.dp.toPx() + wing() * 6.dp.toPx()
                rotationZ = key.turn * side - hop.floatValue * 9f * side
                // He looks at his words.
                scaleX = side
            }
            .semantics { contentDescription = greet }
            .gameClickable(remember { MutableInteractionSource() }, null) {
                audio.play(OpeningSound.questions)
                scope.launch { if (!calm) gameMotion(620) { hop.floatValue = abs(sin(it * 2 * PI.toFloat())) * (1f - it * .6f) }; hop.floatValue = 0f }
            }
            .dialogueBreath()) {
            SharedArt("opening/hudhud-body", null, Modifier.fillMaxSize())
            SharedArt("opening/hudhud-wing", null, Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(.475f, .62f)
                rotationZ = -68f * wing()
            })
        }
        GamePanelValue(stage.line, Modifier.weight(1f)) { SpeechPanel(wc(it.ar, it.en)) }
    }
}

/** A little ship on its way through the scenes. */
@Composable
private fun Route(at: Int, count: Int, modifier: Modifier) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val place = glide(at.toFloat() / (count - 1), 1000)
    fun x(share: Float, width: Float) = width * if (rtl) 1f - share else share
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            repeat(count) { i ->
                val center = Offset(x(i.toFloat() / (count - 1), size.width), size.height / 2)
                drawCircle(if (i <= at) Gold else Color.White.copy(alpha = .6f), 5.dp.toPx(), center)
                drawCircle(Ink, 5.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val width = constraints.maxWidth.toFloat()
            SharedArt("ships/empty", null, Modifier.at(-21f, 9f, 42f, 30f).graphicsLayer { translationX = x(place.floatValue, width) })
        }
    }
}
