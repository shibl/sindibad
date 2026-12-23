package org.sindibad.android.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.HapticFeedbackConstants as Feedback
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView

internal enum class HapticCue { Tap, Move, Success, Error }

internal class GameHaptics(private val view: View, private val enabled: Boolean) {
    private val vibrator by lazy {
        val context = view.context
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun play(cue: HapticCue = HapticCue.Tap, preview: Boolean = false) {
        if (!enabled && !preview) return
        if (cue == HapticCue.Success || cue == HapticCue.Error) {
            if (!view.isHapticFeedbackEnabled || Settings.System.getInt(view.context.contentResolver,
                    Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
            val motor = vibrator
            if (motor?.hasVibrator() == true) {
                val durations = if (cue == HapticCue.Success) longArrayOf(0, 24, 28, 32) else longArrayOf(0, 53)
                val amplitudes = if (cue == HapticCue.Success) intArrayOf(0, 160, 0, 218) else intArrayOf(0, 207)
                val effect = if (motor.hasAmplitudeControl()) VibrationEffect.createWaveform(durations, amplitudes, -1)
                    else VibrationEffect.createWaveform(durations, -1)
                @Suppress("DEPRECATION")
                val played = runCatching { motor.vibrate(effect) }.isSuccess
                if (played) return
            }
        }
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
        val effect = when (cue) {
            HapticCue.Tap -> Feedback.VIRTUAL_KEY
            HapticCue.Move -> if (modern) Feedback.GESTURE_START else Feedback.CONTEXT_CLICK
            HapticCue.Success -> if (modern) Feedback.CONFIRM else Feedback.LONG_PRESS
            HapticCue.Error -> if (modern) Feedback.REJECT else Feedback.LONG_PRESS
        }
        view.performHapticFeedback(effect)
    }
}

internal val LocalGameHaptics = staticCompositionLocalOf<GameHaptics> { error("Game haptics not provided") }

@Composable
internal fun rememberGameHaptics(enabled: Boolean): GameHaptics {
    val view = LocalView.current
    return remember(view, enabled) { GameHaptics(view, enabled) }
}
