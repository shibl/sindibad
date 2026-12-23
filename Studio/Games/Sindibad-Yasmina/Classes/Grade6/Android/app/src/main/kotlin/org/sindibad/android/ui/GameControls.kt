package org.sindibad.android.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Indication
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.FilterChip as MaterialFilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.pressMotion(interactions: MutableInteractionSource, enabled: Boolean = true): Modifier {
    val calm = LocalCalmMotion.current
    var scale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(interactions, enabled, calm) {
        if (!enabled) {
            scale = 1f
            return@LaunchedEffect
        }
        val down = if (calm) .97f else .93f
        var pressed = false
        var hovered = false
        var animation: Job? = null
        suspend fun settle(target: Float, duration: Int) {
            val start = scale
            if (start != target) gameMotion(duration) { scale = start + (target - start) * smoothMotion(it) }
        }
        interactions.interactions.collect { event ->
            when (event) {
                is PressInteraction.Press -> pressed = true
                is PressInteraction.Release, is PressInteraction.Cancel -> pressed = false
                is HoverInteraction.Enter -> hovered = true
                is HoverInteraction.Exit -> hovered = false
                else -> return@collect
            }
            animation?.cancel()
            animation = launch {
                // A quick tap in a scrolling panel can send press and release in the same frame.
                if (event is PressInteraction.Release && scale > down) settle(down, 55)
                if (pressed) settle(down, 80) else settle(if (hovered) 1.035f else 1f, 155)
            }
        }
    }
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
internal fun MotionButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape, colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: BorderStroke? = null, contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    MaterialButton(onClick, modifier.pressMotion(source, enabled), enabled, shape, colors,
        border = border, contentPadding = contentPadding, interactionSource = source, content = content)
}

@Composable
internal fun MotionOutlinedButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape, colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding, content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    MaterialOutlinedButton(onClick, modifier.pressMotion(source, enabled), enabled, shape, colors,
        border = border, contentPadding = contentPadding, interactionSource = source, content = content)
}

@Composable
internal fun MotionTextButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape, colors: ButtonColors = ButtonDefaults.textButtonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    MaterialTextButton(onClick, modifier.pressMotion(source, enabled), enabled, shape, colors,
        interactionSource = source, content = content)
}

@Composable
internal fun MotionIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    MaterialIconButton(onClick, modifier.pressMotion(source), interactionSource = source, content = content)
}

@Composable
internal fun MotionFilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    MaterialFilterChip(selected, onClick, label, Modifier.pressMotion(source), interactionSource = source)
}

@Composable
internal fun PressSurface(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    shape: Shape = RectangleShape, color: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = contentColorFor(color), tonalElevation: Dp = 0.dp, shadowElevation: Dp = 0.dp,
    border: BorderStroke? = null, content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Surface(onClick, modifier.pressMotion(source, enabled), enabled, shape, color, contentColor,
        tonalElevation, shadowElevation, border, source, content)
}

internal fun Modifier.gameClickable(
    enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit,
): Modifier = composed {
    gameClickable(remember { MutableInteractionSource() }, LocalIndication.current, enabled, onClickLabel, role, onClick)
}

internal fun Modifier.gameClickable(
    interactionSource: MutableInteractionSource, indication: Indication?, enabled: Boolean = true,
    onClickLabel: String? = null, role: Role? = null, onClick: () -> Unit,
): Modifier = composed {
    pressMotion(interactionSource, enabled).clickable(interactionSource, indication, enabled, onClickLabel, role, onClick)
}

internal fun Modifier.gameSelectable(selected: Boolean, role: Role, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressMotion(source).selectable(selected, source, LocalIndication.current, role = role, onClick = onClick)
}

internal fun Modifier.gameToggleable(value: Boolean, enabled: Boolean, role: Role, onValueChange: (Boolean) -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    pressMotion(source, enabled).toggleable(value, source, LocalIndication.current, enabled, role, onValueChange)
}
