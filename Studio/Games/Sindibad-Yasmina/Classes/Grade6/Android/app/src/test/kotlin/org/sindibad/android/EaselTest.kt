package org.sindibad.android

import kotlinx.serialization.encodeToString
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.data.GameRepository
import org.sindibad.android.domain.*
import org.sindibad.android.domain.art.*

// «مرسمي»: the easel's strokes, their compact saved form, and the drawings kept per profile.
class EaselTest {
    private fun scribble(n: Int, color: Int = 3, mode: EaselMode = EaselMode.Free) =
        EaselStroke(color, 1, false, mode, List(n) { i -> (i % 97) / 96f to (i % 89) / 88f })

    @Test fun `a drawing comes back from its saved text, points within a 4096th of the sheet`() {
        val strokes = listOf(scribble(40), EaselStroke(9, 2, true, EaselMode.Mandala, listOf(.25f to .75f)), scribble(7, 0, EaselMode.Mirror))
        val back = requireNotNull(ArtworkCodec.decode(ArtworkCodec.encode(strokes)))
        assertEquals(strokes.size, back.size)
        strokes.zip(back).forEach { (a, b) ->
            assertEquals(listOf(a.color, a.size, a.mode), listOf(b.color, b.size, b.mode)); assertEquals(a.erase, b.erase)
            a.points.zip(b.points).forEach { (p, q) -> assertEquals(p.first, q.first, 1f / 4095); assertEquals(p.second, q.second, 1f / 4095) }
        }
        assertEquals(emptyList<EaselStroke>(), ArtworkCodec.decode(ArtworkCodec.encode(emptyList())))
    }

    @Test fun `saved text is compact plain ascii, and a full drawing stays about ten kilobytes`() {
        val full = listOf(scribble(Easel.MAX_POINTS))
        val text = ArtworkCodec.encode(full)
        assertTrue(text.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertEquals(2 + 5 + 4 * Easel.MAX_POINTS, text.length)
        assertTrue(text.length < 10_000)
    }

    @Test fun `damaged saves decode to nothing instead of failing`() {
        for (bad in listOf("", "x1AAA", "e1A", "e1zzzzz", "e1ABA" + "AB")) assertNull(ArtworkCodec.decode(bad), bad)
    }

    @Test fun `points too close together are skipped, and a drawing stops growing when full`() {
        var s = listOf(EaselStroke(1, 0, false, EaselMode.Free, listOf(.5f to .5f)))
        s = Easel.extend(s, .501f, .5f)
        assertEquals(1, s.last().points.size)
        s = Easel.extend(s, .51f, .5f)
        assertEquals(2, s.last().points.size)
        val full = listOf(scribble(Easel.MAX_POINTS))
        assertSame(full, Easel.extend(full, 0f, 0f))
    }

    @Test fun `mirror draws two lines and mandala eight, all the same distance from the centre`() {
        val p = listOf(.7f to .4f, .8f to .45f)
        assertEquals(1, EaselStroke(0, 0, false, EaselMode.Free, p).copies().size)
        val mirror = EaselStroke(0, 0, false, EaselMode.Mirror, p).copies()
        listOf(.3f to .4f, .2f to .45f).zip(mirror[1]).forEach { (want, got) -> assertEquals(want.first, got.first, 1e-5f); assertEquals(want.second, got.second) }
        val mandala = EaselStroke(0, 0, false, EaselMode.Mandala, p).copies()
        assertEquals(Symmetry.MANDALA_TURNS, mandala.size)
        val r = Math.hypot(.2, -.1)
        mandala.forEach { line -> assertEquals(r, Math.hypot(line[0].first - .5, line[0].second - .5.toDouble()), 1e-5) }
    }

    @Test fun `a profile keeps its drawings by id, refuses empty ones and the thirteenth, and its save decodes`() {
        val one = Artwork("a", ArtworkCodec.encode(listOf(scribble(10))))
        var p = Profile("one", "مغامر", Hero.Sindbad, gallery = mapOf("old" to List(64) { 2 }))
        p = p.saveArtwork(one)
        assertEquals(listOf(one), p.artworks)
        val redrawn = one.copy(data = ArtworkCodec.encode(listOf(scribble(12))))
        p = p.saveArtwork(redrawn)
        assertEquals(listOf(redrawn), p.artworks)
        assertSame(p, p.saveArtwork(Artwork("empty", ArtworkCodec.encode(emptyList()))))
        assertSame(p, p.saveArtwork(Artwork("bad", "nonsense")))
        repeat(Easel.MAX_WORKS + 3) { p = p.saveArtwork(Artwork("w$it", one.data)) }
        assertEquals(Easel.MAX_WORKS, p.artworks.size)
        val store = GameStore(activeId = "one", profiles = listOf(p))
        val back = GameRepository.decode(GameRepository.json.encodeToString(store))
        assertEquals(p.artworks, back.active!!.artworks)
        assertEquals(listOf(2), back.active!!.gallery.getValue("old").distinct())
        // A save from before the easel kept drawings still opens, with none.
        val old = GameRepository.json.encodeToString(GameStore(activeId = "one", profiles = listOf(p.copy(artworks = emptyList())))).replace(",\"artworks\":[]", "")
        assertFalse("artworks" in old)
        assertEquals(emptyList<Artwork>(), GameRepository.decode(old).active!!.artworks)
    }
}
