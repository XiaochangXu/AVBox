package com.itos.coui.textfield

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.theme.CouiIcon
import com.itos.coui.theme.CouiTheme

private const val SelectorArrowDurationMillis = 400
private val SelectorArrowEasing = CubicBezierEasing(0.133f, 0f, 0.3f, 1f)

/** 对应联系人 17.31.6 `pb_ic_expander_minimized`（24dp 画布内居中实心倒三角）。 */
private val SelectorArrow: ImageVector = ImageVector.Builder(
    name = "CouiTextFieldSelectorArrow",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).addPath(
    pathData = PathParser().parsePathString(
        "M8.5321,10L15.4679,10C15.7618,10 16,10.2242 16,10.5007C16,10.6145 15.9588,10.7249 15.8832,10.8138" +
            "L12.5191,14.7654C12.2895,15.0352 11.8709,15.0787 11.5842,14.8626C11.546,14.8338 11.5114,14.8013" +
            " 11.4809,14.7654L8.1168,10.8138C7.9331,10.5979 7.9701,10.2828 8.1995,10.1099C8.2938,10.0388" +
            " 8.4112,10 8.5321,10Z",
    ).toNodes(),
    fill = SolidColor(Color.Black),
    pathFillType = PathFillType.EvenOdd,
).build()

/**
 * 位于 [TextField] `prefix` 槽位内的轻量下拉触发器：标签文案 + 旋转倒三角 + 可选竖向分隔线。
 *
 * 整块标签与倒三角共享点击触发，按压与展开态圆形遮罩仅绘制在倒三角图标上（与联系人 17.31.6
 * `SpinnerView` 的 `pb_bg_click_icon_ripple` 一致）。本组件不绑定弹窗或背景采样；
 * 宿主可在外层 `Box` 中配合 [com.itos.coui.menu.Menu] 与
 * `rememberCouiMenuAnchor(CouiPageDefaults.horizontalMargin)` 装配。
 */
@Composable
fun TextFieldSelector(
    modifier: Modifier = Modifier,
    text: String,
    expanded: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    showDivider: Boolean = true,
    dark: Boolean = CouiTheme.isDark,
    colors: CouiTextFieldColors = CouiTextFieldDefaults.colors(dark),
    textStyle: TextStyle = TextStyle.Default,
) {
    val source = remember { MutableInteractionSource() }
    val resolvedStyle = CouiTextFieldDefaults.textStyle().merge(textStyle)
    val indicatorColor = if (enabled) CouiTextFieldDefaults.selectorIndicatorColor(dark) else colors.disabled
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(SelectorArrowDurationMillis, easing = SelectorArrowEasing),
        label = "couiTextFieldSelectorArrow",
    )
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = CouiTextFieldDefaults.minHeight)
                .clickable(
                    interactionSource = source,
                    indication = null,
                    enabled = enabled,
                    role = Role.DropdownList,
                    onClick = onClick,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = text,
                modifier = Modifier.widthIn(
                    min = CouiTextFieldDefaults.selectorMinWidth,
                    max = CouiTextFieldDefaults.selectorMaxWidth,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = resolvedStyle.copy(color = if (enabled) colors.text else colors.disabled),
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .couiButtonFeedback(dark, source, enabled, hoverLocked = expanded),
                contentAlignment = Alignment.Center,
            ) {
                CouiIcon(
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer { rotationZ = arrowRotation },
                    imageVector = SelectorArrow,
                    contentDescription = null,
                    tint = indicatorColor,
                )
            }
        }
        if (showDivider) {
            Spacer(
                modifier = Modifier
                    .size(
                        width = CouiTextFieldDefaults.selectorDividerWidth,
                        height = CouiTextFieldDefaults.selectorDividerHeight,
                    )
                    .background(indicatorColor),
            )
        }
    }
}
