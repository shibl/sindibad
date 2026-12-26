package org.sindibad.android.audio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.sindibad.android.AppUiState
import org.sindibad.android.domain.Preferences

internal val LocalEffectsVolume = staticCompositionLocalOf { 1f }
internal val LocalGameAudio = staticCompositionLocalOf<MusicEngine> { error("Game audio not provided") }

@Composable
internal fun rememberGameAudio(state: AppUiState, prefs: Preferences): MusicEngine {
    val context = LocalContext.current
    val engine = remember(context) { MusicEngine(context) }
    val shore = remember(context) { lazy { AmbientSound.loop(context.assets, "audio/shore.ogg") } }
    val crowd = remember(context) { arrayOfNulls<ShortArray>(1) }
    LaunchedEffect(engine) { withContext(Dispatchers.IO) { engine.warmUp() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = !state.loading && prefs.sound
    val soundtrack = if (enabled && prefs.music) state.soundtrack() else null
    val ambient = if (enabled) state.ambientScene() else AmbientScene.Silent
    DisposableEffect(lifecycle, engine, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> engine.setEnabled(enabled)
                Lifecycle.Event.ON_PAUSE -> engine.setEnabled(false)
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            engine.setEnabled(false)
        }
    }
    LaunchedEffect(prefs.soundVolume, prefs.musicVolume, engine) {
        engine.setVolumes(prefs.soundVolume, prefs.musicVolume)
    }
    LaunchedEffect(soundtrack, engine, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            engine.setBackground(soundtrack)
        }
    }
    // The village crowd is 1 MB: kept through a lesson there, dropped once the player is on another island or at sea.
    if (ambient == AmbientScene.Shore) crowd[0] = null
    LaunchedEffect(ambient, state.screen, state.isle, engine, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (ambient == AmbientScene.Silent) {
                engine.setAmbience(null, null)
            } else {
                val (waves, people) = withContext(Dispatchers.IO) {
                    shore.value to if (ambient != AmbientScene.Village) null
                        else crowd[0] ?: AmbientSound.loop(context.assets, "audio/letters-crowd.ogg").also { crowd[0] = it }
                }
                engine.setAmbience(waves, people)
            }
        }
    }
    return engine
}

/** A score belongs to its screen, even though the mixer belongs to the activity. */
@Composable
internal fun rememberMusicEngine(): MusicEngine {
    val engine = LocalGameAudio.current
    DisposableEffect(engine) { onDispose { engine.stop() } }
    return engine
}
