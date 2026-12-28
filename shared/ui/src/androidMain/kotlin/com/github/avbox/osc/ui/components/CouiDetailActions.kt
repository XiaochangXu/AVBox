package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.navigation.CouiNavigationBarDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val DetailPlayActionHeight = 42.dp

private val DetailPlayActionHorizontalPadding = 24.dp

private val DetailPlayActionIconSize = 20.dp

private val DetailSecondaryActionSpacing = 16.dp

internal val CouiBareIconTouchSize = 40.dp

internal val CouiBareIconGlyphSize = 22.dp

@Composable
fun CouiDetailPlayButton(
    onClick: () -> Unit,
    backdrop: CouiBackdrop?,
    modifier: Modifier = Modifier,
    dark: Boolean = CouiTheme.isDark,
) {
    val contentColor = if (dark) Color.White else Color.Black
    val text = stringResource(Res.string.common_play)
    if (backdrop == null) {
        val colors = CouiPageDefaults.themeColors(dark)
        Box(
            modifier = modifier
                .height(DetailPlayActionHeight)
                .fillMaxWidth()
                .clip(CouiCapsuleShape)
                .background(colors.card)
                .clickable(
                    interactionSource = null,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = DetailPlayActionHorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                CouiPlayActionContent(text = text, color = contentColor)
            }
        }
        return
    }
    val renderer = remember { CouiFloatingRenderer.standalone() }
    val density = LocalDensity.current.density
    val contour = LocalCouiContourGlowEnabled.current
    val material = CouiNavigationBarDefaults.material(dark)
    val shadow = remember(dark, density) {
        topBarShadow(dark, density, capsule = true)
    }
    val interaction = remember { MutableInteractionSource() }
    val motion = rememberCouiTouchMotion(true)
    val press = rememberCouiPressMotion()
    val (lightInput, light) = rememberCouiSpotlight(
        interactive = true,
        preset = SpotlightPreset.OpaqueSmall2,
        dark = dark,
        color = material.lightColor,
    )
    val contentLayer = rememberGraphicsLayer()
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(
        modifier = modifier
            .height(DetailPlayActionHeight)
            .fillMaxWidth()
            .onSizeChanged { size = it }
            .couiFloatingSurface(
                backdrop = backdrop,
                renderer = renderer,
                material = material,
                shadow = shadow,
                shape = CouiCapsuleShape,
                contentLayer = contentLayer,
                contourGlowEnabled = contour,
                surface = {
                    CouiFloatingSurface(
                        bounds = Rect(
                            Offset(motion.translationX.value, motion.translationY.value),
                            Size(size.width.toFloat(), size.height.toFloat()),
                        ),
                        scaleX = motion.scaleX.value + press.scale.value - 1f,
                        scaleY = motion.scaleY.value + press.scale.value - 1f,
                        cornerWeight = 1f,
                    )
                },
            ),
        propagateMinConstraints = true,
    ) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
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
                .couiButtonFeedback(dark, interaction, true)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = DetailPlayActionHorizontalPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            CouiPlayActionContent(text = text, color = contentColor)
        }
    }
}

@Composable
private fun CouiPlayActionContent(text: String, color: Color) {
    Icon(
        painter = painterResource(Res.drawable.player_ic_play),
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(DetailPlayActionIconSize),
    )
    Spacer(Modifier.width(6.dp))
    CouiText(
        text = text,
        kind = CouiTextKind.ItemTitle,
        color = color,
        maxLines = 1,
    )
}

@Composable
fun CouiDetailSecondaryActions(
    onMusic: () -> Unit,
    onCast: () -> Unit,
    onFollow: () -> Unit,
    collected: Boolean,
    onCollect: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = CouiTheme.isDark,
) {
    val tint = CouiPageDefaults.themeColors(dark).title
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DetailSecondaryActionSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiBareIconAction(
            iconRes = Res.drawable.ic_detail_music_player,
            contentDescription = stringResource(Res.string.detail_music_player),
            tint = tint,
            onClick = onMusic,
            dark = dark,
        )
        CouiBareIconAction(
            iconRes = Res.drawable.ic_detail_cast,
            contentDescription = stringResource(Res.string.common_cast),
            tint = tint,
            onClick = onCast,
            dark = dark,
        )
        CouiBareIconAction(
            iconRes = Res.drawable.ic_tab_following,
            contentDescription = stringResource(Res.string.tab_following),
            tint = tint,
            onClick = onFollow,
            dark = dark,
        )
        CouiBareIconAction(
            iconRes = if (collected) Res.drawable.ic_tab_collect_filled else Res.drawable.ic_tab_collect,
            contentDescription = stringResource(
                if (collected) Res.string.detail_uncollect else Res.string.detail_collect,
            ),
            tint = tint,
            onClick = onCollect,
            dark = dark,
        )
    }
}

@Composable
fun CouiBareIconAction(
    iconRes: DrawableResource,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dark: Boolean = CouiTheme.isDark,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(CouiBareIconTouchSize)
            .clip(CircleShape)
            .couiButtonFeedback(dark, interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(CouiBareIconGlyphSize),
        )
    }
}