package com.itos.coui.sheet

import android.graphics.BlendMode
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalPointerSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalPointerSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.view.doOnPreDraw
import com.itos.coui.R
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.backdrop.LocalCouiBackdrop
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.dialog.CouiDialogColors
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.effect.CouiMaterialBlendMode
import com.itos.coui.effect.CouiFloatingMaterial
import com.itos.coui.menu.LocalCouiMenuBackdrop
import com.itos.coui.menu.LocalCouiMenuVisibleBounds
import com.itos.coui.menu.CouiMenuVisibleBounds
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import com.itos.coui.input.isCouiTouchCancelled
import com.itos.coui.motion.CouiVelocityTracker
import com.itos.coui.overlay.CouiOverlayZ
import com.itos.coui.overlay.rememberCouiOverlayEntry
import com.itos.coui.scroll.LocalCouiClipUpwardOverscroll
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.scroll.couiVerticalScrollInput
import com.itos.coui.scroll.rememberCouiOverscrollEffect
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiDarkTheme
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.abs

object CouiSheetDefaults {
    // Clock 普通手机的 NEW_G2 分支，Oplus API > 37。
    val cornerRadius = 45.dp
    val maxWidth = 540.dp
    val endMaxWidth = 640.dp
    val endWidthFraction = 0.45f
    val topSpacing = 40.dp
    val handleHeight = 16.dp
    val bottomPadding = 60.dp
    internal val maxHeight = 2000.dp
    internal const val edgeWeight = 3f
    internal fun innerGlowAlpha(dark: Boolean) = if (dark) .1f else .4f
    internal fun lineAlpha(dark: Boolean) = if (dark) .15f else .8f
    internal fun lineWidth(dark: Boolean) = if (dark) 2.dp else 4.dp
    val toolbarTopSpacing = 11.dp
    val toolbarHeight = 50.dp
    val toolbarHorizontalPadding = 16.dp
    internal val toolbarTitleGap = 4.dp
    internal val toolbarTitleVerticalPadding = 12.dp
    internal val toolbarTitleMinHeight = 26.dp
    fun colors(dark: Boolean): CouiDialogColors = CouiDialogDefaults.colors(dark).copy(
        surface = Color(if (dark) 0xFF383838 else 0xFFFFFFFF))

    /** Clock 17 的 bottomdialog 资源。blurRadius 是 Fast Kawase 引擎等级。 */
    fun material(dark: Boolean) = CouiDialogMaterial(
        mix = Color(if (dark) 0xA4515151 else 0xDCC8C8C8),
        blend = Color(if (dark) 0xB30F0F0F else 0x376E6E6E),
        blurRadius = 400,
        blendMode = if (dark) CouiMaterialBlendMode.Overlay else CouiMaterialBlendMode.ColorDodge,
    )

    /** 按钮在面板底图上使用半透明模糊材质，轮廓沿用 CAPSULE_8 / CIRCLE_4。 */
    fun toolbarMaterial(dark: Boolean, capsule: Boolean) = CouiFloatingMaterial(
        firstColor = Color(if (dark) 0xBF333333 else 0x99F0F0F0),
        firstBlendMode = BlendMode.SRC_OVER,
        secondColor = Color.Transparent,
        secondBlendMode = BlendMode.SRC_OVER,
        strokeType = if (capsule) 1 else 2,
        edgeAlpha = if (dark) .15f else .8f, edgeWidthDp = 1.8f,
        innerGlowAlpha = if (dark) .01f else .1f,
        innerGlowScale = 1f,
    )
}

/**
 * COUI 底部面板。修改 visible.value 控制显隐，持续调用本组件以完成退场。
 * sheetHeight 为包含 handle、内容及底部安全区的可见目标高度；null 按内容测量。
 * 普通手机窗口顶部使用状态栏高度，无状态栏时保留 40dp；屏外绘制余量不占内容高度。
 * leadingButton、titleContent、trailingButton 位于正文上方。正文默认由面板负责滚动、回弹和上沿裁剪；
 * 正文自带纵向滚动容器时传 scrollableContent = false。
 * draggable 允许从留白处下拉关闭，nestedScrollEnabled 也允许正文到顶后的下拉关闭。
 * fullPageOverscroll 开启时，顶部与正文共享回弹，留白也可发起回弹。内置拖动条保持在回弹区域之外。
 * 关闭请求默认将 visible.value 设为 false，可通过 onDismissRequest 接管。
 * 确认、草稿、页面导航和二级面板属于宿主。
 * API 33 及以上且有宿主窗口源时，默认模糊背景并应用材质混色，material = null 可关闭。
 * themeTint 为模糊材质染色基准色（强度由库统一控制，默认为当前主题的染色配置，透明色关闭染色，
 * 顶部操作按钮采样面板底图且不二次染色）。
 * 窗口源须排除当前面板和遮罩。
 * orientation = End 时面板贴右全高、左缘圆角右缘直角，宽度取 sheetWidth 与父宽 45% 的较小值，
 * 手柄与嵌套滚动不生效，material 须为 null 且不支持固定高度。
 * 面板经最近的 CouiOverlayHost 在宿主窗口内渲染，缺少宿主直接失败。
 */
@Composable
fun BottomSheet(
    modifier: Modifier = Modifier,
    visible: MutableState<Boolean>,
    onDismissRequest: (() -> Unit)? = null,
    dismissDescription: String = stringResource(R.string.coui_sheet_dismiss),
    dark: Boolean = CouiTheme.isDark,
    sheetHeight: Dp? = null,
    draggable: Boolean = true,
    dismissOnClickOutside: Boolean = true,
    colors: CouiDialogColors = CouiDialogDefaults.themeColors(dark),
    backdrop: CouiBackdrop? = null,
    material: CouiDialogMaterial? = if (
        CouiDialogDefaults.isMaterialSupported() && (backdrop ?: LocalCouiMenuBackdrop.current) != null
    ) CouiSheetDefaults.material(dark) else null,
    showDragHandle: Boolean = false,
    nestedScrollEnabled: Boolean = false,
    fullPageOverscroll: Boolean = false,
    scrollableContent: Boolean = true,
    leadingButton: CouiSheetButton? = null,
    titleContent: @Composable (() -> Unit)? = null,
    trailingButton: CouiSheetButton? = null,
    themeTint: Color = CouiTheme.materialTintFor(dark),
    orientation: CouiSheetOrientation = CouiSheetOrientation.Bottom,
    sheetWidth: Dp? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isVisible = visible.value
    val end = orientation == CouiSheetOrientation.End
    require(sheetHeight == null || (sheetHeight.value.isFinite() && sheetHeight > 0.dp)) { "面板高度必须为有限正值" }
    require(sheetWidth == null || (sheetWidth.value.isFinite() && sheetWidth > 0.dp)) { "面板宽度必须为有限正值" }
    require(!end || sheetHeight == null) { "侧滑面板不支持固定高度" }
    require(!end || material == null) { "侧滑面板暂不支持材质" }
    val windowBackdrop = backdrop ?: LocalCouiMenuBackdrop.current
    if (material != null) {
        check(Build.VERSION.SDK_INT >= 33) { "面板材质要求 Android 13 或更高版本" }
        checkNotNull(windowBackdrop) { "面板材质需要不包含面板与遮罩的宿主窗口源" }
    }
    var mounted by remember { mutableStateOf(isVisible) }
    if (!isVisible && !mounted) return
    val requestDismiss by rememberUpdatedState<() -> Boolean> {
        if (!visible.value) false else {
            if (onDismissRequest != null) onDismissRequest() else visible.value = false
            true
        }
    }
    val motion = remember(orientation) { CouiSheetMotion(orientation) }
    SideEffect {
        if (isVisible) mounted = true
        motion.onHidden = { if (!visible.value) mounted = false }
    }
    DisposableEffect(motion) { onDispose { motion.dispose() } }
    val panel: @Composable () -> Unit = {
        val view = LocalView.current
        val density = LocalDensity.current
        // 面板纯背景只录制已离屏的 materialLayer 或不透明纯色底，避免再叠加整块面板 Offscreen 缓冲。
        val surfaceBackdrop = rememberCouiBackdrop(parent = windowBackdrop, isolateWhenIdle = false)
        var windowHeight by remember { mutableIntStateOf(-1) }
        var windowWidth by remember { mutableIntStateOf(-1) }
        var parentHeight by remember { mutableIntStateOf(-1) }
        var parentWidth by remember { mutableIntStateOf(-1) }
        var panelHeight by remember { mutableIntStateOf(-1) }
        var panelWidth by remember { mutableIntStateOf(-1) }
        var windowCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
        var panelCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
        var viewportCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
        var geometryReady by remember(view) { mutableStateOf(false) }
        DisposableEffect(view) {
            // 普通面板在窗口首次布局结束后启动入场。
            val listener = view.doOnPreDraw { geometryReady = true }
            onDispose { listener.removeListener() }
        }
        // 原厂 translateUpdate 在开启背景模糊且存在遮罩时对位移取整，避免边缘亚像素错位。
        val roundTranslation = material != null && colors.dimAmount > 0f
        val sheetTranslation = remember(motion, roundTranslation, end, windowHeight, windowWidth) {
            {
                if (motion.span == 0f) (if (end) windowWidth else windowHeight).coerceAtLeast(0).toFloat()
                else if (roundTranslation) motion.offset.roundToInt().toFloat()
                else motion.offset
            }
        }
        val menuBounds = remember(view, density, motion, sheetTranslation, end) {
            CouiMenuVisibleBounds(view) {
                val panel = panelCoordinates?.takeIf { it.isAttached }
                val viewport = viewportCoordinates?.takeIf { it.isAttached }?.boundsInWindow()
                if (panel == null || viewport == null) null else if (motion.span == 0f) {
                    // 几何就绪前表面在窗口之外，菜单可见区也为空。
                    val left = viewport.left.roundToInt()
                    val bottom = viewport.bottom.roundToInt()
                    IntRect(left, bottom, left, bottom)
                } else if (end) {
                    // 面板左缘到父视口右缘，先随面板位移再裁到视口。
                    val shift = sheetTranslation()
                    val width = panel.size.width.toFloat()
                    val origin = panel.localToWindow(Offset(shift, 0f))
                    val far = panel.localToWindow(Offset(shift + width, panel.size.height.toFloat()))
                    val right = far.x.coerceIn(viewport.left, viewport.right)
                    val left = origin.x.coerceIn(viewport.left, right)
                    val top = origin.y.coerceIn(viewport.top, viewport.bottom)
                    val bottom = far.y.coerceIn(top, viewport.bottom)
                    val inset = with(density) { 16.dp.toPx() }
                        .coerceAtMost((right - left - 1f).coerceAtLeast(0f) / 2f)
                    IntRect((left + inset).roundToInt(), top.roundToInt(), right.roundToInt(), bottom.roundToInt())
                } else {
                    // 完整 frame 先随面板位移，再裁到真实父视口；不能先裁静态 H 再平移。
                    val width = panel.size.width.toFloat()
                    val top = sheetTranslation()
                    val bottom = top + panel.size.height + with(density) { CouiSheetDefaults.bottomPadding.roundToPx() }
                    val topLeft = panel.localToWindow(Offset(0f, top))
                    val topRight = panel.localToWindow(Offset(width, top))
                    val bottomLeft = panel.localToWindow(Offset(0f, bottom))
                    val bottomRight = panel.localToWindow(Offset(width, bottom))
                    val left = minOf(topLeft.x, topRight.x, bottomLeft.x, bottomRight.x)
                        .coerceIn(viewport.left, viewport.right)
                    val right = maxOf(topLeft.x, topRight.x, bottomLeft.x, bottomRight.x)
                        .coerceIn(left, viewport.right)
                    val visibleTop = minOf(topLeft.y, topRight.y, bottomLeft.y, bottomRight.y)
                        .coerceIn(viewport.top, viewport.bottom)
                    val visibleBottom = maxOf(topLeft.y, topRight.y, bottomLeft.y, bottomRight.y)
                        .coerceIn(visibleTop, viewport.bottom)
                    val inset = with(density) { 16.dp.toPx() }
                        .coerceAtMost((right - left - 1f).coerceAtLeast(0f) / 2f)
                    IntRect((left + inset).roundToInt(), visibleTop.roundToInt(),
                        (right - inset).roundToInt(), visibleBottom.roundToInt())
                }
            }
        }
        val configuration = LocalConfiguration.current
        val statusInset = WindowInsets.statusBars.getTop(density)
        val topSpacing = when {
            end -> 0.dp
            configuration.smallestScreenWidthDp < 600 && statusInset > 0 -> with(density) { statusInset.toDp() }
            else -> CouiSheetDefaults.topSpacing
        }
        val gestureNavigation = WindowInsets.tappableElement.getBottom(density) == 0
        val peek = if (end) 0f else with(density) { (if (gestureNavigation) 82.dp else 110.dp).toPx() }
        val ime = WindowInsets.ime
        val parentInsets = if (end) WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
            else ime.only(WindowInsetsSides.Bottom)
        val navigationBottom = WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)
        val sheetBottomInsets = if (gestureNavigation) navigationBottom else navigationBottom.exclude(ime)
        val topSpacingPx = with(density) { topSpacing.toPx() }
        LaunchedEffect(isVisible, density, ime, topSpacingPx, peek, end) {
            snapshotFlow {
                if (!geometryReady) return@snapshotFlow null
                if (end) {
                    if (windowWidth < 0 || parentWidth < 0 || panelWidth < 0) return@snapshotFlow null
                    SheetMeasurement(windowWidth, parentWidth, panelWidth, 0f)
                } else {
                    if (windowHeight < 0 || parentHeight < 0 || panelHeight < 0) return@snapshotFlow null
                    val imeSpan = if (ime.getBottom(density) > 0) {
                        (windowHeight - topSpacingPx - parentHeight).coerceAtLeast(0f)
                    } else 0f
                    SheetMeasurement(windowHeight, parentHeight, panelHeight, imeSpan)
                }
            }.filterNotNull().collect { measured ->
                motion.update(
                    visible = isVisible,
                    span = measured.panelSpan.toFloat(),
                    parentSpan = measured.parentSpan.toFloat(),
                    windowSpan = measured.windowSpan.toFloat(),
                    imeSpan = measured.imeSpan,
                    peek = peek,
                )
            }
        }
        val heightModifier = remember(view, sheetHeight) {
            val visibleFrame = Rect()
            Modifier.layout { measurable, constraints ->
                // 只有父容器可能超过面板上限时才查询窗口。上限仍包含屏外余量。
                val frameLimit = CouiSheetDefaults.maxHeight.toPx().toInt()
                val panelLimit = frameLimit - CouiSheetDefaults.bottomPadding.roundToPx()
                val maxHeight = if (constraints.maxHeight > panelLimit) {
                    view.getWindowVisibleDisplayFrame(visibleFrame)
                    if (visibleFrame.height() > frameLimit) panelLimit.coerceAtLeast(constraints.minHeight)
                    else constraints.maxHeight
                } else constraints.maxHeight
                val height = sheetHeight?.roundToPx()?.coerceIn(constraints.minHeight, maxHeight)
                val placeable = measurable.measure(constraints.copy(
                    minHeight = height ?: constraints.minHeight,
                    maxHeight = height ?: maxHeight,
                ))
                layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }
        }
        val endWidth = remember(sheetWidth, parentWidth, density, configuration.screenWidthDp) {
            val available = if (parentWidth > 0) with(density) { parentWidth.toDp() }
                else configuration.screenWidthDp.dp
            minOf(sheetWidth ?: CouiSheetDefaults.endMaxWidth, available * CouiSheetDefaults.endWidthFraction)
        }
        // 可拖拽状态改用 lambda 暴露：手势内按需读取，避免入场结束那一帧重组整个面板内容树。
        val isVisibleNow by rememberUpdatedState(isVisible)
        val draggableNow by rememberUpdatedState(draggable)
        val nestedScrollEnabledNow by rememberUpdatedState(nestedScrollEnabled)
        val fullPageOverscrollNow by rememberUpdatedState(fullPageOverscroll)
        val acceptToolbarClicks = remember { { isVisibleNow } }
        val canDragNow = remember(motion) { { draggableNow && isVisibleNow && motion.entered } }
        val canNestedDragNow = remember(motion, end) {
            { canDragNow() && !end && nestedScrollEnabledNow && !fullPageOverscrollNow }
        }
        val touch = remember { SheetTouchSession() }
        LaunchedEffect(motion, end) {
            snapshotFlow { canDragNow() to canNestedDragNow() }.collect { (drag, nestedDrag) ->
                if (!drag) motion.cancelDrag()
                else if (!nestedDrag && motion.hasNestedDrag) motion.cancelDrag()
            }
        }
        val nested = remember(motion) { object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                if (canNestedDragNow() && touch.canDrag && source == NestedScrollSource.UserInput && available.y < 0f &&
                    (motion.offset > 0f || motion.hasNestedDrag))
                    Offset(0f, motion.drag(available.y, nested = true)) else Offset.Zero
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (canNestedDragNow() && touch.canDrag && source == NestedScrollSource.UserInput && available.y > 0f)
                    Offset(0f, motion.drag(available.y, nested = true)) else Offset.Zero
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!canNestedDragNow() || touch.firstPointer != null || !motion.hasNestedDrag) return Velocity.Zero
                val consume = motion.offset > 0f
                if (motion.releaseNested(available.y)) requestDismiss()
                return if (consume) Velocity(0f, available.y) else Velocity.Zero
            }
            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (canNestedDragNow() && touch.firstPointer == null && motion.releaseNested(available.y)) requestDismiss()
                return Velocity.Zero
            }
        } }
        // 自身表面仍采样外层窗口；新窗口源只供内容里的后续 Popup/Dialog 使用。
        CompositionLocalProvider(LocalCouiMenuBackdrop provides windowBackdrop) {
            ProvideCouiMenuBackdrop(isolateContent = false) { source ->
                Box(Modifier.fillMaxSize().onSizeChanged { windowHeight = it.height; windowWidth = it.width }
                    .onGloballyPositioned { windowCoordinates = it }.then(source)) {
                    val outside = remember { MutableInteractionSource() }
                    val dismissOnScrim = if (isVisible && dismissOnClickOutside) {
                        Modifier.clickable(outside, null, onClickLabel = dismissDescription) { requestDismiss() }
                            .semantics { contentDescription = dismissDescription }
                    } else Modifier
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        // 遮罩只有一个黑色矩形，直接调制 alpha 可省去整窗离屏合成。
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = motion.dim
                    }
                        .background(Color.Black.copy(alpha = colors.dimAmount)).then(dismissOnScrim))
                    // 父容器只避让 IME，导航栏留白由内容层承担，避免面板底色在透明导航栏上方断带。
                    Box(Modifier.fillMaxSize().windowInsetsPadding(parentInsets)
                        // 原厂 Coordinator 不裁顶部留白，上甩回弹只在实际窗口可用区裁切。
                        .clipToBounds().onPlaced { viewportCoordinates = it }
                        .padding(top = topSpacing).consumeWindowInsets(PaddingValues(top = topSpacing))
                        .onSizeChanged { parentHeight = it.height; parentWidth = it.width }) {
                        // motion 与菜单使用可见高度；Surface 单独保留原厂屏外绘制余量。
                        val panelModifier = if (end) {
                            modifier.align(Alignment.CenterEnd).width(endWidth).fillMaxHeight()
                        } else {
                            modifier.align(Alignment.BottomCenter).widthIn(max = CouiSheetDefaults.maxWidth)
                                .fillMaxWidth().then(heightModifier)
                        }
                        Box(panelModifier.onSizeChanged {
                                if (end) panelWidth = it.width else panelHeight = it.height
                            }.onGloballyPositioned { panelCoordinates = it }) {
                            Box((if (end) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).graphicsLayer {
                                    if (end) translationX = sheetTranslation() else translationY = sheetTranslation()
                                }
                                .nestedScroll(nested).sheetDrag(motion, touch, canDragNow, orientation) { requestDismiss() }.pointerInput(motion, touch) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        // UserInput 也包含键盘、滚轮和无障碍滚动；这些输入没有触摸释放阶段。
                                        touch.firstPointer = down.id
                                        touch.toolbarOwnsTouch = false
                                        var released = false
                                        try {
                                            while (true) {
                                                // 系统取消先于子滚动容器的释放处理，避免将 CANCEL 当作向下抬手。
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                if (event.isCouiTouchCancelled()) break
                                                if (event.changes.none { it.pressed }) { released = true; break }
                                            }
                                        } finally {
                                            touch.firstPointer = null
                                            if (!released) motion.cancelDrag()
                                        }
                                    }
                                }.semantics {
                                    if (isVisible) dismiss { requestDismiss() }
                                }) {
                                CouiSheetSurface(if (end) Modifier.fillMaxSize() else Modifier.fillMaxWidth(),
                                    material, windowBackdrop, colors, dark,
                                    themeTint = themeTint,
                                    surfaceBackdrop = surfaceBackdrop,
                                    windowCoordinates = { windowCoordinates },
                                    panelCoordinates = { panelCoordinates },
                                    orientation = orientation, translation = sheetTranslation) {
                                    CompositionLocalProvider(LocalCouiDarkTheme provides dark,
                                        LocalCouiMenuVisibleBounds provides menuBounds,
                                        LocalSheetTouchSession provides touch,
                                        LocalCouiClipUpwardOverscroll provides true,
                                        LocalCouiBackdrop provides surfaceBackdrop,
                                        LocalCouiSheetSurfaceBackdrop provides surfaceBackdrop) {
                                        Column(Modifier.fillMaxWidth().then(if (sheetHeight != null || end) Modifier.fillMaxHeight() else Modifier)
                                            .windowInsetsPadding(sheetBottomInsets)) {
                                            if (showDragHandle && !end) SheetDragHandle(dark)
                                            SheetContent(
                                                fixedHeight = sheetHeight != null,
                                                isVisible = isVisible,
                                                motion = motion,
                                                fullPageOverscroll = fullPageOverscroll && !end,
                                                scrollableContent = scrollableContent,
                                                toolbar = {
                                                    if (leadingButton != null || titleContent != null || trailingButton != null) {
                                                        SheetToolbar(leadingButton, titleContent, trailingButton,
                                                            acceptToolbarClicks)
                                                    }
                                                },
                                                content = content,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    rememberCouiOverlayEntry(
        zIndex = CouiOverlayZ.Sheet,
        onDismissRequest = { requestDismiss() },
    ) {
        panel()
    }
}

@Composable
private fun ColumnScope.SheetContent(
    fixedHeight: Boolean,
    isVisible: Boolean,
    motion: CouiSheetMotion,
    fullPageOverscroll: Boolean,
    scrollableContent: Boolean,
    toolbar: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 入场完成状态只在内容子树内读取，避免入场结束时重组面板表面与遮罩。
    val enabled = isVisible && motion.entered
    val pageEffect = if (fullPageOverscroll) rememberCouiOverscrollEffect() else null
    val sheetContent: @Composable ColumnScope.() -> Unit = {
        toolbar()
        if (scrollableContent) {
            val state = rememberScrollState()
            val modifier = Modifier.fillMaxWidth()
            val scroll = if (pageEffect == null) modifier.couiVerticalScroll(state, enabled = enabled)
                else modifier.couiVerticalScrollInput(state, enabled, pageEffect)
            Column(scroll, content = content)
        } else content()
    }
    if (pageEffect == null) {
        sheetContent()
        return
    }
    val modifier = if (fixedHeight) Modifier.weight(1f) else Modifier
    Column(
        modifier.fillMaxWidth().clipToBounds().overscroll(pageEffect).scrollable(
            state = rememberScrollableState { 0f },
            orientation = Orientation.Vertical,
            overscrollEffect = pageEffect,
            enabled = enabled,
            reverseDirection = true,
        ),
        content = sheetContent,
    )
}

@Composable
private fun SheetDragHandle(dark: Boolean) {
    Canvas(Modifier.fillMaxWidth().height(CouiSheetDefaults.handleHeight)) {
        val width = 36.dp.toPx()
        val height = 4.dp.toPx()
        drawRoundRect(Color(if (dark) 0x40FFFFFF else 0x29000000),
            Offset((size.width - width) / 2f, 12.dp.toPx()), Size(width, height), CornerRadius(height / 2f))
    }
}

private data class SheetMeasurement(
    val windowSpan: Int,
    val parentSpan: Int,
    val panelSpan: Int,
    val imeSpan: Float,
)

/** 首指的命中归属在同一次触摸期间保持，连带阻止嵌套滚动接管。 */
internal class SheetTouchSession {
    var firstPointer: PointerId? = null
    var toolbarOwnsTouch = false
    val canDrag get() = firstPointer != null && !toolbarOwnsTouch
}

internal val LocalSheetTouchSession = staticCompositionLocalOf<SheetTouchSession?> { null }

@Composable
private fun Modifier.sheetDrag(
    motion: CouiSheetMotion,
    touch: SheetTouchSession,
    canDrag: () -> Boolean,
    orientation: CouiSheetOrientation,
    onDismiss: () -> Unit,
): Modifier {
    // 动态可拖拽：手势内按需判定，退场中立即中止，不依赖重组替换修饰符。
    val currentCanDrag by rememberUpdatedState(canDrag)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val end = orientation == CouiSheetOrientation.End
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val configuration = android.view.ViewConfiguration.get(LocalView.current.context)
    return onGloballyPositioned { coordinates = it }.pointerInput(motion, touch, configuration, end) {
        var cancelled = false
        var dragVelocity = 0f
        var releaseVelocity = Velocity.Zero
        fun track(tracker: CouiVelocityTracker, change: PointerInputChange, start: Boolean = false) {
            coordinates?.takeIf { it.isAttached }?.let { tracker.add(change, it, start) }
        }
        try {
            coroutineScope {
                // Initial 先于拖动的 Main 阶段，UP 也在释放判定前完成采样；观察器不消费事件。
                launch(start = CoroutineStart.UNDISPATCHED) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var tracker = CouiVelocityTracker(down.uptimeMillis)
                        cancelled = false
                        dragVelocity = 0f
                        releaseVelocity = Velocity.Zero
                        track(tracker, down)
                        var pointerId = down.id
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.isCouiTouchCancelled() || !currentCanDrag()) { cancelled = true; break }
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null) { cancelled = true; break }
                                track(tracker, change)
                                if (change.pressed && configuration.scaledMaximumFlingVelocity > 10000) {
                                    val velocity = tracker.calculateVelocity(
                                        maximumVelocity = configuration.scaledMaximumFlingVelocity.toFloat())
                                    dragVelocity = if (end) velocity.x else velocity.y
                                }
                                if (!change.pressed) {
                                    val next = event.changes.firstOrNull { it.pressed }
                                    if (next == null) {
                                        val velocity = tracker.calculateVelocity(
                                            maximumVelocity = configuration.scaledMaximumFlingVelocity.toFloat())
                                        val minimum = configuration.scaledMinimumFlingVelocity.toFloat()
                                        releaseVelocity = Velocity(
                                            if (abs(velocity.x) < minimum) 0f else velocity.x,
                                            if (abs(velocity.y) < minimum) 0f else velocity.y)
                                        break
                                    }
                                    // 主指切换重新估速；坐标由当前节点换到窗口，不叠加尚未提交的动画状态。
                                    pointerId = next.id
                                    dragVelocity = 0f
                                    tracker.recycle()
                                    tracker = CouiVelocityTracker(next.uptimeMillis)
                                    track(tracker, next, start = true)
                                }
                            }
                        } finally {
                            tracker.recycle()
                        }
                    }
                }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // 工具栏在 Initial 标记首指，点击和反馈继续处理原事件。
                    if (!currentCanDrag() || touch.toolbarOwnsTouch) return@awaitEachGesture
                    var aborted = false
                    if (end) {
                        val drag = awaitHorizontalPointerSlopOrCancellation(down.id, down.type) { change, overSlop ->
                            if (aborted || !currentCanDrag()) {
                                aborted = true
                                return@awaitHorizontalPointerSlopOrCancellation
                            }
                            change.consume()
                            motion.drag(overSlop, velocity = dragVelocity)
                        } ?: return@awaitEachGesture
                        if (aborted || !currentCanDrag()) {
                            motion.cancelDrag()
                            return@awaitEachGesture
                        }
                        val released = horizontalDrag(drag.id) { change ->
                            if (aborted || !currentCanDrag()) {
                                aborted = true
                                return@horizontalDrag
                            }
                            val delta = change.positionChange().x
                            change.consume()
                            motion.drag(delta, velocity = dragVelocity)
                        }
                        if (!released || cancelled || aborted || !currentCanDrag()) motion.cancelDrag()
                        else if (motion.release(releaseVelocity)) currentOnDismiss()
                    } else {
                        val drag = awaitVerticalPointerSlopOrCancellation(down.id, down.type) { change, overSlop ->
                            if (aborted || !currentCanDrag()) {
                                aborted = true
                                return@awaitVerticalPointerSlopOrCancellation
                            }
                            change.consume()
                            motion.drag(overSlop, velocity = dragVelocity)
                        } ?: return@awaitEachGesture
                        if (aborted || !currentCanDrag()) {
                            motion.cancelDrag()
                            return@awaitEachGesture
                        }
                        val released = verticalDrag(drag.id) { change ->
                            if (aborted || !currentCanDrag()) {
                                aborted = true
                                return@verticalDrag
                            }
                            val delta = change.positionChange().y
                            change.consume()
                            motion.drag(delta, velocity = dragVelocity)
                        }
                        if (!released || cancelled || aborted || !currentCanDrag()) motion.cancelDrag()
                        else if (motion.release(releaseVelocity)) currentOnDismiss()
                    }
                }
            }
        } finally {
            motion.cancelDrag()
        }
    }
}
