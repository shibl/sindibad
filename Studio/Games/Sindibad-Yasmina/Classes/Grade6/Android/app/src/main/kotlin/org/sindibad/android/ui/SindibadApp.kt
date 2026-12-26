@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.sindibad.android.*
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.audio.LocalEffectsVolume
import androidx.compose.ui.text.AnnotatedString
import kotlin.math.roundToInt
import org.sindibad.android.audio.rememberGameAudio
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.*
import org.sindibad.android.ui.farm.FarmIsland
import org.sindibad.android.ui.music.IslandQuest
import org.sindibad.android.ui.music.MusicIsland
import org.sindibad.android.ui.science.ScienceIsland
import org.sindibad.android.ui.english.EnglishIsland
import org.sindibad.android.ui.english.WordBookScreen
import org.sindibad.android.domain.english.hasWord
import org.sindibad.android.ui.atlas.AtlasIsland
import org.sindibad.android.ui.atlas.GlobeScreen
import org.sindibad.android.ui.sea.Sea3DMap
import org.sindibad.android.ui.sea.VoyageRoute
import org.sindibad.android.ui.sea.SailingInterlude
import org.sindibad.android.ui.opening.*
import org.sindibad.android.ui.walk.LettersWalk
import org.sindibad.android.ui.walk.ResidentWorkshop
import org.sindibad.android.ui.walk.ResidentPreview
import org.sindibad.android.ui.walk.workplace

@Composable
fun SindibadApp(vm: GameViewModel) {
    val state by vm.ui.collectAsStateWithLifecycle()
    val prefs = state.store.active?.preferences ?: Preferences()
    val audio = rememberGameAudio(state, prefs)
    val haptics = rememberGameHaptics(prefs.haptics)
    var previousRun by remember { mutableStateOf<ClosingRun?>(null) }
    var previousFarm by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var celebratedRun by remember { mutableStateOf<String?>(null) }
    CompositionLocalProvider(LocalGameAudio provides audio, LocalEffectsVolume provides prefs.soundVolume, LocalGameHaptics provides haptics, LocalCalmMotion provides prefs.calm) {
        CloudTransition(state, prefs.calm) { scene ->
            val run = scene.closingRun()
            var celebration by remember { mutableStateOf<String?>(null) }
            val farmRuns = if (scene.screen == Screen.Farm) {
                scene.store.active?.barn?.runs.orEmpty().values.associate { farm ->
                    val quest = FarmBook.book.quests.firstOrNull { it.id == farm.quest }
                    farm.id to (quest != null && farm.phase(quest) == FarmPhase.Done && farm.stars() > 0)
                }
            } else emptyMap()
            LaunchedEffect(run, farmRuns) {
                val closed = previousRun
                previousRun = run
                if (run?.won == true && closed?.id == run.id && !closed.won) {
                    celebratedRun = run.id
                    celebration = run.id
                    audio.celebrate()
                } else if (closed != null && closed.id != run?.id && closed.id != celebratedRun) {
                    audio.playOutcome(if (closed.won) JourneySound.win else JourneySound.loss)
                }
                val farmWin = farmRuns.entries.firstOrNull { (id, won) -> won && previousFarm[id] == false }
                previousFarm = farmRuns
                if (scene.screen == Screen.Farm && farmWin != null) {
                    celebration = farmWin.key
                    audio.celebrate()
                }
            }
            Box(Modifier.fillMaxSize()) {
                GameContent(vm, scene, prefs)
                StageCelebration(celebration, prefs.calm)
            }
        }
    }
}

private data class ClosingRun(val id: String, val won: Boolean)

private fun AppUiState.closingRun(): ClosingRun? = when (screen) {
    Screen.Quest -> quest?.let { ClosingRun(it.id, it.finished && (it.total == 0.0 || it.stars > 0)) }
    Screen.Lesson -> session?.let {
        val won = if (it.guardian) it.guardianHealth == 0 else starsFor(it.correct, it.questionIds.size) > 0
        ClosingRun(it.id, it.finished && won)
    }
    else -> null
}

@Composable
private fun GameContent(vm: GameViewModel, state: AppUiState, prefs: Preferences) {
    var exitLesson by remember { mutableStateOf(false) }
    var exitQuest by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val openSettings: () -> Unit = { settingsOpen = true }
    val requestBack: () -> Unit = {
        val session = state.session
        val quest = state.quest
        when {
            state.screen == Screen.Quest -> when {
                quest != null && !quest.finished -> exitQuest = true
                quest != null && state.store.active?.completedSessions?.contains(quest.id) != true -> if (!state.busy) vm.saveQuest() else Unit
                else -> vm.back()
            }
            state.screen != Screen.Lesson -> vm.back()
            session?.finished == false -> exitLesson = true
            session != null && state.store.active?.completedSessions?.contains(session.id) != true -> vm.saveResult()
            else -> vm.back()
        }
    }
    SindibadTheme(prefs.largeText) {
        OpeningUi(if (state.screen.openingWebLayout) state.store.language else GameLanguage.Arabic) {
        BackHandler(state.screen != Screen.Home, onBack = requestBack)
        Feedback(state.session?.takeIf { state.screen == Screen.Lesson && vm.lettersJob(it) == null })
        LaunchedEffect(state.session?.id, state.session?.finished) {
            if (state.session?.finished == true) vm.saveResult()
        }
        val edgeScene = state.screen in setOf(Screen.Sea, Screen.Story, Screen.LettersWalk, Screen.Isle)
        Box(Modifier.fillMaxSize()) {
            if (state.screen.portBackdrop) PortScenery(prefs.calm, Modifier.fillMaxSize()) else OceanBackground()
            Column(Modifier.fillMaxSize().then(if (edgeScene) Modifier else Modifier.safeDrawingPadding())) {
                if (!state.loading && !state.screen.openingWebLayout && !edgeScene) AppBar(state, vm, requestBack, openSettings)
                GamePanelValue(state.error) { message ->
                    PaperCard(Modifier.padding(horizontal = 16.dp)) {
                        Text(message, color = MaterialTheme.colorScheme.error)
                        MotionTextButton(onClick = { if (state.session?.finished == true) vm.saveResult() else vm.retryLoad() }) { Text("حاول مرة أخرى") }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    val sceneModifier = if (edgeScene) Modifier else Modifier.widthIn(max = 840.dp)
                    StageViewport(state.screen, sceneModifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                        if (state.loading) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Gold)
                        } else when (state.screen) {
                            Screen.Home -> WebTitle(state, vm, prefs.calm)
                            Screen.Profiles -> WebProfiles(state, vm)
                            Screen.HeroSelect -> WebHeroSelect(state, vm, prefs.calm)
                            Screen.Story -> state.store.active?.let { WebStory(it, vm::finishIntro) }
                            Screen.Voyages -> WebVoyages(state.store.active, vm::sail, requestBack)
                            Screen.Parents -> WebParents(state, vm)
                            Screen.Sea -> SeaMap(state.store.active ?: return@Box, prefs.calm, state, vm)
                            Screen.Isle -> org.sindibad.android.ui.isle.Isle3D(state.isle ?: return@Box, state.store.active ?: return@Box, vm, openSettings) {
                                // No 3D here: the island's own list screen instead.
                                val region = state.isle
                                vm.back()
                                if (region != null) vm.openIslandScreen(region)
                            }
                            Screen.Arabic -> SubjectIsland("arabic", state.store.active ?: return@Box, vm::startTopic)
                            Screen.LettersWalk -> state.store.active?.let { profile -> key(profile.id) { LettersWalk(profile, vm, openSettings) } }
                            Screen.Music -> MusicIsland(state.store.active ?: return@Box, vm)
                            Screen.Quest -> IslandQuest(state, vm)
                            Screen.Science -> ScienceIsland(state.store.active ?: return@Box, vm)
                            Screen.Atlas -> AtlasIsland(state.store.active ?: return@Box, vm)
                            Screen.Globe -> GlobeScreen(state.store.active ?: return@Box, vm)
                            Screen.Art -> org.sindibad.android.ui.art.ArtIsland(state.store.active ?: return@Box, vm)
                            Screen.Easel -> org.sindibad.android.ui.art.EaselScreen(state.store.active ?: return@Box, vm)
                            Screen.ArtGallery -> org.sindibad.android.ui.art.ArtGalleryScreen(state.store.active ?: return@Box, vm)
                            Screen.English -> EnglishIsland(state.store.active ?: return@Box, vm)
                            Screen.WordBook -> WordBookScreen(state.store.active ?: return@Box, vm)
                            Screen.Farm -> FarmIsland(state.store.active ?: return@Box, vm)
                            Screen.Math -> SubjectIsland("math", state.store.active ?: return@Box, vm::startTopic)
                            Screen.Treasure -> TreasureIsland(state.store.active ?: return@Box, vm)
                            Screen.Review -> ReviewList(state.store.active ?: return@Box, vm::startTopic)
                            Screen.Shop -> PearlShop(state.store.active ?: return@Box, state.busy, vm)
                            Screen.Certificate -> Certificate(state.store.active ?: return@Box)
                            Screen.Lesson -> state.session?.let { session ->
                                val job = vm.lettersJob(session)
                                if (job != null && session.phase == Phase.Learn) {
                                    val cards = Topics.get(session.topicId, session.seed).cards
                                    ResidentPreview(job, cards[session.cardIndex], session.cardIndex + 1, cards.size, vm::nextCard)
                                } else if (job != null)
                                    ResidentWorkshop(job, session, state.store.active ?: return@Box, vm)
                                else Lesson(session, state, vm)
                            }
                            Screen.Journey -> Journey(state.store.active ?: return@Box, vm)
                            Screen.Settings -> Settings(prefs, state.busy, vm::preferences)
                            Screen.About -> About()
                        }
                    }
                    }
                }
            }
            if (!state.loading && state.screen.openingWebLayout && state.screen != Screen.Sea) {
                Box(Modifier.fillMaxWidth().windowInsetsPadding(GameHudTopInsets).padding(top = 6.dp, end = 12.dp)) {
                    OpeningLanguageControl(state.store.language, vm::chooseLanguage, Modifier.align(Alignment.TopEnd))
                }
            }
            GameDialog(settingsOpen, { if (!state.busy) settingsOpen = false }) {
                PaperCard(Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
                    Text(wc("الإعدادات", "Settings"), style = MaterialTheme.typography.headlineSmall)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsControls(prefs, state.busy, vm::preferences)
                    }
                    GoldButton(wc("متابعة اللعب", "Resume game"), !state.busy) { settingsOpen = false }
                }
            }
            GameAlert(shown = exitQuest,
                onDismissRequest = { exitQuest = false },
                title = { Text("العودة إلى الجزيرة؟") },
                text = { Text(if (state.quest?.island == "art") "لا بأس! نكمل الرسم متى شئت. 🖌️ تبقى خطوتك محفوظة ما دام التطبيق يذكرها، وتُحفظ النجوم واللوحة في الرواق عند إكمال الدرس."
                    else if (state.quest?.island == "social") "لا بأس! نكمل الرحلة متى شئت. 🧭 تبقى خطوتك محفوظة ما دام التطبيق يذكرها، وتُحفظ النجوم وشعاع البوصلة عند إكمال الدرس."
                    else "لا بأس! نكمل الدرس متى شئت. 🎵 تبقى خطوتك محفوظة ما دام التطبيق يذكرها، وتُحفظ النجوم والنوتة الذهبية عند إكمال الدرس.") },
                confirmButton = { MotionTextButton(onClick = { exitQuest = false; vm.back() }) { Text("العودة") } },
                dismissButton = { MotionTextButton(onClick = { exitQuest = false }) { Text("أكمل الدرس") } },
            )
            GameAlert(shown = exitLesson,
                onDismissRequest = { exitLesson = false },
                title = { Text("العودة إلى الجزيرة؟") },
                text = { Text("يمكنك متابعة هذا الدرس عند فتحه مجدداً ما دامت الجلسة محفوظة. تُحفظ النجوم عند إكمال الدرس.") },
                confirmButton = { MotionTextButton(onClick = { exitLesson = false; vm.back() }) { Text("العودة") } },
                dismissButton = { MotionTextButton(onClick = { exitLesson = false }) { Text("أكمل الدرس") } },
            )
        }
        }
    }
}

@Composable
private fun OceanBackground() {
    Canvas(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF70C9E4), Color(0xFF248FB4), Sea)))) {
        repeat(24) { i ->
            val y = size.height * (i + 1) / 25
            val x = ((i * 97) % 320) / 320f * size.width
            drawLine(Color.White.copy(alpha = .12f), Offset(x, y), Offset(x + 48.dp.toPx(), y - 3.dp.toPx()), 2.dp.toPx())
        }
    }
}

@Composable
private fun AppBar(state: AppUiState, vm: GameViewModel, back: () -> Unit, openSettings: () -> Unit) {
    val title = when (state.screen) {
        Screen.Home -> "رحلات سندباد وياسمينة"
        Screen.HeroSelect -> "اختر بطلك"
        Screen.Story -> "رحلات سندباد وياسمينة"
        Screen.Parents -> "لوحة الأهل"
        Screen.Voyages -> "خريطة الرحلات"
        Screen.Sea -> "بحر الصف السادس"
        Screen.Isle -> state.isle?.let { org.sindibad.android.content.Places.of(it)?.title } ?: "جزيرة"
        Screen.Music -> "جزيرة الأنغام"
        Screen.Science -> "جزيرة العلوم"
        Screen.Atlas -> "جزيرة الأطلس"
        Screen.Art -> "جزيرة الألوان"
        Screen.Easel -> "🖌️ مرسمي"
        Screen.ArtGallery -> "🖼️ رواق اللوحات"
        Screen.English -> "جزيرة Hello"
        Screen.WordBook -> "📖 دفتر كلماتي"
        Screen.Farm -> "مزرعتي السعيدة"
        Screen.Arabic, Screen.LettersWalk -> "جزيرة الحروف"
        Screen.Math -> "جزيرة الأرقام"
        Screen.Treasure -> "جزيرة الكنز"
        Screen.Review -> "أراجع ما تعلّمت"
        Screen.Shop -> "سوق الميناء"
        Screen.Certificate -> "شهادتي"
        Screen.Lesson -> state.session?.let(vm::lettersJob)?.workplace ?: "نتعلّم مع هُدهُد"
        Screen.Quest -> islands.firstOrNull { it.id == state.quest?.island }?.name ?: "درس"
        Screen.Journey -> "رحلتي"
        Screen.Settings -> "الإعدادات"
        Screen.Profiles -> "مَن سيلعب؟"
        Screen.About -> "عن الرحلة"
        Screen.Globe -> "🌍 أطلس العالم"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (state.screen != Screen.Home) MotionTextButton(onClick = back) { Text(wc("رجوع", "Back"), color = Color.White) }
        if (state.screen in setOf(Screen.Arabic, Screen.Math, Screen.Science, Screen.Atlas, Screen.Music,
                Screen.Art, Screen.English, Screen.Treasure, Screen.Farm)) {
            MotionTextButton(onClick = vm::goHome, modifier = Modifier.semantics { contentDescription = "القائمة الرئيسية" }) {
                Text("⌂", color = Color.White, fontSize = 19.sp)
            }
        }
        Text(title, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (state.store.active != null && state.screen != Screen.Settings) {
            val description = wc("الإعدادات", "Settings")
            MotionTextButton(onClick = openSettings, modifier = Modifier.heightIn(min = 48.dp)
                .semantics { contentDescription = description }) { Text("⚙", color = Color.White, fontSize = 23.sp) }
        }
    }
}

@Composable
fun PaperCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.gameEntrance(), color = Paper, shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, Sand)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
internal fun GoldButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    MotionButton({ haptics.play(); audio.playSamples(JourneySound.tap); onClick() }, Modifier.fillMaxWidth().heightIn(min = 52.dp).gameEntrance(), enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
        shape = RoundedCornerShape(16.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun SeaMap(profile: Profile, calm: Boolean, state: AppUiState, vm: GameViewModel) {
    var failed by rememberSaveable { mutableStateOf(false) }
    var hudHeight by remember { mutableIntStateOf(0) }
    var showPort by rememberSaveable(profile.id) {
        mutableStateOf("home" !in profile.helpersMet && state.shipAt in setOf("home", "farm"))
    }
    val portName = openingChart.port.local(state.store.language)
    val openPort = { showPort = true }
    val density = LocalDensity.current
    val quality = org.sindibad.android.ui.isle.rememberQuality(calm)
    val talkBack = org.sindibad.android.ui.isle.rememberTouchExploration()
    val use3D = !state.guidedSeaRoute && !failed && !talkBack
    val bottomClearance = GameHudBottomInsets.getBottom(density)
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
                onPort = openPort, onSailFallback = sailFlat)
            else VoyageRoute(profile, calm, sailFlat, Modifier.padding(top = with(density) { hudHeight.toDp() })
                .windowInsetsPadding(GameHudBottomInsets))
        }
        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth()
            .onSizeChanged { hudHeight = it.height }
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
                OutlinedWebText(wc("الصف السادس", "Grade 6"), 19.sp, Color.White, 4.dp, Modifier.weight(1f))
                SeaHudText("★ ${travelStars(profile)}/${remember { maximumTravelStars() }}")
                SeaHudText("🦪 ${profile.pearls}", onClick = { vm.navigate(Screen.Shop) })
                val settings = wc("الإعدادات", "Settings")
                SeaHudText("⚙", Modifier.size(48.dp).semantics { contentDescription = settings },
                    icon = true, onClick = { vm.navigate(Screen.Settings) })
            }
            FlowRow(Modifier.widthIn(max = 620.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.Center) {
                SeaHudText(wc("🗺 كل الرحلات", "🗺 All voyages"), onClick = { vm.navigate(Screen.Voyages) })
                if (!failed && !talkBack) SeaHudText(
                    if (use3D) wc("مسار الرحلة", "Voyage route") else wc("خريطة البحر", "Sea map"),
                    onClick = { vm.showGuidedSeaRoute(use3D) })
                if (!use3D) SeaHudText(portName, onClick = openPort)
                OpeningLanguageControl(state.store.language, vm::chooseLanguage, compact = true)
            }
        }
        passage?.let { island ->
            val name = openingChart.stops[island.id]?.name?.local(state.store.language) ?: island.name
            SailingInterlude(profile, island, name) { open(island) }
        }
    }
    ArwadIntroduction(showPort && passage == null, portName, use3D) {
        showPort = false
        if ("home" !in profile.helpersMet) vm.meetHelper("home")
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
                WebText(wc("أهلاً بك! أنا هُدهُد. لكلّ مادّةٍ جزيرةٌ في بحر الصفّ السادس.",
                    "Welcome! I'm Hudhud. Each subject has its own island in the Grade 6 sea."), 17.sp)
                if (map3D) WebText(wc("حرّك الخريطة بإصبع، وكبّرها بإصبعين. اختر جزيرةً ثم اضغط «العب» للإبحار.",
                    "Drag to explore and pinch to zoom. Pick an island, then choose Play to sail there."), 16.sp)
                else WebText(wc("تنقّل بين محطّات الرحلة، واختر جزيرةً ثم اضغط «العب».",
                    "Browse the voyage stops, choose an island, then press Play."), 16.sp)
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
private fun SubjectIsland(region: String, profile: Profile, open: (String) -> Unit) {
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

@Composable
internal fun Stars(count: Int, modifier: Modifier = Modifier) {
    Text("★".repeat(count) + "☆".repeat(3 - count), modifier.semantics { contentDescription = "$count من 3 نجوم" },
        color = Color(0xFFAE7308), fontSize = 28.sp)
}

@Composable
internal fun ResultStars(count: Int) {
    if (count > 0) {
        val calm = LocalCalmMotion.current
        var entrance by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(count) { gameMotion(if (calm) 250 else 650) { entrance = it } }
        Text("★".repeat(count) + "☆".repeat(3 - count),
            Modifier.semantics { contentDescription = "$count من 3 نجوم" }.graphicsLayer {
                val pulse = if (calm) 0f else kotlin.math.sin(entrance * kotlin.math.PI).toFloat() * .18f
                scaleX = .8f + .2f * smoothMotion(entrance) + pulse
                scaleY = scaleX
                alpha = .6f + entrance * .4f
            }, color = Color(0xFFAE7308), fontSize = 40.sp, fontWeight = FontWeight.Bold)
    } else Stars(count)
}

@Composable
private fun Lesson(session: LessonSession, state: AppUiState, vm: GameViewModel) {
    val topic = remember(session.topicId, session.seed) { Topics.get(session.topicId, session.seed) }
    val saved = state.store.profiles.find { it.id == session.profileId }?.completedSessions?.contains(session.id) == true
    val scroll = rememberScrollState()
    LaunchedEffect(session.phase, session.index, session.cardIndex) { scroll.scrollTo(0) }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(topic.title, color = Color.White, style = MaterialTheme.typography.headlineSmall)
        when (session.phase) {
            Phase.Learn -> {
                val card = topic.cards[session.cardIndex]
                Text("أتعلّم  •  ${session.cardIndex + 1} / ${topic.cards.size}", color = Paper)
                PaperCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SharedArt("cosmetics/hudhud/${state.store.active?.variant("hat") ?: "original"}", "هُدهُد", Modifier.size(80.dp).dialogueBreath())
                        Text(card.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    }
                    if (card.spoken.isNotBlank()) SpokenPrompt(card.spoken, state.store.active?.preferences?.sound == true)
                    else TypedNarration(AnnotatedString(card.text), MaterialTheme.typography.bodyLarge)
                    card.art.forEach { id -> SharedArt(id, card.title, Modifier.fillMaxWidth().height(150.dp)) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        card.example.forEachIndexed { i, example ->
                            Surface(color = listOf(Rose, Teal, Color(0xFF8360A5))[i % 3].copy(alpha = .12f), shape = RoundedCornerShape(12.dp)) {
                                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(example, style = MaterialTheme.typography.titleLarge)
                                    card.labels.getOrNull(i)?.let { Text(it, color = Teal, style = MaterialTheme.typography.bodySmall) }
                                }
                            }
                        }
                    }
                    card.words.forEach { word ->
                        Text(word.en + " — " + word.ar)
                        Text(word.sentence)
                        val added = state.store.active?.hasWord(word.en) == true
                        MotionTextButton(enabled = !added, onClick = { vm.bookmarkWord(word) }) { Text(if (added) "✓" else "أضف إلى دفتر كلماتي") }
                    }
                    var practiceDone by rememberSaveable(session.id, session.cardIndex) { mutableStateOf(false) }
                    val hasPractice = card.response.isNotEmpty() || card.sequence.isNotEmpty()
                    if (hasPractice) key(session.id, session.cardIndex) { PracticeCard(card, session.seed, practiceDone) { practiceDone = true } }
                    var usedTools by rememberSaveable(session.id, session.cardIndex) { mutableStateOf<List<String>>(emptyList()) }
                    var toolHint by rememberSaveable(session.id, session.cardIndex) { mutableStateOf("") }
                    if (card.tools.isNotEmpty()) {
                        FlowRow {
                            card.tools.forEach { tool ->
                                MotionTextButton(enabled = tool !in usedTools, onClick = {
                                    if (tool in card.requiredTools) {
                                        usedTools = usedTools + tool
                                        toolHint = tool + " ✓"
                                    } else toolHint = "حاول بأداة أخرى"
                                }) { Text(tool) }
                            }
                        }
                        Text(toolHint)
                    }
                    var noteIndex by rememberSaveable(session.id, session.cardIndex) { mutableIntStateOf(0) }
                    if (card.notes.isNotEmpty()) PracticeKeyboard(card.notes, noteIndex) { noteIndex++ }
                    GoldButton(if (session.cardIndex == topic.cards.lastIndex) "فهمت، لنجرّب!" else "التالي", enabled = (!hasPractice || practiceDone) && usedTools.containsAll(card.requiredTools) && noteIndex >= card.notes.size, onClick = vm::nextCard)
                    if (session.cardIndex > 0) MotionTextButton(onClick = vm::previousCard) { Text("السابق") }
                    if (session.reviewing) MotionTextButton(onClick = vm::returnToQuestion) { Text("العودة إلى السؤال") }
                }
            }
            Phase.Question -> QuestionPanel(session, topic, vm)
            Phase.Result -> {
                PaperCard(Modifier.fillMaxWidth()) {
                    StyledShip(state.store.active, Modifier.fillMaxWidth().height(150.dp))
                    if (session.guardian) {
                        SharedArt("guardians/${session.topicId.removePrefix("guardian-")}/${if (session.guardianHealth == 0) "happy" else "ok"}", null, Modifier.height(130.dp).fillMaxWidth())
                        Text(if (session.guardianHealth == 0) "أحسنت! كسبت صداقة الحارس" else "راجع دروسك ثم عُد للتحدّي")
                    }
                    if (!session.guardian) Text(if (session.correct.toFloat() / session.questionIds.size >= .7f) "أحسنت يا مغامر!" else "كل محاولة تعلّمك شيئاً", style = MaterialTheme.typography.headlineSmall)
                    if (!session.guardian) ResultStars(starsFor(session.correct, session.questionIds.size))
                    Text("${session.correct} إجابات صحيحة من المحاولة الأولى")
                    if (session.topicId == "review-treasure") {
                        val stars = starsFor(session.correct, session.questionIds.size)
                        Text(if (stars > 0) "فتحت صندوق الكنز! عُد إلى الجزيرة لتستلم شهادتك."
                            else "اقتربت من الكنز! راجع التلميحات ثم جرّب مرّة أخرى.", color = Teal)
                    }
                    Text(if (saved) "حُفظ تقدّمك على هذا الجهاز" else "جارٍ حفظ التقدّم…", color = Teal)
                    GoldButton("العودة إلى الجزيرة", saved && !state.busy, vm::back)
                    MotionOutlinedButton(enabled = saved && !state.busy, onClick = { vm.startTopic(session.topicId) }) {
                        Text("أراجع وأجرّب مجدداً")
                    }
                    if (!saved && !state.busy) MotionTextButton(onClick = vm::saveResult) { Text("إعادة الحفظ") }
                }
            }
        }
    }
}

@Composable
private fun QuestionPanel(session: LessonSession, topic: Topic, vm: GameViewModel) {
    val question = session.currentQuestion(topic)
    var hint by rememberSaveable(session.id, session.index) { mutableStateOf(false) }
    Text("السؤال ${session.index + 1} من ${session.questionIds.size}", color = Paper)
    if (session.topicId == "review-treasure") {
        val goal = (session.questionIds.size + 1) / 2
        Text("لفتح الصندوق: ${session.correct} من $goal إجابات صحيحة من المحاولة الأولى", color = Paper)
    }
    LinearProgressIndicator(progress = { session.index.toFloat() / session.questionIds.size }, modifier = Modifier.fillMaxWidth(),
        color = Gold, trackColor = Color.White.copy(alpha = .2f))
    PaperCard(Modifier.fillMaxWidth()) {
        if (session.guardian) {
            val region = session.topicId.removePrefix("guardian-")
            SharedArt("guardians/$region/${if (session.guardianHealth == 0) "happy" else if (session.lastCorrect == true) "hit" else "ok"}", null, Modifier.fillMaxWidth().height(100.dp))
            Text("قوة الحارس: ${session.guardianHealth}  •  القلوب: ${session.hearts} / 3",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        TypedNarration(AnnotatedString(question.prompt), MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.ContentOrLtr))
        question.art.forEach { id -> SharedArt(id, "رسم السؤال: ${question.prompt}", Modifier.fillMaxWidth().height(150.dp)) }
        if (question.stimulus.isNotEmpty()) {
            Text(question.stimulus, Modifier.fillMaxWidth().padding(vertical = 14.dp), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
        }
        if (topic.kind == ActivityKind.Build) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                question.slots.forEachIndexed { slot, label ->
                    val chosen = session.selection.getOrNull(slot)
                    MotionOutlinedButton(onClick = { chosen?.let(vm::choose) }, enabled = chosen != null && !session.resolved,
                        modifier = Modifier.heightIn(min = 60.dp), shape = RoundedCornerShape(12.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(chosen?.let { question.choices[it] } ?: "…", style = MaterialTheme.typography.titleMedium)
                            Text(label, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            HorizontalDivider(color = Sand)
        }
        if (question.number != null) {
            MathControl(session, topic, vm)
        } else if (topic.kind == ActivityKind.Word || topic.kind == ActivityKind.Build) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.choiceOrder(topic).forEach { i ->
                    AnswerChip(question.choices[i], session, question, i, topic.kind == ActivityKind.Build && i in session.selection) { vm.choose(i) }
                }
            }
        } else {
            session.choiceOrder(topic).forEach { i ->
                AnswerChip(question.choices[i], session, question, i, false, Modifier.fillMaxWidth()) { vm.choose(i) }
            }
        }
        if (topic.kind == ActivityKind.Build && !session.resolved) GoldButton("تحقّق", session.selection.size == question.answer.size, vm::submit)
        key(session.id, session.index) {
            GamePanelValue(session.lastCorrect) { correct ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val explanation = if (correct || session.resolved) question.explanation else "ليس تماماً… ${question.hint}"
                    TypedNarration(AnnotatedString(explanation), MaterialTheme.typography.bodyLarge.copy(color = if (correct) Correct else Ink))
                    if (session.resolved) {
                        Text("${if (question.number?.acceptable != null) "مثال صحيح" else "الإجابة"}: ${question.answerText()}", fontWeight = FontWeight.Bold)
                        val finished = session.index == session.questionIds.lastIndex ||
                            (session.guardian && (session.guardianHealth == 0 || session.hearts == 0))
                        GoldButton(if (finished) "نتيجة الرحلة" else "السؤال التالي", onClick = vm::nextQuestion)
                    }
                }
            }
        }
        GamePanel(hint && !session.resolved) {
            TypedNarration(AnnotatedString(question.hint), MaterialTheme.typography.bodyLarge.copy(color = Teal))
        }
        FlowRow {
            MotionTextButton(onClick = { hint = !hint }) { Text(if (hint) "إخفاء التلميح" else "تلميح من هُدهُد") }
            MotionTextButton(onClick = vm::review) { Text("أراجع الشرح") }
        }
    }
}

@Composable
private fun AnswerChip(text: String, session: LessonSession, question: Question, index: Int, inTraySelection: Boolean,
    modifier: Modifier = Modifier, onClick: () -> Unit) {
    val isAnswer = session.resolved && index in question.answer
    MotionOutlinedButton(onClick, modifier.heightIn(min = 52.dp), enabled = !session.resolved && !inTraySelection,
        border = BorderStroke(if (isAnswer) 2.dp else 1.dp, if (isAnswer) Correct else Sand),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink, containerColor = Color.White,
            disabledContainerColor = if (isAnswer) Correct.copy(alpha = .12f) else Paper,
            disabledContentColor = if (isAnswer) Correct else Ink.copy(alpha = .5f))) {
        Text(text, style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.ContentOrLtr), textAlign = TextAlign.Center)
    }
}

@Composable
private fun Journey(profile: Profile, vm: GameViewModel) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { PaperCard(Modifier.fillMaxWidth()) {
            Text("${profile.name}  •  ${profile.totalStars} نجوم", style = MaterialTheme.typography.headlineSmall)
            Text("${profile.pearls} لآلئ من اكتشافاتك")
            Text("تحصل على 5 لآلئ لكل نجمة جديدة. أفضل نتيجة لك تبقى محفوظة.")
        } }
        item { PaperCard(Modifier.fillMaxWidth()) {
            GoldButton("أراجع ما تعلّمت") { vm.navigate(Screen.Review) }
            GoldButton("سوق الميناء") { vm.navigate(Screen.Shop) }
            if (profile.certificateEarned) GoldButton("شهادتي") { vm.navigate(Screen.Certificate) }
        } }
        items(Topics.all) { topic -> PaperCard(Modifier.fillMaxWidth()) {
            Text(topic.title, style = MaterialTheme.typography.titleMedium)
            val record = profile.topics[topic.id]
            Stars(record?.stars ?: 0)
            Text(if (record == null) "رحلة تنتظرك" else "المحاولات: ${record.plays}  •  أفضل نتيجة: ${(record.best * 100).toInt()}%")
        } }
    }
}

@Composable
private fun Settings(prefs: Preferences, busy: Boolean, change: (Preferences) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        PaperCard(Modifier.fillMaxWidth()) {
            Text(wc("رحلة تناسبك", "Your voyage"), style = MaterialTheme.typography.headlineSmall)
            SettingsControls(prefs, busy, change)
        }
    }
}

@Composable
private fun SettingsControls(prefs: Preferences, busy: Boolean, change: (Preferences) -> Unit) {
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    Toggle(wc("الصوت", "Sound"), prefs.sound, !busy) { change(prefs.copy(sound = it)) }
    VolumeSetting(wc("مستوى المؤثرات الصوتية", "Sound effects volume"), prefs.soundVolume, prefs.sound && !busy,
        preview = { audio.setVolumes(it, prefs.musicVolume) },
        commit = { change(prefs.copy(soundVolume = it)); audio.answer(true) })
    Toggle(wc("الموسيقى", "Music"), prefs.music, prefs.sound && !busy) { change(prefs.copy(music = it)) }
    VolumeSetting(wc("مستوى الموسيقى", "Music volume"), prefs.musicVolume, prefs.sound && prefs.music && !busy,
        preview = { audio.setVolumes(prefs.soundVolume, it) },
        commit = { change(prefs.copy(musicVolume = it)) })
    Toggle(wc("الاهتزاز", "Vibration"), prefs.haptics, !busy) {
        if (it) haptics.play(HapticCue.Success, preview = true)
        change(prefs.copy(haptics = it))
    }
    Toggle(wc("حركة هادئة", "Reduced motion"), prefs.calm, !busy) { change(prefs.copy(calm = it)) }
    Toggle(wc("خط أكبر", "Larger text"), prefs.largeText, !busy) { change(prefs.copy(largeText = it)) }
}

@Composable
private fun VolumeSetting(label: String, saved: Float, enabled: Boolean,
    preview: (Float) -> Unit, commit: (Float) -> Unit) {
    var level by remember(saved) { mutableFloatStateOf(saved.coerceIn(0f, 1f)) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("${(level * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        }
        Slider(value = level, onValueChange = {
            level = it
            preview(it)
        }, onValueChangeFinished = { commit(level) }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = label
                stateDescription = "${(level * 100).roundToInt()}%"
            }, colors = SliderDefaults.colors(thumbColor = Gold, activeTrackColor = Teal))
    }
}

@Composable
private fun Toggle(label: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    // One TalkBack stop for the whole row: the label is read once with the switch's state (#15).
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).gameToggleable(value, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun About() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PaperCard(Modifier.fillMaxWidth()) {
            Text("رحلات سندباد وياسمينة", style = MaterialTheme.typography.headlineSmall)
            Text("مغامرة تعليمية مجانية مستوحاة من المنهاج السوري. تعمل دون إنترنت، ويحفظ هذا الجهاز تقدّم كل مغامر.")
            Text("المحتوى التعليمي مسوّدة بانتظار مراجعة معلّمين سوريين.")
            Text("الإصدار التجريبي $version لتطبيق أندرويد. ما زال بعض ما في نسخة الويب غير منقول إلى هذا التطبيق.")
        }
    }
}

@Composable
private fun Feedback(session: LessonSession?) {
    val haptics = LocalGameHaptics.current
    val audio = LocalGameAudio.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Only feedback for answers submitted during this composition, not restoration.
    var previous by remember { mutableStateOf(session?.let { "${it.id}:${it.index}:${it.attempts}:${it.finished}" }) }
    LaunchedEffect(session?.id, session?.index, session?.attempts, session?.finished) {
        val key = session?.let { "${it.id}:${it.index}:${it.attempts}:${it.finished}" }
        if (previous != key && session != null && session.attempts > 0 && session.lastCorrect != null && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            haptics.play(if (session.lastCorrect == true) HapticCue.Success else HapticCue.Error)
            JourneySound.feedback(audio, session.lastCorrect == true)
        }
        previous = key
    }
}
