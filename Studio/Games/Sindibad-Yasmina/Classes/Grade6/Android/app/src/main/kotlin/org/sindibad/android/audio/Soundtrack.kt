package org.sindibad.android.audio

import org.sindibad.android.AppUiState
import org.sindibad.android.Screen

/** The owner's original recordings, bundled at their original stereo quality. */
internal enum class Soundtrack(val asset: String, val gain: Float) {
    Title("audio/track.mp3", .36f),
    Islands("audio/alt-1.mp3", .27f),
    Stages("audio/alt-2.mp3", .18f),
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
