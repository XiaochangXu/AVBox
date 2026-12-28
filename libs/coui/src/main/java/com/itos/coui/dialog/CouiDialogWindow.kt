package com.itos.coui.dialog

import android.content.res.Configuration
import android.graphics.Paint
import android.os.Build
import android.view.accessibility.AccessibilityManager
import android.view.animation.AnimationUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.tappableElementIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.rememberCouiMaterialEffect
import com.itos.coui.menu.LocalCouiMenuBackdrop
import com.itos.coui.menu.rememberCouiKawaseBlur
import com.itos.coui.overlay.CouiOverlayProperties
import com.itos.coui.overlay.CouiOverlayZ
import com.itos.coui.overlay.rememberCouiOverlayEntry
import com.itos.coui.shape.CouiShape
import com.itos.coui.shape.resolveCouiCornerRadius
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** 输入预设是否由卡片跟随键盘移动；其余弹窗不消费 ime inset。 */
internal val LocalCouiDialogImeFollow = staticCompositionLocalOf { false }

/** 卡片自身表面的采样源，供标题行玻璃按钮使用；不包含卡片内容。 */
internal val LocalCouiDialogSurfaceBackdrop = staticCompositionLocalOf<CouiBackdrop?> { null }

/**
 * 普通警告窗口。宿主持有可见性、回调和不包含弹窗自身的窗口源。
 * 可选材质要求 API 33 与有效 backdrop；缺失时明确报错，不把 Kawase 等级当作高斯半径。
 * 只处理背景的采样、材质与轮廓，文字和按钮不进入背景滤镜。
 * 不提供 Tiny、列表、推荐按钮和拖拽面板。
 * 经 [CouiOverlayZ.Dialog] 层在宿主窗口内渲染, 遮罩、外部点击与键盘避让由覆盖层承担。
 * imeFollow 让自带输入框的宿主内容跟随键盘上移, 与输入预设同一套位移。
 */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun CouiDialogWindow(
    modifier: Modifier = Modifier,
    onDismissRequest: () -> Unit,
    colors: CouiDialogColors,
    dark: Boolean,
    placement: CouiDialogPlacement = CouiDialogPlacement.Bottom,
    shape: Shape = CouiDialogDefaults.shape,
    cornerRadius: Dp = Dp.Unspecified,
    properties: CouiOverlayProperties = CouiOverlayProperties(),
    material: CouiDialogMaterial? = null,
    backdrop: CouiBackdrop? = null,
    visible: Boolean? = null,
    imeFollow: Boolean = false,
    maxWidth: Dp = CouiDialogDefaults.maxWidth,
    horizontalMargin: Dp = CouiDialogDefaults.horizontalMargin,
    themeTint: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    val hostView = LocalView.current
    val opacity = remember { Animatable(0f) }
    val scale = remember { Animatable(.8f) }
    val translation = remember { Animatable(0f, visibilityThreshold = .5f) }
    var retained by remember { mutableStateOf(false) }
    var motionStarted by remember { mutableStateOf(false) }
    var windowSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(visible) {
        if (visible == null) return@LaunchedEffect
        if (visible) {
            val fresh = !retained
            retained = true
            // 覆盖层完成测量并提交初始画面后才计时，避免首帧消耗入场的后半段。
            snapshotFlow { windowSize }.first { it.height > 0 }
            if (fresh) {
                scale.snapTo(.8f)
                opacity.snapTo(0f)
                translation.snapTo(windowSize.height.toFloat())
            }
            withFrameNanos { }
            motionStarted = true
        } else if (!motionStarted) {
            retained = false
            return@LaunchedEffect
        }
        coroutineScope {
            if (placement == CouiDialogPlacement.Bottom) {
                // 原厂 TranslateAnimation 的进入是 100% self，退出是 100% parent。
                // WindowState.startAnimation 以 DisplayInfo.appHeight 初始化 parentHeight。
                val target = if (visible) 0f else {
                    val appSize = android.graphics.Point()
                    @Suppress("DEPRECATION")
                    checkNotNull(hostView.display).getSize(appSize)
                    appSize.y.toFloat()
                }
                translation.animateTo(target, tween(CouiDialogDefaults.enterDuration,
                    easing = if (visible) CouiDialogDefaults.enterEasing else CouiDialogDefaults.exitEasing))
            } else {
                if (visible) launch {
                    scale.animateTo(1f, tween(CouiDialogDefaults.enterDuration, easing = CouiDialogDefaults.enterEasing))
                }
                opacity.animateTo(if (visible) 1f else 0f, tween(
                    if (visible) CouiDialogDefaults.enterDuration else CouiDialogDefaults.centerExitDuration,
                    easing = if (visible) CouiDialogDefaults.enterEasing else CouiDialogDefaults.exitEasing))
            }
        }
        if (!visible) {
            retained = false
            motionStarted = false
        }
    }
    if (visible != null && !visible && !retained) return
    val frameScale = if (visible == null || placement == CouiDialogPlacement.Bottom) 1f else scale.value
    val frameTranslation = if (visible == null || placement == CouiDialogPlacement.Center) 0f
        else if (motionStarted) translation.value else null
    val frameAlpha = if (visible == null || placement == CouiDialogPlacement.Bottom) 1f else opacity.value
    val windowBackdrop = backdrop ?: LocalCouiMenuBackdrop.current
    if (material != null) {
        check(Build.VERSION.SDK_INT >= 33) { "弹窗项目材质要求 Android 13 或更高版本" }
        checkNotNull(windowBackdrop) { "弹窗项目材质需要宿主提供不包含弹窗自身的窗口背景源" }
        windowBackdrop.RetainWhileComposed()
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val navigationBarHeight = WindowInsets.navigationBars.getBottom(density)
    val gestureNavigation = WindowInsets.tappableElementIgnoringVisibility.getBottom(density) == 0
    val bottomPadding = with(density) {
        CouiDialogDefaults.bottomPaddingPx(navigationBarHeight, gestureNavigation, density).toDp()
    }
    val accessibility = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var touchExploration by remember(accessibility) { mutableStateOf(accessibility?.isTouchExplorationEnabled == true) }
    val dismiss = rememberUpdatedState(onDismissRequest)
    val ownsImePosition = imeFollow || LocalCouiDialogImeFollow.current
    val imeNavigationInset = if (ownsImePosition) with(density) { navigationBarHeight.toDp() } else 0.dp
    val imeTarget = if (ownsImePosition) {
        (WindowInsets.imeAnimationTarget.getBottom(density) - navigationBarHeight).coerceAtLeast(0).toFloat()
    } else 0f
    val imeOffset = remember { Animatable(imeTarget, visibilityThreshold = .5f) }
    if (ownsImePosition) {
        // WindowState.MoveAnimationSpec 使用系统的 quint 插值器和 mediumAnimTime。
        val easing = remember(context) {
            val interpolator = AnimationUtils.loadInterpolator(context, android.R.interpolator.decelerate_quint)
            Easing { interpolator.getInterpolation(it) }
        }
        val duration = context.resources.getInteger(android.R.integer.config_mediumAnimTime)
        LaunchedEffect(imeTarget, visible) {
            // 退场时固定避让位置，避免键盘收起与卡片退出叠加两次下移。
            if (visible != false) imeOffset.animateTo(imeTarget, tween(duration, easing = easing))
        }
    }
    DisposableEffect(accessibility) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { touchExploration = it }
        accessibility?.addTouchExplorationStateChangeListener(listener)
        onDispose { accessibility?.removeTouchExplorationStateChangeListener(listener) }
    }
    val panel: @Composable () -> Unit = {
        val configuration = LocalConfiguration.current
        val wideScreen = configuration.smallestScreenWidthDp >= CouiDialogDefaults.wideScreenMinWidthDp
        val maxHeight = if (!wideScreen && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE)
            CouiDialogDefaults.landscapeMaxHeight else CouiDialogDefaults.maxHeight
        val effectiveMaxWidth = if (wideScreen) CouiDialogDefaults.wideMaxWidth else maxWidth
        // 原厂 maxHeight 包含基础底部 InsetDrawable 留白；调整导航留白不改变卡片本身的上限。
        val maxCardHeight = if (placement == CouiDialogPlacement.Bottom)
            (maxHeight - CouiDialogDefaults.bottomMargin).coerceAtLeast(0.dp) else maxHeight
        val contourEnabled = LocalCouiContourGlowEnabled.current
        val edge = remember(material != null, contourEnabled) {
            if (material != null && contourEnabled && Build.VERSION.SDK_INT >= 33) CouiContour(style = CouiContourStyle.Dialog) else null
        }
        val radiusPx = if (edge != null) with(LocalDensity.current) { shape.resolveCouiCornerRadius(cornerRadius).toPx() } else 0f
        val edgeWeight = (shape as? CouiShape)?.cornerWeight ?: CouiDialogDefaults.edgeWeight
        var outerCoordinates: LayoutCoordinates? by remember { mutableStateOf(null) }
        var cardCoordinates: LayoutCoordinates? by remember { mutableStateOf(null) }
        // 覆盖层没有可固定的独立窗口：根铺满宿主，键盘避让只移动卡片。
        val edgeInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        // 非输入弹窗让出系统栏，底部导航留白才与窗口路径一致；输入弹窗底部由 imeOffset 承担。
        val viewport = if (ownsImePosition) {
            Modifier.fillMaxSize().windowInsetsPadding(edgeInsets)
        } else {
            Modifier.fillMaxSize().windowInsetsPadding(
                edgeInsets.union(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)))
        }
        val alignment = if (placement == CouiDialogPlacement.Bottom) Alignment.BottomCenter else Alignment.Center
        val tapOutside = Modifier.onGloballyPositioned { outerCoordinates = it }
            .pointerInput(properties.dismissOnClickOutside, touchExploration) {
                if (properties.dismissOnClickOutside && !touchExploration) detectTapGestures { point ->
                    val outer = outerCoordinates
                    val card = cardCoordinates
                    if (outer != null && card != null && outer.isAttached && card.isAttached &&
                        !Rect(0f, 0f, card.size.width.toFloat(), card.size.height.toFloat())
                            .contains(card.localPositionOf(outer, point))) dismiss.value()
                }
            }
        val scrim = remember { Animatable(0f) }
        // 遮罩复刻 FLAG_DIM_BEHIND 的系统淡出时序。
        LaunchedEffect(visible) {
            val leaving = visible == false
            scrim.animateTo(if (leaving) 0f else colors.dimAmount,
                tween(if (leaving && placement == CouiDialogPlacement.Center) CouiDialogDefaults.centerExitDuration
                    else CouiDialogDefaults.enterDuration,
                    easing = if (leaving) CouiDialogDefaults.exitEasing else CouiDialogDefaults.enterEasing))
        }
        val scrimAlpha = scrim.value
        val surfaceBackdrop = rememberCouiBackdrop()
        val layer: @Composable (Modifier) -> Unit = { hostModifier ->
            BoxWithConstraints(hostModifier, contentAlignment = alignment) {
                val padding = if (placement == CouiDialogPlacement.Bottom) bottomPadding + imeNavigationInset else 0.dp
                val availableHeight = (this.maxHeight - with(density) { imeTarget.toDp() } - padding)
                    .coerceAtLeast(0.dp)
                // 键盘位移在布局期读取，避免每个动画帧重组卡片内容并重排文字。
                val imeShift: () -> Float = if (placement == CouiDialogPlacement.Bottom) {
                    { imeOffset.value }
                } else {
                    { imeOffset.value / 2f }
                }
                // maxWidth 包含左右留白；入场距离只取卡片外框高度，不取全屏高度。
                Box(Modifier.widthIn(max = effectiveMaxWidth).fillMaxWidth()
                    .offset { IntOffset(0, -imeShift().roundToInt()) }
                    .onGloballyPositioned { windowSize = it.size }
                    .padding(horizontal = horizontalMargin).padding(bottom = padding)) {
                    DialogCard(modifier.fillMaxWidth().heightIn(max = minOf(maxCardHeight, availableHeight)),
                        material, windowBackdrop, colors, shape, edge, dark, radiusPx, edgeWeight, themeTint,
                        frameScale, frameTranslation, frameAlpha,
                        with(density) { padding.toPx() }, surfaceBackdrop, { cardCoordinates = it }, content)
                }
            }
        }
        // 遮罩铺满宿主窗口，卡片仍受 safeDrawing 约束；外部点击由全屏节点接管，模态期间不穿透到页面。
        Box(Modifier.fillMaxSize().then(tapOutside)) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha)))
            layer(viewport)
        }
    }
    rememberCouiOverlayEntry(
        zIndex = CouiOverlayZ.Dialog,
        dismissOnBackPress = properties.dismissOnBackPress,
        onDismissRequest = onDismissRequest,
    ) {
        DisposableEffect(Unit) {
            onDispose { windowSize = IntSize.Zero }
        }
        panel()
    }
}

@Composable
private fun DialogCard(
    modifier: Modifier,
    material: CouiDialogMaterial?,
    backdrop: CouiBackdrop?,
    colors: CouiDialogColors,
    shape: Shape,
    edge: CouiContour?,
    dark: Boolean,
    radiusPx: Float,
    edgeWeight: Float,
    themeTint: Color,
    frameScale: Float,
    frameTranslationY: Float?,
    frameAlpha: Float,
    bottomPaddingPx: Float,
    surfaceBackdrop: CouiBackdrop,
    onCardPositioned: (LayoutCoordinates) -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val blur = if (material != null) rememberCouiKawaseBlur(checkNotNull(backdrop), colors.surface, material.blurRadius) else null
    val materialEffect = if (Build.VERSION.SDK_INT >= 33 && material != null) {
        rememberCouiMaterialEffect(
            material.mix, material.blend, material.blendMode,
            rgbMix = true, slightDither = material.blurRadius > 0, themeTint = themeTint,
        )
    } else null
    val surfaceEffect = remember(materialEffect) { materialEffect?.asComposeRenderEffect() }
    val layer = rememberGraphicsLayer()
    val recordingDensity = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val edgePaint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    var coordinates: LayoutCoordinates? by remember { mutableStateOf(null, neverEqualPolicy()) }
    // 外层只记录到位后的锚点；动画仅作用于内层，采样显式应用同一变换的逆矩阵。
    Box(modifier.onGloballyPositioned { coordinates = it }) {
    Box(Modifier.fillMaxWidth().graphicsLayer {
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = frameScale
        scaleY = frameScale
        translationX = size.width * (1f - frameScale) / 2f
        translationY = size.height * (1f - frameScale) / 2f + (frameTranslationY ?: (size.height + bottomPaddingPx))
        alpha = frameAlpha
    }.onGloballyPositioned(onCardPositioned).clip(shape)) {
        Box(Modifier.matchParentSize().couiBackdrop(surfaceBackdrop).drawBehind {
            val sampleTranslation = Offset(size.width * (1f - frameScale) / 2f,
                size.height * (1f - frameScale) / 2f + (frameTranslationY ?: (size.height + bottomPaddingPx)))
            val target = coordinates
            if (Build.VERSION.SDK_INT >= 33 && blur != null && surfaceEffect != null &&
                target != null && target.isAttached && size.width > 0f && size.height > 0f) {
                layer.renderEffect = surfaceEffect
                layer.record(recordingDensity, layoutDirection,
                    IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))) {
                    blur.draw(this, target, frameScale, sampleTranslation, dimAmount = colors.dimAmount)
                }
                drawLayer(layer)
            } else drawRect(colors.surface)
            // 原厂 RootLayout.onDraw 先画白光，再由 dispatchDraw 绘制文字与按钮。
            if (Build.VERSION.SDK_INT >= 33) edge?.let { renderer ->
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, edgePaint.apply { shader = renderer.shader(size, density, radiusPx, edgeWeight,
                            Color.Transparent, if (dark) .03f else .4f, if (dark) .3f else .6f, 1f,
                            (if (dark) 2f else 4f) * density) })
                }
            }
        })
        CompositionLocalProvider(LocalCouiDialogSurfaceBackdrop provides surfaceBackdrop) { content() }
    }
    }
}
