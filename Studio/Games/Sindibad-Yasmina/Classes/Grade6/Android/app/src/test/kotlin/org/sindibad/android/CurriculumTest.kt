package org.sindibad.android

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.*
import org.sindibad.android.ui.sea.SeaLayout

class CurriculumTest {
    @Test fun `older textbook progress can still be read`() {
        val progress = GameRepository.json.decodeFromString<CurriculumProgress>("""
            {"religion":"Christian","bookmarks":{"math":16,"chr":15},"explored":{"math":[4]}}
        """.trimIndent())
        assertEquals(16, progress.bookmarks["math"])
        assertEquals(setOf(4), progress.explored["math"])
    }

    @Test fun `the native chart matches the current subject stops`() {
        val frame = SeaLayout.fit(1080.0, 1920.0, 260.0, 80.0, includeFarm = false)
        assertEquals(sailingIslands.map { it.id }.toSet() + "home", frame.islands.keys)
        assertFalse(sailingIslands.any { it.id == "farm" || it.id == "religion" })
    }

}
