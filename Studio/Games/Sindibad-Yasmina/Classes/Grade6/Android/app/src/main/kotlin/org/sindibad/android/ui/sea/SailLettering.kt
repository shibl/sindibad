package org.sindibad.android.ui.sea

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.pow

/**
 * The child's name for the 3D ship's sail: a small glTF model made on the phone, one picture of the name on each face of
 * the cloth, in the coordinates of sea/ship.glb and bent as its sail is. It is placed exactly as the ship is.
 */
internal object SailLettering {
    private const val WIDTH = 2.5
    private const val HEIGHT = 1.04
    private const val PIXELS_X = 512
    private const val PIXELS_Y = 213
    // The middle of the lettering, and the direction of the yard, which it follows.
    private const val X = -.22
    private const val Y = 3.50
    private const val COS = .938
    private const val SIN = .346
    const val COLUMNS = 10
    const val ROWS = 5
    const val FACE = (COLUMNS + 1) * (ROWS + 1)

    /** The depth of the sail at a point of it: the same three corners and wind as in tools/make-voyage.mjs. */
    fun cloth(x: Double, y: Double): Double {
        val area = (-2.55 - 2.6) * (1.75 - 3.25) - (-.85 - 2.6) * (5.15 - 3.25)
        val b = ((x - 2.6) * (1.75 - 3.25) - (-.85 - 2.6) * (y - 3.25)) / area
        val c = ((-2.55 - 2.6) * (y - 3.25) - (x - 2.6) * (5.15 - 3.25)) / area
        return -(.1 + .62 * max(0.0, 27 * b * max(0.0, c) * (1 - b - c)).pow(.75))
    }

    fun glb(name: String, font: Typeface, colour: Int): ByteArray {
        val picture = picture(name, font, colour)
        return PictureModel.glb(corners(), PictureModel.grid(COLUMNS, ROWS, 2), PictureModel.png(picture)).also { picture.recycle() }
    }

    private fun picture(name: String, font: Typeface, colour: Int): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; color = colour; textAlign = Paint.Align.CENTER; textSize = 100f }
        val box = Rect()
        paint.getTextBounds(name, 0, name.length, box)
        paint.textSize = 100f * minOf(PIXELS_X * .95f / box.width().coerceAtLeast(1), PIXELS_Y * .92f / box.height().coerceAtLeast(1), 1.9f)
        paint.getTextBounds(name, 0, name.length, box)
        return Bitmap.createBitmap(PIXELS_X, PIXELS_Y, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawText(name, PIXELS_X / 2f, PIXELS_Y / 2f - box.exactCenterY(), paint)
        }
    }

    /** A grid per face, from its lower left corner: position, then place in the picture. Each reads the right way from its side. */
    internal fun corners(): FloatArray {
        val out = ArrayList<Float>()
        for (side in listOf(-1, 1)) for (j in 0..ROWS) for (i in 0..COLUMNS) {
            val along = (i.toDouble() / COLUMNS - .5) * WIDTH * side
            val up = (j.toDouble() / ROWS - .5) * HEIGHT
            val x = X + along * COS + up * SIN
            val y = Y - along * SIN + up * COS
            out += listOf(x, y, cloth(x, y) + side * .05, i.toDouble() / COLUMNS, 1 - j.toDouble() / ROWS).map(Double::toFloat)
        }
        return out.toFloatArray()
    }
}

/** Pictures as models, made while the game runs: unlit, see-through where the picture is. */
internal object PictureModel {
    fun png(bitmap: Bitmap): ByteArray =
        ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** The triangles of [faces] grids of points, one after the other. */
    fun grid(columns: Int, rows: Int, faces: Int): ShortArray {
        val out = ArrayList<Short>()
        for (f in 0 until faces) for (j in 0 until rows) for (i in 0 until columns) {
            val a = f * (columns + 1) * (rows + 1) + j * (columns + 1) + i
            for (v in intArrayOf(a, a + 1, a + columns + 2, a, a + columns + 2, a + columns + 1)) out += v.toShort()
        }
        return out.toShortArray()
    }

    /** [points] holds five numbers for each point: x, y, z, and its place in the picture. */
    fun glb(points: FloatArray, triangles: ShortArray, png: ByteArray, bothSides: Boolean = false): ByteArray {
        val count = points.size / 5
        fun padded(size: Int) = (size + 3) / 4 * 4
        val indices = points.size * 4
        val image = padded(indices + triangles.size * 2)
        fun edge(axis: Int, pick: (List<Float>) -> Float) = pick(List(count) { points[it * 5 + axis] })
        val low = (0..2).joinToString(",") { edge(it) { all -> all.min() }.toString() }
        val high = (0..2).joinToString(",") { edge(it) { all -> all.max() }.toString() }
        val json = """{"asset":{"version":"2.0"},"scene":0,"scenes":[{"nodes":[0]}],"nodes":[{"name":"picture","mesh":0}],
            "extensionsUsed":["KHR_materials_unlit"],
            "meshes":[{"primitives":[{"attributes":{"POSITION":0,"TEXCOORD_0":1},"indices":2,"material":0}]}],
            "materials":[{"name":"picture","alphaMode":"BLEND","doubleSided":$bothSides,"extensions":{"KHR_materials_unlit":{}},
            "pbrMetallicRoughness":{"baseColorTexture":{"index":0},"metallicFactor":0,"roughnessFactor":1}}],
            "textures":[{"source":0,"sampler":0}],"images":[{"bufferView":2,"mimeType":"image/png"}],
            "samplers":[{"magFilter":9729,"minFilter":9987,"wrapS":33071,"wrapT":33071}],
            "accessors":[{"bufferView":0,"componentType":5126,"count":$count,"type":"VEC3","min":[$low],"max":[$high]},
            {"bufferView":0,"byteOffset":12,"componentType":5126,"count":$count,"type":"VEC2"},
            {"bufferView":1,"componentType":5123,"count":${triangles.size},"type":"SCALAR"}],
            "bufferViews":[{"buffer":0,"byteLength":$indices,"byteStride":20,"target":34962},
            {"buffer":0,"byteOffset":$indices,"byteLength":${triangles.size * 2},"target":34963},
            {"buffer":0,"byteOffset":$image,"byteLength":${png.size}}],
            "buffers":[{"byteLength":${image + png.size}}]}""".replace(Regex("\n *"), "").toByteArray()
        val text = padded(json.size)
        val data = padded(image + png.size)
        return ByteBuffer.allocate(12 + 8 + text + 8 + data).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x46546C67).putInt(2).putInt(capacity())
            putInt(text).putInt(0x4E4F534A).put(json)
            repeat(text - json.size) { put(' '.code.toByte()) }
            putInt(data).putInt(0x004E4942)
            val start = position()
            points.forEach(::putFloat); triangles.forEach(::putShort)
            position(start + image); put(png)
        }.array()
    }
}
