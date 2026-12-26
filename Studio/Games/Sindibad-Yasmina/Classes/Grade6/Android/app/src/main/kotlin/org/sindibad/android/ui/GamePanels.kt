package org.sindibad.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog

internal val LocalCalmMotion = staticCompositionLocalOf { false }
internal val BottomOrigin = TransformOrigin(.5f, 1f)
@Composable
private fun panelProgress(shown: Boolean): State<Float> {
    val calm = LocalCalmMotion.current
    val progress = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shown) {
        val start = progress.floatValue
        val end = if (shown) 1f else 0f
        if (start == end) return@LaunchedEffect
        val duration = if (shown) (if (calm) 200 else 315) else (if (calm) 155 else 235)
        gameMotion(duration) { progress.floatValue = start + (end - start) * smoothMotion(it) }
    }
    return progress
}

private fun Modifier.blockClosingPanel(shown: Boolean): Modifier = if (shown) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}

@Composable
internal fun GamePanel(
    shown: Boolean,
    modifier: Modifier = Modifier,
    origin: TransformOrigin = TransformOrigin.Center,
    content: @Composable () -> Unit,
) {
    val calm = LocalCalmMotion.current
    val progress = panelProgress(shown)
    val hasContent by remember(progress) { derivedStateOf { progress.value > 0f } }
    if (shown || hasContent) {
        Box(modifier.blockClosingPanel(shown).gameScale(origin, if (calm) .88f else .66f) { progress.value }) {
            content()
        }
    }
}

/** Keep the outgoing content alive during its exit, including when its value is cleared. */
@Composable
internal fun <T : Any> GamePanelValue(
    value: T?,
    modifier: Modifier = Modifier,
    origin: TransformOrigin = TransformOrigin.Center,
    content: @Composable (T) -> Unit,
) {
    var latest by remember { mutableStateOf(value) }
    SideEffect { if (value != null) latest = value }
    GamePanel(value != null, modifier, origin) { (value ?: latest)?.let { content(it) } }
}

@Composable
internal fun <T> GamePanelSwap(
    value: T,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.CenterStart,
    content: @Composable (T) -> Unit,
) {
    val calm = LocalCalmMotion.current
    var presented by remember { mutableStateOf(value) }
    var progress by remember { mutableFloatStateOf(0f) }
    val active = presented == value
    LaunchedEffect(value) {
        if (presented != value) {
            val start = progress
            gameMotion(if (calm) 110 else 155) { progress = start * (1f - smoothMotion(it)) }
            presented = value
        }
        val start = progress
        if (start < 1f) gameMotion(if (calm) 200 else 280) { progress = start + (1f - start) * smoothMotion(it) }
    }
    Box(modifier.blockClosingPanel(active)
        .gameScale(TransformOrigin.Center, if (calm) .90f else .71f) { progress }, contentAlignment = alignment) {
        key(presented) { content(presented) }
    }
}

@Composable
internal fun GameDialog(shown: Boolean, onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
    val calm = LocalCalmMotion.current
    val progress = panelProgress(shown)
    val hasContent by remember(progress) { derivedStateOf { progress.value > 0f } }
    if (shown || hasContent) {
        Dialog(onDismissRequest = { if (shown) onDismissRequest() }) {
            Box(Modifier.blockClosingPanel(shown)
                .gameScale(TransformOrigin.Center, if (calm) .86f else .65f) { progress.value }) { content() }
        }
    }
}

@Composable
internal fun GameAlert(
    shown: Boolean = true,
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
) {
    GameDialog(shown, onDismissRequest) {
        Surface(Modifier.widthIn(min = 240.dp, max = 560.dp), shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ProvideTextStyle(MaterialTheme.typography.headlineSmall) { title() }
                Box(Modifier.weight(1f, fill = false)) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) { text() }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalArrangement = Arrangement.Center) {
                    dismissButton?.invoke()
                    confirmButton()
                }
            }
        }
    }
}
