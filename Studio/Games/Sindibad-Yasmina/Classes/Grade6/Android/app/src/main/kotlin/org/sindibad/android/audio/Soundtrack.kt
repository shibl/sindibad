package org.sindibad.android.audio

import org.sindibad.android.AppUiState
import org.sindibad.android.Screen

internal enum class Soundtrack(val asset: String, val gain: Float) {
    Title("audio/track.ogg", .43f),
    Islands("audio/alt-1.ogg", .32f),
    Stages("audio/alt-2.ogg", .214f),
    Music("audio/Classical_Hints.ogg", .214f),
    Science("audio/Geometry_of_Water.ogg", .214f),
    Art("audio/The_Oasis_Riddle.ogg", .214f),
    Math("audio/Counting_Tiles_in_the_Sun.ogg", .214f),
}

private fun walkingMusic(region: String?): Soundtrack? = when (region) {
    "music" -> Soundtrack.Music
    "science" -> Soundtrack.Science
    "art" -> Soundtrack.Art
    "math" -> Soundtrack.Math
    else -> null
}

internal fun AppUiState.soundtrack(): Soundtrack? = when (screen) {
    Screen.Home, Screen.Profiles, Screen.Story, Screen.Parents, Screen.About -> Soundtrack.Title
    Screen.Sea, Screen.Voyages, Screen.LettersWalk, Screen.Settings,
    Screen.Shop, Screen.Journey -> Soundtrack.Islands
    Screen.Isle -> walkingMusic(isle) ?: Soundtrack.Islands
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
