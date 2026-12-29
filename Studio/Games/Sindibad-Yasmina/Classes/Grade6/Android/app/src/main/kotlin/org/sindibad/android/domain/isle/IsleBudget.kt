package org.sindibad.android.domain.isle

import org.sindibad.android.content.Places

/**
 * How much the 3D views draw on this phone. Budget phones (2 GB RAM, Android's low-RAM flag
 * or a small app memory class) get a smaller picture, fewer frames, no anti-aliasing, only the
 * `lite` props and no drifting mist; calm (reduced motion) stops idle animation and camera swoops.
 */
data class Quality(
    /** A budget phone: Android's low-RAM flag, or a small memory class. */
    val lowRam: Boolean,
    /** The picture is drawn at this share of the screen's pixels, then scaled up. */
    val scale: Double,
    /** At most one frame every this many milliseconds. */
    val frameMs: Long,
    val antialias: Boolean,
    /** Drifting mist puffs over the water (the "fog particles"). */
    val mist: Boolean,
    /** Gulls over the sea. */
    val gulls: Int,
    /** Idle animation: bobbing ship and helper, the whale, gulls, mist drifting. */
    val idle: Boolean,
    /** The smallest ripples of the sea, which cost a weak graphics chip the most. */
    val fine: Boolean,
) {
    companion object {
        /** A phone is a budget phone when Android says so or gives the app at most 192 MB. */
        fun lowRam(isLowRamDevice: Boolean, memoryClassMb: Int) = isLowRamDevice || memoryClassMb <= 192

        /** A phone sold with 4 GB (Android counts a little less) starts on the lighter sea. */
        fun modest(totalBytes: Long) = totalBytes < 4_600_000_000

        fun of(lowRam: Boolean, calm: Boolean, modest: Boolean = lowRam) = Quality(
            lowRam = lowRam,
            scale = if (lowRam) 0.7 else 1.0,
            frameMs = if (lowRam) 33 else 16,
            antialias = !lowRam,
            mist = !lowRam,
            gulls = if (lowRam || calm) 0 else 3,
            idle = !calm,
            fine = !lowRam && !modest,
        )

        /** The props drawn: all of them, or only the `lite` ones on a budget phone (as the web's lite mode). */
        fun props(isle: Places.Isle, lowRam: Boolean) = if (lowRam) isle.props.filter { it.lite } else isle.props
    }
}

/** From the 3D island to the lessons: the island → place → quest hierarchy. */
object IsleMap {
    /** The quest id of a lesson topic (`science-hunters` → `hunters`). */
    fun questId(region: String, topic: String) = topic.removePrefix("$region-")

    /** The quests a place holds, as (quest id, topic) in the book's order. */
    fun questsAt(isle: Places.Isle, placeId: String): List<Pair<String, String>> =
        isle.place(placeId)?.topics.orEmpty().map { questId(isle.region, it) to it }

    /** The place that holds a topic, if any. */
    fun placeOf(isle: Places.Isle, topic: String) = isle.places.firstOrNull { topic in it.topics }

    /** The next place to visit: where the first lesson (in the book's [order]) not yet done is (the web's golden arrow). */
    fun next(isle: Places.Isle, order: List<String>, done: Set<String>): Places.Place? =
        order.firstOrNull { it !in done }?.let { placeOf(isle, it) }

    /** How many of a place's lessons are done: (done, total). */
    fun progress(place: Places.Place, played: Set<String>) = place.topics.count { it in played } to place.topics.size

    /** The farm's places open its own screen at that place: a plot for the fields, else the place itself. */
    fun farmPlace(placeId: String) = if (placeId == "fields") "plot-0" else placeId
}
