package com.itos.coui.effect

import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.util.DisplayMetrics
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.CanvasHolder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastFirstOrNull
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

data class CouiFloatingMaterial(
    val firstColor: Color,
    val firstBlendMode: BlendMode,
    val secondColor: Color,
    val edgeAlpha: Float,
    val innerGlowAlpha: Float,
    val secondBlendMode: BlendMode = BlendMode.LUMINOSITY,
    val blurRadius: Float = 25f,
    val strokeType: Int = 1,
    val index: Int = 2,
    val extension: Int = 0,
    val lightColor: Color = Color.White,
    /** 染色基准色；透明或未指定颜色关闭染色，非透明按库内固定强度执行保亮度染色。 */
    val themeTint: Color = Color.Transparent,
    val edgeWidthDp: Float = 2.5f,
    val innerGlowScale: Float = 1f,
)

/** 长度均为像素; lightZ=0 保留原厂 renderer 默认高度, smoothCorner 对应底栏的 fullsmooth Outline。 */
data class CouiFloatingShadow(
    val elevation: Float,
    val color: Color,
    val lightY: Float,
    val lightZ: Float,
    val lightRadius: Float,
    val causticColor: Color,
    val layout: Rect,
    val sdf: Float,
    val power: Float = 0.6f,
    val powerMix: Float = 0.6f,
    val speed: Float = 18f,
    val smoothCorner: Boolean = false,
)

/** 构造时取得所需的着色程序，首次编译失败时由宿主处理。 */
@RequiresApi(34)
class CouiFloatingRenderer private constructor(internal val surfaceCount: Int) {
    constructor() : this(3)

    internal val standalone = surfaceCount == 1
    internal val materialPrograms = if (standalone) SharedFloatingResources.standalone else SharedFloatingResources.metaball
    internal val shadowRenderer = CouiShadowRenderer(surfaceCount)
    internal val destinationEffect: RenderEffect = SharedFloatingResources.destinationEffect

    companion object {
        fun standalone(): CouiFloatingRenderer = CouiFloatingRenderer(1)
        /** 搜索框与取消按钮的真实双主体链；不创建第三个布局或内容节点。 */
        fun pair(): CouiFloatingRenderer = CouiFloatingRenderer(2)
    }
}

/** 每次完整写入当前主体的 uniform，并在其他调用写入前生成独立的 RenderEffect 快照。 */
@RequiresApi(34)
internal class FloatingShaderProgram(source: String) {
    private val shader = RuntimeShader(source)

    inline fun createEffect(setUniforms: RuntimeShader.() -> Unit): RenderEffect = synchronized(shader) {
        shader.setUniforms()
        RenderEffect.createRuntimeShaderEffect(shader, "u_originShader")
    }
}

@RequiresApi(34)
private object SharedFloatingResources {
    val standalone by lazy { listOf(FloatingShaderProgram(couiFloatingStandaloneShader())) }
    val metaball by lazy {
        listOf(FloatingShaderProgram(couiFloatingShader(1)), FloatingShaderProgram(couiFloatingShader(2)))
    }
    val destinationEffect: RenderEffect by lazy {
        RenderEffect.createRuntimeShaderEffect(
            RuntimeShader("uniform shader image; half4 main(float2 p) { return image.eval(p); }"), "image",
        )
    }
}

/**
 * 单主体 BaseShader; 不绑定底栏, 不创建融球资源。
 * foregroundComposition 为 true 时材质和光晕仅输出前景; 共用 backdrop, 源须覆盖不透明 SDR 页面。
 * beforeContent 在材质之后、内容之前直接混合到目标；接收内容的缓存裁剪路径，调用方不得修改。
 * 回调坐标仍为节点本地坐标，变换及裁剪由调用方提供。
 * renderer、contentLayer 与返回的 Modifier 绑定一个绘制节点，不跨节点复用。
 */
@RequiresApi(34)
@Composable
fun Modifier.couiFloatingSurface(
    backdrop: CouiBackdrop,
    renderer: CouiFloatingRenderer,
    material: CouiFloatingMaterial,
    shadow: CouiFloatingShadow,
    shape: Shape,
    contentLayer: GraphicsLayer,
    contourGlowEnabled: Boolean,
    foregroundComposition: Boolean = false,
    beforeContent: (DrawScope.(Path) -> Unit)? = null,
    surface: () -> CouiFloatingSurface,
): Modifier = couiFloatingSurface(backdrop, renderer, material, shadow, shape, contentLayer,
    contourGlowEnabled, foregroundComposition, beforeContent, useMenuLightEdge = false, surface = surface)

@RequiresApi(34)
@Composable
internal fun Modifier.couiFloatingSurface(
    backdrop: CouiBackdrop,
    renderer: CouiFloatingRenderer,
    material: CouiFloatingMaterial,
    shadow: CouiFloatingShadow,
    shape: Shape,
    contentLayer: GraphicsLayer,
    contourGlowEnabled: Boolean,
    foregroundComposition: Boolean,
    beforeContent: (DrawScope.(Path) -> Unit)?,
    useMenuLightEdge: Boolean,
    sampleDrawnSurfaces: Boolean = false,
    surface: () -> CouiFloatingSurface,
): Modifier {
    require(renderer.standalone)
    return floatingSurfaces(backdrop, renderer, listOf(material), listOf(shadow), listOf(shape),
        listOf(contentLayer), contourGlowEnabled, foregroundComposition,
        useMenuLightEdge = useMenuLightEdge,
        sampleDrawnSurfaces = sampleDrawnSurfaces,
        beforeContent = beforeContent?.let { draw -> { _, path -> draw(path) } }) { listOf(surface()) }
}

/** 三主体在同一节点按 Z 排序，同 Z 保留宿主子项顺序；资源与返回的 Modifier 不跨节点复用。菜单 index 1，两侧附件 index 2。 */
@RequiresApi(34)
@Composable
fun Modifier.couiFloatingSurfaces(
    backdrop: CouiBackdrop,
    renderer: CouiFloatingRenderer,
    materials: List<CouiFloatingMaterial>,
    shadows: List<CouiFloatingShadow>,
    shapes: List<Shape>,
    contentLayers: List<GraphicsLayer>,
    contourGlowEnabled: Boolean,
    surfaces: () -> List<CouiFloatingSurface>,
): Modifier {
    require(renderer.surfaceCount == 3)
    require(materials.size == 3 && shadows.size == 3 && shapes.size == 3 && contentLayers.size == 3)
    require(materials.map { it.index }.sorted() == listOf(1, 2, 2))
    return floatingSurfaces(backdrop, renderer, materials, shadows, shapes, contentLayers, contourGlowEnabled, surfaces = surfaces)
}

/** 双主体的采样、融球和光效；顺序与 material.index 必须分别为 1、2。 */
@RequiresApi(34)
@Composable
fun Modifier.couiFloatingPair(
    backdrop: CouiBackdrop,
    renderer: CouiFloatingRenderer,
    materials: List<CouiFloatingMaterial>,
    shadows: List<CouiFloatingShadow>,
    shapes: List<Shape>,
    contentLayers: List<GraphicsLayer>,
    contourGlowEnabled: Boolean,
    beforeContent: (DrawScope.(Int, Path) -> Unit)? = null,
    drawOrder: List<Int> = listOf(0, 1),
    foregroundComposition: Boolean = false,
    surfaces: () -> List<CouiFloatingSurface>,
): Modifier {
    require(renderer.surfaceCount == 2)
    require(materials.size == 2 && shadows.size == 2 && shapes.size == 2 && contentLayers.size == 2)
    require(materials.map { it.index } == listOf(1, 2))
    require(drawOrder.sorted() == listOf(0, 1))
    return floatingSurfaces(backdrop, renderer, materials, shadows, shapes, contentLayers, contourGlowEnabled,
        foregroundComposition = foregroundComposition,
        // 成对胶囊在同一绘制节点内，后绘制的材质可读取下层已画出的胶囊和投影。
        sampleDrawnSurfaces = true,
        beforeContent = beforeContent, drawOrder = drawOrder, surfaces = surfaces)
}

@RequiresApi(34)
@Composable
private fun Modifier.floatingSurfaces(
    backdrop: CouiBackdrop,
    renderer: CouiFloatingRenderer,
    materials: List<CouiFloatingMaterial>,
    shadows: List<CouiFloatingShadow>,
    shapes: List<Shape>,
    contentLayers: List<GraphicsLayer>,
    contourGlowEnabled: Boolean,
    foregroundComposition: Boolean = false,
    useMenuLightEdge: Boolean = false,
    sampleDrawnSurfaces: Boolean = false,
    beforeContent: (DrawScope.(Int, Path) -> Unit)? = null,
    drawOrder: List<Int>? = null,
    surfaces: () -> List<CouiFloatingSurface>,
): Modifier {
    val configuration = LocalConfiguration.current
    val recordingDensity = LocalDensity.current
    val density = recordingDensity.density
    val view = LocalView.current
    val lightZCache = remember(configuration, density, view) { FloatArray(1) { Float.NaN } }
    val shadowLayers = List(renderer.surfaceCount) { rememberGraphicsLayer() }
    val materialLayers = List(renderer.surfaceCount) { rememberGraphicsLayer() }
    // 退出组合后父层仍可能引用最后一帧，内层节点随外层录制一起释放。
    val patchCache = remember(materialLayers) { FloatingPatchCache(materialLayers) }
    // 每个主体至多有投影、材质和内容三条指令。包围盒只在构建前缀时使用。
    val commandBounds = remember(renderer) { arrayOfNulls<Rect>(renderer.surfaceCount * 3) }
    // Capsule 轮廓只依赖像素尺寸; 每个槽位仅保留当前轮廓, 不积累动画历史。
    val capsuleOutlines = remember(renderer) {
        arrayOfNulls<Pair<Size, Outline>>(renderer.surfaceCount)
    }
    val materialInputs = remember(materials) {
        materials.map { material ->
            // 顶栏默认半径为零, 仍须保留采样及两层混色。
            val blur = if (material.blurRadius == 0f) {
                RenderEffect.createOffsetEffect(0f, 0f)
            } else {
                RenderEffect.createBlurEffect(material.blurRadius, material.blurRadius, Shader.TileMode.MIRROR)
            }
            val color1 = RenderEffect.createColorFilterEffect(BlendModeColorFilter(material.firstColor.toArgb(), material.firstBlendMode), blur)
            RenderEffect.createColorFilterEffect(BlendModeColorFilter(material.secondColor.toArgb(), material.secondBlendMode), color1)
        }
    }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    return onGloballyPositioned { coordinates = it }.drawWithCache {
        val target = coordinates
        val nodes = surfaces()
        require(nodes.size == renderer.surfaceCount)
        if (target?.isAttached == true && size.width > 0f && size.height > 0f &&
            nodes.all { it.bounds.width > 0f && it.bounds.height > 0f }
        ) {
            val viewport = target.localBoundingBoxOf(target.findRootCoordinates(), false)
            val commands = ArrayList<GraphicsLayer>(commandBounds.size)
            val patches = mutableListOf<FloatingPatch>()
            fun appendCommand(layer: GraphicsLayer, bounds: Rect? = null) {
                commandBounds[commands.size] = bounds
                commands.add(layer)
            }
            fun appendPatch(layer: GraphicsLayer, crop: Rect,
                blendMode: ComposeBlendMode = ComposeBlendMode.Src,
                pointwise: Boolean = true,
                includePrefix: Boolean = true, effect: (Rect) -> RenderEffect) {
                val clipped = crop.intersect(viewport)
                if (clipped.width <= 0f || clipped.height <= 0f) return
                val bounds = Rect(floor(clipped.left), floor(clipped.top), ceil(clipped.right), ceil(clipped.bottom))
                layer.topLeft = IntOffset(bounds.left.toInt(), bounds.top.toInt())
                layer.clip = true
                // 完整 patch 用 Src; 分离后的透明前景只使用 SrcOver。
                if (layer.blendMode != blendMode) {
                    layer.renderEffect = null
                    layer.blendMode = blendMode
                }
                // 采样范围是裁到视口后向外取整的整块录制区域。越界投影和范围未知的内容始终保留。
                val prefix = if (includePrefix) {
                    val layers = ArrayList<GraphicsLayer>(commands.size)
                    for (i in commands.indices) {
                        if (commandBounds[i]?.overlaps(bounds) != false) layers.add(commands[i])
                    }
                    layers
                } else emptyList()
                patches.add(FloatingPatch(layer, bounds, prefix, effect(bounds), pointwise))
                appendCommand(layer, bounds)
            }
            val outlines = nodes.mapIndexed { index, node ->
                val shape = shapes[index]
                val outlineSize = node.bounds.size
                if (shape === CouiCapsuleShape) {
                    val cached = capsuleOutlines[index]
                    if (cached?.first == outlineSize) {
                        cached.second
                    } else {
                        shape.createOutline(outlineSize, layoutDirection, this).also {
                            capsuleOutlines[index] = outlineSize to it
                        }
                    }
                } else {
                    capsuleOutlines[index] = null
                    shape.createOutline(outlineSize, layoutDirection, this)
                }
            }
            val beforeClips = if (beforeContent != null) outlines.map { outline ->
                if (outline is Outline.Generic) outline.path else Path().apply { addOutline(outline) }
            } else emptyList()
            val defaultLightZ = if (lightZCache[0].isNaN()) {
                val metrics = DisplayMetrics()
                @Suppress("DEPRECATION")
                checkNotNull(view.display).getRealMetrics(metrics)
                // PJZ110 renderer 的默认资源与显示尺寸校准; 不继承其他 OEM 的不同光照主题。
                (500f * density * (2f + min(metrics.widthPixels, metrics.heightPixels) /
                    (450f * metrics.density)) / 3f).also { lightZCache[0] = it }
            } else lightZCache[0]
            val windowOrigin = target.localToWindow(Offset.Zero)
            nodes.forEachIndexed { index, node ->
                if (!node.visible) return@forEachIndexed
                contentLayers[index].apply {
                    translationX = node.bounds.left
                    translationY = node.bounds.top
                    scaleX = node.scaleX
                    scaleY = node.scaleY
                    alpha = node.alpha
                }
                shadowLayers[index].apply {
                    translationX = node.bounds.center.x - node.bounds.width * node.scaleX * 0.5f
                    translationY = node.bounds.center.y - node.bounds.height * node.scaleY * 0.5f
                    scaleX = 1f
                    scaleY = 1f
                    alpha = 1f
                    clip = false
                    // alpha 不触发按主体尺寸离屏, 避免收放时裁掉外部半影。
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                contentLayers[index].setOutline(outlines[index])
                contentLayers[index].clip = true
            }
            floatingDrawGroups(shadows.map { it.elevation }).forEach { indices ->
                val visible = indices.filter { nodes[it].visible }
                val group = if (drawOrder == null) visible else visible.sortedBy { drawOrder.indexOf(it) }
                val mergedCrop = if (renderer.surfaceCount == 2 && !foregroundComposition &&
                    group == listOf(0, 1) && materials[0].copy(index = materials[1].index) == materials[1]
                ) {
                    nodes[0].materialRect(materials[0].extension)
                        .enclosing(nodes[1].materialRect(materials[0].extension))
                } else null
                group.forEach { appendCommand(shadowLayers[it]) }
                group.forEach materialLoop@{ index ->
                    if (mergedCrop != null && index != 0) {
                        appendCommand(contentLayers[index], nodes[index].contentBounds(contentLayers[index], shapes[index]))
                        return@materialLoop
                    }
                    val node = nodes[index]
                    val material = materials[index]
                    appendPatch(materialLayers[index], mergedCrop ?: node.materialRect(material.extension),
                        blendMode = if (foregroundComposition) ComposeBlendMode.SrcOver else ComposeBlendMode.Src,
                        pointwise = material.blurRadius == 0f,
                        includePrefix = !foregroundComposition || sampleDrawnSurfaces) { bounds ->
                        val height = bounds.height
                        val origin = bounds.topLeft
                        val ball = node.ball(height, origin)
                        val program = renderer.materialPrograms[if (renderer.standalone) 0 else material.index - 1]
                        val materialEffect = program.createEffect {
                            val common = floatArrayOf(bounds.width * 0.5f, height * 0.5f, ball[0], ball[1], ball[2],
                                ball[3], ball[4], ball[5], ball[6], ball[7], height, 0f)
                            setFloatUniform("u_size", bounds.width, height)
                            // 只淡出材质前景; 最后合成的 destination 必须保持原 alpha。
                            setFloatUniform("u_alpha", node.alpha)
                            setFloatUniform("uUseMenuLightEdge", if (useMenuLightEdge) 1f else 0f)
                            setFloatUniform("u_commonArray", common)
                            if (renderer.standalone) {
                                setFloatUniform("u_baseShapeCtxArray", floatingShapeContext(ball[2], ball[3], ball[5], ball[4]))
                            } else {
                                val activeBalls = floatingBallSlots(index, materials.map { it.index }).map { slot ->
                                    if (nodes[slot].visible) nodes[slot].ball(height, origin) else FloatArray(8)
                                }
                                // Native Shader 的 influence 容量为 3；未注册槽位保持零，不产生绘制/内容节点。
                                val balls = List(3) { slot -> activeBalls.getOrNull(slot) ?: FloatArray(8) }
                                balls.forEachIndexed { i, linked ->
                                    setFloatUniform("u_ball${i + 1}Array", linked)
                                    setFloatUniform("u_ball${i + 1}ShapeCtxArray", floatingShapeContext(linked[2], linked[3], linked[5], linked[4]))
                                }
                                setFloatUniform("u_preCmpArray12", floatingPair(balls[0], balls[1], 4f * density))
                                setFloatUniform("u_preCmpArray13", floatingPair(balls[0], balls[2], 4f * density))
                                setFloatUniform("u_preCmpArray23", floatingPair(balls[1], balls[2], 4f * density))
                            }
                            fun lighting(target: FloatArray): Pair<FloatArray, FloatArray> {
                                val edge = floatingEdge(target, material.edgeWidthDp * density,
                                    if (contourGlowEnabled) material.edgeAlpha else 0f, material.strokeType)
                                val glow = floatingInnerGlow(target, if (contourGlowEnabled) material.innerGlowAlpha else 0f,
                                    material.strokeType, material.innerGlowScale)
                                for (parameters in listOf(edge, glow)) {
                                    parameters[0] = material.lightColor.red
                                    parameters[1] = material.lightColor.green
                                    parameters[2] = material.lightColor.blue
                                }
                                return edge to glow
                            }
                            val (edge, glow) = lighting(ball)
                            setFloatUniform("u_edgeArray", edge)
                            setFloatUniform("u_shadowArray", glow)
                            setFloatUniform("u_shadowShapeCtxArray", floatingShadowShapeContext(ball, glow))
                            setColorUniform("u_color", Color.Transparent.toArgb())
                            setColorUniform("u_themeTint", resolveCouiThemeTint(material.themeTint).toArgb())
                            if (!renderer.standalone && material.index == 1) {
                                val secondBall = mergedCrop?.let { nodes[1].ball(height, origin) }
                                val (secondEdge, secondGlow) = secondBall?.let { lighting(it) }
                                    ?: (FloatArray(28) to FloatArray(28))
                                setFloatUniform("u_mergeCoverage", if (secondBall == null) 0f else 1f)
                                setFloatUniform("u_edge2Array", secondEdge)
                                setFloatUniform("u_shadow2Array", secondGlow)
                                setFloatUniform("u_shadow2ShapeCtxArray",
                                    secondBall?.let { floatingShadowShapeContext(it, secondGlow) } ?: FloatArray(24))
                            }
                        }
                        val effect = RenderEffect.createChainEffect(materialEffect, materialInputs[index])
                        // 分开材质前景与完整背景, 不让材质 patch 外沿覆盖实际 destination。
                        // shortcut: 独立兄弟节点不自动录制；重叠时由宿主加入 backdrop。
                        if (foregroundComposition) effect else
                            RenderEffect.createBlendModeEffect(renderer.destinationEffect, effect, BlendMode.SRC_OVER)
                    }
                    appendCommand(contentLayers[index], node.contentBounds(contentLayers[index], shapes[index]))
                }
            }
            patchCache.prepare(patches, recordingDensity, layoutDirection)
            onDrawWithContent {
                // 子项只录制透明前景; 真实输出遵守 shadow -> material/content 的 Z 分组顺序。
                drawContent()
                shadowLayers.forEachIndexed { index, layer ->
                    if (!nodes[index].visible) return@forEachIndexed
                    val bounds = nodes[index].bounds
                    val node = nodes[index]
                    val recordSize = IntSize(ceil(bounds.width * node.scaleX).toInt().coerceAtLeast(1),
                        ceil(bounds.height * node.scaleY).toInt().coerceAtLeast(1))
                    // 纯投影不录制 drawContent; 显式 Density 避免重定向外层作用域后形成循环引用。
                    layer.record(density = recordingDensity, layoutDirection = layoutDirection, size = recordSize) {
                        drawIntoCanvas { canvas ->
                            val roundedRect = node.cornerRadius != null &&
                                node.resolvedCornerRadius < min(bounds.width, bounds.height) * 0.5f
                            renderer.shadowRenderer.draw(canvas.nativeCanvas, index, bounds.width, bounds.height,
                                node.scaleX, node.scaleY, windowOrigin.x + layer.translationX,
                                windowOrigin.y + layer.translationY, node.alpha, shadows[index].color.toArgb(),
                                shadows[index].elevation, shadows[index].lightY,
                                if (shadows[index].lightZ > 0f) shadows[index].lightZ else defaultLightZ,
                                shadows[index].lightRadius,
                                if (roundedRect) CouiShadowOutline.RoundRect
                                else if (shadows[index].smoothCorner) CouiShadowOutline.SmoothCapsule else CouiShadowOutline.Oval,
                                radius = node.resolvedCornerRadius, clipping = !roundedRect)
                        }
                    }
                }
                patches.forEach { patch ->
                    patch.layer.record(recordingDensity, layoutDirection, patch.size) {
                        patchCache.drawPatch(this, patch, backdrop, target)
                    }
                }
                commands.forEach { layer ->
                    if (beforeContent != null) {
                        val index = contentLayers.indexOf(layer)
                        if (index >= 0) beforeContent.invoke(this, index, beforeClips[index])
                    }
                    drawLayer(layer)
                }
            }
        } else {
            patchCache.prepare(emptyList(), recordingDensity, layoutDirection)
            onDrawWithContent { drawContent() }
        }
    }
}

private class FloatingPatch(
    val layer: GraphicsLayer,
    val bounds: Rect,
    val prefix: List<GraphicsLayer>,
    val effect: RenderEffect,
    val pointwise: Boolean,
) {
    val size = IntSize(bounds.width.toInt(), bounds.height.toInt())
    var filteredNode: RenderNode? = null
}

@RequiresApi(34)
private class FloatingPatchCache(private val layers: List<GraphicsLayer>) {
    private val filters = arrayOfNulls<RenderNode>(layers.size)
    private val canvasHolder = CanvasHolder()

    fun prepare(patches: List<FloatingPatch>, density: Density, layoutDirection: LayoutDirection) {
        for (i in layers.indices) {
            val layer = layers[i]
            val patch = patches.fastFirstOrNull { it.layer === layer }
            val wasCached = layer.compositingStrategy == CompositingStrategy.Offscreen
            if (patch == null && !wasCached && layer.renderEffect == null) continue
            // 主画布已消费一次。仅缓存有下游采样的点运算，模糊还依赖脏区以外的像素。
            val cache = patch != null && patch.pointwise && patches.fastAny { layer in it.prefix }
            if (wasCached && !cache) filters[i]?.discardFilter()
            if (patch == null) {
                // Src 和滤镜也会请求离屏。清空旧录制，让 Compose 同步解除子图层依赖。
                layer.renderEffect = null
                layer.blendMode = ComposeBlendMode.SrcOver
                layer.compositingStrategy = CompositingStrategy.Auto
                layer.record(density, layoutDirection, IntSize.Zero) {}
            } else if (cache) {
                layer.renderEffect = null
                layer.compositingStrategy = CompositingStrategy.Offscreen
                val node = filters[i] ?: RenderNode("COUI floating filter").apply {
                    setUseCompositingLayer(false, null)
                    setClipToBounds(true)
                    filters[i] = this
                }
                node.setPosition(0, 0, patch.size.width, patch.size.height)
                node.setRenderEffect(patch.effect)
                patch.filteredNode = node
            } else {
                layer.compositingStrategy = CompositingStrategy.Auto
                layer.renderEffect = patch.effect.asComposeRenderEffect()
            }
        }
    }

    fun drawPatch(scope: DrawScope, patch: FloatingPatch, backdrop: CouiBackdrop, target: LayoutCoordinates) {
        val node = patch.filteredNode
        val canvas = scope.drawContext.canvas.nativeCanvas
        if (node == null || !canvas.isHardwareAccelerated) {
            scope.drawInput(patch, backdrop, target)
            return
        }
        val recording = node.beginRecording()
        try {
            canvasHolder.drawInto(recording) {
                // 仅重定向输入画布，子图层仍由外层跟踪；位置和最终混合也只作用于外层。
                scope.draw(scope.drawContext.density, scope.layoutDirection, this, scope.size, patch.layer) {
                    drawInput(patch, backdrop, target)
                }
            }
        } finally {
            node.endRecording()
        }
        canvas.drawRenderNode(node)
    }

    private fun RenderNode.discardFilter() {
        setRenderEffect(null)
        discardDisplayList()
    }

    private fun DrawScope.drawInput(patch: FloatingPatch, backdrop: CouiBackdrop, target: LayoutCoordinates) {
        translate(-patch.bounds.left, -patch.bounds.top) {
            backdrop.draw(this, target)
            patch.prefix.forEach { drawLayer(it) }
        }
    }
}

private fun CouiFloatingSurface.contentBounds(layer: GraphicsLayer, shape: Shape): Rect? {
    // 自定义轮廓可能越出主体；宿主还可为内容层单独设置模糊、投影或变换。
    if ((shape !== CouiCapsuleShape && shape !is CouiShape) ||
        layer.renderEffect != null || layer.shadowElevation != 0f || layer.topLeft != IntOffset.Zero ||
        layer.rotationX != 0f || layer.rotationY != 0f || layer.rotationZ != 0f ||
        layer.pivotOffset != Offset.Unspecified || scaleX <= 0f || scaleY <= 0f
    ) return null
    // 默认缩放中心取自录制的 IntSize，矩形轮廓也会取整，浮点尺寸无法保证两者与主体对齐。
    if (bounds.width != floor(bounds.width) || bounds.height != floor(bounds.height)) return null
    if (scaleX == 1f && scaleY == 1f) return bounds
    return mapRect(Rect(Offset.Zero, bounds.size))
}

private fun Rect.enclosing(other: Rect): Rect =
    Rect(min(left, other.left), min(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

private fun GraphicsLayer.setOutline(outline: Outline) {
    when (outline) {
        is Outline.Rectangle -> setRectOutline(outline.rect.topLeft, outline.rect.size)
        is Outline.Rounded -> setPathOutline(Path().apply { addRoundRect(outline.roundRect) })
        is Outline.Generic -> setPathOutline(outline.path)
    }
}
