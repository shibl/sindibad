package org.sindibad.android

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.Hero
import org.sindibad.android.domain.Profile
import org.sindibad.android.domain.TopicRecord
import org.sindibad.android.domain.islands
import org.sindibad.android.ui.sea.bestStars
import org.sindibad.android.ui.sea.maxStars
import org.sindibad.android.ui.sea.recommendedStop

class VoyageRouteTest {
    @Test fun `recommendation advances without hiding earlier scores`() {
        val profile = Profile("p", "", Hero.Sindbad)
        assertEquals(0, recommendedStop(profile))
        val letters = islands.first()
        val topics = Topics.inRegion(letters.id)
        val completed = profile.copy(topics = topics.associate { it.id to TopicRecord(stars = 1) })
        assertEquals(1, recommendedStop(completed))
        assertEquals(topics.size, letters.bestStars(completed))
        assertEquals(topics.size * 3, letters.maxStars())
        assertEquals(0, islands.last().bestStars(completed))
    }
}
