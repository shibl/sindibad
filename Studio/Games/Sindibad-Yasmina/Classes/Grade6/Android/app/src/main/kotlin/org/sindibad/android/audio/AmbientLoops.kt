package org.sindibad.android.audio

import org.sindibad.android.AppUiState
import org.sindibad.android.Screen

internal enum class AmbientScene { Silent, Shore, Village }

internal fun AppUiState.ambientScene(): AmbientScene = when (screen) {
    Screen.LettersWalk -> AmbientScene.Village
    Screen.Sea, Screen.Isle, Screen.Arabic, Screen.Farm, Screen.Music,
    Screen.Math, Screen.Science, Screen.Atlas, Screen.Art, Screen.English -> AmbientScene.Shore
    else -> AmbientScene.Silent
}

/** The shoreline keeps its place when the village's second ambient layer starts or stops. */
internal class AmbientLoops {
    private class Loop(val samples: FloatArray, val gain: Float) {
        private var at = 0
        fun addTo(out: FloatArray) {
            for (i in out.indices) {
                out[i] += samples[at] * gain
                if (++at == samples.size) at = 0
            }
        }
    }

    private var shore: Loop? = null
    private var crowd: Loop? = null
    val active get() = shore != null || crowd != null

    fun set(waves: FloatArray?, people: FloatArray?) {
        if (shore?.samples !== waves) shore = waves?.takeIf { it.isNotEmpty() }?.let { Loop(it, SHORE_GAIN) }
        if (crowd?.samples !== people) crowd = people?.takeIf { it.isNotEmpty() }?.let { Loop(it, CROWD_GAIN) }
    }

    fun addTo(out: FloatArray) {
        shore?.addTo(out)
        crowd?.addTo(out)
    }

    companion object {
        // The original sea loop is very quiet (-52 dBFS RMS). Bring it to approximately -36 dBFS.
        const val SHORE_GAIN = 6f
        const val CROWD_GAIN = .38f
    }
}
