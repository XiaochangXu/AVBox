package com.github.avbox.osc.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingMaterial
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.CouiFloatingShadow
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiFloatingSurface
import com.itos.coui.effect.couiToolbarFeedback
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.motion.CouiPressMotion
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import com.itos.coui.topappbar.LocalCouiToolbarBackdrop
import com.itos.coui.theme.LocalCouiContentColor
import com.itos.coui.theme.LocalCouiTextStyle

private val TopBarHeight = 52.dp

private val TopBarButtonHeight = 40.dp

private val TopBarButtonSize = 40.dp

private val TopBarHorizontalMargin = 12.dp

private val TopBarPillSidePadding = 8.dp

private val TopBarMinCapsuleWidth = 60.dp

private val TopBarCapsulePadding = 12.dp

private const val TopBarPatchSideSlackPx = 53f

private const val TopBarMaxTouchScale = 1.2f

/**
 * 顶栏投影: elevation 取库中档 16dp, alpha 取 CouiTopAppBarButtonDefaults 按钮档(30/255)。
 * 顶栏 lightRadius 只有底栏的 1/2.7, 柔化更窄, 同 alpha 会显得更浓, 所以不跟进底栏的 0x2D。
 */
private const val TopBarShadowElevationDp = 16f

private const val TopBarShadowAlphaLight = 0.12f

private const val TopBarShadowAlphaDark = 0.32f

internal fun topBarShadow(dark: Boolean, density: Float, capsule: Boolean): CouiFloatingShadow =
    CouiFloatingShadow(
        elevation = TopBarShadowElevationDp * density,
        color = Color.Black.copy(alpha = if (dark) TopBarShadowAlphaDark else TopBarShadowAlphaLight),
        lightY = -120f * density,
        lightZ = 0f,
        lightRadius = 600f * density,
        causticColor = Color.Transparent,
        layout = Rect.Zero,
        sdf = 3f * density,
        smoothCorner = capsule,
    )

@Composable
fun CouiTopBar(
    backdrop: CouiBackdrop,
    onSourceClick: () -> Unit,
    onActionClick: () -> Unit,
    sourceContent: @Composable RowScope.() -> Unit,
    actionContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = CouiTheme.isDark,
    material: CouiFloatingMaterial = CouiNavigationBarDefaults.material(dark),
    secondaryActionContent: (@Composable () -> Unit)? = null,
    onSecondaryActionClick: (() -> Unit)? = null,
    secondaryActionModifier: Modifier = Modifier,
    leadingActionContent: (@Composable () -> Unit)? = null,
    onLeadingActionClick: (() -> Unit)? = null,
    leadingActionModifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val contour = LocalCouiContourGlowEnabled.current
    val contentColor = (if (dark) Color.White else Color.Black).copy(alpha = 230f / 255f)
    val textStyle = CouiTheme.typography.body.copy(color = contentColor)
    val capsuleShadow = remember(dark, density) { topBarShadow(dark, density.density, true) }

    val capsuleLayer = rememberGraphicsLayer()
    val capsuleMotion = rememberCouiTouchMotion(true)
    val capsulePress = rememberCouiPressMotion()
    val capsuleInteraction = remember { MutableInteractionSource() }
    val (capsuleLightInput, capsuleLight) = rememberCouiSpotlight(
        interactive = true,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
        color = material.lightColor,
    )

    val actionLayer = rememberGraphicsLayer()
    val actionMotion = rememberCouiTouchMotion(true)
    val actionPress = rememberCouiPressMotion()
    val actionInteraction = remember { MutableInteractionSource() }
    val (actionLightInput, actionLight) = rememberCouiSpotlight(
        interactive = true,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
        color = material.lightColor,
    )

    val secondaryContent = secondaryActionContent
    val hasSecondary = secondaryContent != null
    val leadingContent = leadingActionContent
    val hasLeading = leadingContent != null
    val actionCount = 1 + (if (hasSecondary) 1 else 0) + (if (hasLeading) 1 else 0)

    var capsuleSize by remember { mutableStateOf(IntSize.Zero) }

    val horizontalMarginPx = with(density) { TopBarHorizontalMargin.toPx() }
    val verticalMarginPx = with(density) { (TopBarHeight - TopBarButtonHeight).toPx() * 0.5f }
    val actionSizePx = with(density) { TopBarButtonSize.toPx() }
    val pillSidePaddingPx = with(density) { TopBarPillSidePadding.toPx() }
    val extension = with(density) { 4.dp.roundToPx() }
    val patchSidePx = extension + TopBarPatchSideSlackPx
    val patchSideDp = with(density) { patchSidePx.toDp() }
    val pillWidthPx = actionSizePx * actionCount + 2f * pillSidePaddingPx
    val maxTranslateX = (horizontalMarginPx - 1f).coerceAtLeast(0f)
    val maxTranslateY = (verticalMarginPx - 1f).coerceAtLeast(0f)

    fun clampTranslationX(value: Float): Float = value.coerceIn(-maxTranslateX, maxTranslateX)

    fun clampTranslationY(value: Float): Float = value.coerceIn(-maxTranslateY, maxTranslateY)

    fun capsuleScaleMax(): Float =
        (1f + 2f * maxTranslateX / capsuleSize.width.coerceAtLeast(1)).coerceIn(1f, TopBarMaxTouchScale)

    fun buttonScaleMax(): Float =
        (1f + 2f * maxTranslateX / pillWidthPx.coerceAtLeast(1f)).coerceIn(1f, TopBarMaxTouchScale)

    fun capsuleSurface(): CouiFloatingSurface = CouiFloatingSurface(
        bounds = Rect(
            Offset(
                horizontalMarginPx + clampTranslationX(capsuleMotion.translationX.value),
                verticalMarginPx + clampTranslationY(capsuleMotion.translationY.value),
            ),
            Size(capsuleSize.width.toFloat(), capsuleSize.height.toFloat()),
        ),
        scaleX = capsuleMotion.scaleX.value.coerceAtMost(capsuleScaleMax()) + capsulePress.scale.value - 1f,
        scaleY = capsuleMotion.scaleY.value.coerceAtMost(capsuleScaleMax()) + capsulePress.scale.value - 1f,
        cornerWeight = 1f,
    )

    fun buttonSurface(): CouiFloatingSurface = CouiFloatingSurface(
        bounds = Rect(
            Offset(
                patchSidePx + clampTranslationX(actionMotion.translationX.value),
                verticalMarginPx + clampTranslationY(actionMotion.translationY.value),
            ),
            Size(pillWidthPx, actionSizePx),
        ),
        scaleX = actionMotion.scaleX.value.coerceAtMost(buttonScaleMax()) + actionPress.scale.value - 1f,
        scaleY = actionMotion.scaleY.value.coerceAtMost(buttonScaleMax()) + actionPress.scale.value - 1f,
        cornerWeight = 1f,
    )

    val capsuleModifier = topBarButtonModifier(
        motion = capsuleMotion,
        press = capsulePress,
        lightInput = capsuleLightInput,
        contentLayer = capsuleLayer,
        light = capsuleLight,
        shape = CouiCapsuleShape,
        dark = dark,
        interactionSource = capsuleInteraction,
        clampTranslationX = ::clampTranslationX,
        clampTranslationY = ::clampTranslationY,
        maxScale = ::capsuleScaleMax,
    )
    val actionModifier = topBarButtonModifier(
        motion = actionMotion,
        press = actionPress,
        lightInput = actionLightInput,
        contentLayer = actionLayer,
        light = actionLight,
        shape = CouiCapsuleShape,
        dark = dark,
        interactionSource = actionInteraction,
        clampTranslationX = ::clampTranslationX,
        clampTranslationY = ::clampTranslationY,
        maxScale = ::buttonScaleMax,
    )

    val toolbarBackdrop = LocalCouiToolbarBackdrop.current
    val toolbarStyle = if (toolbarBackdrop != null) CouiTopAppBarButtonDefaults.style(dark = dark) else null
    val surfaceMaterial = remember(material, toolbarStyle, extension) {
        toolbarStyle?.material(true)?.copy(extension = 0) ?: material.copy(extension = extension)
    }
    val surfaceShadow = toolbarStyle?.shadow(true) ?: capsuleShadow
    val sampleBackdrop = toolbarBackdrop ?: backdrop
    val capsuleDrawing = Modifier.couiFloatingSurface(
        backdrop = sampleBackdrop,
        renderer = remember { CouiFloatingRenderer.standalone() },
        material = surfaceMaterial,
        shadow = surfaceShadow,
        shape = CouiCapsuleShape,
        contentLayer = capsuleLayer,
        contourGlowEnabled = contour,
        foregroundComposition = true,
        surface = { capsuleSurface() },
    )
    val buttonAreaDrawing = Modifier.couiFloatingSurface(
        backdrop = sampleBackdrop,
        renderer = remember { CouiFloatingRenderer.standalone() },
        material = surfaceMaterial,
        shadow = surfaceShadow,
        shape = CouiCapsuleShape,
        contentLayer = actionLayer,
        contourGlowEnabled = contour,
        foregroundComposition = true,
        surface = { buttonSurface() },
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TopBarHeight),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .matchParentSize()
                .then(capsuleDrawing),
        ) {
            val reservedWidth = with(density) { (2f * patchSidePx + pillWidthPx).toDp() }
            val maxCapsuleWidth = (maxWidth - TopBarHorizontalMargin * 2 - reservedWidth)
                .coerceAtLeast(TopBarMinCapsuleWidth)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = TopBarHorizontalMargin)
                    .widthIn(min = TopBarMinCapsuleWidth, max = maxCapsuleWidth)
                    .height(TopBarButtonHeight)
                    .onSizeChanged { capsuleSize = it }
                    .then(capsuleModifier)
                    .clickable(
                        interactionSource = capsuleInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onSourceClick,
                    ),
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(min = TopBarMinCapsuleWidth)
                        .height(TopBarButtonHeight)
                        .padding(horizontal = TopBarCapsulePadding),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CompositionLocalProvider(
                        LocalContentColor provides contentColor,
                        LocalTextStyle provides textStyle,
                        LocalCouiContentColor provides contentColor,
                        LocalCouiTextStyle provides textStyle,
                    ) {
                        sourceContent()
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = TopBarHorizontalMargin)
                .offset(x = patchSideDp)
                .height(TopBarHeight)
                .then(buttonAreaDrawing),
        ) {
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = patchSideDp)
                    .height(TopBarButtonHeight)
                    .then(actionModifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(TopBarPillSidePadding))
                if (leadingContent != null) {
                    Box(
                        modifier = Modifier
                            .then(leadingActionModifier)
                            .size(TopBarButtonSize)
                            .clickable(
                                interactionSource = actionInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = { onLeadingActionClick?.invoke() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides contentColor,
                            LocalTextStyle provides textStyle,
                            LocalCouiContentColor provides contentColor,
                            LocalCouiTextStyle provides textStyle,
                        ) {
                            leadingContent()
                        }
                    }
                }
                if (secondaryContent != null) {
                    Box(
                        modifier = Modifier
                            .then(secondaryActionModifier)
                            .size(TopBarButtonSize)
                            .clickable(
                                interactionSource = actionInteraction,
                                indication = null,
                                role = Role.Button,
                                onClick = { onSecondaryActionClick?.invoke() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides contentColor,
                            LocalTextStyle provides textStyle,
                            LocalCouiContentColor provides contentColor,
                            LocalCouiTextStyle provides textStyle,
                        ) {
                            secondaryContent()
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(TopBarButtonSize)
                        .clickable(
                            interactionSource = actionInteraction,
                            indication = null,
                            role = Role.Button,
                            onClick = onActionClick,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    CompositionLocalProvider(
                        LocalContentColor provides contentColor,
                        LocalTextStyle provides textStyle,
                        LocalCouiContentColor provides contentColor,
                        LocalCouiTextStyle provides textStyle,
                    ) {
                        actionContent()
                    }
                }
                Spacer(Modifier.width(TopBarPillSidePadding))
            }
        }
    }
}

@Composable
private fun topBarButtonModifier(
    motion: CouiTouchMotion,
    press: CouiPressMotion,
    lightInput: Modifier,
    contentLayer: GraphicsLayer,
    light: (DrawScope.() -> Unit)?,
    shape: Shape,
    dark: Boolean,
    interactionSource: MutableInteractionSource,
    clampTranslationX: (Float) -> Float,
    clampTranslationY: (Float) -> Float,
    maxScale: () -> Float,
): Modifier = Modifier
    .graphicsLayer {
        translationX = clampTranslationX(motion.translationX.value)
        translationY = clampTranslationY(motion.translationY.value)
        scaleX = motion.scaleX.value.coerceAtMost(maxScale()) + press.scale.value - 1f
        scaleY = motion.scaleY.value.coerceAtMost(maxScale()) + press.scale.value - 1f
    }
    .couiTouchMotion(motion, true)
    .couiPressMotion(press, true)
    .then(lightInput)
    .drawWithContent { contentLayer.record { this@drawWithContent.drawContent() } }
    .clip(shape)
    .couiToolbarFeedback(dark, interactionSource, true)