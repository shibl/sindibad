import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.log2
import kotlin.math.pow

/** Only the shared 3D models the native sea and islands draw go into the APK, compacted, not the whole catalog. */
abstract class CopySharedModels : DefaultTask() {
    @get:InputDirectory abstract val source: DirectoryProperty
    @get:Input abstract val models: ListProperty<String>
    @get:OutputDirectory abstract val output: DirectoryProperty
    @TaskAction fun copy() {
        val out = output.get().asFile.apply { deleteRecursively() }
        for (id in models.get()) {
            val target = out.resolve("models/$id.glb").apply { parentFile.mkdirs() }
            target.writeBytes(CompactGlb.compact(source.get().file("$id.glb").asFile.readBytes()))
        }
    }
}

private typealias Json = MutableMap<String, Any?>

/**
 * The exported models repeat a vertex for every triangle that touches it and carry texture coordinates without a
 * texture. This keeps each distinct vertex once, behind an index, and drops the unused coordinates. Numbers are also
 * rounded so that they compress: a position moves by at most 1/32768 of its mesh's size, a normal by about 1/4 degree.
 * Triangles, their order and their colours stay the same.
 */
object CompactGlb {
    private const val JSON_CHUNK = 0x4E4F534A
    private const val BIN_CHUNK = 0x004E4942
    private val components = mapOf("SCALAR" to 1, "VEC2" to 2, "VEC3" to 3, "VEC4" to 4)
    private val componentBytes = mapOf(5120 to 1, 5121 to 1, 5122 to 2, 5123 to 2, 5125 to 4, 5126 to 4)

    private fun Any?.int() = (this as Number?)?.toInt()
    @Suppress("UNCHECKED_CAST") private fun Json.list(key: String) = (this[key] ?: emptyList<Any>()) as List<Json>
    private fun buffer(bytes: ByteArray) = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

    fun compact(glb: ByteArray): ByteArray {
        val head = buffer(glb)
        val jsonLength = head.getInt(12)
        @Suppress("UNCHECKED_CAST")
        val gltf = JsonSlurper().parse(glb.copyOfRange(20, 20 + jsonLength)) as Json
        val bin = glb.copyOfRange(28 + jsonLength, glb.size)
        val meshes = gltf.list("meshes")
        val primitives = meshes.flatMap { it.list("primitives") }
        // The catalog has only static triangle meshes. Anything else is copied as it is.
        if (gltf.list("animations").isNotEmpty() || gltf.list("skins").isNotEmpty() ||
            primitives.any { "targets" in it || (it["mode"].int() ?: 4) != 4 || "extensions" in it }) return glb

        val accessors = gltf.list("accessors")
        val views = gltf.list("bufferViews")
        val newAccessors = ArrayList<Json>()
        val newViews = ArrayList<Json>()
        val out = ByteArrayOutputStream()

        fun view(bytes: ByteArray, target: Int?): Int {
            while (out.size() % 4 != 0) out.write(0)
            newViews += linkedMapOf<String, Any?>("buffer" to 0, "byteOffset" to out.size(), "byteLength" to bytes.size)
                .also { if (target != null) it["target"] = target }
            out.write(bytes)
            return newViews.lastIndex
        }
        fun size(accessor: Json) = components.getValue(accessor["type"] as String) * componentBytes.getValue(accessor["componentType"].int()!!)
        /** The accessor's values, one after another. */
        fun values(accessor: Json): ByteArray {
            val from = views[accessor["bufferView"].int()!!]
            val start = (from["byteOffset"].int() ?: 0) + (accessor["byteOffset"].int() ?: 0)
            val size = size(accessor); val stride = from["byteStride"].int() ?: size; val count = accessor["count"].int()!!
            return ByteArray(size * count).also { for (i in 0 until count) System.arraycopy(bin, start + i * stride, it, i * size, size) }
        }

        /** Rounds positions and normals in place, and the accessor's bounds with them. */
        fun round(name: String, accessor: Json, data: ByteArray) {
            if (accessor["componentType"].int() != 5126 || name != "POSITION" && name != "NORMAL") return
            val floats = buffer(data).asFloatBuffer()
            val all = FloatArray(floats.remaining()) { floats[it] }
            val axes = (0..2).map { axis -> all.filterIndexed { i, _ -> i % 3 == axis } }
            // A power of two, so every rounded number is exact in binary.
            val step = if (name == "NORMAL") 1.0 / 128 else
                2.0.pow(ceil(log2(axes.maxOf { it.max() - it.min() }.toDouble().coerceAtLeast(1e-6))) - 14)
            for (i in all.indices) floats.put(i, (Math.rint(all[i] / step) * step).toFloat() + 0f)
            if (name == "POSITION") for ((key, bound) in listOf("min" to { a: List<Float> -> a.min() }, "max" to { a -> a.max() }))
                accessor[key] = axes.map { Math.rint(bound(it) / step) * step }
        }

        for (primitive in primitives) {
            val material = primitive["material"].int()?.let { gltf.list("materials")[it] }
            val textured = material != null && "Texture" in JsonOutput.toJson(material)
            @Suppress("UNCHECKED_CAST")
            val attributes = (primitive["attributes"] as Map<String, Any?>).filterKeys { textured || !it.startsWith("TEXCOORD") }
            val columns = attributes.map { (name, id) ->
                val accessor = accessors[id.int()!!]
                Triple(name, accessor, values(accessor).also { round(name, accessor, it) })
            }
            val count = columns.first().second["count"].int()!!
            val order = primitive["indices"].int()?.let { id ->
                val accessor = accessors[id]; val raw = buffer(values(accessor))
                IntArray(accessor["count"].int()!!) { i ->
                    when (size(accessor)) { 1 -> raw.get(i).toInt() and 0xFF; 2 -> raw.getShort(i * 2).toInt() and 0xFFFF; else -> raw.getInt(i * 4) }
                }
            } ?: IntArray(count) { it }

            val slots = HashMap<ByteBuffer, Int>()
            val kept = ArrayList<Int>()
            val indices = IntArray(order.size) { i ->
                val vertex = order[i]
                val key = ByteBuffer.allocate(columns.sumOf { size(it.second) })
                for ((_, accessor, data) in columns) key.put(data, vertex * size(accessor), size(accessor))
                key.flip()
                slots.getOrPut(key) { kept += vertex; kept.lastIndex }
            }
            primitive["attributes"] = columns.associate { (name, accessor, data) ->
                val size = size(accessor)
                val bytes = ByteArray(kept.size * size).also { for ((slot, vertex) in kept.withIndex()) System.arraycopy(data, vertex * size, it, slot * size, size) }
                newAccessors += LinkedHashMap(accessor).also {
                    it.remove("byteOffset"); it["bufferView"] = view(bytes, 34962); it["count"] = kept.size
                }
                name to newAccessors.lastIndex
            }
            val short = kept.size < 65535
            val bytes = buffer(ByteArray(indices.size * if (short) 2 else 4))
            for (index in indices) if (short) bytes.putShort(index.toShort()) else bytes.putInt(index)
            newAccessors += linkedMapOf("bufferView" to view(bytes.array(), 34963), "componentType" to if (short) 5123 else 5125,
                "count" to indices.size, "type" to "SCALAR")
            primitive["indices"] = newAccessors.lastIndex
        }
        for (image in gltf.list("images")) image["bufferView"].int()?.let { id ->
            val from = views[id]; val start = from["byteOffset"].int() ?: 0
            image["bufferView"] = view(bin.copyOfRange(start, start + from["byteLength"].int()!!), null)
        }
        while (out.size() % 4 != 0) out.write(0)
        gltf["accessors"] = newAccessors
        gltf["bufferViews"] = newViews
        gltf["buffers"] = listOf(mapOf("byteLength" to out.size()))
        var json = JsonOutput.toJson(gltf).toByteArray()
        json += ByteArray((4 - json.size % 4) % 4) { ' '.code.toByte() }
        return buffer(ByteArray(28 + json.size + out.size()))
            .putInt(0x46546C67).putInt(2).putInt(28 + json.size + out.size())
            .putInt(json.size).putInt(JSON_CHUNK).put(json)
            .putInt(out.size()).putInt(BIN_CHUNK).put(out.toByteArray()).array()
    }
}
