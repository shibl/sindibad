@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package org.sindibad.android.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable

// Scene art is full bleed. Inset only touch targets, without moving them when an edge swipe reveals the bars.
internal val GameHudTopInsets: WindowInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets.statusBarsIgnoringVisibility)
        .union(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Horizontal))
        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

internal val GameHudBottomInsets: WindowInsets
    @Composable get() = WindowInsets.displayCutout.union(WindowInsets.navigationBarsIgnoringVisibility)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
