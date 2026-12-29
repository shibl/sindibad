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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.sindibad.android.*
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalEffectsVolume
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.audio.rememberGameAudio
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.*
import org.sindibad.android.ui.atlas.AtlasIsland
import org.sindibad.android.ui.atlas.GlobeScreen
import org.sindibad.android.ui.english.EnglishIsland
import org.sindibad.android.ui.english.WordBookScreen
import org.sindibad.android.ui.farm.FarmIsland
import org.sindibad.android.ui.music.IslandQuest
import org.sindibad.android.ui.music.MusicIsland
import org.sindibad.android.ui.opening.*
import org.sindibad.android.ui.science.ScienceIsland
import org.sindibad.android.ui.walk.LettersWalk
import org.sindibad.android.ui.walk.ResidentPreview
import org.sindibad.android.ui.walk.ResidentWorkshop
import org.sindibad.android.ui.walk.workplace

@Composable
fun SindibadApp(vm: GameViewModel, onReady: () -> Unit = {}) {
    val state by vm.ui.collectAsStateWithLifecycle()
    var opened by rememberSaveable { mutableStateOf(false) }
    val fade by animateFloatAsState(if (opened) 1f else 0f, tween(900), label = "opening")
    LaunchedEffect(state.loading) {
        if (!state.loading) {
            awaitPictures()
            opened = true
            onReady()
        }
    }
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
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade }) {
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
        OpeningUi(if (state.screen.openingWebLayout || state.screen == Screen.About || state.screen == Screen.Settings) state.store.language else GameLanguage.Arabic) {
        BackHandler(state.screen != Screen.Home, onBack = requestBack)
        Feedback(state.session?.takeIf { state.screen == Screen.Lesson && vm.lettersJob(it) == null })
        LaunchedEffect(state.session?.id, state.session?.finished) {
            if (state.session?.finished == true) vm.saveResult()
        }
        val edgeScene = state.screen in setOf(Screen.Sea, Screen.Story, Screen.LettersWalk, Screen.Isle)
        Box(Modifier.fillMaxSize()) {
            // The opening draws its own sky and sea.
            if (state.screen.portBackdrop) PortScenery(prefs.calm, Modifier.fillMaxSize()) else if (state.screen != Screen.Story) OceanBackground()
            Column(Modifier.fillMaxSize().then(if (edgeScene) Modifier else Modifier.gameScreenPadding())) {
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
                            Screen.Settings -> Settings(prefs, state.store.language, state.busy, vm::chooseLanguage, vm::preferences)
                            Screen.About -> About()
                        }
                    }
                    }
                }
            }
            GameDialog(settingsOpen, { if (!state.busy) settingsOpen = false }) {
                PaperCard(Modifier.fillMaxWidth().heightIn(max = 620.dp)) {
                    Text(wc("الإعدادات", "Settings"), style = MaterialTheme.typography.headlineSmall)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SettingsControls(prefs, state.store.language, state.busy, vm::chooseLanguage, vm::preferences)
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
        Screen.Settings -> wc("الإعدادات", "Settings")
        Screen.Profiles -> "مَن سيلعب؟"
        Screen.About -> wc("عن المشروع", "About the project")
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
internal fun Journey(profile: Profile, vm: GameViewModel) {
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
