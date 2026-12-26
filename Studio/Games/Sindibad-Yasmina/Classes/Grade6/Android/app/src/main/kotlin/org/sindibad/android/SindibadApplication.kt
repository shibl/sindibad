package org.sindibad.android

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import org.sindibad.android.data.GameRepository
import org.sindibad.android.ui.ArtCache

private val Context.gameDataStore by preferencesDataStore(name = "sindibad")

class SindibadApplication : Application() {
    val repository by lazy { GameRepository(gameDataStore) }

    /** Gives cached shared art back when the app is hidden or memory runs low (2 GB phones, #15). */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) ArtCache.trim()
    }
}
