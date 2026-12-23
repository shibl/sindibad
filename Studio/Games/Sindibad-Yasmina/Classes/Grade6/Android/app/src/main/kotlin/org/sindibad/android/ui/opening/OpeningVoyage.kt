package org.sindibad.android.ui.opening

import org.sindibad.android.ui.gameClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.serialization.Serializable
import org.sindibad.android.AppUiState
import org.sindibad.android.GameViewModel
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.sailingIslands
import org.sindibad.android.ui.GameHudBottomInsets
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.BottomOrigin
import org.sindibad.android.ui.GamePanelValue
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.SharedArt
import org.sindibad.android.ui.sea.bestStars
import org.sindibad.android.ui.sea.maxStars
import kotlin.random.Random

@Serializable internal data class WebCopy(val ar: String, val en: String) {
    fun local(language: GameLanguage) = language.copy(ar, en)
}
@Serializable internal data class VoyageStage(val icon: String, val color: String, val name: WebCopy, val from: Int, val to: Int, val exam: WebCopy?)
@Serializable internal data class VoyageEntry(val grade: Int, val open: Boolean, val name: WebCopy, val gradeName: WebCopy)
@Serializable internal data class VoyageIsland(val name: WebCopy, val subject: WebCopy)
@Serializable internal data class VoyageChart(
    val stages: List<VoyageStage>, val voyages: List<VoyageEntry>, val port: WebCopy, val stops: Map<String, VoyageIsland>,
)

internal val openingChart: VoyageChart by lazy {
    val source = requireNotNull(VoyageChart::class.java.getResourceAsStream("/opening/voyages.json"))
    GameRepository.json.decodeFromString(source.bufferedReader().use { it.readText() })
}

@Composable
internal fun WebVoyages(profile: Profile?, open: () -> Unit, back: () -> Unit) {
    val chart = openingChart
    val lang = LocalWebLanguage.current
    var hint by rememberSaveable { mutableStateOf<Int?>(null) }
    var pulse by remember { mutableIntStateOf(0) }
    LaunchedEffect(hint, pulse) { if (hint != null) { delay(3200); hint = null } }
    val scroll = rememberLazyListState(initialFirstVisibleItemIndex = chart.stages.indexOfFirst { stage ->
        chart.voyages.any { it.open && it.grade in stage.from..stage.to }
    }.coerceAtLeast(0))
    Box(Modifier.fillMaxSize().padding(top = 60.dp, start = 16.dp, end = 16.dp)) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize().align(Alignment.TopCenter)) {
            OpeningTopBar(wc("خريطة الرحلات", "Voyage map"), back)
            Spacer(Modifier.height(4.dp))
            LazyColumn(Modifier.fillMaxSize(), state = scroll,
                contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 26.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                items(chart.stages, key = { it.from }) { stage ->
                    val accent = Color(0xff000000 or stage.color.removePrefix("#").toLong(16))
                    val entries = chart.voyages.filter { it.grade in stage.from..stage.to }
                    Box(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(top = 18.dp)) {
                        Column(Modifier.fillMaxWidth().webPlate(radius = 22.dp).background(Paper.copy(alpha = .96f))
                            .padding(horizontal = 12.dp, vertical = 9.dp).padding(top = 18.dp)) {
                            entries.forEachIndexed { i, chapter ->
                                VoyageStop(chapter, accent, profile, i == 0, i == entries.lastIndex) {
                                    if (chapter.open) open() else { hint = chapter.grade; pulse++ }
                                }
                            }
                        }
                        val grades = lang.copy("الصفوف ${stage.from} إلى ${stage.to}", "Grades ${stage.from} to ${stage.to}")
                        Row(Modifier.align(Alignment.TopStart).offset(y = (-19).dp).padding(horizontal = 5.dp)
                            .webPlate(radius = 100.dp, drop = 3.dp).background(accent).padding(horizontal = 12.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            WebText("${stage.icon} ${stage.name.local(lang)}", 16.sp, color = Color.White, bold = true)
                            WebText(grades + (stage.exam?.let { " • ${it.local(lang)}" } ?: ""), 12.sp, color = Color.White, bold = true)
                        }
                    }
                }
            }
        }
        GamePanelValue(hint, Modifier.align(Alignment.BottomCenter), BottomOrigin) { grade ->
            val name = chart.voyages.first { it.grade == grade }.name.local(lang)
            SpeechPanel(lang.copy("$name ما زالت تحت الضباب… سنُبحر إليها قريباً! ⛵",
                "$name is still under the fog… we'll sail there soon! ⛵"),
                Modifier.padding(bottom = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun VoyageStop(chapter: VoyageEntry, accent: Color, profile: Profile?, first: Boolean, last: Boolean, onClick: () -> Unit) {
    val language = LocalWebLanguage.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val shape = RoundedCornerShape(18.dp)
    val background = if (chapter.open) Modifier.background(Color.White, shape).border(3.dp, accent, shape) else Modifier
    Row(Modifier.fillMaxWidth().then(background).clip(shape).drawBehind {
        val x = if (rtl) size.width - 35.dp.toPx() else 35.dp.toPx()
        drawLine(Ink.copy(alpha = .22f),
            Offset(x, if (first) size.height / 2 else 0f), Offset(x, if (last) size.height / 2 else size.height),
            strokeWidth = 4.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
    }.gameClickable(role = Role.Button, onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxSize().webPlate(radius = 50.dp, drop = 4.dp)
                .background(if (chapter.open) accent else Color(0xFFCFC6B6)), contentAlignment = Alignment.Center) {
                OutlinedWebText(chapter.grade.toString(), 30.sp, if (chapter.open) Color.White else Color(0xFFF6F1E8), 5.dp)
            }
            Box(Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-6).dp).size(28.dp)
                .clip(CircleShape).background(Color.White).border(2.dp, Ink, CircleShape),
                contentAlignment = Alignment.Center) { WebText(if (chapter.open) "⛵" else "🔒", 14.sp) }
        }
        Column(Modifier.weight(1f)) {
            WebText(chapter.name.local(language), 18.sp, color = if (chapter.open) Ink else InkSoft, bold = true)
            WebText(chapter.gradeName.local(language) + if (chapter.open) "" else wc(" • قريباً", " • Coming soon"), 14.sp, color = InkSoft)
            if (chapter.open) {
                val max = remember { maximumTravelStars() }
                val badges = remember(profile) {
                    profile?.let { p -> sailingIslands.count { it.maxStars() > 0 && it.bestStars(p) == it.maxStars() } } ?: 0
                }
                WebText("★ ${travelStars(profile)}/$max  🏅 $badges/${sailingIslands.count { it.maxStars() > 0 }}", 14.sp, color = GoldDeep, bold = true)
            }
        }
        if (chapter.open) Box(Modifier.webPlate(radius = 100.dp, drop = 4.dp).background(
            Brush.verticalGradient(listOf(Color(0xFFFFE58A), Gold, Color(0xFFEAA92A))))
            .padding(horizontal = 14.dp, vertical = 7.dp)) { WebText(wc("أبحر", "Set sail"), 16.sp, bold = true) }
    }
}

@Composable
internal fun WebStory(profile: Profile, done: () -> Unit) {
    val hero = profile.hero
    val name = hero.name(LocalWebLanguage.current)
    var page by rememberSaveable(profile.id) { mutableIntStateOf(0) }
    val gradient = when (page) {
        0 -> listOf(Color(0xFF2A3F86), Color(0xFF0B1638))
        1 -> listOf(Color(0xFF6B4A2A), Color(0xFF2A1A0E))
        2 -> listOf(Color(0xFF9FB2C8), Color(0xFF5B7896))
        else -> listOf(Color(0xFFFFCF8A), Color(0xFFFF9F6E), Color(0xFF45B8D4), Color(0xFF0F4F7A))
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF0B1638))) {
        Box(Modifier.fillMaxWidth().weight(1f).background(Brush.verticalGradient(gradient)), contentAlignment = Alignment.Center) {
            when (page) {
                0 -> {
                    Box(Modifier.align(Alignment.TopCenter).offset(x = 64.dp, y = 76.dp).size(56.dp).clip(CircleShape).background(Color(0xFFFFF3CC)))
                    SharedArt("ships/${hero.asset}", null, Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 20.dp)
                        .widthIn(max = 440.dp).fillMaxWidth(.70f).aspectRatio(1.4f))
                    SharedArt("heroes/hudhud", null, Modifier.align(Alignment.CenterEnd).padding(end = 30.dp).size(104.dp))
                    WebText("📜", 31.sp, Modifier.align(Alignment.CenterEnd).offset(x = (-19).dp, y = 36.dp))
                }
                1 -> Column(Modifier.padding(24.dp).widthIn(max = 500.dp).webPlate().background(
                    Brush.verticalGradient(listOf(Color(0xFFFFF0C5), Color(0xFFE8C786)))).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    WebText(wc("من الحكيم لقمان", "From Luqman the Wise"), 23.sp, bold = true)
                    WebText(wc("إلى ${if (hero == Hero.Yasmina) "البحّارة الشجاعة" else "البحّار الشجاع"} $name:", "To the brave sailor $name:"), 18.sp)
                    WebText(wc("هبط ضباب النسيان على جزر المعرفة، فنسي أهلها ما كانوا يعرفون: الحروف والأرقام والعلوم وحكايات بلادهم.",
                        "The Fog of Forgetfulness settled over the islands of knowledge. Their people forgot their letters, numbers, science and the stories of their homeland."), 17.sp, line = 1.5f)
                }
                2 -> {
                    SharedArt("islands/letters", null, Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 38.dp).size(124.dp))
                    SharedArt("islands/numbers", null, Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 52.dp).size(135.dp))
                    SharedArt("opening/citadel", null, Modifier.align(Alignment.Center).size(124.dp))
                    SharedArt("scenery/cloud", null, Modifier.align(Alignment.CenterStart).padding(start = 12.dp).fillMaxWidth(.67f).height(120.dp))
                    SharedArt("scenery/cloud", null, Modifier.align(Alignment.CenterEnd).offset(y = 57.dp).fillMaxWidth(.67f).height(120.dp))
                }
                else -> {
                    Box(Modifier.align(Alignment.TopCenter).offset(y = 62.dp).size(86.dp).clip(CircleShape).background(Color(0xFFFFE38F)))
                    SharedArt("ships/${hero.asset}", null, Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp)
                        .widthIn(max = 540.dp).fillMaxWidth(.84f).aspectRatio(1.4f))
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(Paper).border(3.dp, Ink).windowInsetsPadding(GameHudBottomInsets)
            .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val text = when (page) {
                0 -> wc("في ليلة هادئة على شاطئ أرواد، حطّ طائرٌ غريب على سفينة $name… كان هُدهُد، يحمل في منقاره رسالة.",
                    "One quiet night on the shore of Arwad, a strange bird landed on $name's ship… It was Hudhud, carrying a letter in his beak.")
                1 -> wc("قرأ هدهد الرسالة بصوت عالٍ، ثم نفش ريش تاجه قلقاً.", "Hudhud read the letter aloud, then ruffled his crest with worry.")
                2 -> wc("الضباب لا يتبدّد بالريح… بل بالمعرفة. كلما ساعدتَ أهل جزيرة على التذكّر وتعلّمتَ معهم، انقشع الضباب عن جزيرة جديدة.",
                    "The fog is not lifted by wind… but by knowledge. Each time you help an island's people remember and learn with them, the fog lifts from another island.")
                else -> wc("وفي آخر الرحلة، ينتظر كنز الحكمة في جزيرة بعيدة. هل أنت ${if (hero == Hero.Yasmina) "مستعدة" else "مستعد"} يا $name؟",
                    "At the end of the voyage, the Treasure of Wisdom awaits on a distant island. Are you ready, $name?")
            }
            WebText(text, 17.sp, Modifier.widthIn(max = 620.dp), centered = true, line = 1.58f)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.widthIn(max = 620.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                WebButton(wc("تخطَّ", "Skip"), kind = WebButtonStyle.Ghost, fontSize = 16.sp, onClick = done)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(4) { i -> Box(Modifier.size(if (i == page) 20.dp else 9.dp, 9.dp).clip(CircleShape)
                        .background(if (i == page) Gold else Color(0xFFE6D3AE)).border(1.dp, Ink, CircleShape)) }
                }
                WebButton(if (page == 3) wc("هيّا نُبحر! ⛵", "Let's set sail! ⛵") else wc("التالي ←", "Next →"),
                    fontSize = 16.sp) { if (page == 3) done() else page++ }
            }
        }
    }
}

@Composable
internal fun WebParents(state: AppUiState, vm: GameViewModel) {
    var passed by rememberSaveable { mutableStateOf(false) }
    var answer by rememberSaveable { mutableStateOf("") }
    var wrong by rememberSaveable { mutableStateOf(false) }
    val a = rememberSaveable { Random.nextInt(3, 10) }
    val b = rememberSaveable { Random.nextInt(3, 10) }
    val words = listOf("", "واحد", "اثنان", "ثلاثة", "أربعة", "خمسة", "ستة", "سبعة", "ثمانية", "تسعة")
    val enWords = listOf("", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine")
    val ask = "${wc(words[a], enWords[a])} × ${wc(words[b], enWords[b])}"
    val unlock = {
        val normalized = answer.filter { it.isDigit() }.mapNotNull { it.digitToIntOrNull() }.joinToString("")
        if (normalized.toIntOrNull() == a * b) { passed = true; wrong = false } else wrong = true
    }
    Column(Modifier.fillMaxSize().padding(top = 60.dp, start = 16.dp, end = 16.dp, bottom = 18.dp)
        .verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)) {
        OpeningTopBar(wc("لوحة الأهل", "Parents’ dashboard"), vm::back, Modifier.widthIn(max = 620.dp))
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().webPlate().background(Paper).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!passed) {
                WebText(wc("🔒 للأهل فقط", "🔒 Parents only"), 23.sp, bold = true)
                WebText(wc("للدخول إلى لوحة الأهل، اكتب ناتج: $ask", "To open the parents' dashboard, enter: $ask"), 17.sp)
                WebInput(answer, { answer = it.take(4) }, wc("الناتج", "Answer"), numeric = true, submit = unlock)
                WebButton(wc("دخول", "Enter"), onClick = unlock)
                if (wrong) WebText(wc("ليس صحيحاً، حاول مرة أخرى.", "Not quite right. Try again."), 15.sp, color = Color(0xFFB3303A))
            } else if (state.store.profiles.isEmpty()) {
                WebText(wc("لا توجد ملفات بعد.", "No profiles yet."), 19.sp, bold = true)
            } else {
                for (profile in state.store.profiles) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HeroFace(profile.hero, Modifier.size(46.dp))
                        WebText(profile.name, 20.sp, Modifier.weight(1f), bold = true)
                        WebText("★ ${profile.totalStars}", 17.sp, color = GoldDeep, bold = true)
                    }
                }
                WebButton(wc("مَن يلعب؟", "Who's playing?"), kind = WebButtonStyle.Ghost) { vm.navigate(org.sindibad.android.Screen.Profiles) }
            }
        }
    }
}
