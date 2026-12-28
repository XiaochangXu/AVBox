package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.DetailSourceChip
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.effect.couiFloatingSurface
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarButtonDefaults
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val DetailTopBarIconSize = 22.dp

private val DetailTopBarControlHeight = 40.dp

private val DetailTopBarMinCapsuleWidth = 60.dp

private val DetailTopBarCapsuleMaxWidth = 200.dp

private const val CouiTopControlMaxTouchScale = 1.2f

@Composable
fun CouiDetailTopActions(
    onBack: () -> Unit,
    backdrop: CouiBackdrop?,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    sourceCapsule: (@Composable RowScope.(CouiBackdrop?) -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(statusBarInsetsIgnoringVisibility())
            .padding(start = 16.dp, end = 16.dp, top = 6.dp + topInset, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiGlassIconButton(
            iconRes = Res.drawable.ic_arrow_left,
            contentDescription = stringResource(Res.string.common_back),
            backdrop = backdrop,
            onClick = onBack,
        )
        if (sourceCapsule != null) {
            Spacer(Modifier.weight(1f))
            sourceCapsule(backdrop)
        }
    }
}

@Composable
fun CouiDetailSourceSwitcher(
    sourceChips: List<DetailSourceChip>,
    currentSourceName: String?,
    onSourceSwitch: (String) -> Unit,
    backdrop: CouiBackdrop?,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val anchor = rememberCouiMenuAnchor()
    val entries = remember(sourceChips, currentSourceName) {
        buildList {
            if (currentSourceName != null && sourceChips.none { it.name == currentSourceName }) {
                add(currentSourceName to null)
            }
            sourceChips.forEach { add(it.name to it.key) }
        }
    }
    val selectedIndex = entries.indexOfFirst { it.second == null || it.first == currentSourceName }
    val label = stringResource(Res.string.detail_switch_source)
    val enabled = entries.isNotEmpty()
    val dark = CouiTheme.isDark
    val contentColor = if (dark) Color.White else Color.Black
    CouiGlassTopControl(
        backdrop = backdrop,
        shape = CouiCapsuleShape,
        cornerWeight = 1f,
        cornerRadiusPx = null,
        capsule = true,
        dark = dark,
        onClick = { if (enabled) anchor.open { expanded = true } },
        enabled = enabled,
        modifier = modifier
            .widthIn(max = DetailTopBarCapsuleMaxWidth)
            .couiMenuAnchor(anchor),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = label,
                style = LocalCouiTextStyle.current.copy(color = contentColor),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(2.dp))
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_down),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
    Menu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        items = entries.mapIndexed { index, entry ->
            CouiMenuItem(index, entry.first, selected = index == selectedIndex)
        },
        onItemClick = { item ->
            expanded = false
            entries.getOrNull(item.value)?.second?.let(onSourceSwitch)
        },
        anchor = anchor,
    )
}

@Composable
fun CouiGlassIconButton(
    iconRes: DrawableResource,
    contentDescription: String,
    backdrop: CouiBackdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = CouiTheme.isDark,
    controlSize: Dp = DetailTopBarControlHeight,
    iconSize: Dp = DetailTopBarIconSize,
) {
    val shape = CouiTopAppBarButtonDefaults.circleShape
    val contentColor = if (dark) Color.White else Color.Black
    CouiGlassTopControl(
        backdrop = backdrop,
        shape = shape,
        cornerWeight = shape.cornerWeight,
        cornerRadiusPx = with(LocalDensity.current) { shape.radius.toPx() },
        capsule = false,
        dark = dark,
        onClick = onClick,
        modifier = modifier.size(controlSize),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun CouiGlassTopControl(
    backdrop: CouiBackdrop?,
    shape: Shape,
    cornerWeight: Float,
    cornerRadiusPx: Float?,
    capsule: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit,
) {
    if (backdrop == null) {
        val colors = CouiPageDefaults.themeColors(dark)
        Box(
            modifier = modifier
                .clip(shape)
                .background(colors.card)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(contentPadding),
            contentAlignment = Alignment.Center,
            content = content,
        )
        return
    }
    val renderer = remember { CouiFloatingRenderer.standalone() }
    val density = LocalDensity.current
    val contour = LocalCouiContourGlowEnabled.current
    val material = CouiNavigationBarDefaults.material(dark)
    val shadow = remember(dark, capsule, density) {
        topBarShadow(dark, density.density, capsule)
    }
    val interaction = remember { MutableInteractionSource() }
    val motion = rememberCouiTouchMotion(enabled)
    val press = rememberCouiPressMotion()
    val (lightInput, light) = rememberCouiSpotlight(
        interactive = enabled,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
        color = material.lightColor,
    )
    val contentLayer = rememberGraphicsLayer()
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = modifier
            .onSizeChanged { size = it }
            .couiFloatingSurface(
                backdrop = backdrop,
                renderer = renderer,
                material = material,
                shadow = shadow,
                shape = shape,
                contentLayer = contentLayer,
                contourGlowEnabled = contour,
                surface = {
                    CouiFloatingSurface(
                        bounds = Rect(
                            Offset(motion.translationX.value, motion.translationY.value),
                            Size(size.width.toFloat(), size.height.toFloat()),
                        ),
                        scaleX = motion.scaleX.value.coerceAtMost(CouiTopControlMaxTouchScale) +
                            press.scale.value - 1f,
                        scaleY = motion.scaleY.value.coerceAtMost(CouiTopControlMaxTouchScale) +
                            press.scale.value - 1f,
                        cornerWeight = cornerWeight,
                        cornerRadius = cornerRadiusPx,
                    )
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = if (capsule) {
                Modifier
                    .widthIn(min = DetailTopBarMinCapsuleWidth)
                    .height(DetailTopBarControlHeight)
            } else {
                Modifier.fillMaxSize()
            }.then(
                Modifier
                    .graphicsLayer {
                        translationX = motion.translationX.value
                        translationY = motion.translationY.value
                        scaleX = motion.scaleX.value.coerceAtMost(CouiTopControlMaxTouchScale) +
                            press.scale.value - 1f
                        scaleY = motion.scaleY.value.coerceAtMost(CouiTopControlMaxTouchScale) +
                            press.scale.value - 1f
                    }
                    .couiTouchMotion(motion, enabled)
                    .couiPressMotion(press, enabled)
                    .then(lightInput)
                    .drawWithContent { contentLayer.record { this@drawWithContent.drawContent() } }
                    .clip(shape)
                    .drawBehind { light?.invoke(this) }
                    .couiButtonFeedback(dark, interaction, enabled)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .padding(contentPadding),
            ),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}