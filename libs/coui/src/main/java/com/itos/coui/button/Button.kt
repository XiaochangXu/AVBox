package com.itos.coui.button

import android.graphics.Paint
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.effect.CouiContour
import com.itos.coui.effect.CouiContourStyle
import com.itos.coui.effect.CouiFloatingRenderer
import com.itos.coui.effect.CouiFloatingShadow
import com.itos.coui.effect.CouiFloatingSurface
import com.itos.coui.effect.LocalCouiContourGlowEnabled
import com.itos.coui.effect.SpotlightPreset
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.effect.couiFloatingSurface
import com.itos.coui.effect.rememberCouiSpotlight
import com.itos.coui.motion.couiPressMotion
import com.itos.coui.motion.couiTouchMotion
import com.itos.coui.motion.rememberCouiPressMotion
import com.itos.coui.motion.rememberCouiTouchMotion
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.ProvideCouiContent

/**
 * 可在页面中直接使用的 COUI 胶囊操作按钮，点击时调用 [onClick]。
 * 复用项目平滑胶囊（等宽高呈正圆）、按压形变、轮廓光与跟手光；内容槽 [content] 位于居中对齐的 `RowScope` 中，
 * 自动提供当前启用/禁用态内容色与 [CouiButtonDefaults.textStyle] 按钮排版（原生与 Material 3 主题均可直接放置
 * `com.itos.coui.icon.Icon`，文字可使用 `com.itos.coui.text.Text(text = ..., kind = CouiTextKind.Button)` 或读取
 * `LocalCouiContentColor`/`LocalCouiTextStyle`；启用 Material 3 适配时也可直接放置 Material 3 `Text`/`Icon`）。
 * 纯图标按钮请为内部图标提供无障碍描述，并可传 `contentPadding = PaddingValues(0.dp)` 以保持等宽高正圆且不挤压图标。
 *
 * 拖动位移越过系统触摸阈值后，按钮会主动接管移动以完成形变并阻止父级页面跟随滚动，同时取消本次点击；
 * 阈值内的轻触正常触发 [onClick]，按钮外空白区域仍可正常滚动页面。
 *
 * [backdrop] 为空时使用普通填色（API 31+，API 33+ 叠加轮廓光与跟手光）；
 * 传入不含本按钮的不透明兄弟背景源 [backdrop] 时，按钮自身启用原厂实时背景模糊材质（要求 API 34+，低版本抛出 `IllegalStateException`）：
 * `Primary` 按 [colors] 的表面色叠加强调模糊，`Secondary` 与 `Transparent` 使用原厂中性玻璃预设并按 [themeTint] 染色
 * （[themeTint] 传 `Color.Transparent` 可关闭染色，`Primary` 与无 [backdrop] 模式忽略），内容色始终由 [colors] 控制。
 */
@Composable
fun Button(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    enabled: Boolean = true,
    backdrop: CouiBackdrop? = null,
    dark: Boolean = CouiTheme.isDark,
    style: CouiButtonStyle = CouiButtonStyle.Secondary,
    themeTint: Color = CouiTheme.materialTintFor(dark),
    colors: CouiButtonColors = when (style) {
        CouiButtonStyle.Primary -> CouiButtonDefaults.primaryColors(dark)
        CouiButtonStyle.Secondary -> CouiButtonDefaults.secondaryColors(dark)
        CouiButtonStyle.Transparent -> CouiButtonDefaults.transparentColors(dark)
    },
    contentPadding: PaddingValues = CouiButtonDefaults.contentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    check(backdrop == null || Build.VERSION.SDK_INT >= 34) { "按钮背景模糊材质要求 Android 14 或更高版本" }
    if (backdrop != null && Build.VERSION.SDK_INT >= 34) {
        BackdropButtonContent(
            modifier = modifier,
            onClick = onClick,
            enabled = enabled,
            backdrop = backdrop,
            dark = dark,
            style = style,
            themeTint = themeTint,
            colors = colors,
            contentPadding = contentPadding,
            content = content,
        )
    } else {
        ButtonContent(
            modifier = modifier,
            onClick = onClick,
            enabled = enabled,
            dark = dark,
            style = style,
            material = false,
            colors = colors,
            consumeDrag = true,
            contentPadding = contentPadding,
            content = content,
        )
    }
}

/**
 * 胶囊文字按钮过渡重载；请改用带尾随 `content` 槽位的 [Button]。
 * [text] 不能为空白，否则在入口抛出 `IllegalArgumentException`。
 */
@Deprecated(
    message = "请改用带尾随 content 槽位的 Button；纯文字可在槽位中使用 com.itos.coui.text.Text(text = ..., kind = CouiTextKind.Button) 或 Material 3 Text。",
)
@Composable
fun Button(
    modifier: Modifier = Modifier,
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    backdrop: CouiBackdrop? = null,
    dark: Boolean = CouiTheme.isDark,
    style: CouiButtonStyle = CouiButtonStyle.Secondary,
    themeTint: Color = CouiTheme.materialTintFor(dark),
    colors: CouiButtonColors = when (style) {
        CouiButtonStyle.Primary -> CouiButtonDefaults.primaryColors(dark)
        CouiButtonStyle.Secondary -> CouiButtonDefaults.secondaryColors(dark)
        CouiButtonStyle.Transparent -> CouiButtonDefaults.transparentColors(dark)
    },
) {
    require(text.isNotBlank()) { "按钮文案不能为空" }
    Button(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        backdrop = backdrop,
        dark = dark,
        style = style,
        themeTint = themeTint,
        colors = colors,
    ) {
        Text(
            text = text,
            kind = CouiTextKind.Button,
            color = if (enabled) colors.content else colors.disabledContent,
        )
    }
}

/** 独立按钮的自身背景模糊材质路径（原厂 `mIsDrawMaterialEffect = false`），复用单主体 `couiFloatingSurface`。 */
@RequiresApi(34)
@Composable
private fun BackdropButtonContent(
    modifier: Modifier,
    onClick: () -> Unit,
    enabled: Boolean,
    backdrop: CouiBackdrop,
    dark: Boolean,
    style: CouiButtonStyle,
    themeTint: Color,
    colors: CouiButtonColors,
    contentPadding: PaddingValues,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val motion = rememberCouiTouchMotion(enabled)
    val press = rememberCouiPressMotion()
    val renderer = remember { CouiFloatingRenderer.standalone() }
    val contentLayer = rememberGraphicsLayer()
    val contourEnabled = LocalCouiContourGlowEnabled.current
    val shadow = remember { CouiFloatingShadow(0f, Color.Transparent, 0f, 0f, 0f, Color.Transparent, Rect.Zero, 0f) }
    val surfaceColor = if (enabled) colors.surface else colors.disabledSurface
    val material = remember(style, dark, enabled, surfaceColor, themeTint) {
        CouiButtonDefaults.material(style, dark, enabled, surfaceColor, themeTint)
    }
    val (lightInput, drawLight) = rememberCouiSpotlight(
        interactive = enabled,
        dark = dark,
        preset = buttonSpotlightPreset(style),
        cancelOnConsumedMove = false,
    )
    var bounds by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = CouiButtonDefaults.minHeight, minHeight = CouiButtonDefaults.minHeight)
            .onSizeChanged { bounds = it }
            .couiTouchMotion(motion, enabled, cancelOnConsumedMove = false, consumeDrag = true)
            .couiPressMotion(press, enabled, cancelOnConsumedMove = false)
            .then(lightInput)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .couiFloatingSurface(
                backdrop = backdrop,
                renderer = renderer,
                material = material,
                shadow = shadow,
                shape = CouiButtonDefaults.shape,
                contentLayer = contentLayer,
                contourGlowEnabled = contourEnabled,
                foregroundComposition = true,
                beforeContent = { clip ->
                    if (drawLight != null) {
                        withTransform({
                            translate(motion.translationX.value, motion.translationY.value)
                            scale(
                                motion.scaleX.value + press.scale.value - 1f,
                                motion.scaleY.value + press.scale.value - 1f,
                                center,
                            )
                        }) {
                            // 跟手光须直接混合在已绘制材质之上，不能写入透明 contentLayer。
                            clipPath(clip) { drawLight.invoke(this) }
                        }
                    }
                },
            ) {
                CouiFloatingSurface(
                    bounds = Rect(
                        Offset(motion.translationX.value, motion.translationY.value),
                        Size(bounds.width.toFloat(), bounds.height.toFloat()),
                    ),
                    scaleX = motion.scaleX.value + press.scale.value - 1f,
                    scaleY = motion.scaleY.value + press.scale.value - 1f,
                    cornerWeight = if (bounds.width == bounds.height) 2f else 1f,
                )
            },
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true,
    ) {
        Row(
            modifier = Modifier
                .drawWithContent { contentLayer.record { this@drawWithContent.drawContent() } }
                .couiButtonFeedback(dark, source, enabled, pressFeedback = false)
                .padding(contentPadding),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProvideCouiContent(
                color = if (enabled) colors.content else colors.disabledContent,
                textStyle = CouiButtonDefaults.textStyle(),
            ) {
                content()
            }
        }
    }
}

/**
 * 无自模糊的实色按钮及弹窗内操作按钮（原厂 `mIsDrawMaterialEffect = true`）。
 * [material] 为 true 时表示位于已开启模糊材质的弹窗内，关闭按压黑膜，要求 API 33+；
 * [consumeDrag] 仅在超高可滚动弹窗操作栏中为 false 以让渡给父级滚动。
 */
@Composable
internal fun ButtonContent(
    modifier: Modifier,
    onClick: () -> Unit,
    enabled: Boolean,
    dark: Boolean,
    style: CouiButtonStyle,
    material: Boolean,
    colors: CouiButtonColors,
    consumeDrag: Boolean,
    contentPadding: PaddingValues = CouiButtonDefaults.contentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    check(!material || Build.VERSION.SDK_INT >= 33) { "按钮模糊背景材质要求 Android 13 或更高版本" }
    val source = remember { MutableInteractionSource() }
    val motion = rememberCouiTouchMotion(enabled)
    val press = rememberCouiPressMotion()
    val yieldToParentScroll = !consumeDrag
    val (lightInput, drawLight) = rememberCouiSpotlight(
        interactive = enabled,
        dark = dark,
        preset = buttonSpotlightPreset(style),
        cancelOnConsumedMove = yieldToParentScroll,
    )
    Row(
        modifier = modifier
            .defaultMinSize(minWidth = CouiButtonDefaults.minHeight, minHeight = CouiButtonDefaults.minHeight)
            .graphicsLayer {
                scaleX = motion.scaleX.value + press.scale.value - 1f
                scaleY = motion.scaleY.value + press.scale.value - 1f
                translationX = motion.translationX.value
                translationY = motion.translationY.value
            }
            .couiTouchMotion(motion, enabled, cancelOnConsumedMove = yieldToParentScroll, consumeDrag = consumeDrag)
            .couiPressMotion(press, enabled, cancelOnConsumedMove = yieldToParentScroll)
            .then(lightInput)
            .clip(CouiButtonDefaults.shape)
            .drawWithContent {
                drawContent()
                drawLight?.invoke(this)
            }
            .buttonSurface(dark, enabled, if (enabled) colors.surface else colors.disabledSurface, style)
            .couiButtonFeedback(dark, source, enabled, pressFeedback = !material)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(contentPadding),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProvideCouiContent(
            color = if (enabled) colors.content else colors.disabledContent,
            textStyle = CouiButtonDefaults.textStyle(),
        ) {
            content()
        }
    }
}

private fun buttonSpotlightPreset(style: CouiButtonStyle): SpotlightPreset = when (style) {
    CouiButtonStyle.Primary -> SpotlightPreset.OpaqueMedium1
    CouiButtonStyle.Secondary -> SpotlightPreset.OpaqueMedium2
    CouiButtonStyle.Transparent -> SpotlightPreset.TransparentMedium1
}

/** 胶囊按钮表面与 API 33+ 轮廓光，复用公共轮廓后端（对应原厂 `TYPE_CONTENT_CAPSULE_4 / 5 / 6`）。 */
@Composable
private fun Modifier.buttonSurface(
    dark: Boolean,
    enabled: Boolean,
    surfaceColor: Color,
    style: CouiButtonStyle = CouiButtonStyle.Secondary,
): Modifier {
    val glow = LocalCouiContourGlowEnabled.current
    val contour = remember(glow) {
        if (glow && Build.VERSION.SDK_INT >= 33) CouiContour(style = CouiContourStyle.Button) else null
    }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    return drawWithContent {
        drawRect(surfaceColor)
        if (Build.VERSION.SDK_INT >= 33 && contour != null) {
            val alpha = when (style) {
                CouiButtonStyle.Primary -> if (dark) (if (enabled) .25f else .05f) else .3f
                CouiButtonStyle.Secondary -> if (dark) (if (enabled) .1f else .03f) else (if (enabled) .8f else .24f)
                CouiButtonStyle.Transparent -> if (dark) (if (enabled) .15f else .045f) else (if (enabled) .5f else .15f)
            }
            val inner = when (style) {
                CouiButtonStyle.Primary -> if (enabled) .1f else if (dark) .06f else .04f
                CouiButtonStyle.Secondary -> if (dark) .01f else .05f
                CouiButtonStyle.Transparent -> .01f
            }
            val lineWidthDp = if (style == CouiButtonStyle.Primary) 2.5f else 3f
            paint.shader = contour.shader(
                size,
                density,
                size.minDimension / 2f,
                if (size.width == size.height) 2f else 1f,
                Color.Transparent,
                inner,
                alpha,
                1f,
                lineWidthDp * density,
            )
            drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
        }
        drawContent()
    }
}
