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
    private class Loop(val samples: ShortArray, gain: Float) {
        private val scale = gain / 32768f
        private var at = 0
        fun addTo(out: FloatArray) {
            for (i in out.indices) {
                out[i] += samples[at] * scale
                if (++at == samples.size) at = 0
            }
        }
    }

    private var shore: Loop? = null
    private var crowd: Loop? = null
    /** The water along the ship at sea. */
    val ship = ShipWash()
    val active get() = shore != null || crowd != null || ship.active

    fun set(waves: ShortArray?, people: ShortArray?) {
        if (shore?.samples !== waves) shore = waves?.takeIf { it.isNotEmpty() }?.let { Loop(it, SHORE_GAIN) }
        if (crowd?.samples !== people) crowd = people?.takeIf { it.isNotEmpty() }?.let { Loop(it, CROWD_GAIN) }
    }

    fun addTo(out: FloatArray) {
        shore?.addTo(out)
        crowd?.addTo(out)
        ship.addTo(out)
    }

    companion object {
        // The sea recording is quiet (-40 dBFS RMS). Bring it to approximately -36 dBFS.
        const val SHORE_GAIN = 1.5f
        const val CROWD_GAIN = .38f
    }
}
