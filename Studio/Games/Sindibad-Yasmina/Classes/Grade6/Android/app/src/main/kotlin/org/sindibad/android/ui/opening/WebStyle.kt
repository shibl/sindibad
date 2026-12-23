package org.sindibad.android.ui.opening

import org.sindibad.android.ui.gameClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sindibad.android.R
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.ui.LocalGameHaptics
import org.sindibad.android.ui.gameEntrance
import org.sindibad.android.domain.GameLanguage
import org.sindibad.android.ui.ArabicFont
import org.sindibad.android.ui.Gold
import org.sindibad.android.ui.Ink
import org.sindibad.android.ui.Paper

internal val LocalWebLanguage = staticCompositionLocalOf { GameLanguage.Arabic }
internal val LatinFont = FontFamily(Font(R.font.baloo_latin_500), Font(R.font.baloo_latin_800, FontWeight.Bold))
internal val InkSoft = Color(0xFF6A4A34)
internal val GoldDeep = Color(0xFFC98D1C)

internal fun GameLanguage.copy(ar: String, en: String): String = if (this == GameLanguage.English) en else ar
@Composable internal fun wc(ar: String, en: String): String = LocalWebLanguage.current.copy(ar, en)

@Composable
internal fun WebText(
    label: String, size: TextUnit, modifier: Modifier = Modifier,
    color: Color = Ink, bold: Boolean = false, centered: Boolean = false, line: Float = 1.25f,
) = Text(label, modifier.gameEntrance(), style = TextStyle(
    fontFamily = if (LocalWebLanguage.current == GameLanguage.English) LatinFont else ArabicFont,
    fontSize = size, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    lineHeight = (size.value * line).sp, color = color,
    textAlign = if (centered) TextAlign.Center else TextAlign.Start,
))

@Composable
internal fun OutlinedWebText(
    text: String, size: TextUnit, fill: Color, stroke: Dp, modifier: Modifier = Modifier,
    strokeColor: Color = Ink, maxLines: Int = Int.MAX_VALUE,
) {
    val style = TextStyle(
        fontFamily = if (LocalWebLanguage.current == GameLanguage.English) LatinFont else ArabicFont,
        fontWeight = FontWeight.Bold, fontSize = size, lineHeight = (size.value * 1.12f).sp,
        textAlign = TextAlign.Center,
    )
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { stroke.toPx() }
    Box(modifier.gameEntrance(), contentAlignment = Alignment.Center) {
        Text(text, Modifier.clearAndSetSemantics {}, color = strokeColor, style = style.copy(drawStyle = Stroke(px)),
            maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        Text(text, color = fill, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
    }
}

internal fun Modifier.webPlate(radius: Dp = 22.dp, drop: Dp = 6.dp, outline: Dp = 3.dp) =
    drawBehind {
        drawRoundRect(Ink, topLeft = Offset(0f, drop.toPx()), cornerRadius = CornerRadius(radius.toPx()))
    }.border(outline, Ink, RoundedCornerShape(radius)).clip(RoundedCornerShape(radius))

internal enum class WebButtonStyle { Gold, Ghost, Round, Link }

@Composable
internal fun WebButton(
    label: String, modifier: Modifier = Modifier, kind: WebButtonStyle = WebButtonStyle.Gold,
    enabled: Boolean = true, fontSize: TextUnit = if (kind == WebButtonStyle.Gold) 22.sp else 18.sp,
    onClick: () -> Unit,
) {
    val taps = remember { MutableInteractionSource() }
    val pressed by taps.collectIsPressedAsState()
    val audio = LocalGameAudio.current
    val haptics = LocalGameHaptics.current
    val isLink = kind == WebButtonStyle.Link
    val round = kind == WebButtonStyle.Round
    val drop = if (kind == WebButtonStyle.Gold) 6.dp else 4.dp
    val plate = if (isLink) Modifier.clip(CircleShape)
        .border(2.dp, Color.White.copy(alpha = .6f), CircleShape) else Modifier.webPlate(
        radius = 100.dp, drop = if (pressed) 1.dp else drop,
    )
    val bg = when {
        isLink -> Brush.linearGradient(listOf(Ink.copy(alpha = .45f), Ink.copy(alpha = .45f)))
        kind == WebButtonStyle.Gold && enabled -> Brush.verticalGradient(0f to Color(0xFFFFE58A), .55f to Gold, 1f to Color(0xFFEAA92A))
        kind == WebButtonStyle.Gold -> Brush.verticalGradient(listOf(Color(0xFFE0D8C6), Color(0xFFCFC6B6)))
        else -> Brush.linearGradient(listOf(Paper, Paper))
    }
    Box(
        modifier.gameEntrance().graphicsLayer { translationY = if (pressed && !isLink) (drop - 1.dp).toPx() else 0f }
            .then(if (round) Modifier.size(52.dp) else Modifier.heightIn(min = if (isLink) 36.dp else 52.dp))
            .gameClickable(taps, indication = null, enabled = enabled, role = Role.Button) {
                haptics.play()
                audio.playSamples(JourneySound.tap)
                onClick()
            }.then(plate).background(bg).padding(horizontal = if (round) 0.dp else if (isLink) 10.dp else 16.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) { WebText(label, fontSize, color = if (isLink) Color.White else Ink, bold = true, centered = true) }
}

@Composable
internal fun OpeningLanguageControl(
    language: GameLanguage, select: (GameLanguage) -> Unit, modifier: Modifier = Modifier, compact: Boolean = false,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(GameLanguage.Arabic to "العربية", GameLanguage.English to "English").forEach { (item, label) ->
            val current = item == language
            Box(
                Modifier.widthIn(min = if (compact) 48.dp else 76.dp).height(if (compact) 48.dp else 40.dp)
                    .clip(CircleShape)
                    .then(if (compact) Modifier else Modifier.background(if (current) Gold else Paper.copy(alpha = .8f))
                        .border(2.dp, Ink.copy(alpha = .2f), CircleShape))
                    .semantics { selected = current; contentDescription = label }
                    .gameClickable(role = Role.Button) { if (!current) select(item) }.padding(horizontal = if (compact) 4.dp else 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                CompositionLocalProvider(LocalWebLanguage provides item) {
                    if (compact) OutlinedWebText(if (item == GameLanguage.Arabic) "عربي" else "EN", 14.sp,
                        if (current) Gold else Color.White, 3.dp)
                    else WebText(label, 15.sp, bold = true)
                }
            }
        }
    }
}
