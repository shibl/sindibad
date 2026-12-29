@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui

import kotlinx.coroutines.delay
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.*
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.audio.OpeningSound
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.*
import org.sindibad.android.ui.opening.*
import org.sindibad.android.ui.sea.SailingInterlude
import org.sindibad.android.ui.sea.Sea3DMap
import org.sindibad.android.ui.sea.VoyageRoute

// The sea map with its floating buttons, and the lesson list of an island.

@Composable
internal fun SeaMap(profile: Profile, calm: Boolean, state: AppUiState, vm: GameViewModel) {
    var failed by rememberSaveable { mutableStateOf(false) }
    var hudHeight by remember { mutableIntStateOf(0) }
    var showPort by rememberSaveable(profile.id) {
        mutableStateOf("home" !in profile.helpersMet && state.shipAt in setOf("home", "farm"))
    }
    var showGrades by rememberSaveable { mutableStateOf(false) }
    val portName = openingChart.port.local(state.store.language)
    val openPort = { showPort = true }
    val density = LocalDensity.current
    val quality = org.sindibad.android.ui.isle.rememberQuality(calm)
    val talkBack = org.sindibad.android.ui.isle.rememberTouchExploration()
    val use3D = !state.guidedSeaRoute && !failed && !talkBack
    val bottomClearance = GameHudBottomInsets.getBottom(density)
    // A new captain first sails in to Arwad; the buttons and the welcome wait until the whole sea is seen.
    val arriving = state.arriving && use3D && !calm
    LaunchedEffect(state.arriving, arriving) { if (state.arriving && !arriving) vm.arrived() }
    var welcome by remember { mutableStateOf(!arriving) }
    LaunchedEffect(arriving) { if (!arriving && !welcome) { delay(1600); welcome = true } }
    val hud by animateFloatAsState(if (arriving) 0f else 1f, tween(700), label = "sea buttons")
    var passage by remember(profile.id) { mutableStateOf<Island?>(null) }
    val sailFlat: (Island) -> Unit = { passage = it }
    val open: (Island) -> Unit = { island ->
        vm.moor(island.id)
        if (island.id == "arabic" && !talkBack) vm.openLettersWalk()
        else if (!failed && !talkBack && org.sindibad.android.content.Places.of(island.id) != null) vm.openIsle(island.id)
        else vm.openIslandScreen(island.id)
    }
    Box(Modifier.fillMaxSize()) {
        if (hudHeight > 0) {
            if (use3D) Sea3DMap(profile, calm, quality, state.shipAt, open, onFailed = { failed = true },
                topHudPx = hudHeight, bottomInsetPx = bottomClearance,
                onPort = openPort, onSailFallback = sailFlat, arriving = arriving, onArrived = vm::arrived)
            else VoyageRoute(profile, calm, sailFlat, Modifier.padding(top = with(density) { hudHeight.toDp() })
                .windowInsetsPadding(GameHudBottomInsets))
        }
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .onSizeChanged { hudHeight = it.height }
            .graphicsLayer { alpha = hud }
            .background(Brush.verticalGradient(0f to Color.Black.copy(alpha = .42f),
                .56f to Color.Black.copy(alpha = .24f), 1f to Color.Transparent))
            .windowInsetsPadding(GameHudTopInsets)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 13.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val journey = wc("رحلتي", "My journey")
                Box(Modifier.size(48.dp).semantics { contentDescription = journey }
                    .gameClickable(role = Role.Button) { vm.navigate(Screen.Journey) }, contentAlignment = Alignment.Center) {
                    HeroFace(profile.hero, Modifier.size(44.dp))
                }
                val change = wc("غيّر الصف", "Change grade")
                Box(Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = change }
                    .gameClickable(role = Role.Button) { showGrades = true }, contentAlignment = Alignment.CenterStart) {
                    OutlinedWebText("${gradeName(profile.grade ?: GRADES.last, state.store.language)} ▾", 19.sp, Color.White, 4.dp)
                }
                SeaHudText("★ ${travelStars(profile)}/${remember { maximumTravelStars() }}")
                SeaHudText("🦪 ${profile.pearls}", onClick = { vm.navigate(Screen.Shop) })
                val settings = wc("الإعدادات", "Settings")
                SeaHudText("⚙", Modifier.size(48.dp).semantics { contentDescription = settings },
                    icon = true, onClick = { vm.navigate(Screen.Settings) })
            }
            if (!use3D) Box(Modifier.widthIn(max = 620.dp).fillMaxWidth()) { SeaHudText(portName, onClick = openPort) }
        }
        if (arriving) Box(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
        })
        passage?.let { island ->
            val name = openingChart.stops[island.id]?.name?.local(state.store.language) ?: island.name
            SailingInterlude(profile, island, name) { open(island) }
        }
    }
    GradePicker(showGrades, profile.grade, close = { showGrades = false }) {
        showGrades = false
        if (it != profile.grade) vm.chooseGrade(it)
    }
    ArwadIntroduction(showPort && welcome && passage == null, portName, use3D) {
        showPort = false
        if ("home" !in profile.helpersMet) vm.meetHelper("home")
    }
}

@Composable
private fun GradePicker(shown: Boolean, current: Int?, close: () -> Unit, choose: (Int) -> Unit) {
    val audio = LocalGameAudio.current
    val language = LocalWebLanguage.current
    GameDialog(shown, onDismissRequest = close) {
        PaperCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                WebText(wc("في أيّ صفّ أنت؟", "What grade are you in?"), 23.sp, bold = true)
                for (row in GRADES.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (grade in row) {
                        val name = gradeName(grade, language)
                        Box(Modifier.size(72.dp).semantics { contentDescription = name; selected = grade == current }
                            .gameClickable(role = Role.RadioButton) { audio.play(OpeningSound.grade(grade)); choose(grade) }
                            .webPlate(radius = 20.dp, drop = 5.dp).background(if (grade == current) Gold else Color.White),
                            contentAlignment = Alignment.Center) { WebText(grade.toString(), 32.sp, bold = true) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArwadIntroduction(shown: Boolean, portName: String, map3D: Boolean, close: () -> Unit) {
    GameDialog(shown, onDismissRequest = close) {
        PaperCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SharedArt("islands/port", null, Modifier.fillMaxWidth().height(84.dp))
                WebText(portName, 25.sp, bold = true)
                WebText(wc("أهلاً بك في مينائنا! لكلّ مادّةٍ جزيرةٌ في بحر المعرفة.",
                    "Welcome to our port! Each subject has its own island in the sea of knowledge."), 17.sp)
                if (map3D) WebText(wc("حرّك الخريطة بإصبعك لترى كلّ الجزر، ثم المس جزيرةً لنبحر إليها!",
                    "Slide the map to see all the islands, then tap one to sail there!"), 16.sp)
                else WebText(wc("تنقّل بين محطّات الرحلة، ثم المس جزيرةً لنبحر إليها!",
                    "Browse the voyage stops, then tap an island to sail there!"), 16.sp)
                WebText(wc("ابدأ بشرح كل درس على الجزيرة، ثم جرّب النشاط واستعن بالتلميح عند الحاجة.",
                    "Start with the island lesson, then try the activity. Use the hint whenever you need it."), 16.sp)
                WebButton(wc("إلى البحر", "To the sea"), Modifier.fillMaxWidth(), onClick = close)
            }
        }
    }
}

@Composable
private fun SeaHudText(label: String, modifier: Modifier = Modifier, icon: Boolean = false, onClick: (() -> Unit)? = null) {
    val action = if (onClick == null) Modifier else Modifier.heightIn(min = 48.dp).gameClickable(role = Role.Button, onClick = onClick)
    Box(modifier.then(action).padding(horizontal = 4.dp).gameEntrance(), contentAlignment = Alignment.Center) {
        OutlinedWebText(label, if (icon) 24.sp else 14.sp, Color.White, 3.dp)
    }
}

@Composable
internal fun SubjectIsland(region: String, profile: Profile, open: (String) -> Unit) {
    val island = islands.first { it.id == region }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                SharedArt("islands/${island.art}", null, Modifier.height(150.dp))
                Text(if (region == "math") "أبحر بالأرقام، وجّه السفينة، وأدِر الناعورة" else if (region == "arabic") "كل جملة شيفرة… وأنت مَن يفكّها" else island.subject, color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            }
        }
        if (region in listOf("arabic", "math")) item { PaperCard(Modifier.fillMaxWidth()) {
            val ready = Topics.guardianReady(profile, region)
            SharedArt("guardians/$region/${if (region in profile.guardians) "happy" else "ok"}", null, Modifier.height(90.dp).fillMaxWidth())
            Text(if (ready) "الحارس يتحدّاك!" else "اجمع نجمة في كل درس قبل تحدّي الحارس")
            GoldButton("تحدّي الحارس", ready) { open("guardian-$region") }
        } }
        items(Topics.inRegion(region), key = { it.id }) { topic ->
            PressSurface(onClick = { open(topic.id) }, color = Paper, shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(topic.title, style = MaterialTheme.typography.titleLarge)
                    Text(topic.blurb, style = MaterialTheme.typography.bodyMedium)
                    Stars(profile.topics[topic.id]?.stars ?: 0)
                }
            }
        }
    }
}
