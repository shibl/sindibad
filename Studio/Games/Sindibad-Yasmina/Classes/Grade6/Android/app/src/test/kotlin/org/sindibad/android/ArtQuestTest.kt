package org.sindibad.android

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.content.QuestBooks
import org.sindibad.android.content.Topics
import org.sindibad.android.domain.*
import org.sindibad.android.domain.art.*
import org.sindibad.android.domain.quest.*
import kotlin.math.hypot

class ArtQuestTest {
    private val art = QuestBooks.get("art")
    private val lib = ArtLibrary.get
    private val player = Profile("p", "مغامر", Hero.Sindbad)

    private fun play(run0: QuestRun, slip: (Int, Step, StepState) -> String? = { _, _, _ -> null }): QuestRun {
        var run = run0
        var guard = 0
        while (!run.finished) {
            check(guard++ < 5000) { "stuck at step ${run.index}" }
            val step = run.step(art)
            if (run.state.done) { run = run.next(art); continue }
            val wrong = slip(run.index, step, run.state)
            run = if (wrong != null) run.tap(art, wrong)
                else run.tap(art, requireNotNull(StepMachine.expected(step, run.state)) { "${step::class.simpleName} at ${run.index}" })
        }
        return run
    }
    private fun start(id: String, quest: Quest, seed: Int = 7) = QuestRun.start(id, player.id, "art", quest, seed)
    private inline fun <reified T : Step> first(): Pair<Quest, T> = art.quests.firstNotNullOf { q -> q.steps.filterIsInstance<T>().firstOrNull()?.let { q to it } }
    /** Plays a step to its end with the right answers. */
    private fun finish(step: Step, s0: StepState): StepState {
        var s = s0; var guard = 0
        while (!s.done) { check(guard++ < 500); s = StepMachine.tap(step, s, StepMachine.expected(step, s)!!) }
        return s
    }

    // ---------- The book ----------

    @Test fun `the twenty-five art quests and fifteen places decode, and each can be finished with three stars`() {
        assertEquals(25, art.quests.size)
        assertEquals(15, art.stations.size)
        assertEquals(listOf(1, 2, 3, 4, 5), art.units.map { it.n })
        assertEquals("ريشة", art.helper.name)
        assertEquals(151, art.quests.sumOf { it.steps.size })
        for (quest in art.quests) {
            val station = art.stations.single { it.id == quest.station }
            assertNotNull(art.units.singleOrNull { it.n == station.unit }, station.id)
            assertEquals("art-${quest.id}", quest.topic)
            assertTrue(Topics.inRegion("art").any { it.id == quest.topic }, "the old lesson stays as the review: ${quest.topic}")
            assertTrue(quest.steps.first().teaches, "teach first: ${quest.id}")
            for (seed in listOf(1, 7, 4242)) {
                val run = play(start("r-${quest.id}-$seed", quest, seed))
                assertTrue(run.total >= 1, quest.id)
                assertEquals(run.total, run.ok, 1e-9, "${quest.id} seed $seed")
                assertEquals(3, run.stars, quest.id)
            }
        }
        // Every place has a quest.
        assertEquals(art.stations.map { it.id }.toSet(), art.quests.map { it.station }.toSet())
    }

    @Test fun `every art game kind is in the book and every graded step has a hint after a teaching step`() {
        val text = javaClass.getResourceAsStream("/islands/art-quests.json")!!.bufferedReader().readText()
        val kinds = Json.parseToJsonElement(text).jsonObject["quests"]!!.jsonArray
            .flatMap { q -> q.jsonObject["steps"]!!.jsonArray.map { it.jsonObject["kind"]!!.jsonPrimitive.content } }.toSet()
        val games = setOf("art-mix", "art-paint", "art-vanish", "art-fold", "art-collage", "art-pattern", "art-mirror", "art-gallery", "art-press", "art-craft")
        assertTrue(kinds.containsAll(games), "missing: ${games - kinds}")
        val shared = setOf("explore", "choice", "tf", "sort", "match", "order", "label", "twoway")
        assertEquals(games + shared, kinds)
        assertFalse(Regex("<[a-z/][^>]*>").containsMatchIn(text), "no HTML")
        for (quest in art.quests) for ((i, step) in quest.steps.withIndex()) {
            if (step.teaches) continue
            assertTrue(quest.steps.take(i).any { it.teaches }, "${quest.id} step $i")
            assertFalse(step.hint.isNullOrBlank(), "${quest.id} step $i hint")
        }
    }

    @Test fun `every picture, region, piece, tile, painting and fold a step names exists`() {
        for (quest in art.quests) for (step in quest.steps) when (step) {
            is ArtPaint -> {
                val view = requireNotNull(lib.views[step.view]) { step.view }
                assertTrue(view.regions.containsAll(step.regions.keys), "${quest.id} ${step.view}: ${step.regions.keys - view.regions.toSet()}")
                for ((r, want) in step.regions) assertTrue(step.palette.any { Palette.fits(want, it) }, "${quest.id} $r wants $want")
                for (c in step.palette) assertNotNull(lib.paint(c), c)
            }
            is ArtCollage -> {
                val slots = lib.views.getValue(step.view).slots
                assertEquals(slots.toSet(), ArtGames.pieces(step).map { it.id }.toSet(), step.view)
            }
            is ArtCraft -> { assertNotNull(lib.views[step.view], step.view); for (s in step.seq) assertTrue(step.tools.any { it.id == s.tool }, s.tool) }
            is ArtPattern -> for (t in step.seq + step.extra.orEmpty()) assertNotNull(lib.tiles[t], "${quest.id} tile $t")
            is ArtGallery -> { for (f in step.frames) assertNotNull(lib.arts[f.art], f.art); for (a in step.ask) assertTrue(step.frames.any { it.id == a.frame }, a.frame) }
            is ArtPress -> for (t in step.tasks) { assertTrue(t.want in setOf("in", "on")); assertNotNull(lib.marks[t.tool], t.tool) }
            is ArtFold -> assertNotNull(lib.stages[step.modelName])
            is ArtMix -> for (r in step.rounds) { assertTrue(step.potList.containsAll(r.from)); assertEquals(r.want, Palette.mix(r.from) ?: r.want); assertNotNull(lib.paint(r.want)) }
            is ArtMirror -> { assertTrue(step.grid.all { it.length == step.grid[0].length }); for (ch in step.grid.joinToString("").toSet() - '.') assertNotNull(step.colors[ch.toString()], "$ch") }
            is Explore -> step.view?.let { assertNotNull(lib.views[it], "${quest.id} view $it") }
            is LabelStep -> assertNotNull(lib.views[step.view], step.view)
            is Choice -> step.pic?.let { if (it.startsWith("art:")) assertNotNull(lib.arts[it.removePrefix("art:")], it) else assertNotNull(lib.views[it], it) }
            else -> {}
        }
        assertEquals(25, lib.lessonArt.size)
        for (a in lib.lessonArt) assertNotNull(lib.arts[a], a)
        // Tool icons drawn as little pictures on the web are native pictures here.
        for (quest in art.quests) for (step in quest.steps) {
            val icons = (step as? Order)?.icons.orEmpty() + (step as? ArtCraft)?.tools.orEmpty().map { it.icon }
            for (i in icons) { assertFalse(i.startsWith("<")); if (i.startsWith("svg:")) assertNotNull(lib.icons[i.removePrefix("svg:")], i) }
        }
    }

    @Test fun `art stickers are in the book, and the art Palmyra sticker is kept apart from the English one`() {
        assertEquals(listOf("fatna", "perspective", "art-palmyra", "mask", "origami", "marwan"), art.stickers.map { it.id })
        for (q in art.quests) q.sticker?.let { assertNotNull(art.sticker(it), q.id) }
        val ids = QuestBooks.regions.flatMap { QuestBooks.get(it).stickers.map { s -> s.id } }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun `rewards are idempotent - stars, the gallery's painting and a sticker once per quest`() {
        var store = GameStore(activeId = player.id, profiles = listOf(player))
        val fatna = art.quest("fatna")
        val first = play(start("one", fatna))
        store = store.finishQuest(first, art)
        assertEquals(store, store.finishQuest(first, art))
        assertEquals(listOf("fatna"), store.active!!.islandQuests["art"])
        assertEquals(listOf("fatna"), store.active!!.stickers)
        assertEquals(3, store.active!!.topics.getValue("art-fatna").stars)
        store = store.finishQuest(play(start("two", fatna, 2)), art)
        assertEquals(listOf("fatna"), store.active!!.stickers)
        for ((i, q) in art.quests.withIndex()) store = store.finishQuest(play(start("all-$i", q, i)), art)
        assertEquals(25, store.active!!.islandQuests.getValue("art").size)
        assertEquals(art.stickers.map { it.id }.toSet(), store.active!!.stickers.toSet())
    }

    // ---------- Colour mixing and paint ----------

    @Test fun `two pots make the book's colours, a wrong pot leaves mud and the round counts as missed`() {
        assertEquals("orange", Palette.mix(listOf("yellow", "red")))
        assertEquals("green", Palette.mix(listOf("blue", "yellow")))
        assertEquals("purple", Palette.mix(listOf("red", "blue")))
        assertEquals("pink", Palette.mix(listOf("white", "red")))
        assertNull(Palette.mix(listOf("red", "green")))
        assertTrue(Palette.fits("warm", "orange")); assertFalse(Palette.fits("warm", "blue")); assertTrue(Palette.fits("blue", "blue"))
        val (_, mix) = first<ArtMix>()
        var s = StepState(3)
        val round = mix.rounds[0]
        val wrong = mix.potList.first { it !in round.from }
        s = StepMachine.tap(mix, s, round.from[0])
        assertEquals(listOf(round.from[0]), s.placed)
        s = StepMachine.tap(mix, s, wrong)
        assertEquals(ArtGames.MUD, s.pick); assertTrue(s.note!!.endsWith("= لون آخر 🤔")); assertEquals(Mood.Oops, s.line!!.mood)
        assertEquals(emptyList<String>(), s.placed, "the bowl is emptied")
        for (p in round.from) s = StepMachine.tap(mix, s, p)
        assertEquals(1, s.part); assertEquals(round.want, if (mix.rounds.size > 1) s.pick else s.pick ?: round.want)
        s = finish(mix, s)
        val n = mix.rounds.size.toDouble()
        assertEquals((n - 1) / n, StepMachine.result(mix, s).ok, 1e-9)
    }

    @Test fun `painting needs a colour first, slips count once per region, and a part with no colour says keep`() {
        val (_, paint) = first<ArtPaint>()
        val view = lib.views.getValue(paint.view)
        var s = StepState(1)
        val r = paint.regions.keys.first()
        s = StepMachine.tap(paint, s, "r:$r")
        assertEquals(0, s.misses, "no colour yet is not a slip"); assertEquals(paint.pick ?: ArtGames.PICK, s.line!!.text)
        val bad = paint.palette.first { !Palette.fits(paint.regions.getValue(r), it) }
        s = StepMachine.tap(paint, s, "c:$bad"); s = StepMachine.tap(paint, s, "r:$r"); s = StepMachine.tap(paint, s, "r:$r")
        assertEquals(2, s.misses); assertEquals(listOf(r), s.slips); assertTrue(s.reveal)
        // A part the picture has but the step leaves as it is: a slip, said with the step's «keep» line (a test step).
        val left = paint.regions.keys.last()
        val keep = paint.copy(regions = paint.regions - left, keep = "keep")
        val fresh = StepMachine.tap(keep, StepMachine.tap(keep, StepState(2), "c:${paint.palette[0]}"), "r:$left")
        assertEquals("keep", fresh.line!!.text); assertEquals(1, fresh.misses)
        assertTrue(view.regions.containsAll(paint.regions.keys))
        s = finish(paint, s)
        val n = paint.regions.size.toDouble()
        assertEquals((n - 1) / n, StepMachine.result(paint, s).ok, 1e-9)
        assertEquals(paint.regions.size, s.placed.size)
    }

    // ---------- Symmetry, mirror and the easel ----------

    @Test fun `the mirror game fills the right half, an empty cell is a slip, and scoring is one minus slips over cells`() {
        assertEquals(7, Symmetry.mirrorColumn(0, 8)); assertEquals(4, Symmetry.mirrorColumn(3, 8))
        val half = listOf(".ab", "c..")
        assertEquals('b', Symmetry.cellOf(half, 0, 3)); assertEquals('a', Symmetry.cellOf(half, 0, 4)); assertEquals('.', Symmetry.cellOf(half, 0, 5))
        assertEquals('c', Symmetry.cellOf(half, 1, 5))
        val (_, mirror) = first<ArtMirror>()
        val targets = ArtGames.mirrorTargets(mirror)
        val wh = mirror.grid[0].length
        for (t in targets) {
            val (r, c) = t.split('-').map(String::toInt)
            assertTrue(c >= wh); assertEquals(mirror.grid[r][2 * wh - 1 - c], ArtGames.mirrorCell(mirror, r, c))
        }
        val empty = (0 until mirror.grid.size).flatMap { r -> (wh until 2 * wh).map { c -> r to c } }.first { (r, c) -> ArtGames.mirrorCell(mirror, r, c) == '.' }
        var s = StepMachine.tap(mirror, StepState(1), "${empty.first}-${empty.second}")
        assertEquals(1, s.misses)
        assertEquals(s, StepMachine.tap(mirror, s, "0-0"), "the given half is not a target")
        s = finish(mirror, s)
        assertEquals(1.0 - 1.0 / targets.size, StepMachine.result(mirror, s).ok, 1e-9)
    }

    @Test fun `the easel's mirror and eight-fold mandala copies`() {
        assertEquals(listOf(.2f to .3f), Symmetry.copies(EaselMode.Free, .2f, .3f))
        assertEquals(listOf(.2f to .3f, .8f to .3f), Symmetry.copies(EaselMode.Mirror, .2f, .3f))
        val m = Symmetry.copies(EaselMode.Mandala, .7f, .5f)
        assertEquals(8, m.size)
        assertEquals(.7f, m[0].first, 1e-6f); assertEquals(.5f, m[0].second, 1e-6f)
        for ((x, y) in m) assertEquals(.2, hypot(x - .5, y - .5.toDouble()), 1e-5)
        assertEquals(.5f, m[2].first, 1e-5f); assertEquals(.7f, m[2].second, 1e-5f) // a quarter turn
        assertEquals(.3f, m[4].first, 1e-5f) // a half turn
    }

    // ---------- Fold, pattern, perspective ----------

    @Test fun `fold lines parse, a fold reflects the paper over the line, and only the right line folds`() {
        val v = FoldLine.of("M100 20V180")
        assertEquals(FoldLine(100.0, 20.0, 100.0, 180.0), v)
        assertEquals(140.0 to 50.0, v.reflect(60.0, 50.0))
        assertEquals(FoldLine(20.0, 100.0, 180.0, 100.0), FoldLine.of("M20 100H180"))
        val d = FoldLine.of("M0 0L200 200")
        val (x, y) = d.reflect(200.0, 0.0); assertEquals(0.0, x, 1e-9); assertEquals(200.0, y, 1e-9)
        assertEquals(45.0, d.angleDegrees, 1e-9)
        assertTrue(d.side(200.0, 0.0) * d.side(0.0, 200.0) < 0)
        assertEquals(0.0, d.distance(50.0, 50.0), 1e-9)
        val (_, fold) = first<ArtFold>()
        val stages = ArtGames.foldStages(fold)
        assertNull(stages.last().lines)
        for (st in stages.dropLast(1)) { assertEquals(1, st.lines!!.count { it.ok }); st.lines!!.forEach { FoldLine.of(it.d) } }
        var s = StepState(5)
        val wrong = stages[0].lines!!.indexOfFirst { !it.ok }
        s = StepMachine.tap(fold, s, "l:$wrong"); assertEquals(0, s.part); assertEquals(1, s.missedParts)
        s = StepMachine.tap(fold, s, "l:$wrong"); assertEquals(1, s.missedParts, "one slip per stage")
        s = finish(fold, s)
        val n = ArtGames.parts(fold).toDouble()
        assertEquals(stages.size - 1, ArtGames.parts(fold))
        assertEquals((n - 1) / n, StepMachine.result(fold, s).ok, 1e-9)
    }

    @Test fun `a rhythm hides its last tiles, offers each tile once and scores per hidden tile`() {
        val (_, pattern) = first<ArtPattern>()
        val opts = ArtGames.patternOptions(pattern, StepState(9))
        assertEquals((pattern.seq + pattern.extra.orEmpty()).toSet(), opts.toSet()); assertEquals(opts.size, opts.toSet().size)
        var s = StepState(9)
        val want = pattern.seq[ArtGames.patternStart(pattern)]
        s = StepMachine.tap(pattern, s, opts.first { it != want })
        assertEquals(1, s.missedParts)
        s = finish(pattern, s)
        val h = pattern.hidden.toDouble()
        assertEquals((h - 1) / h, StepMachine.result(pattern, s).ok, 1e-9)
    }

    @Test fun `perspective - the street meets at the vanishing point on the horizon, near is big and far is light`() {
        for (x0 in listOf(58.0, 262.0, 20.0, 300.0)) assertTrue(Perspective.onLineToVanishingPoint(x0, Perspective.FX, Perspective.FY))
        assertTrue(Perspective.onLineToVanishingPoint(58.0, 109.0, 144.0))
        assertTrue(Perspective.hitsVanishingPoint(170.0, 85.0)); assertFalse(Perspective.hitsVanishingPoint(200.0, 78.0))
        assertEquals(78, Perspective.horizonAt(70.0)); assertEquals(40, Perspective.horizonAt(45.0)); assertNull(Perspective.horizonAt(105.0))
        assertTrue(Perspective.isHorizon(78)); assertFalse(Perspective.isHorizon(132))
        // The tree slots shrink towards the vanishing point, and the sizes offered are in the same order.
        val heights = Perspective.SLOTS.map { it.third }
        assertEquals(heights.sortedDescending(), heights)
        assertEquals(Perspective.TREE_SIZES.map { it.second }.sortedDescending(), Perspective.TREE_SIZES.map { it.second })
        assertTrue(Perspective.scaleAt(196.0) > Perspective.scaleAt(120.0))
        val (_, vanish) = first<ArtVanish>()
        assertEquals(listOf("point", "horizon", "tree0", "tree1", "tree2", "far"), ArtGames.vanishParts(vanish))
        var s = StepState(4)
        s = StepMachine.tap(vanish, s, "h:78"); assertEquals(0, s.misses, "a horizon line is not there yet")
        s = StepMachine.tap(vanish, s, "x"); assertEquals(1, s.missedParts)
        s = StepMachine.tap(vanish, s, "f"); assertEquals(ArtGames.POINT_SAY, s.line!!.text)
        s = StepMachine.tap(vanish, s, "h:132"); assertEquals(2, s.missedParts); assertTrue(s.reveal)
        s = StepMachine.tap(vanish, s, "h:78"); assertEquals(ArtGames.HORIZON_SAY, s.line!!.text)
        s = StepMachine.tap(vanish, s, "t:2"); assertEquals(3, s.missedParts)
        s = StepMachine.tap(vanish, s, "t:0"); s = StepMachine.tap(vanish, s, "t:1"); s = StepMachine.tap(vanish, s, "t:2")
        assertEquals("far", ArtGames.vanishTask(vanish, s))
        s = StepMachine.tap(vanish, s, "c:darkblue"); s = StepMachine.tap(vanish, s, "c:lightblue")
        assertTrue(s.done)
        assertEquals((6 - 4) / 6.0, StepMachine.result(vanish, s).ok, 1e-9)
    }

    // ---------- Collage, gallery, press, craft ----------

    @Test fun `collage needs a piece first, a misplaced piece slips once, and its line is said`() {
        val (_, collage) = first<ArtCollage>()
        val pieces = ArtGames.pieces(collage)
        var s = StepMachine.tap(collage, StepState(2), "s:${pieces[0].id}")
        assertEquals(ArtGames.PICK_PIECE, s.line!!.text); assertEquals(0, s.misses)
        s = StepMachine.tap(collage, s, "p:${pieces[0].id}")
        s = StepMachine.tap(collage, s, "s:${pieces[1].id}"); s = StepMachine.tap(collage, s, "s:${pieces[1].id}")
        assertEquals(listOf(pieces[0].id), s.slips)
        s = StepMachine.tap(collage, s, "s:${pieces[0].id}")
        assertNull(s.pick); assertTrue(pieces[0].id in s.found)
        pieces[0].say?.let { assertEquals(it, s.line!!.text) }
        s = finish(collage, s)
        assertEquals((pieces.size - 1.0) / pieces.size, StepMachine.result(collage, s).ok, 1e-9)
        assertEquals(pieces.toSet(), ArtGames.tray(collage, StepState(2)).toSet())
    }

    @Test fun `gallery, press and craft score one per question, task and stage`() {
        val (_, gallery) = first<ArtGallery>()
        var g = StepState(1)
        g = StepMachine.tap(gallery, g, gallery.frames.first { it.id != gallery.ask[0].frame }.id)
        g = finish(gallery, g)
        assertEquals(gallery.ask.map { it.frame }, g.found)
        assertEquals((gallery.ask.size - 1.0) / gallery.ask.size, StepMachine.result(gallery, g).ok, 1e-9)

        val (_, press) = first<ArtPress>()
        var p = StepState(1)
        p = StepMachine.tap(press, p, if (press.tasks[0].want == "in") "on" else "in")
        p = finish(press, p)
        assertEquals(press.tasks.map { it.want }, p.placed)
        assertEquals((press.tasks.size - 1.0) / press.tasks.size, StepMachine.result(press, p).ok, 1e-9)

        val (_, craft) = first<ArtCraft>()
        var c = StepState(1)
        c = StepMachine.tap(craft, c, craft.tools.first { it.id != craft.seq[0].tool }.id)
        assertEquals(craft.hint, c.line!!.text)
        c = finish(craft, c)
        assertEquals(craft.doneText ?: ArtGames.CRAFT_DONE, c.note)
        assertEquals((craft.seq.size - 1.0) / craft.seq.size, StepMachine.result(craft, c).ok, 1e-9)
        // The picture's stage shapes show from their stage and go at their end.
        val shape = Shape(d = "M0 0", from = 1, until = 3)
        assertFalse(shape.shownAt(0)); assertTrue(shape.shownAt(1)); assertTrue(shape.shownAt(2)); assertFalse(shape.shownAt(3))
    }

    @Test fun `a step is the same after process death - shuffles depend on the run's seed only`() {
        val (_, gallery) = first<ArtGallery>()
        assertEquals(ArtGames.galleryOrder(gallery, StepState(11)), ArtGames.galleryOrder(gallery, StepState(11, part = 1)))
        val (_, craft) = first<ArtCraft>()
        assertEquals(craft.tools.toSet(), ArtGames.craftTools(craft, StepState(3)).toSet())
    }
}
