package org.sindibad.android.domain

import kotlinx.serialization.Serializable

/** Retains textbook bookmarks in saves from older Android builds. */
@Serializable
data class CurriculumProgress(
    val bookmarks: Map<String, Int> = emptyMap(),
    val explored: Map<String, Set<Int>> = emptyMap(),
)
