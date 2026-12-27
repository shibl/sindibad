package org.sindibad.android.audio

import org.sindibad.android.AppUiState
import org.sindibad.android.Screen

/** The owner's recordings as about 67 kbps stereo Opus. The full-quality MP3s are in Git history before 0.9.0-beta. */
internal enum class Soundtrack(val asset: String, val gain: Float) {
    Title("audio/track.ogg", .43f),
    Islands("audio/alt-1.ogg", .32f),
    Stages("audio/alt-2.ogg", .214f),
}

/** Keep the map music continuous as the player sails and walks between islands. */
internal fun AppUiState.soundtrack(): Soundtrack? = when (screen) {
    Screen.Home, Screen.Profiles, Screen.HeroSelect, Screen.Story, Screen.Parents, Screen.About -> Soundtrack.Title
    Screen.Sea, Screen.Voyages, Screen.Isle, Screen.LettersWalk, Screen.Settings,
    Screen.Shop, Screen.Journey -> Soundtrack.Islands
    Screen.Arabic, Screen.Math, Screen.Farm, Screen.Science, Screen.Atlas, Screen.Globe,
    Screen.Art, Screen.Easel, Screen.ArtGallery, Screen.English, Screen.Review,
    Screen.Treasure, Screen.Certificate -> Soundtrack.Stages
    // Musical exercises and English listening and pronunciation need clear audio.
    Screen.Music, Screen.WordBook -> null
    Screen.Quest -> quest?.island?.let { subjectMusic(it) }
    Screen.Lesson -> session?.topicId?.substringBefore('-')?.let { subjectMusic(it) }
}

private fun subjectMusic(region: String): Soundtrack? =
    if (region == "music" || region == "english") null else Soundtrack.Stages
