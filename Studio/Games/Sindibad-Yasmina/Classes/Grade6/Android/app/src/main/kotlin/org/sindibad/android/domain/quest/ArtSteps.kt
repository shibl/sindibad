package org.sindibad.android.domain.quest

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The art island's own step kinds (web: core/studio/games.ts), as imported by tools/import-quests.mjs (written
// art-<kind>, since «pattern» is also a music game). Their rules are in ArtGames; their pictures in
// resources/islands/art-pictures.json (domain/art/ArtLibrary).

@Serializable data class MixRound(val want: String, val from: List<String>, val say: String? = null)
@Serializable data class GalleryFrame(val id: String, val art: String)
@Serializable data class GalleryAsk(val frame: String, val q: String, val plate: String? = null)
@Serializable data class PressTask(val want: String, val tool: String, val text: String)
@Serializable data class CraftTool(val id: String, val icon: String, val label: String)
@Serializable data class CraftStage(val tool: String, val text: String, val say: String? = null)

/** The art island's games. Each resolves ok = a share of 1 (web finish(…, ratio)). */
@Serializable sealed class ArtGame : Step() { abstract val q: String? }

/** Pour two pots into the bowl to make each round's colour (pots: colour ids; default red, yellow, blue, white). */
@Serializable @SerialName("art-mix")
data class ArtMix(
    override val q: String? = null, val rounds: List<MixRound>, val pots: List<String>? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame() { val potList get() = pots ?: listOf("red", "yellow", "blue", "white") }

/** Pick a colour, tap the parts of a picture: region id → the colour id it wants, or a tag ('warm', 'light'…). */
@Serializable @SerialName("art-paint")
data class ArtPaint(
    override val q: String? = null, val view: String, val palette: List<String>, val regions: Map<String, String>,
    val pick: String? = null, val keep: String? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame()

/** Perspective: the vanishing point, the horizon, trees from near to far, the far mountain (default all four). */
@Serializable @SerialName("art-vanish")
data class ArtVanish(
    override val q: String? = null, val tasks: List<String>? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame() { val taskList get() = tasks ?: listOf("point", "horizon", "trees", "far") }

/** Origami: tap the right fold line, stage after stage (model: a key of the stages; default butterfly). */
@Serializable @SerialName("art-fold")
data class ArtFold(
    override val q: String? = null, val model: String? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame() { val modelName get() = model ?: "butterfly" }

/** Pick a cut piece, glue it into its outline (the view's pieces). */
@Serializable @SerialName("art-collage")
data class ArtCollage(
    override val q: String? = null, val view: String,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame()

/** Continue a rhythm of tiles: the last `hide` (default 2) of `seq` are to find; `extra` tiles to choose from too. */
@Serializable @SerialName("art-pattern")
data class ArtPattern(
    override val q: String? = null, val seq: List<String>, val hide: Int? = null, val extra: List<String>? = null, val look: String? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame() { val hidden get() = hide ?: 2 }

/** Complete the other half of a symmetric picture: the left half by rows ('.' empty), colours, chars already on both sides. */
@Serializable @SerialName("art-mirror")
data class ArtMirror(
    override val q: String? = null, val grid: List<String>, val colors: Map<String, String>, val base: String? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame()

/** Tap the painting that answers each question. */
@Serializable @SerialName("art-gallery")
data class ArtGallery(
    override val q: String? = null, val frames: List<GalleryFrame>, val ask: List<GalleryAsk>,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame()

/** Clay: a sunken ('in', pressed in) or raised ('on', added on) mark for each task. */
@Serializable @SerialName("art-press")
data class ArtPress(
    override val q: String? = null, val tasks: List<PressTask>,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame()

/** The right tool for each stage of a work; the picture changes stage by stage. */
@Serializable @SerialName("art-craft")
data class ArtCraft(
    override val q: String? = null, val view: String, val tools: List<CraftTool>, val seq: List<CraftStage>, val doneText: String? = null,
    override val say: String? = null, override val hint: String? = null, override val explain: String? = null, override val scoring: Scoring? = null,
) : ArtGame()
