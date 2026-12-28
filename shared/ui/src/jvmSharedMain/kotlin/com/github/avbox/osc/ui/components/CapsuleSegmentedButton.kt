package com.github.avbox.osc.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.theme.PressMorphCornerRadius

private val TrackShape = RoundedCornerShape(percent = 50)

private val CapsuleToggleShapes = ToggleButtonShapes(
    shape = TrackShape,
    pressedShape = TrackShape,
    checkedShape = TrackShape,
)

private val PressMorphCapsuleShapes = ToggleButtonShapes(
    shape = TrackShape,
    pressedShape = RoundedCornerShape(PressMorphCornerRadius),
    checkedShape = TrackShape,
)

private val TrackPadding = 4.dp

private val TrackSegmentSpacing = 4.dp

private val TrackContentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)

private val SeparatedSegmentSpacing = 8.dp

private val SeparatedContentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun <T> CapsuleSegmentedButton(
    options: List<SegmentOption<T>>,
    selectedValue: T,
    onOptionSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    style: SegmentStyle = SegmentStyle.Connected,
    containerColor: Color = Color.Unspecified,
    pressMorph: Boolean = false,
    equalWidth: Boolean = true,
    enabled: Boolean = true,
) {
    val selectedIndex = options.indexOfFirst { it.value == selectedValue }.coerceAtLeast(0)
    val container = if (containerColor == Color.Unspecified) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        containerColor
    }

    if (style == SegmentStyle.Track) {
        Surface(
            modifier = modifier,
            shape = TrackShape,
            color = container,
        ) {
            Row(
                modifier = Modifier.padding(TrackPadding),
                horizontalArrangement = Arrangement.spacedBy(TrackSegmentSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                options.forEachIndexed { index, option ->
                    CapsuleToggleButton(
                        option = option,
                        checked = selectedIndex == index,
                        onCheckedChange = { onOptionSelected(option.value) },
                        index = index,
                        count = options.size,
                        style = style,
                        pressMorph = pressMorph,
                        enabled = enabled,
                        modifier = if (equalWidth) Modifier.weight(1f) else Modifier,
                    )
                }
            }
        }
        return
    }

    if (style == SegmentStyle.Separated) {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(SeparatedSegmentSpacing),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEachIndexed { index, option ->
                CapsuleToggleButton(
                    option = option,
                    checked = selectedIndex == index,
                    onCheckedChange = { onOptionSelected(option.value) },
                    index = index,
                    count = options.size,
                    style = style,
                    containerColor = container,
                    pressMorph = pressMorph,
                    enabled = enabled,
                    modifier = if (equalWidth) Modifier.weight(1f) else Modifier,
                )
            }
        }
        return
    }

    ButtonGroup(
        overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val optionIcon = option.icon
            val optionIconPainter = option.iconPainter
            customItem(
                buttonGroupContent = {
                    CapsuleToggleButton(
                        option = option,
                        checked = selectedIndex == index,
                        onCheckedChange = { onOptionSelected(option.value) },
                        index = index,
                        count = options.size,
                        style = style,
                        containerColor = container,
                        pressMorph = pressMorph,
                        enabled = enabled,
                        modifier = if (equalWidth) Modifier.weight(1f) else Modifier,
                    )
                },
                menuContent = { menuState ->
                    DropdownMenuItem(
                        text = { Text(text = option.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        onClick = {
                            onOptionSelected(option.value)
                            menuState.dismiss()
                        },
                        enabled = enabled,
                        leadingIcon = when {
                            optionIcon != null -> {
                                { Icon(imageVector = optionIcon, contentDescription = null) }
                            }

                            optionIconPainter != null -> {
                                { Icon(painter = optionIconPainter, contentDescription = null) }
                            }

                            else -> null
                        },
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> CapsuleToggleButton(
    option: SegmentOption<T>,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    style: SegmentStyle,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    pressMorph: Boolean = false,
    enabled: Boolean = true,
) {
    CapsuleSegmentToggle(
        checked = checked,
        onCheckedChange = onCheckedChange,
        index = index,
        count = count,
        style = style,
        modifier = modifier,
        containerColor = containerColor,
        pressMorph = pressMorph,
        enabled = enabled,
    ) {
        SegmentContent(
            option = option,
            badgeStyle = if (style == SegmentStyle.Track) {
                MaterialTheme.typography.labelSmall
            } else {
                MaterialTheme.typography.bodySmall
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CapsuleSegmentToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    style: SegmentStyle,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    checkedContainerColor: Color? = null,
    checkedContentColor: Color? = null,
    pressMorph: Boolean = false,
    enabled: Boolean = true,
    role: Role = Role.RadioButton,
    content: @Composable () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow),
        label = "capsuleScale",
    )

    val segmentModifier = modifier
        .semantics { this.role = role }
        .scale(scale)

    when (style) {
        SegmentStyle.Track -> ToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = segmentModifier,
            enabled = enabled,
            shapes = if (pressMorph) PressMorphCapsuleShapes else CapsuleToggleShapes,
            colors = ToggleButtonDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceBright,
                contentColor = contentColor,
            ),
            elevation = null,
            contentPadding = TrackContentPadding,
            interactionSource = interactionSource,
        ) {
            content()
        }

        SegmentStyle.Separated -> ToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = segmentModifier,
            enabled = enabled,
            shapes = if (pressMorph) PressMorphCapsuleShapes else CapsuleToggleShapes,
            colors = ToggleButtonDefaults.colors(containerColor = containerColor, contentColor = contentColor),
            contentPadding = SeparatedContentPadding,
            interactionSource = interactionSource,
        ) {
            content()
        }

        SegmentStyle.Connected -> ToggleButton(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = segmentModifier,
            enabled = enabled,
            shapes = if (pressMorph) {
                val base = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
                ToggleButtonShapes(
                    shape = base.shape,
                    pressedShape = RoundedCornerShape(PressMorphCornerRadius),
                    checkedShape = base.checkedShape,
                )
            } else {
                when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
            },
            colors = if (checkedContainerColor == null && checkedContentColor == null) {
                ToggleButtonDefaults.colors(containerColor = containerColor, contentColor = contentColor)
            } else {
                ToggleButtonDefaults.colors(
                    containerColor = containerColor,
                    contentColor = contentColor,
                    checkedContainerColor = checkedContainerColor ?: containerColor,
                    checkedContentColor = checkedContentColor ?: contentColor,
                )
            },
            interactionSource = interactionSource,
        ) {
            content()
        }
    }
}

@Composable
private fun <T> SegmentContent(option: SegmentOption<T>, badgeStyle: TextStyle) {
    if (option.icon != null) {
        Icon(imageVector = option.icon, contentDescription = null)
        Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
    } else if (option.iconPainter != null) {
        Icon(painter = option.iconPainter, contentDescription = null)
        Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = option.label, overflow = TextOverflow.Ellipsis, maxLines = 1)
        option.badge?.let { badge ->
            Text(
                text = badge,
                style = badgeStyle,
                color = LocalContentColor.current.copy(alpha = 0.75f),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
            )
        }
    }
}
