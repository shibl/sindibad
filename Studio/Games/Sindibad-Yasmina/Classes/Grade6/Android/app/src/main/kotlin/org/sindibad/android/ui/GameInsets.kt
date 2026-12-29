@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

// Scene art is full bleed. Inset only touch targets, without moving them when an edge swipe reveals the bars.
internal val GameHudTopInsets: WindowInsets
    @Composable get() {
        // The status bar is always hidden, so it needs no room. A camera hole in the middle only has to miss the words, which
        // are half a bar lower than its edge; one in a corner is where the buttons are.
        val density = LocalDensity.current
        val cutout = WindowInsets.displayCutout.getTop(density)
        val hole = LocalView.current.rootWindowInsets?.displayCutout?.boundingRectTop
        val width = LocalWindowInfo.current.containerSize.width
        val middle = hole != null && !hole.isEmpty && hole.left > width * .25f && hole.right < width * .75f
        val top = with(density) { maxOf(if (middle) cutout - 18.dp.roundToPx() else cutout, 10.dp.roundToPx()) }
        return WindowInsets(top = top).union(WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility)
            .only(WindowInsetsSides.Horizontal))
    }

/** For a screen of cards and text: clear of the edges and the keyboard, as high as the HUD of the scenes. */
@Composable
internal fun Modifier.gameScreenPadding() = windowInsetsPadding(GameHudTopInsets)
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))

internal val GameHudBottomInsets: WindowInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
