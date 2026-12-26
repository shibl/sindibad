package org.sindibad.android.content

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The six 3D quest islands as the web game builds them: where each landmark
 * stands, the walking path, the terraces, the camera, the colours, and which
 * lessons each landmark holds. Imported at development time from Web/ by
 * tools/import-places.mjs into resources/islands/places.json; no Android
 * types, so it is unit-tested.
 */
object Places {
    @Serializable
    data class Isle(
        /** The lessons' region, as in [Topics.inRegion]: farm, music, science, social, art, english. */
        val region: String,
        /** The web island's own name (lab, atlas, studio, english, tunes, farm). */
        val key: String,
        val title: String,
        /** The terraces model ("lab/terrain"), or null when the ground is drawn natively (the farm). */
        val terrain: String? = null,
        /** The island's helper model, or null (the farm's helpers have no shared model). */
        val helper: String? = null,
        /** The farm's flat island: width, depth, corner radius and beach, in metres. */
        val ground: Ground? = null,
        val isle: Bounds,
        /** levelAt's table: [top, below]; the first applies everywhere (below = null). */
        val levels: List<List<Double?>>,
        /** Walkable lines, each a list of [x, y, z] points; they meet at shared points. */
        val paths: List<List<List<Double>>>,
        val pathWidth: Double,
        val pathColors: List<String>,
        val camera: CameraSpec,
        val look: Look,
        val places: List<Place>,
        /** Other buildings and plants; `lite` ones stay on low-memory phones. */
        val props: List<Prop> = emptyList(),
        /** The farm's six fields, [x, z] centres. */
        val plots: List<List<Double>> = emptyList(),
    ) {
        /** The height of the ground at depth z (the terrace it is on). */
        fun levelAt(z: Double): Double {
            for (level in levels.asReversed()) {
                val below = level[1]
                if (below != null && z < below) return level[0]!!
            }
            return levels[0][0]!!
        }
        fun place(id: String) = places.firstOrNull { it.id == id }
        /** Every model the island draws, for packaging and checks. */
        val models get() = (listOfNotNull(terrain, helper) + places.mapNotNull { it.model } + props.map { it.model }).distinct()
    }

    @Serializable data class Ground(val w: Double, val d: Double, val r: Double, val beach: Double)
    @Serializable data class Bounds(val cx: Double, val cz: Double, val hx: Double, val hz: Double)
    @Serializable data class Box(val x: Double, val zMin: Double, val zMax: Double)
    @Serializable
    data class CameraSpec(
        val start: List<Double>, val dist: List<Double>, val bounds: Box,
        val yaw: Double, val pitch: Double, val min: Double, val max: Double,
        /** Vertical field of view in degrees: [portrait, landscape]. */
        val fov: List<Double>,
    )
    @Serializable
    data class Look(val sky: String, val fog: List<Double>, val sea: List<String>, val sun: String)

    @Serializable
    data class Place(
        val id: String, val name: String, val icon: String, val unit: Int = 0,
        /** The lessons played here: Topic ids `<region>-<quest>`. */
        val topics: List<String>,
        /** No lessons: the island's own workshop (the farm's barn and orders board). */
        val workshop: Boolean = false,
        val x: Double, val y: Double, val z: Double, val ry: Double,
        /** How far the landmark reaches around its centre: taps within it pick it. */
        val r: Double,
        /** The top of the landmark above its ground, for its label. */
        val height: Double,
        /** Its shared model ("lab/forest"); null for the farm's fields, drawn natively. */
        val model: String? = null,
    )
    @Serializable
    data class Prop(val model: String, val x: Double, val y: Double, val z: Double, val ry: Double, val lite: Boolean = true)

    private val json = Json { ignoreUnknownKeys = false }
    val all: List<Isle> by lazy {
        val stream = requireNotNull(javaClass.getResourceAsStream("/islands/places.json")) { "places.json missing" }
        stream.bufferedReader().use { json.decodeFromString<List<Isle>>(it.readText()) }
    }
    /** The 3D island of a region, or null (arabic, math and treasure have none). */
    fun of(region: String): Isle? = all.firstOrNull { it.region == region }
}
