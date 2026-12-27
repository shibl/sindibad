package org.sindibad.android.domain.art

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The art island's pictures and game tables (resources/islands/art-pictures.json, written by tools/import-art.mjs
// from the web's own views, paintings and games.js tables). Pure data: the app draws it (ui/art/ArtPicture.kt);
// the rules (ArtGames) read the collage pieces, the paint colours and the mixes from it.

/**
 * One shape: an SVG path `d` with its fill (`#rrggbb[aa]` or `url:<pattern>`) and stroke, or a text `t`; `m` a 2D
 * matrix [a b c d e f]. Tags say what a game does with it: a «أتعلّم» spot, a part to colour (region), a collage
 * outline (slot, with `part` fill / art / line), a spot's touch box (part hit), a craft stage (from / until).
 */
@Serializable data class Shape(
    val d: String? = null, val t: String? = null,
    val f: String? = null, val fo: Double? = null, val s: String? = null, val w: Double? = null,
    val cap: String? = null, val join: String? = null, val dash: List<Double>? = null, val eo: Boolean = false,
    val o: Double? = null, val m: List<Double>? = null,
    val spot: String? = null, val region: String? = null, val slot: String? = null, val part: String? = null,
    val from: Int? = null, val until: Int? = null,
    val x: Double = 0.0, val y: Double = 0.0, val size: Double = 16.0, val kind: String? = null,
    val bold: Boolean = false, val italic: Boolean = false, val anchor: String? = null,
) {
    val isText get() = t != null
    /** Shown at a craft's stage n (web data-from / data-until). */
    fun shownAt(stage: Int) = (from == null || from <= stage) && (until == null || until > stage)
}
@Serializable data class Pattern(val w: Double, val h: Double, val shapes: List<Shape>)
/** A picture in its own units (views: 320 × 200). */
@Serializable data class Picture(val w: Double, val h: Double, val shapes: List<Shape>, val patterns: Map<String, Pattern>? = null) {
    val spots get() = shapes.mapNotNull { it.spot }.distinct()
    val regions get() = shapes.mapNotNull { it.region }.distinct()
    val slots get() = shapes.mapNotNull { it.slot }.distinct()
}
/** A collage piece: its name, its place on the picture [x, y, w, h], its look (in its box's units). */
@Serializable data class Piece(val id: String, val label: String, val box: List<Double>, val shapes: List<Shape>, val say: String? = null)
@Serializable data class FoldLineData(val d: String, val ok: Boolean = false)
/** A fold of an origami model on its 200 × 200 sheet; the last stage has no lines. */
@Serializable data class FoldStage(val sheet: List<Shape>, val say: String, val lines: List<FoldLineData>? = null)
/** A paint of the island: its colour, its name and the tags a region may ask for. */
@Serializable data class Paint(val id: String, val c: String, val name: String, val icon: String? = null, val tags: List<String>)

@Serializable data class ArtLibrary(
    val views: Map<String, Picture>,
    /** The little paintings (100 × 80). */
    val arts: Map<String, List<Shape>>,
    /** The painting each quest hangs in the gallery, in the quests' order (web LESSON_ART). */
    val lessonArt: List<String>,
    val pieces: Map<String, List<Piece>>,
    val stages: Map<String, List<FoldStage>>,
    /** The rhythm tiles (40 × 40). */
    val tiles: Map<String, List<Shape>>,
    /** The clay marks: an SVG path round (0, 0), and the tool's icon. */
    val marks: Map<String, String>, val toolIcons: Map<String, String>,
    /** Tool icons the web draws as little pictures (a step's icon «svg:<key>»). */
    val icons: Map<String, Picture> = emptyMap(),
    val colors: List<Paint>, val mix: Map<String, String>, val mud: String,
) {
    fun paint(id: String) = colors.firstOrNull { it.id == id }

    companion object {
        private val json = Json
        @Volatile private var open: ArtLibrary? = null
        val get: ArtLibrary get() = open ?: synchronized(this) { open ?: read().also { open = it } }
        /** The player went to another island: the pictures are read again on the next visit. */
        fun close() { open = null }
        private fun read(): ArtLibrary {
            val resource = requireNotNull(ArtLibrary::class.java.getResourceAsStream("/islands/art-pictures.json")) { "No art pictures" }
            return json.decodeFromString(serializer(), resource.bufferedReader().use { it.readText() })
        }
    }
}
