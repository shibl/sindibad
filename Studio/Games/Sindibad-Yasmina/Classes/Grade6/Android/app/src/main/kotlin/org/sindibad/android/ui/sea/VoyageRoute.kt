package org.sindibad.android.ui.sea

import org.sindibad.android.ui.PressSurface
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.sindibad.android.audio.JourneySound
import org.sindibad.android.audio.LocalGameAudio
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.Island
import org.sindibad.android.domain.sailingIslands
import org.sindibad.android.domain.Profile
import org.sindibad.android.ui.*
import org.sindibad.android.ui.opening.*
import androidx.compose.ui.unit.sp

internal fun Island.bestStars(profile: Profile): Int =
    if (id == "treasure") profile.topics["review-treasure"]?.stars ?: 0
    else Topics.inRegion(id).sumOf { profile.topics[it.id]?.stars ?: 0 }

internal fun Island.maxStars(): Int = if (id == "treasure") 3 else Topics.inRegion(id).size * 3

internal fun recommendedStop(profile: Profile): Int =
    sailingIslands.indexOfFirst { island ->
        if (island.id == "treasure") !profile.certificateEarned
        else Topics.inRegion(island.id).any { (profile.topics[it.id]?.stars ?: 0) == 0 }
    }.takeIf { it >= 0 } ?: sailingIslands.lastIndex

@Composable
internal fun VoyageRoute(profile: Profile, calm: Boolean, open: (Island) -> Unit, modifier: Modifier = Modifier) {
    val islands = sailingIslands
    val start = remember(profile.id) { recommendedStop(profile) }
    val pager = rememberPagerState(initialPage = start) { islands.size }
    val pageIndex = pager.currentPage.coerceIn(islands.indices)
    val language = LocalWebLanguage.current
    val stars = remember(profile.topics) { islands.associate { it.id to it.bestStars(profile) } }
    val maximum = remember { islands.associate { it.id to it.maxStars() } }
    fun subject(island: Island) = openingChart.stops[island.id]?.subject?.local(language) ?: island.subject
    fun name(island: Island) = openingChart.stops[island.id]?.name?.local(language) ?: island.name
    val scope = rememberCoroutineScope()
    val audio = LocalGameAudio.current
    val haptics by rememberUpdatedState(LocalGameHaptics.current)
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var sailing by remember { mutableStateOf(false) }
    val current = islands[pageIndex]
    // Scrolling previews a stop. It never selects it or launches it.
    LaunchedEffect(pager.isScrollInProgress) { if (pager.isScrollInProgress) selected = null }
    fun browse(delta: Int) {
        val target = pageIndex + delta
        if (sailing || target !in islands.indices) return
        selected = null
        scope.launch {
            pager.animateScrollToPage(target, animationSpec = tween(if (calm) 205 else 300))
        }
    }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val status = "${pageIndex + 1} / ${islands.size}"
        WebText(wc("محطّة $status", "Stop $status"), 16.sp, color = Paper, centered = true)
        HorizontalPager(state = pager, userScrollEnabled = !sailing) { page ->
            val island = islands[page]
            val active = selected == island.id
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SailingBoat(profile, Modifier.weight(.7f).height(134.dp).gameEntrance())
                PressSurface(
                    onClick = {
                        if (!pager.isScrollInProgress && !sailing && page == pageIndex) {
                            selected = island.id
                            haptics.play()
                            audio.playSamples(JourneySound.tap)
                        }
                    },
                    modifier = Modifier.weight(1.3f).gameEntrance().semantics { this.selected = active },
                    color = Paper, shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(if (active) 3.dp else 1.dp, if (active) Gold else Sand)
                ) {
                    Column(Modifier.fillMaxWidth().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        SharedArt("islands/${island.art}", null, Modifier.height(100.dp).fillMaxWidth())
                        WebText(name(island), 20.sp, bold = true, centered = true)
                        WebText(subject(island), 15.sp, centered = true)
                        WebText("★ ${stars[island.id]} / ${maximum[island.id]}", 15.sp,
                            color = Color(0xFF765413), bold = true)
                    }
                }
            }
        }
        GamePanelSwap(selected == current.id && !pager.isScrollInProgress,
            Modifier.fillMaxWidth().heightIn(min = 52.dp), Alignment.Center) { confirmed ->
            if (confirmed) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WebButton(wc("العب", "Play"), Modifier.fillMaxWidth(), enabled = !sailing) {
                        sailing = true
                        haptics.play(HapticCue.Success)
                        open(current)
                    }
                }
            } else WebText(wc("اضغط على الجزيرة، ثم اضغط «العب».", "Tap the island, then choose Play."), 15.sp, color = Paper, centered = true)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val previous = islands.getOrNull(pageIndex - 1)
            val next = islands.getOrNull(pageIndex + 1)
            RouteStop(wc("السابق", "Previous"), previous?.let { name(it) } ?: openingChart.port.local(language),
                previous?.let { "★ ${stars[it.id]} / ${maximum[it.id]}" },
                previous != null && !sailing, Paper, Modifier.weight(1f)) { browse(-1) }
            RouteStop(wc("التالي", "Next"), next?.let { name(it) } ?: wc("آخر محطّة", "Final stop"), null,
                next != null && !sailing, Color(0xFFE4E6E5), Modifier.weight(1f)) { browse(1) }
        }
    }
}

@Composable
private fun RouteStop(label: String, name: String, score: String?, enabled: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    PressSurface(onClick = onClick, modifier = modifier, enabled = enabled, color = color, contentColor = Ink, shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.heightIn(min = 64.dp).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            WebText(label, 13.sp, centered = true)
            WebText(name, 16.sp, bold = true, centered = true)
            if (score != null) WebText(score, 13.sp, color = GoldDeep, centered = true)
        }
    }
}
