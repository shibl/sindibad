package org.sindibad.android.ui.opening

import org.sindibad.android.ui.DialogueHum
import org.sindibad.android.ui.SpeechTrail
import org.sindibad.android.ui.TypedSpeech
import org.sindibad.android.ui.dialogueBreath
import org.sindibad.android.ui.speechEntrance
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.text.AnnotatedString
import org.sindibad.android.ui.gameClickable
import org.sindibad.android.ui.gameSelectable
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.AppUiState
import org.sindibad.android.GameViewModel
import org.sindibad.android.Screen
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.sailingIslands
import org.sindibad.android.ui.ArabicFont
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.GamePanelSwap
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.Paper
import org.sindibad.android.ui.SharedArt
import org.sindibad.android.ui.sea.bestStars
import org.sindibad.android.ui.sea.maxStars

internal val Screen.openingWebLayout: Boolean
    get() = this in setOf(Screen.Home, Screen.Profiles, Screen.HeroSelect, Screen.Story, Screen.Voyages, Screen.Parents, Screen.Sea, Screen.LettersWalk)

internal val Screen.portBackdrop: Boolean
    get() = openingWebLayout && this != Screen.Story && this != Screen.Sea && this != Screen.LettersWalk

@Composable
internal fun OpeningUi(language: GameLanguage, content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalWebLanguage provides language,
        LocalLayoutDirection provides if (language == GameLanguage.Arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
        content = content,
    )
}

internal fun Hero.name(language: GameLanguage): String = language.copy(arabic, if (this == Hero.Sindbad) "Sindbad" else "Yasmina")
internal fun travelStars(p: Profile?): Int = if (p == null) 0 else sailingIslands.sumOf { it.bestStars(p) }
internal fun maximumTravelStars(): Int = sailingIslands.sumOf { it.maxStars() }

@Composable
internal fun WebTitle(state: AppUiState, vm: GameViewModel, calm: Boolean) {
    val language = LocalWebLanguage.current
    val returning = state.store.active?.takeIf { state.store.profiles.size == 1 }
    val phase = if (calm) null else rememberInfiniteTransition(label = "title").animateFloat(
        -1f, 1f, infiniteRepeatable(tween(1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "title-boat",
    )
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        val viewportW = maxWidth.value + 32f
        val geo = PortGeometry(viewportW, maxHeight.value)
        val compact = maxHeight.value < 590f
        val titleSize = (viewportW * if (language == GameLanguage.Arabic) .125f else .11f).coerceIn(34f, 76f).sp
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 62.dp).widthIn(max = 650.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OutlinedWebText(wc("رحلات", "The Journeys of"), (viewportW * .06f).coerceIn(22f, 34f).sp,
                Color.White, 7.dp)
            Spacer(Modifier.height(4.dp))
            OutlinedWebText(wc("سندباد وياسمينة", "Sindbad & Yasmina"), titleSize, Color(0xFFFFD23F), 8.dp)
            Spacer(Modifier.height(10.dp))
            val tagline = if (returning == null) wc("مغامرة في بحر المعرفة • الصف السادس", "An adventure on the sea of knowledge • Grade 6")
                else wc("مرحباً بعودتك يا ${returning.hero.arabic}! ⛵", "Welcome back, ${returning.hero.name(language)}! ⛵")
            WebText(tagline, (viewportW * .036f).coerceIn(13f, 17f).sp,
                Modifier.clip(CircleShape).background(Ink.copy(alpha = .55f)).padding(horizontal = 14.dp, vertical = 5.dp),
                color = Color.White, centered = true)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SharedArt("ships/crew", null, Modifier
                .width((geo.boatWidth * if (compact) .84f else 1f).dp)
                .aspectRatio(378f / 270f)
                .graphicsLayer {
                    rotationZ = (phase?.value ?: 0f) * 1.6f
                    translationY = size.height * .0125f * ((phase?.value ?: 0f) - 1)
                })
            if (returning != null) {
                WelcomeCard(returning)
                Spacer(Modifier.height(9.dp))
            }
            val label = when {
                state.store.profiles.size > 1 -> wc("مَن يلعب؟", "Who's playing?")
                returning != null -> wc("تابِع الرحلة", "Continue voyage")
                else -> wc("ابدأ الرحلة", "Start journey")
            }
            WebButton(label, Modifier.heightIn(min = 60.dp).padding(horizontal = 16.dp),
                fontSize = (viewportW * .07f).coerceIn(24f, 32f).sp, onClick = vm::startVoyage)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WebButton(wc("👪 للأهل", "👪 Parents"), kind = WebButtonStyle.Link, fontSize = 12.sp) { vm.navigate(Screen.Parents) }
                WebButton(wc("ℹ️ عن المشروع", "ℹ️ About the project"), kind = WebButtonStyle.Link, fontSize = 12.sp) { vm.navigate(Screen.About) }
            }
        }
    }
}

@Composable
private fun WelcomeCard(profile: Profile) {
    val max = remember { maximumTravelStars() }
    Row(Modifier.webPlate(radius = 100.dp, drop = 5.dp).background(Paper.copy(alpha = .95f))
        .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HeroFace(profile.hero, Modifier.size(44.dp))
        WebText(profile.name, 19.sp, bold = true)
        WebText("★ ${travelStars(profile)}/$max", 16.sp, color = GoldDeep, bold = true)
    }
}

@Composable
internal fun HeroFace(hero: Hero, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.clip(CircleShape).background(Color(0xFFFFE9B0)).border(2.dp, Ink, CircleShape)) {
        val portrait = maxWidth
        // The original browser badge crops the top of the full-body hero SVG.
        SharedArt("heroes/${hero.asset}", null, Modifier.requiredSize(portrait * 1.95f, portrait * 2.92f)
            .align(Alignment.TopCenter).offset(y = portrait * .80f))
    }
}

@Composable
internal fun WebProfiles(state: AppUiState, vm: GameViewModel) {
    val first = state.store.profiles.isEmpty()
    var new by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf(state.draftName) }
    val canSubmit = name.isNotBlank() && !state.busy
    val submit: () -> Unit = { if (canSubmit) vm.submitName(name) }
    Box(Modifier.fillMaxSize().padding(top = 58.dp, start = 16.dp, end = 16.dp, bottom = 16.dp),
        contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (first) {
                SharedArt("heroes/hudhud", null, Modifier.size(132.dp, 115.dp))
                SpeechPanel(wc("أهلاً بك في الميناء! أنا هُدهُد. قبل أن نُبحر… ما اسمك؟",
                    "Welcome to the harbour! I'm Hudhud. Before we set sail… what is your name?"))
                WebInput(name, { name = it.take(20) }, wc("اكتب اسمك هنا", "Type your name here"), submit = submit)
                WebButton(wc("هذا اسمي ←", "This is my name →"), enabled = canSubmit, onClick = submit)
            } else {
                Column(Modifier.fillMaxWidth().webPlate(radius = 26.dp, drop = 8.dp)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFFAF0), Color(0xFFF3DFB0))))
                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    WebText(wc("مَن سيبحر اليوم؟", "Who's sailing today?"), 26.sp, Modifier.fillMaxWidth(), bold = true, centered = true)
                    (state.store.profiles.map { it as Profile? } + null).chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { profile ->
                                Column(
                                    Modifier.weight(1f).webPlate(radius = 20.dp, drop = 5.dp).background(Color.White)
                                        .gameClickable(enabled = !state.busy, role = Role.Button) {
                                            if (profile == null) new = true else vm.switchProfile(profile.id)
                                        }.padding(horizontal = 6.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    if (profile != null) HeroFace(profile.hero, Modifier.size(76.dp))
                                    else Box(Modifier.size(76.dp).border(2.dp, InkSoft, CircleShape), contentAlignment = Alignment.Center) {
                                        WebText("＋", 40.sp, color = InkSoft)
                                    }
                                    WebText(profile?.name ?: wc("طفل جديد", "New child"), 19.sp, bold = true, centered = true)
                                    WebText(profile?.let { "★ ${it.totalStars}" } ?: wc("ملف جديد", "New profile"), 15.sp, color = GoldDeep, bold = true)
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (new) {
                        WebText(wc("ما اسمك؟", "What is your name?"), 18.sp, bold = true)
                        WebInput(name, { name = it.take(20) }, wc("اكتب اسمك هنا", "Type your name here"), submit = submit)
                        WebButton(wc("التالي ←", "Next →"), Modifier.fillMaxWidth(), enabled = canSubmit, onClick = submit)
                    }
                }
            }
            WebButton(wc("رجوع", "Back"), kind = WebButtonStyle.Ghost, onClick = vm::goHome)
        }
    }
}

@Composable
internal fun WebInput(
    value: String, change: (String) -> Unit, placeholder: String, numeric: Boolean = false, submit: () -> Unit,
) {
    BasicTextField(value, change,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White)
            .border(3.dp, Ink, RoundedCornerShape(14.dp)).semantics { contentDescription = placeholder }
            .heightIn(min = 52.dp),
        singleLine = true,
        textStyle = TextStyle(color = Ink, fontSize = 22.sp, fontFamily = ArabicFont),
        cursorBrush = SolidColor(Ink),
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Text,
            imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { submit() }),
        decorationBox = { input ->
            Box(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) WebText(placeholder, 19.sp, color = InkSoft)
                input()
            }
        },
    )
}

@Composable
internal fun SpeechPanel(text: String, modifier: Modifier = Modifier) {
    DialogueHum("هُدهُد", text)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SpeechTrail()
        GamePanelSwap(text, Modifier.weight(1f).speechEntrance(TransformOrigin.Center)
            .webPlate(radius = 22.dp, drop = 4.dp).background(Paper).padding(horizontal = 14.dp, vertical = 12.dp)) { message ->
            val font = if (LocalWebLanguage.current == GameLanguage.English) LatinFont else ArabicFont
            TypedSpeech(AnnotatedString(message), TextStyle(color = Ink, fontFamily = font, fontSize = 17.sp, lineHeight = 24.sp))
        }
    }
}

@Composable
internal fun WebHeroSelect(state: AppUiState, vm: GameViewModel, calm: Boolean) {
    var chosen by rememberSaveable(state.draftName) { mutableStateOf<Hero?>(null) }
    BoxWithConstraints(Modifier.fillMaxSize().padding(top = 60.dp, start = 16.dp, end = 16.dp, bottom = 16.dp)) {
        val compact = maxHeight < 550.dp
        Column(Modifier.widthIn(max = 560.dp).fillMaxSize().align(Alignment.TopCenter).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                SharedArt("heroes/hudhud", null, Modifier.size(if (compact) 70.dp else 94.dp, 96.dp).dialogueBreath())
                val line = when (chosen) {
                    Hero.Sindbad -> wc("سندباد البحّار الشجاع! لا يخاف الموج ولا الأسئلة الصعبة.", "Sindbad the brave sailor! He fears neither waves nor tricky questions.")
                    Hero.Yasmina -> wc("ياسمينة المستكشفة الذكية! عينها على كل سرّ في الخريطة.", "Yasmina the clever explorer! She spots every secret on the map.")
                    null -> wc("أهلاً! أنا هُدهُد، دليلك في الرحلة. مَن سيبحر معي اليوم؟",
                        "Hello! I'm Hudhud, your guide on this voyage. Who will sail with me today?")
                }
                SpeechPanel(line, Modifier.weight(1f).padding(bottom = 15.dp))
            }
            Row(Modifier.fillMaxWidth().selectableGroup().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Hero.entries.forEach { hero ->
                    HeroSelectionCard(hero, active = chosen == hero, otherPicked = chosen != null && chosen != hero,
                        compact = compact, calm = calm, modifier = Modifier.weight(1f)) { chosen = hero }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                WebButton(wc("رجوع", "Back"), kind = WebButtonStyle.Ghost, onClick = vm::goHome)
                WebButton(wc("هيّا نُبحر!", "Let's set sail!"), enabled = chosen != null && !state.busy,
                    fontSize = if (compact) 17.sp else 22.sp) { chosen?.let(vm::createProfile) }
            }
        }
    }
}

@Composable
private fun HeroSelectionCard(hero: Hero, active: Boolean, otherPicked: Boolean, compact: Boolean, calm: Boolean,
    modifier: Modifier, select: () -> Unit) {
    val lang = LocalWebLanguage.current
    val scale by animateFloatAsState(if (active) 1.03f else if (otherPicked) .94f else 1f,
        tween(if (calm) 0 else 220), label = "hero")
    Column(
        modifier.graphicsLayer {
            scaleX = scale; scaleY = scale; translationY = if (active && !calm) -8.dp.toPx() else 0f
            alpha = if (otherPicked) .88f else 1f
        }.webPlate(radius = 26.dp, drop = 6.dp)
            .background(Brush.verticalGradient(if (active) listOf(Color(0xFFFFF3C4), Color(0xFFFFD76A))
                else listOf(Paper, Color(0xFFF7E3BB))))
            .drawBehind {
                val inset = 7.dp.toPx()
                drawRoundRect(GoldDeep.copy(alpha = .6f), Offset(inset, inset),
                    androidx.compose.ui.geometry.Size(size.width - 2 * inset, size.height - 2 * inset),
                    CornerRadius(20.dp.toPx()), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }.gameSelectable(active, role = Role.RadioButton, onClick = select).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SharedArt("heroes/${hero.asset}", null, Modifier.widthIn(max = if (compact) 100.dp else 170.dp)
            .fillMaxWidth().aspectRatio(2f / 3f))
        WebText(hero.name(lang), if (compact) 22.sp else 25.sp, bold = true)
        val trait = if (hero == Hero.Sindbad) wc("البحّار الشجاع", "The brave sailor") else wc("المستكشفة الذكية", "The clever explorer")
        WebText(trait, 13.sp, color = InkSoft, centered = true)
    }
}

@Composable
internal fun OpeningTopBar(title: String, back: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        val arrow = if (LocalLayoutDirection.current == LayoutDirection.Rtl) "→" else "←"
        val backLabel = wc("رجوع", "Back")
        WebButton(arrow, Modifier.semantics { contentDescription = backLabel },
            kind = WebButtonStyle.Round, fontSize = 24.sp, onClick = back)
        OutlinedWebText(title, 24.sp, Color.White, 6.dp)
    }
}
