package org.sindibad.android.domain.quest

import org.sindibad.android.domain.Mood
import org.sindibad.android.domain.art.ArtLibrary
import org.sindibad.android.domain.art.Palette
import org.sindibad.android.domain.art.Perspective
import org.sindibad.android.domain.art.Symmetry

/**
 * The rules of the art island's games (web: core/studio/games.ts), as pure functions of the step and its
 * [StepState]. The web's tracker is shared (first miss → the hint, or the game's own line; from the second the
 * answer glows), and each game resolves a share of 1 exactly as the web's finish(…, ratio):
 *  mix, vanish, fold, pattern, gallery, press, craft: (parts − parts with a slip) / parts ·
 *  paint: (regions − distinct regions slipped on) / regions · collage: (pieces − distinct pieces misplaced) / pieces ·
 *  mirror: max(0, 1 − slips / cells to fill).
 *
 * What a tap's value means (see [expected] for the right one now):
 *  mix: a pot's colour id · paint: «c:<colour>» picks a colour, «r:<region>» paints a part ·
 *  vanish: «f» the vanishing point, «x» elsewhere on the street, «h:<y>» a horizon line, «t:<0..2>» a tree size
 *  (big, middle, small), «c:<colour>» a paint for the mountain · fold: «l:<k>» the k-th line of the stage ·
 *  collage: «p:<piece>» picks a piece, «s:<slot>» glues it · pattern: a tile id · mirror: «<row>-<column>» ·
 *  gallery: a frame id · press: «in» or «on» · craft: a tool id.
 */
object ArtGames {
    const val PICK = "اختر لوناً من الألوان أولاً 🎨"
    const val PICK_PIECE = "اختر قطعة من الأسفل أولاً ✂️"
    const val CRAFT_DONE = "✨ تمّ العمل!"
    const val MUD = "mud"
    const val POINT_SAY = "هنا تلتقي خطوط الشارع كلّها: **نقطة الفرار**. 🎯"
    const val HORIZON_SAY = "خطّ الأفق يمرّ بنقطة الفرار، على مستوى عين الناظر. 👁️"
    const val TREES_SAY = "القريب كبير، والبعيد صغير. 🌳🌲🌱"
    val VANISH_TASKS = mapOf(
        "point" to "أين تلتقي خطوط الشارع؟ اضغط عليها", "horizon" to "اضغط على خطّ الأفق",
        "tree0" to "ازرع شجرة قريبة منك", "tree1" to "ازرع شجرة أبعد", "tree2" to "ازرع شجرة بعيدة قرب نقطة الفرار",
        "far" to "لوّن الجبل البعيد: البعيد فاتح",
    )
    /** The two blues offered for the far mountain; far things are light. */
    val FAR_PAINTS = listOf("darkblue", "lightblue")
    const val FAR_RIGHT = "lightblue"

    private val lib get() = ArtLibrary.get

    fun parts(step: ArtGame): Int = when (step) {
        is ArtMix -> step.rounds.size
        is ArtPaint -> step.regions.size
        is ArtVanish -> vanishParts(step).size
        is ArtFold -> foldStages(step).count { it.lines != null }
        is ArtCollage -> pieces(step).size
        is ArtPattern -> step.hidden
        is ArtMirror -> mirrorTargets(step).size
        is ArtGallery -> step.ask.size
        is ArtPress -> step.tasks.size
        is ArtCraft -> step.seq.size
    }

    fun result(step: ArtGame, state: StepState): StepResult {
        val n = parts(step).toDouble()
        val ok = when (step) {
            is ArtPaint, is ArtCollage -> (n - minOf(state.slips.size.toDouble(), n)) / n
            is ArtMirror -> (1.0 - state.stepMisses / n).coerceAtLeast(0.0)
            else -> (n - state.missedParts) / n
        }
        return StepResult(ok, 1.0)
    }

    // ---------- what each game shows ----------

    /** The vanish game's parts in order: the trees are three (near, farther, far). */
    fun vanishParts(step: ArtVanish) = step.taskList.flatMap { if (it == "trees") listOf("tree0", "tree1", "tree2") else listOf(it) }
    fun vanishTask(step: ArtVanish, state: StepState) = vanishParts(step).getOrNull(state.part)
    /** The tree sizes in the order shown for this tree (web: shuffled each time). */
    fun treeSizes(state: StepState) = StepMachine.permutation(state, 3, 40 + state.part)
    fun farPaints(state: StepState) = StepMachine.permutation(state, 2, 50).map { FAR_PAINTS[it] }

    fun foldStages(step: ArtFold) = requireNotNull(lib.stages[step.modelName]) { "No fold model ${step.modelName}" }
    /** The lines of this stage in the order shown (indices into the stage's lines). */
    fun foldOrder(step: ArtFold, state: StepState) = foldStages(step)[state.part].lines?.let { StepMachine.permutation(state, it.size, 60 + state.part) } ?: emptyList()

    fun pieces(step: ArtCollage) = requireNotNull(lib.pieces[step.view]) { "No pieces for ${step.view}" }
    /** The tray, shuffled once. */
    fun tray(step: ArtCollage, state: StepState) = pieces(step).let { p -> StepMachine.permutation(state, p.size, 70).map { p[it] } }

    fun patternStart(step: ArtPattern) = step.seq.size - step.hidden
    /** The tiles to choose from: every tile of the rhythm and the extra ones, once each, shuffled. */
    fun patternOptions(step: ArtPattern, state: StepState): List<String> {
        val all = (step.seq + step.extra.orEmpty()).distinct()
        return StepMachine.permutation(state, all.size, 80).map { all[it] }
    }

    fun mirrorWidth(step: ArtMirror) = step.grid[0].length * 2
    fun mirrorCell(step: ArtMirror, r: Int, c: Int) = Symmetry.cellOf(step.grid, r, c)
    /** The cells to fill: the right half's coloured cells not already on both sides (base). */
    fun mirrorTargets(step: ArtMirror): List<String> {
        val wh = step.grid[0].length; val base = step.base.orEmpty()
        return buildList {
            for (r in step.grid.indices) for (c in wh until wh * 2) {
                val ch = mirrorCell(step, r, c)
                if (ch != '.' && ch !in base) add("$r-$c")
            }
        }
    }

    fun galleryOrder(step: ArtGallery, state: StepState) = StepMachine.permutation(state, step.frames.size, 90).map { step.frames[it] }
    fun craftTools(step: ArtCraft, state: StepState) = StepMachine.permutation(state, step.tools.size, 95).map { step.tools[it] }

    /** The paint game's regions still to colour, in the picture's order. */
    fun openRegions(step: ArtPaint, state: StepState) = step.regions.keys.filter { it !in state.found }

    // ---------- the right move now ----------

    fun expected(step: ArtGame, state: StepState): String? = when (step) {
        is ArtMix -> step.rounds.getOrNull(state.part)?.from?.firstOrNull { it !in state.placed }
        is ArtPaint -> openRegions(step, state).firstOrNull()?.let { r ->
            val want = step.regions.getValue(r)
            val pick = state.pick
            if (pick != null && Palette.fits(want, pick)) "r:$r" else "c:" + step.palette.first { Palette.fits(want, it) }
        }
        is ArtVanish -> when (val t = vanishTask(step, state)) {
            "point" -> "f"
            "horizon" -> "h:${Perspective.FY.toInt()}"
            "far" -> "c:$FAR_RIGHT"
            null -> null
            else -> "t:${t.last()}"
        }
        is ArtFold -> foldStages(step)[state.part].lines?.indexOfFirst { it.ok }?.let { "l:$it" }
        is ArtCollage -> state.pick?.takeIf { it !in state.found }?.let { "s:$it" } ?: pieces(step).firstOrNull { it.id !in state.found }?.let { "p:${it.id}" }
        is ArtPattern -> step.seq.getOrNull(patternStart(step) + state.part)
        is ArtMirror -> mirrorTargets(step).firstOrNull { it !in state.found }
        is ArtGallery -> step.ask.getOrNull(state.part)?.frame
        is ArtPress -> step.tasks.getOrNull(state.part)?.want
        is ArtCraft -> step.seq.getOrNull(state.part)?.tool
    }

    // ---------- taps ----------

    fun tap(step: ArtGame, state: StepState, value: String): StepState {
        if (state.done) return state
        return when (step) {
            is ArtMix -> mix(step, state, value)
            is ArtPaint -> paint(step, state, value)
            is ArtVanish -> vanish(step, state, value)
            is ArtFold -> fold(step, state, value)
            is ArtCollage -> collage(step, state, value)
            is ArtPattern -> ordered(step, state, value, step.seq.getOrNull(patternStart(step) + state.part))
            is ArtMirror -> mirror(step, state, value)
            is ArtGallery -> ordered(step, state, value, step.ask.getOrNull(state.part)?.frame, found = value)
            is ArtPress -> ordered(step, state, value, step.tasks.getOrNull(state.part)?.want, placed = value)
            is ArtCraft -> {
                val stage = step.seq.getOrNull(state.part)
                val next = ordered(step, state, value, stage?.tool)
                if (next.part > state.part && !next.done) stage?.say?.let { next.copy(line = Line(it, Mood.Happy)) } ?: next
                else if (next.done) next.copy(note = step.doneText ?: CRAFT_DONE) else next
            }
        }
    }

    /** A slip: the tracker's line (the game's own on the first, the hint and the glow from the second). */
    private fun slip(step: ArtGame, state: StepState, first: String? = null, countPart: Boolean = true): StepState {
        val misses = state.misses + 1
        return state.copy(
            misses = misses, stepMisses = state.stepMisses + 1, glow = misses >= 2, wrongTick = state.wrongTick + 1,
            missedParts = state.missedParts + if (countPart && !state.missedHere) 1 else 0, missedHere = state.missedHere || countPart,
            line = if (misses == 1) Line(first ?: step.hint.orEmpty(), Mood.Oops) else Line("${step.hint.orEmpty()} **${StepMachine.GLOW}**", Mood.Think),
        )
    }

    /** A part done: on to the next one (unlit, as on the web), or the end. */
    private fun advance(step: ArtGame, state: StepState, line: Line? = state.line): StepState {
        val part = state.part + 1
        val next = state.copy(part = part, okParts = state.okParts + if (state.missedHere) 0 else 1, missedHere = false, glow = false, line = line)
        return if (part >= parts(step)) StepMachine.finish(step, next) else next
    }

    /** One right answer per part (pattern, gallery, press, craft). */
    private fun ordered(step: ArtGame, state: StepState, value: String, want: String?, found: String? = null, placed: String? = null): StepState = when {
        want == null -> state
        value != want -> slip(step, state)
        else -> advance(step, state.copy(found = found?.let { state.found + it } ?: state.found, placed = placed?.let { state.placed + it } ?: state.placed))
    }

    private fun mix(step: ArtMix, state: StepState, pot: String): StepState {
        val round = step.rounds.getOrNull(state.part) ?: return state
        if (pot !in step.potList) return state
        // A slip leaves mud in the bowl; the next pot starts the round's mix again.
        val fresh = if (state.pick == MUD) state.copy(pick = null, note = null) else state
        if (pot in fresh.placed) return fresh
        if (pot !in round.from) {
            val names = (fresh.placed + pot).joinToString(" + ") { lib.paint(it)?.name ?: it }
            return slip(step, fresh).copy(pick = MUD, placed = emptyList(), note = "$names = لون آخر 🤔")
        }
        val added = fresh.placed + pot
        if (added.size < round.from.size) return fresh.copy(placed = added, pick = pot, note = null)
        val made = Palette.mix(added) ?: round.want
        val sum = added.joinToString(" + ") { lib.paint(it)?.name ?: it } + " = " + (lib.paint(made)?.name ?: made)
        return advance(step, fresh.copy(placed = emptyList(), pick = made, note = sum), line = round.say?.let { Line(it, Mood.Cheer) } ?: fresh.line)
    }

    private fun paint(step: ArtPaint, state: StepState, value: String): StepState {
        if (value.startsWith("c:")) {
            val id = value.substring(2)
            return if (id in step.palette) state.copy(pick = id) else state
        }
        if (!value.startsWith("r:")) return state
        val region = value.substring(2)
        if (region in state.found) return state
        val pick = state.pick ?: return state.copy(line = Line(step.pick ?: PICK, Mood.Think))
        val want = step.regions[region]
        if (want == null || !Palette.fits(want, pick)) {
            val slipped = if (region in state.slips) state.slips else state.slips + region
            return slip(step, state, first = if (want == null) step.keep ?: step.hint else step.hint, countPart = false).copy(slips = slipped)
        }
        val next = state.copy(found = state.found + region, placed = state.placed + "$region:$pick", glow = false, part = state.part + 1)
        return if (next.found.size >= step.regions.size) StepMachine.finish(step, next) else next
    }

    private fun vanish(step: ArtVanish, state: StepState, value: String): StepState {
        val task = vanishTask(step, state) ?: return state
        val right = expected(step, state)
        val counts = when (task) {
            "point" -> value == "f" || value == "x"
            "horizon" -> value.startsWith("h:")
            "far" -> value.startsWith("c:")
            else -> value.startsWith("t:")
        }
        if (!counts) return state
        if (value != right) return slip(step, state)
        val line = when (task) {
            "point" -> Line(POINT_SAY, Mood.Cheer)
            "horizon" -> Line(HORIZON_SAY, Mood.Happy)
            "tree2" -> Line(TREES_SAY, Mood.Happy)
            else -> state.line
        }
        return advance(step, state.copy(found = state.found + task), line)
    }

    private fun fold(step: ArtFold, state: StepState, value: String): StepState {
        val lines = foldStages(step).getOrNull(state.part)?.lines ?: return state
        val k = value.removePrefix("l:").toIntOrNull() ?: return state
        val line = lines.getOrNull(k) ?: return state
        if (!line.ok) return slip(step, state)
        return advance(step, state)
    }

    private fun collage(step: ArtCollage, state: StepState, value: String): StepState {
        val ids = pieces(step).map { it.id }
        if (value.startsWith("p:")) {
            val id = value.substring(2)
            return if (id in ids && id !in state.found) state.copy(pick = id) else state
        }
        if (!value.startsWith("s:")) return state
        val slot = value.substring(2)
        if (slot in state.found || slot !in ids) return state
        val pick = state.pick?.takeIf { it !in state.found } ?: return state.copy(line = Line(PICK_PIECE, Mood.Think))
        if (slot != pick) return slip(step, state, countPart = false).copy(slips = if (pick in state.slips) state.slips else state.slips + pick)
        val say = pieces(step).first { it.id == pick }.say
        val next = state.copy(found = state.found + slot, pick = null, glow = false, part = state.part + 1, line = say?.let { Line(it, Mood.Happy) } ?: state.line)
        return if (next.found.size >= ids.size) StepMachine.finish(step, next) else next
    }

    private fun mirror(step: ArtMirror, state: StepState, value: String): StepState {
        val (r, c) = value.split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return state
        val wh = step.grid[0].length
        if (r !in step.grid.indices || c !in wh until wh * 2) return state
        val targets = mirrorTargets(step)
        if (value in targets) {
            if (value in state.found) return state
            val next = state.copy(found = state.found + value, glow = false, part = state.part + 1)
            return if (next.found.size >= targets.size) StepMachine.finish(step, next) else next
        }
        // An empty cell on the right side: its mirror is empty too.
        return if (mirrorCell(step, r, c) == '.') slip(step, state, countPart = false) else state
    }
}
