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
import org.sindibad.android.domain.isle.Quality
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.roundToInt

/**
 * What the native 3D views share (the sea in [SeaRenderer], the islands in ui/isle/): one
 * Filament engine with its renderer, scene, view, camera, sun and sky light; the shared GLB
 * models (packaged as assets/models/, see app/build.gradle.kts) loaded with gltfio's
 * ubershader materials, so no compiled material of our own is shipped; flat vertex-coloured
 * meshes for water, ground and paths; and a frame loop that runs only while the screen is
 * resumed, at an even display-vsync cadence, drawing only when something changed.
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
    /** Called on the main thread if drawing fails; the flat screen takes over. */
    private val onError: (Throwable) -> Unit,
) : UiHelper.RendererCallback, Choreographer.FrameCallback {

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
                minScale = .72f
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
            .color(1.0f, 0.95f, 0.88f)
            .intensity(95_000f)
            .direction(0.55f, -0.75f, -0.4f)
            .castShadows(false)
            .build(engine, sun)
        scene.addEntity(sun)
        indirect = IndirectLight.Builder()
            .irradiance(1, floatArrayOf(0.85f, 0.95f, 1.05f))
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

    private fun bytes(id: String): ByteBuffer {
        val bytes = context.assets.open("models/$id.glb").use { it.readBytes() }
        return ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.flip() }
    }

    /** One shared model ("lab/forest"), added to the scene. */
    protected fun load(id: String): FilamentAsset {
        val asset = requireNotNull(loader.createAsset(bytes(id))) { "Invalid model: $id" }
        return add(asset)
    }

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

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        if (frameNumber++ % frameDivider != 0) return
        val dt = if (lastNanos == 0L) 0.0 else ((frameTimeNanos - lastNanos) / 1e9).coerceAtMost(0.1)
        lastNanos = frameTimeNanos
        try {
            if (!laidOut) return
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
