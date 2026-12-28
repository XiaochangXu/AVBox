package com.github.avbox.osc.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.CouiFloatingShadow
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiFabFeedback
import com.itos.coui.effect.couiFloatingPair
import com.itos.coui.effect.couiNavigationFeedback
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.floatingactionbutton.CouiFabDefaults
import com.itos.coui.motion.CouiPressMotion
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle

data class CouiBottomBarItem(val title: String, val icon: ImageVector)

data class CouiBottomBarAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
)

private val BarHeight = 56.dp

private val BarHorizontalMargin = 16.dp

private val BarVerticalMargin = 16.dp

private val BarActionSize = 56.dp

private val BarActionGap = 10.dp

private val BarTabPadding = 12.dp

private val BarTabGap = 8.dp

private val BarTabHeight = 48.dp

@Composable
fun CouiBottomBar(
    items: List<CouiBottomBarItem>,
    selectedIndex: Int,
    onSelection: (Int) -> Unit,
    backdrop: CouiBackdrop,
    action: CouiBottomBarAction,
    modifier: Modifier = Modifier,
    dark: Boolean = CouiTheme.isDark,
    dragSkipIndex: Int? = null,
) {
    val density = LocalDensity.current
    val contour = LocalCouiContourGlowEnabled.current
    val neutralColor = if (dark) Color.White else Color.Black
    val selectedColor = CouiTheme.colorSchemeFor(dark).accentOnSurface.copy(alpha = 230f / 255f)
    val unselectedColor = neutralColor.copy(alpha = 184f / 255f)
    val actionColor = neutralColor.copy(alpha = 230f / 255f)

    var previewSelection by remember { mutableIntStateOf(selectedIndex) }
    val currentSelection by rememberUpdatedState(selectedIndex)
    LaunchedEffect(selectedIndex) { previewSelection = selectedIndex }
    val itemBounds = remember(items.size) { mutableMapOf<Int, Rect>() }
    var menuCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var nodeSize by remember { mutableStateOf(IntSize.Zero) }

    // 胶囊与右侧动作共用同一份底栏材质（等价于库的 transparentActionStyle），
    // 材质相同才是液态融合的前提；动作侧只换 shadow 的形态参数。
    val navMaterial = CouiNavigationBarDefaults.material(dark)
    val navShadow = remember(dark, density, contour, navMaterial.lightColor) {
        barTransparentShadow(dark, density.density, contour, navMaterial.lightColor, capsule = true)
    }
    val actionShadow = remember(dark, density, contour, navMaterial.lightColor) {
        barTransparentShadow(dark, density.density, contour, navMaterial.lightColor, capsule = false)
    }
    val navLayer = rememberGraphicsLayer()
    val navMotion = rememberCouiTouchMotion(true)
    val navPress = rememberCouiPressMotion()
    val (navLightInput, navLight) = rememberCouiSpotlight(
        interactive = true,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
        color = navMaterial.lightColor,
    )

    val fabLayer = rememberGraphicsLayer()
    val fabMotion = rememberCouiTouchMotion(true)
    val fabPress = rememberCouiPressMotion()
    val fabInteractionSource = remember { MutableInteractionSource() }
    val (fabLightInput, fabLight) = rememberCouiSpotlight(
        interactive = true,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
        color = navMaterial.lightColor,
    )

    val fabWidthPx = with(density) { BarActionSize.roundToPx() }
    val gapPx = with(density) { BarActionGap.roundToPx() }
    val heightPx = with(density) { BarHeight.roundToPx() }
    val capsuleWidthPx = (nodeSize.width - fabWidthPx - gapPx).coerceAtLeast(0)

    // 动作表面必须与内容 clip 的形状同源：库给附件传 shape.cornerWeight / shape.radius，
    // 胶囊则用 CouiCapsuleShape 的 weight = 1。写错会让轮廓光与融合形状偏离内容边界。
    val actionShape = CouiFabDefaults.circleShape
    val actionCornerRadiusPx = with(density) { actionShape.radius.toPx() }

    fun capsuleSurface(widthPx: Int): CouiFloatingSurface = CouiFloatingSurface(
        bounds = Rect(
            Offset(navMotion.translationX.value, navMotion.translationY.value),
            Size(widthPx.toFloat(), heightPx.toFloat()),
        ),
        scaleX = navMotion.scaleX.value + navPress.scale.value - 1f,
        scaleY = navMotion.scaleY.value + navPress.scale.value - 1f,
        cornerWeight = 1f,
    )

    fun fabSurface(): CouiFloatingSurface = CouiFloatingSurface(
        bounds = Rect(
            Offset(
                capsuleWidthPx + gapPx + fabMotion.translationX.value,
                fabMotion.translationY.value,
            ),
            Size(fabWidthPx.toFloat(), heightPx.toFloat()),
        ),
        scaleX = fabMotion.scaleX.value + fabPress.scale.value - 1f,
        scaleY = fabMotion.scaleY.value + fabPress.scale.value - 1f,
        cornerWeight = actionShape.cornerWeight,
        cornerRadius = actionCornerRadiusPx,
    )

    val tabs: @Composable (Modifier) -> Unit = { tabsModifier ->
        CouiBottomBarTabs(
            modifier = tabsModifier,
            items = items,
            previewSelection = previewSelection,
            currentPreview = { previewSelection },
            selectedColor = selectedColor,
            unselectedColor = unselectedColor,
            dark = dark,
            onSelection = onSelection,
            onPreviewSelection = { previewSelection = it },
            onResetPreview = { previewSelection = currentSelection },
            itemBounds = itemBounds,
            coordinates = { menuCoordinates },
            onCoordinates = { menuCoordinates = it },
            dragSkipIndex = dragSkipIndex,
        )
    }

    val bottomMargin = if (WindowInsets.tappableElement.getBottom(density) > 0) 0.dp else 8.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.tappableElement.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(
                start = BarHorizontalMargin,
                end = BarHorizontalMargin,
                top = BarVerticalMargin,
                bottom = BarVerticalMargin + bottomMargin,
            )
            .height(BarHeight)
            .onSizeChanged { nodeSize = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val renderer = remember { CouiFloatingRenderer.pair() }
        val extension = with(density) { 4.dp.roundToPx() }
        val materials = remember(navMaterial, extension) {
            listOf(
                navMaterial.copy(index = 1, extension = extension),
                navMaterial.copy(index = 2, extension = extension),
            )
        }
        val shadows = remember(navShadow, actionShadow) { listOf(navShadow, actionShadow) }
        val shapes = remember { listOf<Shape>(CouiCapsuleShape, CouiFabDefaults.circleShape) }
        val drawing = Modifier.couiFloatingPair(
            backdrop = backdrop,
            renderer = renderer,
            materials = materials,
            shadows = shadows,
            shapes = shapes,
            contentLayers = listOf(navLayer, fabLayer),
            contourGlowEnabled = contour,
            surfaces = { listOf(capsuleSurface(capsuleWidthPx), fabSurface()) },
        )
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .then(drawing),
            content = {
                tabs(
                    capsuleContentModifier(
                        motion = navMotion,
                        press = navPress,
                        lightInput = navLightInput,
                        contentLayer = navLayer,
                        light = navLight,
                    ),
                )
                CouiBottomBarActionSlot(
                    modifier = fabContentModifier(
                        motion = fabMotion,
                        press = fabPress,
                        lightInput = fabLightInput,
                        contentLayer = fabLayer,
                        light = fabLight,
                        dark = dark,
                        interactionSource = fabInteractionSource,
                    ),
                    action = action,
                    interactionSource = fabInteractionSource,
                    contentColor = actionColor,
                )
            },
        ) { measurables, constraints ->
            val width = constraints.maxWidth
            val capsuleWidth = (width - fabWidthPx - gapPx).coerceAtLeast(0)
            val capsule = measurables[0].measure(Constraints.fixed(capsuleWidth, heightPx))
            val fab = measurables[1].measure(Constraints.fixed(fabWidthPx, heightPx))
            layout(width, heightPx) {
                capsule.place(0, 0)
                fab.place(capsuleWidth + gapPx, 0)
            }
        }
    }
}

@Composable
private fun capsuleContentModifier(
    motion: CouiTouchMotion,
    press: CouiPressMotion,
    lightInput: Modifier,
    contentLayer: GraphicsLayer,
    light: (DrawScope.() -> Unit)?,
): Modifier = Modifier
    .fillMaxSize()
    .graphicsLayer {
        translationX = motion.translationX.value
        translationY = motion.translationY.value
        scaleX = motion.scaleX.value + press.scale.value - 1f
        scaleY = motion.scaleY.value + press.scale.value - 1f
    }
    .couiTouchMotion(motion, true)
    .couiPressMotion(press, true)
    .then(lightInput)
    .drawWithContent { contentLayer.record { this@drawWithContent.drawContent() } }
    .clip(CouiCapsuleShape)
    .drawBehind { light?.invoke(this) }

@Composable
private fun fabContentModifier(
    motion: CouiTouchMotion,
    press: CouiPressMotion,
    lightInput: Modifier,
    contentLayer: GraphicsLayer,
    light: (DrawScope.() -> Unit)?,
    dark: Boolean,
    interactionSource: MutableInteractionSource,
): Modifier = Modifier
    .fillMaxSize()
    .graphicsLayer {
        translationX = motion.translationX.value
        translationY = motion.translationY.value
        scaleX = motion.scaleX.value + press.scale.value - 1f
        scaleY = motion.scaleY.value + press.scale.value - 1f
    }
    .couiTouchMotion(motion, true)
    .couiPressMotion(press, true)
    .then(lightInput)
    .couiFabFeedback(dark, interactionSource)
    .drawWithContent { contentLayer.record { this@drawWithContent.drawContent() } }
    .clip(CouiFabDefaults.circleShape)
    .drawBehind { light?.invoke(this) }

@Composable
private fun CouiBottomBarTabs(
    items: List<CouiBottomBarItem>,
    previewSelection: Int,
    currentPreview: () -> Int,
    selectedColor: Color,
    unselectedColor: Color,
    dark: Boolean,
    onSelection: (Int) -> Unit,
    onPreviewSelection: (Int) -> Unit,
    onResetPreview: () -> Unit,
    itemBounds: MutableMap<Int, Rect>,
    coordinates: () -> LayoutCoordinates?,
    onCoordinates: (LayoutCoordinates) -> Unit,
    dragSkipIndex: Int?,
    modifier: Modifier = Modifier,
) {
    val select by rememberUpdatedState(onSelection)
    val preview by rememberUpdatedState(onPreviewSelection)
    val reset by rememberUpdatedState(onResetPreview)
    Row(
        modifier = modifier
            .selectableGroup()
            .onGloballyPositioned(onCoordinates)
            .pointerInput(items.size, dragSkipIndex) {
                var active: PointerId? = null
                var pending: Int? = null
                var downItem: Int? = null
                var downPosition = Offset.Zero
                var dragged = false
                fun hit(position: Offset): Int? =
                    itemBounds.entries.firstOrNull { it.value.contains(position) }?.key
                fun dragHit(position: Offset): Int? =
                    hit(position)?.takeIf { it != dragSkipIndex }
                fun finish(position: Offset?) {
                    val target = barReleaseTarget(
                        preview = currentPreview(),
                        pending = pending,
                        down = downItem,
                        up = position?.let(::hit),
                        dragged = dragged,
                        dragSkipIndex = dragSkipIndex,
                    )
                    if (target != null) select(target) else reset()
                    active = null
                    pending = null
                    downItem = null
                    dragged = false
                }
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val tracked = event.changes.firstOrNull { it.id == active }
                            val pointer = tracked?.takeIf { it.pressed }
                                ?: event.changes.firstOrNull { it.pressed }
                                ?: tracked ?: continue
                            if (active == null) {
                                downItem = hit(pointer.position)
                                downPosition = pointer.position
                                dragged = false
                            } else if (pointer.pressed) {
                                if (!dragged &&
                                    (pointer.position - downPosition).getDistance() > viewConfiguration.touchSlop
                                ) {
                                    dragged = true
                                }
                                if (pointer.position != pointer.previousPosition) {
                                    dragHit(pointer.position)?.let { index ->
                                        if (currentPreview() != index) {
                                            preview(index)
                                            pending = index
                                        }
                                    }
                                }
                            }
                            active = pointer.id
                            if (!pointer.pressed) finish(pointer.position)
                            event.changes.forEach { it.consume() }
                        }
                    }
                } finally {
                    reset()
                }
            }
            .padding(horizontal = BarTabPadding),
        horizontalArrangement = Arrangement.spacedBy(BarTabGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = previewSelection == index
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(BarTabHeight)
                    .onGloballyPositioned { node ->
                        coordinates()?.let { menuNode ->
                            itemBounds[index] = menuNode.localBoundingBoxOf(node, false)
                        }
                    }
                    .semantics(mergeDescendants = true) {
                        role = Role.Tab
                        selected = isSelected
                        onClick {
                            select(index)
                            true
                        }
                    }
                    .focusable(interactionSource = interactionSource),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .couiNavigationFeedback(dark, interactionSource)
                        .padding(top = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (isSelected) selectedColor else unselectedColor,
                    )
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = item.title,
                        style = LocalCouiTextStyle.current.copy(
                            color = if (isSelected) selectedColor else unselectedColor,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun CouiBottomBarActionSlot(
    action: CouiBottomBarAction,
    interactionSource: MutableInteractionSource,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = action.onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = action.icon,
            contentDescription = action.contentDescription,
            modifier = Modifier.size(24.dp),
            tint = contentColor,
        )
    }
}


/** 等价于库内 internal 的 `CouiNavigationBarDefaults.transparentShadow`，按表面形态取两组参数。 */
private fun barTransparentShadow(
    dark: Boolean,
    density: Float,
    contour: Boolean,
    lightColor: Color,
    capsule: Boolean,
): CouiFloatingShadow {
    fun pixelOffset(dp: Float) = (dp * density).toInt().toFloat()
    fun pixelSize(dp: Float): Float {
        val px = dp * density
        return (if (px >= 0f) px + 0.5f else px - 0.5f).toInt().toFloat()
    }
    val projectionColor = when {
        contour -> if (capsule) Color(0x2D000000) else Color(0x23000000)
        dark -> Color(0x78000000)
        else -> Color(0x28000000)
    }
    return CouiFloatingShadow(
        elevation = pixelSize(if (contour) 24f else 350f),
        color = projectionColor,
        lightY = pixelSize(if (contour) -320f else -160f),
        lightZ = if (contour) 0f else pixelSize(10000f),
        lightRadius = pixelSize(if (contour) 1600f else 2000f),
        causticColor = lightColor.copy(alpha = 0x42 / 255f),
        layout = Rect(0f, 0f, 0f, pixelOffset(if (capsule) 4.9f else 11.2f)),
        sdf = pixelOffset(if (capsule) 10.4f else 20f),
        smoothCorner = capsule,
    )
}
