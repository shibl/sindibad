package org.sindibad.android.content

import org.sindibad.android.domain.art.ArtLibrary
import org.sindibad.android.domain.quest.QuestBook

/** Islands played as quests (resources/islands/<region>-quests.json, made by tools/import-quests.mjs). */
object QuestBooks {
    val regions = listOf("music", "science", "social", "english", "art")
    /** Only the island being played: the others are read again when the player gets there. */
    private var open: Pair<String, QuestBook>? = null

    fun has(region: String) = region in regions
    @Synchronized fun get(region: String): QuestBook = open?.takeIf { it.first == region }?.second ?: read(region).also {
        open = region to it
        if (region != "art") ArtLibrary.close()
    }

    private fun read(region: String): QuestBook {
        require(has(region)) { "No quests for $region" }
        val resource = requireNotNull(javaClass.getResourceAsStream("/islands/$region-quests.json")) { "No quests for $region" }
        return QuestBook.decode(resource.bufferedReader().use { it.readText() })
    }
}
