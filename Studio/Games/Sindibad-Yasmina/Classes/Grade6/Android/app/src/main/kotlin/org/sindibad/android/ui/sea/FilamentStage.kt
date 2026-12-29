package org.sindibad.android.ui.sea

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Box
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.MaterialProvider
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import org.sindibad.android.domain.isle.Quality

/**
 * What the native 3D views share (the sea in [SeaRenderer], the islands in ui/isle/): one
 * Filament engine with its renderer, scene, view, camera, sun and sky light; the shared GLB
 * models (packaged as assets/models/, see app/build.gradle.kts) loaded with gltfio's
 * ubershader materials; flat vertex-coloured meshes for ground and paths, and [surface]s with a
 * compiled material of our own (art/materials/, the sea and its sky); and a frame loop that runs
 * only while the screen is resumed, at an even display-vsync cadence, drawing only when something
 * changed. A phone that cannot keep up is noticed ([struggling]) and gets a lighter picture.
 *
 * Owns every Filament object it makes. The owner calls [resume]/[pause] with the lifecycle
 * and [destroy] exactly once when the screen goes; after that nothing of it is left.
 */
internal abstract class FilamentStage(
    protected val context: Context,
    private val textureView: TextureView,
    protected val quality: Quality,
    /** The sky: the clear colour and the fog's colour (0xRRGGBB). */
    sky: Int,
    light: Light = Light(),
    /** Called on the main thread if drawing fails; the flat screen takes over. */
    private val onError: (Throwable) -> Unit,
) : UiHelper.RendererCallback, Choreographer.FrameCallback {

    /** The sun (its colour, strength and direction) and the light of the sky, as spherical harmonics in 1 or 2 bands. */
    class Light(
        val sun: FloatArray = floatArrayOf(1.0f, 0.95f, 0.88f), val strength: Float = 95_000f,
        val direction: FloatArray = floatArrayOf(0.55f, -0.75f, -0.4f),
        val bands: Int = 1, val sky: FloatArray = floatArrayOf(0.85f, 0.95f, 1.05f),
    )

    protected val engine: Engine
    private val renderer: Renderer
    protected val scene: Scene
    protected val view: View
    protected val camera: Camera
    private val cameraEntity: Int
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private var swapChain: SwapChain? = null

    private val materials: UbershaderProvider
    private val loader: AssetLoader
    private val resources: ResourceLoader
    private val assets = mutableListOf<FilamentAsset>()
    private val meshes = mutableListOf<Mesh>()
    private val sun: Int
    private val indirect: IndirectLight
    private val grading: ColorGrading

    private val surfaces = mutableListOf<Surface3>()
    private val own = mutableListOf<Material>()

    /** A mesh drawn with a material of our own. */
    protected class Surface3(val entity: Int, internal val vb: VertexBuffer, internal val ib: IndexBuffer, val material: MaterialInstance)

    private class Mesh(val entity: Int, val vb: VertexBuffer, val ib: IndexBuffer, val material: MaterialInstance)

    /** The view's size in pixels (what Compose overlays use); the picture may be drawn smaller. */
    protected var viewWidth = 0; private set
    protected var viewHeight = 0; private set
    private var laidOut = false
    private var running = false
    private var destroyed = false
    /** False once [destroy] ran: nothing may touch a Filament object after that. */
    protected val alive get() = !destroyed
    private var lastNanos = 0L
    private var frameNumber = 0
    private var frameDivider = 1
    /** Something changed: draw the next frame. */
    protected var dirty = true

    init {
        Filament.init()
        Gltfio.init()
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()
        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)
        view.scene = scene
        view.camera = camera
        val back = linear(sky)
        renderer.clearOptions = Renderer.ClearOptions().apply { clear = true; clearColor = doubleArrayOf(back[0].toDouble(), back[1].toDouble(), back[2].toDouble(), 1.0) }
        // The game's flat cartoon colours: no filmic tone curve, like the web.
        grading = ColorGrading.Builder().toneMapper(ToneMapper.Linear()).build(engine)
        view.colorGrading = grading
        view.antiAliasing = if (quality.antialias) View.AntiAliasing.FXAA else View.AntiAliasing.NONE
        if (!quality.lowRam) {
            view.dynamicResolutionOptions = View.DynamicResolutionOptions().apply {
                enabled = true
                minScale = .5f
                maxScale = 1f
                homogeneousScaling = true
                quality = View.QualityLevel.LOW
            }
            renderer.frameRateOptions = Renderer.FrameRateOptions().apply {
                interval = 1
                headRoomRatio = .12f
                scaleRate = .10f
                history = 12
            }
        }
        view.setShadowingEnabled(false)

        sun = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.SUN)
            .color(light.sun[0], light.sun[1], light.sun[2])
            .intensity(light.strength)
            .direction(light.direction[0], light.direction[1], light.direction[2])
            .castShadows(false)
            .build(engine, sun)
        scene.addEntity(sun)
        indirect = IndirectLight.Builder()
            .irradiance(light.bands, light.sky)
            .intensity(32_000f)
            .build(engine)
        scene.indirectLight = indirect

        materials = UbershaderProvider(engine)
        loader = AssetLoader(engine, materials, EntityManager.get())
        resources = ResourceLoader(engine)
    }

    /** Subclasses call this at the end of their own setup: the surface starts arriving after it. */
    protected fun attach() {
        uiHelper.isOpaque = true
        uiHelper.renderCallback = this
        uiHelper.attachTo(textureView)
    }

    // ---------- Models ----------

    private fun bytes(id: String) = buffer(context.assets.open("models/$id.glb").use { it.readBytes() })
    private fun buffer(bytes: ByteArray): ByteBuffer =
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }

    /** One shared model ("lab/forest"), added to the scene. */
    protected fun load(id: String): FilamentAsset {
        val asset = requireNotNull(loader.createAsset(bytes(id))) { "Invalid model: $id" }
        return add(asset)
    }

    /** A model made while the game runs, as the bytes of a .glb. */
    protected fun load(glb: ByteArray): FilamentAsset = add(requireNotNull(loader.createAsset(buffer(glb))) { "Invalid model" })

    /** [n] copies of one model sharing its geometry (the farm's trees): their roots. */
    protected fun loadMany(id: String, n: Int): List<Int> {
        val instances = arrayOfNulls<FilamentInstance>(n)
        val asset = requireNotNull(loader.createInstancedAsset(bytes(id), instances)) { "Invalid model: $id" }
        add(asset)
        return instances.map { requireNotNull(it) { "No instance of $id" }.root }
    }

    private fun add(asset: FilamentAsset): FilamentAsset {
        try {
            resources.loadResources(asset)
            asset.releaseSourceData()
            scene.addEntities(asset.entities)
        } catch (t: Throwable) { loader.destroyAsset(asset); throw t }
        assets += asset
        return asset
    }

    /** Hide or show a model. */
    protected fun show(asset: FilamentAsset, on: Boolean) {
        if (on) scene.addEntities(asset.entities) else scene.removeEntities(asset.entities)
    }

    /** Place an entity: scale, yaw about y (three.js rotation.y), then roll about its length (z). */
    protected fun place(root: Int, x: Double, y: Double, z: Double, scale: Double = 1.0, yaw: Double = 0.0, roll: Double = 0.0) {
        val tm = engine.transformManager
        val s = scale.toFloat()
        val cy = cos(yaw).toFloat(); val sy = sin(yaw).toFloat()
        val cr = cos(roll).toFloat(); val sr = sin(roll).toFloat()
        // column-major
        val m = floatArrayOf(
            s * cy * cr, s * sr, -s * sy * cr, 0f,
            -s * cy * sr, s * cr, s * sy * sr, 0f,
            s * sy, 0f, s * cy, 0f,
            x.toFloat(), y.toFloat(), z.toFloat(), 1f,
        )
        tm.setTransform(tm.getInstance(root), m)
    }

    /**
     * The same with every turn a ship makes ([SeaCast.Pose]). For a part of a drawing that stands there: its joint is at
     * [x], [y] in the drawing, whose units are [unit] of the pose's, and it turns by [turn]; [mirror] turns the drawing round.
     */
    protected fun place(root: Int, pose: SeaCast.Pose, x: Double = 0.0, y: Double = 0.0, turn: Double = 0.0, unit: Double = 1.0, mirror: Boolean = false) {
        val tm = engine.transformManager
        val cy = cos(pose.yaw); val sy = sin(pose.yaw)
        val cp = cos(pose.pitch); val sp = sin(pose.pitch)
        val cr = cos(pose.roll); val sr = sin(pose.roll)
        val s = pose.scale * unit
        val side = if (mirror) -s else s
        val right = doubleArrayOf(cy * cp * side, sp * side, -sy * cp * side)
        val up = doubleArrayOf((-cy * sp * cr + sy * sr) * s, cp * cr * s, (sy * sp * cr + cy * sr) * s)
        val out = doubleArrayOf((cy * sp * sr + sy * cr) * s, -cp * sr * s, (-sy * sp * sr + cy * cr) * s)
        val at = doubleArrayOf(pose.at.x, pose.at.y, pose.at.z)
        val c = cos(turn); val n = sin(turn)
        val m = FloatArray(16)
        for (i in 0..2) {
            m[i] = (right[i] * c + up[i] * n).toFloat()
            m[4 + i] = (up[i] * c - right[i] * n).toFloat()
            m[8 + i] = out[i].toFloat()
            m[12 + i] = (at[i] + right[i] * x + up[i] * y).toFloat()
        }
        m[15] = 1f
        tm.setTransform(tm.getInstance(root), m)
    }

    /** Which see-through things are drawn later, over the others: 0 to 7. */
    protected fun layer(asset: FilamentAsset, layer: Int) {
        val rm = engine.renderableManager
        for (e in asset.renderableEntities) rm.setPriority(rm.getInstance(e), layer)
    }

    // ---------- Surfaces with a material of our own ----------

    /** Triangles drawn with assets/materials/[name].filamat (art/materials/, tools/compile-materials.sh). */
    protected fun surface(name: String, xyz: FloatArray, indices: IntArray, radius: Float, fog: Boolean): Surface3 {
        val code = buffer(context.assets.open("materials/$name.filamat").use { it.readBytes() })
        val material = Material.Builder().payload(code, code.remaining()).build(engine).also { own += it }
        val pos = ByteBuffer.allocateDirect(xyz.size * 4).order(ByteOrder.nativeOrder()).also { it.asFloatBuffer().put(xyz) }
        val idx = ByteBuffer.allocateDirect(indices.size * 4).order(ByteOrder.nativeOrder()).also { it.asIntBuffer().put(indices) }
        val vb = VertexBuffer.Builder().bufferCount(1).vertexCount(xyz.size / 3)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12).build(engine)
        vb.setBufferAt(engine, 0, pos)
        val ib = IndexBuffer.Builder().indexCount(indices.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, idx)
        val instance = material.createInstance()
        val e = EntityManager.get().create()
        // Drawn after the models, so that what they hide costs nothing.
        RenderableManager.Builder(1).boundingBox(Box(0f, 0f, 0f, radius, radius, radius))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib).material(0, instance)
            .culling(false).castShadows(false).receiveShadows(false).fog(fog).priority(if (fog) 5 else 6).build(engine, e)
        engine.transformManager.let { if (!it.hasComponent(e)) it.create(e) }
        scene.addEntity(e)
        return Surface3(e, vb, ib, instance).also { surfaces += it }
    }

    /** A flat disc whose rings grow with the distance from its middle, so that it is fine near by and reaches the horizon. */
    protected fun disc(inner: Double, outer: Double, rings: Int, segments: Int): Pair<FloatArray, IntArray> {
        val xyz = FloatArray((1 + rings * segments) * 3)
        val idx = ArrayList<Int>()
        for (j in 0 until rings) for (i in 0 until segments) {
            val r = inner * (outer / inner).pow(j.toDouble() / (rings - 1)); val a = 2 * Math.PI * i / segments
            val v = 1 + j * segments + i; val w = 1 + j * segments + (i + 1) % segments
            xyz[v * 3] = (r * cos(a)).toFloat(); xyz[v * 3 + 2] = (r * sin(a)).toFloat()
            if (j == 0) idx += listOf(0, w, v) else idx += listOf(v - segments, w - segments, v, w - segments, w, v)
        }
        return xyz to idx.toIntArray()
    }

    /** The inside of a ball, for a sky. */
    protected fun ball(radius: Double, rings: Int, segments: Int): Pair<FloatArray, IntArray> {
        val xyz = ArrayList<Float>(); val idx = ArrayList<Int>()
        for (j in 0..rings) for (i in 0..segments) {
            val u = Math.PI * j / rings; val v = 2 * Math.PI * i / segments
            xyz += listOf(radius * sin(u) * cos(v), radius * cos(u), radius * sin(u) * sin(v)).map(Double::toFloat)
            val a = j * (segments + 1) + i
            if (j < rings && i < segments) idx += listOf(a, a + 1, a + segments + 1, a + 1, a + segments + 2, a + segments + 1)
        }
        return xyz.toFloatArray() to idx.toIntArray()
    }

    protected fun show(surface: Surface3, on: Boolean) { if (on) scene.addEntity(surface.entity) else scene.remove(surface.entity) }

    // ---------- Flat vertex-coloured meshes ----------

    /**
     * A mesh of triangles with a colour per vertex, unlit (the glTF loader's own unlit
     * material). [xyz] holds 3 floats per vertex, [rgb] one 0xRRGGBB (sRGB) per vertex.
     */
    protected fun mesh(xyz: FloatArray, rgb: IntArray, indices: IntArray, lift: Boolean = false): Int {
        val verts = rgb.size
        require(xyz.size == verts * 3 && indices.isNotEmpty())
        val pos = ByteBuffer.allocateDirect(verts * 12).order(ByteOrder.nativeOrder())
        for (v in xyz) pos.putFloat(v)
        val col = ByteBuffer.allocateDirect(verts * 4).order(ByteOrder.nativeOrder())
        for (c in rgb) { val l = linear(c); for (k in 0..2) col.put((l[k].coerceIn(0f, 1f) * 255).roundToInt().toByte()); col.put(255.toByte()) }
        val idx = ByteBuffer.allocateDirect(indices.size * 4).order(ByteOrder.nativeOrder())
        for (i in indices) idx.putInt(i)
        pos.flip(); col.flip(); idx.flip()
        val vb = VertexBuffer.Builder().bufferCount(2).vertexCount(verts)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.UBYTE4, 0, 4)
            .normalized(VertexBuffer.VertexAttribute.COLOR)
            .build(engine)
        vb.setBufferAt(engine, 0, pos)
        vb.setBufferAt(engine, 1, col)
        val ib = IndexBuffer.Builder().indexCount(indices.size).bufferType(IndexBuffer.Builder.IndexType.UINT).build(engine)
        ib.setBuffer(engine, idx)
        val key = MaterialProvider.MaterialKey().apply { unlit = true; hasVertexColors = true; doubleSided = true }
        val mat = requireNotNull(materials.createMaterialInstance(key, IntArray(8), "flat", "")) { "No flat material" }
        mat.setParameter("baseColorFactor", 1f, 1f, 1f, 1f)
        // Paths lie on the ground: drawn a little towards the camera so they never flicker.
        if (lift) mat.setPolygonOffset(-2f, -4f)
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (i in 0 until verts) {
            minX = minOf(minX, xyz[i * 3]); maxX = maxOf(maxX, xyz[i * 3])
            minY = minOf(minY, xyz[i * 3 + 1]); maxY = maxOf(maxY, xyz[i * 3 + 1])
            minZ = minOf(minZ, xyz[i * 3 + 2]); maxZ = maxOf(maxZ, xyz[i * 3 + 2])
        }
        val e = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(Box((minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2, (maxX - minX) / 2 + 0.01f, (maxY - minY) / 2 + 0.01f, (maxZ - minZ) / 2 + 0.01f))
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, vb, ib)
            .material(0, mat)
            .castShadows(false).receiveShadows(false)
            .build(engine, e)
        scene.addEntity(e)
        meshes += Mesh(e, vb, ib, mat)
        return e
    }

    /** Remove one mesh made by [mesh] (the sea's water when the screen size changes). */
    protected fun destroyMesh(entity: Int) {
        val m = meshes.firstOrNull { it.entity == entity } ?: return
        meshes -= m
        free(m)
    }

    private fun free(m: Mesh) {
        scene.remove(m.entity)
        engine.destroyEntity(m.entity)
        EntityManager.get().destroy(m.entity)
        engine.destroyVertexBuffer(m.vb)
        engine.destroyIndexBuffer(m.ib)
        engine.destroyMaterialInstance(m.material)
    }

    // ---------- Light, fog, camera ----------

    /** The web's linear fog [near, far] in the sky's colour, as Filament's distance fog. */
    protected fun fog(sky: Int, near: Double, far: Double) {
        val c = linear(sky)
        view.fogOptions = View.FogOptions().apply {
            enabled = true
            distance = near.toFloat()
            // 95 % fogged at `far`, about where the web's linear fog is complete.
            density = (ln(20.0) / (far - near).coerceAtLeast(1.0)).toFloat()
            heightFalloff = 0.001f
            maximumOpacity = 1f
            color = floatArrayOf(c[0], c[1], c[2])
            fogColorFromIbl = false
        }
    }

    protected fun lookAt(eyeX: Double, eyeY: Double, eyeZ: Double, x: Double, y: Double, z: Double, fov: Double) {
        if (destroyed || viewWidth <= 0 || viewHeight <= 0) return
        camera.setProjection(fov, viewWidth.toDouble() / viewHeight, 0.5, 900.0, Camera.Fov.VERTICAL)
        camera.lookAt(eyeX, eyeY, eyeZ, x, y, z, 0.0, 1.0, 0.0)
        dirty = true
    }

    // ---------- What a subclass draws ----------

    /** The view is [width] × [height] pixels (new or changed). */
    protected abstract fun layout(width: Int, height: Int)

    /** One step of [dt] seconds before drawing; set [dirty] when the picture changed. */
    protected abstract fun step(dt: Double)

    /** Free what the subclass made outside [load]/[mesh] (none by default). */
    protected open fun release() = Unit

    // ---------- The frame loop: only while resumed ----------

    fun resume() {
        if (running || destroyed) return
        running = true
        lastNanos = 0L
        frameNumber = 0
        val refresh = textureView.display?.refreshRate ?: 60f
        frameDivider = if (quality.lowRam) (refresh / 30f).roundToInt().coerceAtLeast(1) else 1
        dirty = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun pause() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    protected open fun presented() = Unit

    // Of the last frames in a row, how many came late.
    private var frames = 0
    private var late = 0
    private var light = false

    /** This phone draws too slowly: called once. The picture loses what is missed least. */
    protected open fun struggling() { view.antiAliasing = View.AntiAliasing.NONE }

    private fun watch(dt: Double) {
        if (light || dt <= 0.0) return
        frames++
        if (dt > (if (quality.lowRam) .045 else .027)) late++
        if (frames < 75) return
        if (late > 30) { light = true; struggling() }
        frames = 0; late = 0
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        if (frameNumber++ % frameDivider != 0) return
        val dt = if (lastNanos == 0L) 0.0 else ((frameTimeNanos - lastNanos) / 1e9).coerceAtMost(0.1)
        lastNanos = frameTimeNanos
        try {
            if (!laidOut) return
            watch(dt)
            step(dt)
            val sc = swapChain ?: return
            if (!dirty || !uiHelper.isReadyToRender) return
            if (renderer.beginFrame(sc, frameTimeNanos)) {
                renderer.render(view)
                renderer.endFrame()
                dirty = false
                presented()
            }
        } catch (t: Throwable) { fail(t) }
    }

    protected fun fail(t: Throwable) {
        pause()
        onError(t)
    }

    override fun onNativeWindowChanged(surface: Surface) {
        swapChain?.let(engine::destroySwapChain)
        swapChain = engine.createSwapChain(surface)
        dirty = true
    }

    override fun onDetachedFromSurface() {
        swapChain?.let { engine.destroySwapChain(it); engine.flushAndWait() }
        swapChain = null
    }

    override fun onResized(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || destroyed) return
        val vw = textureView.width.takeIf { it > 0 } ?: width
        val vh = textureView.height.takeIf { it > 0 } ?: height
        // Budget phones draw a smaller picture that the view scales up.
        if (quality.scale < 1.0) {
            val dw = (vw * quality.scale).roundToInt(); val dh = (vh * quality.scale).roundToInt()
            if (uiHelper.desiredWidth != dw || uiHelper.desiredHeight != dh) { uiHelper.setDesiredSize(dw, dh); return }
        }
        try {
            viewWidth = vw; viewHeight = vh
            view.viewport = Viewport(0, 0, width, height)
            layout(vw, vh)
            laidOut = true
            dirty = true
        } catch (t: Throwable) { fail(t) }
    }

    /** Free everything: models, meshes, materials, lights, the swap chain and the engine. Once. */
    fun destroy() {
        if (destroyed) return
        destroyed = true
        pause()
        uiHelper.detach()
        release()
        for (m in meshes) free(m)
        meshes.clear()
        for (s in surfaces) {
            scene.remove(s.entity)
            engine.destroyEntity(s.entity)
            EntityManager.get().destroy(s.entity)
            engine.destroyVertexBuffer(s.vb)
            engine.destroyIndexBuffer(s.ib)
            engine.destroyMaterialInstance(s.material)
        }
        surfaces.clear()
        own.forEach(engine::destroyMaterial)
        own.clear()
        for (a in assets) { scene.removeEntities(a.entities); loader.destroyAsset(a) }
        assets.clear()
        resources.destroy()
        loader.destroy()
        materials.destroyMaterials()
        materials.destroy()
        scene.remove(sun)
        engine.destroyEntity(sun)
        EntityManager.get().destroy(sun)
        engine.destroyIndirectLight(indirect)
        engine.destroyColorGrading(grading)
        swapChain?.let(engine::destroySwapChain)
        swapChain = null
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(cameraEntity)
        EntityManager.get().destroy(cameraEntity)
        engine.destroy()
    }

    companion object {
        fun linear(rgb: Int) = floatArrayOf(channel(rgb shr 16 and 0xFF), channel(rgb shr 8 and 0xFF), channel(rgb and 0xFF))
        private fun channel(v: Int): Float = (v / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }.toFloat()
        fun hex(s: String) = s.removePrefix("#").toInt(16)
        /** Mix two 0xRRGGBB colours (in sRGB, as the web's canvas gradients). */
        fun mix(a: Int, b: Int, k: Double): Int {
            val t = k.coerceIn(0.0, 1.0)
            fun ch(s: Int) = (((a shr s) and 0xFF) + (((b shr s) and 0xFF) - ((a shr s) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
            return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
        fun smooth(e0: Double, e1: Double, x: Double) = ((x - e0) / (e1 - e0)).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
    }
}
