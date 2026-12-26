package org.sindibad.android.ui.sea

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Runs a 3D renderer only while the activity is resumed. It never destroys it: the effect also ends when the renderer
 * is first set (its key changes), so the AndroidView's onRelease does that.
 */
@Composable
internal fun <T : Any> RunWhileResumed(renderer: T?, resume: (T) -> Unit, pause: (T) -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, renderer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) renderer?.let(resume)
            if (event == Lifecycle.Event.ON_PAUSE) renderer?.let(pause)
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) renderer?.let(resume)
        onDispose {
            lifecycle.removeObserver(observer)
            renderer?.let(pause)
        }
    }
}
