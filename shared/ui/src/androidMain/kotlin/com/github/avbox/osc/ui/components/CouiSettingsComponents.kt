package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogColors
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.input.CouiHapticFeedback
import com.itos.coui.input.performCouiHapticFeedback
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider
import com.itos.coui.layout.Item
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.radiobutton.CouiRadioButtonDefaults
import com.itos.coui.radiobutton.RadioButton
import com.itos.coui.shape.CouiShape
import com.itos.coui.sheet.CouiSheetDefaults
import com.itos.coui.sheet.CouiSheetOrientation
import com.itos.coui.slider.CouiSliderDefaults
import com.itos.coui.slider.Slider
import com.itos.coui.switch.CouiSwitchDefaults
import com.itos.coui.switch.Switch
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private val CouiSettingsTextStart = 56.dp

val CouiCardShape = CouiShape(24.dp, 2.5f)

@Immutable
private class CouiEdgeRoundedShape(private val top: Boolean) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return RectangleShape.createOutline(size, layoutDirection, density)
        }
        val radiusPx = with(density) { CouiCardShape.radius.toPx() }.coerceAtMost(size.height)
        val outline = CouiCardShape.createOutline(
            Size(size.width, size.height + radiusPx),
            layoutDirection,
            density,
        )
        if (outline !is Outline.Generic) return outline
        if (!top) outline.path.translate(Offset(0f, -radiusPx))
        return outline
    }
}

private val CouiGroupTopShape: Shape = CouiEdgeRoundedShape(top = true)

private val CouiGroupBottomShape: Shape = CouiEdgeRoundedShape(top = false)

private val CouiSettingsValueMaxWidth = 162.dp

@Composable
fun couiSettingsPageColors(dark: Boolean = CouiTheme.isDark): CouiPageColors =
    CouiPageDefaults.themeColors(dark)

@Composable
fun couiSheetColors(dark: Boolean = CouiTheme.isDark): CouiDialogColors {
    val colors = CouiDialogDefaults.themeColors(dark)
    return if (dark) colors else colors.copy(surface = CouiPageDefaults.themeColors(dark).background)
}

@Composable
fun couiSheetMaterial(
    orientation: CouiSheetOrientation,
    dark: Boolean = CouiTheme.isDark,
    backdrop: CouiBackdrop? = rememberCouiWindowBackdrop(),
): CouiDialogMaterial? =
    if (orientation == CouiSheetOrientation.End) null
    else if (CouiDialogDefaults.isMaterialSupported() && backdrop != null) CouiSheetDefaults.material(dark) else null

@Composable
fun couiSelectableChipContainer(dark: Boolean = CouiTheme.isDark): Color =
    if (dark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.08f)

@Composable
fun CouiSheetSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    dark: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
) {
    val colors = couiSettingsPageColors(dark)
    Box(
        modifier = modifier
            .height(height)
            .clip(CouiCardShape)
            .background(colors.card)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = CouiIcons.Outlined.Search,
                contentDescription = null,
                tint = colors.disabled,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) {
                    CouiText(
                        text = hint,
                        kind = CouiTextKind.ItemSummary,
                        color = colors.disabled,
                        maxLines = 1,
                    )
                }
                HoistedBasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LocalCouiTextStyle.current.copy(color = colors.title),
                    cursorBrush = SolidColor(colors.accent),
                )
            }
        }
    }
}

@Composable
fun CouiSheetSearchAction(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
) {
    val colors = couiSettingsPageColors(CouiTheme.isDark)
    Box(
        modifier = modifier
            .size(size)
            .clip(CouiCardShape)
            .background(colors.card)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CouiIcons.Outlined.Search,
            contentDescription = contentDescription,
            tint = colors.summary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun CouiSettingsGroup(
    title: String?,
    modifier: Modifier = Modifier,
    footer: String? = null,
    colors: CouiPageColors = couiSettingsPageColors(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val topSpacing = if (title.isNullOrEmpty()) CouiPageDefaults.groupSpacing else CouiPageDefaults.categoryTopSpacing
    Column(modifier.fillMaxWidth().padding(top = topSpacing)) {
        if (!title.isNullOrEmpty()) {
            Row(
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp).heightIn(min = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiText(
                    text = title,
                    kind = CouiTextKind.GroupTitle,
                    color = colors.summary,
                    modifier = Modifier.weight(1f).semantics { heading() },
                    textAlign = TextAlign.Start,
                )
            }
        }
        Column(
            modifier = Modifier
                .padding(horizontal = CouiPageDefaults.horizontalMargin)
                .fillMaxWidth()
                .clip(CouiCardShape)
                .background(colors.card),
            content = content,
        )
        if (!footer.isNullOrEmpty()) {
            CouiText(
                text = footer,
                kind = CouiTextKind.GroupFooter,
                color = colors.summary,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun CouiSettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueText: String? = null,
    enabled: Boolean = true,
    leadingIconRes: DrawableResource? = null,
    leadingIconTint: Color? = null,
    showChevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    pressFeedback: Boolean = true,
) {
    val colors = CouiPageDefaults.themeColors()
    val externalInteraction = !pressFeedback && onClick != null
    Item(
        modifier = if (externalInteraction) {
            val dark = CouiTheme.isDark
            val source = remember { MutableInteractionSource() }
            modifier
                .couiButtonFeedback(dark, source, enabled, pressFeedback = false, list = true)
                .clickable(source, null, enabled, role = Role.Button) { onClick() }
        } else {
            modifier
        },
        icon = couiLeadingIcon(leadingIconRes, enabled, colors, leadingIconTint),
        summary = subtitle?.let { couiSummarySlot(it, enabled, colors) },
        onClick = if (externalInteraction) null else onClick,
        enabled = enabled,
        title = couiTitleSlot(title, enabled, colors),
        trailing = {
            if (valueText != null) {
                CouiItemValue(valueText, enabled, colors)
            }
            trailing?.invoke()
            if (showChevron) {
                Icon(
                    imageVector = CouiIcons.Filled.Next,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp).size(width = 12.dp, height = 24.dp),
                    tint = colors.disabled,
                )
            }
        },
    )
}

@Composable
fun CouiSettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    leadingIconRes: DrawableResource? = null,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    val view = LocalView.current
    Item(
        modifier = modifier
            .couiButtonFeedback(dark, source, enabled, list = true)
            .toggleable(checked, source, null, enabled, Role.Switch) { target ->
                view.performCouiHapticFeedback(CouiHapticFeedback.Switch)
                onCheckedChange(target)
            },
        icon = couiLeadingIcon(leadingIconRes, enabled, colors),
        summary = subtitle?.let { couiSummarySlot(it, enabled, colors) },
        enabled = enabled,
        title = couiTitleSlot(title, enabled, colors),
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                dark = dark,
                colors = CouiSwitchDefaults.colors(colors.accent, dark),
                enabled = enabled,
                interactionSource = source,
                onDragCheckedChange = onCheckedChange,
            )
        },
    )
}

@Composable
fun CouiSettingsOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    Item(
        modifier = modifier
            .couiButtonFeedback(dark, source, enabled, list = true)
            .combinedClickable(
                interactionSource = source,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        enabled = enabled,
        title = {
            CouiText(
                text = title,
                kind = CouiTextKind.ItemTitle,
                color = when {
                    !enabled -> colors.disabled
                    selected -> colors.accent
                    else -> colors.title
                },
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        summary = summary?.let { text ->
            {
                CouiText(
                    text = text,
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    textAlign = TextAlign.Start,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        trailing = {
            RadioButton(
                selected = selected,
                enabled = enabled,
                colors = CouiRadioButtonDefaults.colors(colors.accent, dark),
            )
        },
    )
}

@Composable
fun CouiSettingsSliderRow(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    valueText: String? = null,
    leadingIconRes: DrawableResource? = null,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors(dark)
    Column(modifier = modifier.fillMaxWidth()) {
        Item(
            icon = couiLeadingIcon(leadingIconRes, true, colors),
            title = couiTitleSlot(title, true, colors),
            trailing = {
                if (valueText != null) {
                    CouiItemValue(valueText, true, colors)
                }
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiPageDefaults.rowPadding)
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Slider(
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = title },
                value = value,
                onValueChange = onValueChange,
                dark = dark,
                colors = CouiSliderDefaults.colors(colors.accent, dark, true),
                valueRange = valueRange,
                steps = steps,
                showTickMarks = steps > 0,
                onValueChangeFinished = onValueChangeFinished,
            )
        }
    }
}

@Composable
fun CouiSettingsOptionMenuRow(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minHeight: Dp? = null,
    subtitle: String? = null,
    valueText: String? = null,
    enabled: Boolean = true,
    leadingIconRes: DrawableResource? = null,
    leadingIconTint: Color? = null,
) {
    val dark = CouiTheme.isDark
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    val anchor = rememberCouiMenuAnchor()
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Item(
            modifier = Modifier
                .heightIn(min = minHeight ?: 0.dp)
                .couiMenuAnchor(anchor)
                .couiButtonFeedback(dark, source, enabled, pressFeedback = !expanded, list = true, hoverLocked = expanded)
                .clickable(source, null, enabled, role = Role.Button) {
                    anchor.open { expanded = true }
                },
            icon = couiLeadingIcon(leadingIconRes, enabled, colors, leadingIconTint),
            summary = subtitle?.let { couiSummarySlot(it, enabled, colors) },
            enabled = enabled,
            title = couiTitleSlot(title, enabled, colors),
            trailing = {
                if (valueText != null) {
                    CouiItemValue(valueText, enabled, colors)
                }
                Icon(
                    imageVector = CouiIcons.Outlined.Popup,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp).size(width = 14.dp, height = 24.dp),
                    tint = colors.disabled,
                )
            },
        )
        Menu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            items = options.mapIndexed { index, option ->
                CouiMenuItem(index, option, selected = index == selectedIndex)
            },
            onItemClick = { item ->
                expanded = false
                onSelect(item.value)
            },
            anchor = anchor,
        )
    }
}

@Composable
fun CouiSettingsDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = CouiSettingsTextStart,
    endIndent: Dp = CouiPageDefaults.rowPadding,
) {
    Divider(modifier = modifier, startIndent = startIndent, endIndent = endIndent)
}

private fun couiLeadingIcon(
    res: DrawableResource?,
    enabled: Boolean,
    colors: CouiPageColors,
    tint: Color? = null,
): (@Composable () -> Unit)? = res?.let { drawable ->
    @Composable {
        Icon(
            painter = painterResource(drawable),
            contentDescription = null,
            modifier = Modifier.size(CouiPageDefaults.iconSize),
            tint = if (enabled) tint ?: colors.summary else colors.disabled,
        )
    }
}

private fun couiTitleSlot(
    text: String,
    enabled: Boolean,
    colors: CouiPageColors,
): @Composable () -> Unit = {
    CouiText(
        text = text,
        kind = CouiTextKind.ItemTitle,
        color = if (enabled) colors.title else colors.disabled,
        textAlign = TextAlign.Start,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun couiSummarySlot(
    text: String,
    enabled: Boolean,
    colors: CouiPageColors,
): @Composable () -> Unit = {
    CouiText(
        text = text,
        kind = CouiTextKind.ItemSummary,
        color = if (enabled) colors.summary else colors.disabled,
        textAlign = TextAlign.Start,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun CouiItemValue(
    text: String,
    enabled: Boolean,
    colors: CouiPageColors,
) {
    CouiText(
        modifier = Modifier
            .padding(start = 16.dp)
            .widthIn(max = CouiSettingsValueMaxWidth),
        text = text,
        kind = CouiTextKind.ItemValue,
        color = if (enabled) colors.summary else colors.disabled,
        textAlign = TextAlign.End,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}