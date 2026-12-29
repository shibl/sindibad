package org.sindibad.android

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.sindibad.android.ui.pictureSample
import androidx.compose.ui.unit.IntSize
import java.io.File
import java.security.MessageDigest

/** The app ships pictures packed by tools/pack-pictures.py; these fail when a source changed and it was not run again. */
class PackedPicturesTest {
    private val packed = File("src/main/assets/pictures")
    private val same = File(packed, "same.txt").readLines().associate { it.substringBefore('=') to it.substringAfter('=') }
    private val sources = listOf(File("../../Shared/Art/runtime/png"), File("../art/png"))

    @Test fun `a picture is never read smaller than it is shown`() {
        val picture = IntSize(600, 900)
        assertEquals(4, pictureSample(picture, IntSize(150, 225), 1f, crop = false))
        assertEquals(2, pictureSample(picture, IntSize(150, 225), 2f, crop = false))
        assertEquals(1, pictureSample(picture, IntSize(400, 600), 1f, crop = false))
        assertEquals(2, pictureSample(picture, IntSize(1000, 450), 1f, crop = false), "fitted by its height")
        assertEquals(1, pictureSample(picture, IntSize(1000, 200), 1f, crop = true), "filled by its width")
        assertEquals(1, pictureSample(picture, IntSize.Zero, 1f, crop = false), "size unknown")
    }

    @Test fun `every packed picture was made from the current source`() {
        val shas = Json.decodeFromString<Map<String, String>>(File("src/test/resources/pictures.json").readText())
        for ((id, sha) in shas) {
            val file = sources.flatMap { listOf(File(it, "$id.png"), File(it, "$id.jpg")) }.last { it.isFile } // the app's own picture replaces the shared one
            assertEquals(sha, MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }, id)
            assertTrue(File(packed, "${same[id] ?: id}.webp").isFile, id)
        }
        assertEquals(shas.size - same.size, packed.walk().count { it.extension == "webp" })
        val android = sources[1].walk().filter { it.isFile }.map { it.relativeTo(sources[1]).invariantSeparatorsPath.substringBeforeLast('.') }
        assertTrue(android.all { it in shas }, "A new picture in Android/art was not packed")
    }
}
