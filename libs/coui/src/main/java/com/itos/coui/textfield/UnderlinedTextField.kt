package com.itos.coui.textfield

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.toTextFieldBuffer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.R
import com.itos.coui.dialog.DialogText
import com.itos.coui.dialog.DialogTextKind
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.theme.CouiTheme

/**
 * 带焦点下划线、可选前置图标、尾部清除按钮、输入计数与自定义尾部槽位（如密码显隐按钮）的输入框，
 * 默认对齐原厂 `COUIInputView` / `COUIInputPreference` 的 `15sp`（`couiTextBodyL`）正文排版与主题配色。
 * 宿主持有文本值、[counter] 文案及 [counterIsError] 错误状态，所在页面或弹层负责键盘避让。
 *
 * [autoFocus] 在启用且非只读、所属窗口获焦后请求焦点并显示键盘（同一页面至多开启一处）；点击输入行留白同样可聚焦。
 * [minLines] 与 [maxLines] 须满足 `minLines > 0` 且 `maxLines >= minLines`，否则在入口抛出 `IllegalArgumentException`。
 * 两者均为 `1` 时自动单行横向滚动；任一大于 `1` 自动多行撑高并在超出 [maxLines] 后内部滚动，右侧槽位沿用原厂 `COUIInputView` 保持垂直居中。
 * [leading] 位于左侧并与输入区留出 `16.dp` 间距，底部下划线仅从输入区起边开始绘制，不延伸至前置图标下方。
 * [title] 为可选静态顶部小标题（`16sp` Medium，点击标题同样可聚焦输入框，禁用时自动切换禁用色）；传入非空 [title] 且省略 [contentPadding] 时
 * 自动使用 [CouiTextFieldDefaults.titledContentPadding]（上 `10.dp`、标题与输入区间距 `4.dp`、下 `11.dp`），否则使用 [CouiTextFieldDefaults.underlinedContentPadding]
 * （水平 `16.dp`、垂直 `15.dp`），底部下划线绘制在水平内边距之内。
 * 清除按钮在 [clearable] 为 true 且启用、非只读、获焦、内容非空时显示，点击后通过 [onValueChange] 回调空字符串并保留焦点。
 * [trailing] 位于清除按钮之后（对应原厂密码显隐或自定义尾部图标），与计数、清除按钮共用输入区底部焦点下划线。
 * [textStyle] 合并覆盖默认 `15sp` 正文排版，文字颜色始终由 [colors] 控制。
 * [placeholder] 按 [visualTransformation] 变换后的可见文本判断空态，受 [maxLines] 限制并写入编辑节点无障碍提示。
 * `enabled = false` 时停止输入、释放已有焦点、收起键盘并改用禁用色；`readOnly = true` 仍可聚焦、选择与复制。
 * [clearContentDescription] 默认使用库内本地化文案，[clearable] 为 true 且显式传入空白串时抛出 `IllegalArgumentException`。
 */
@Composable
fun UnderlinedTextField(
    modifier: Modifier = Modifier,
    value: String,
    onValueChange: (String) -> Unit,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    autoFocus: Boolean = false,
    clearable: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = minLines,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: MutableInteractionSource? = null,
    dark: Boolean = CouiTheme.isDark,
    colors: CouiUnderlinedTextFieldColors = CouiTextFieldDefaults.underlinedColors(dark),
    contentPadding: PaddingValues? = null,
    textStyle: TextStyle = TextStyle.Default,
    title: String? = null,
    placeholder: String? = null,
    counter: String? = null,
    counterIsError: Boolean = false,
    clearContentDescription: String = stringResource(R.string.coui_textfield_clear),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    require(minLines > 0) { "minLines 必须大于 0，当前为 $minLines" }
    require(maxLines >= minLines) { "maxLines ($maxLines) 不能小于 minLines ($minLines)" }
    require(!clearable || clearContentDescription.isNotBlank()) { "清除按钮的无障碍描述不能为空" }
    val resolvedStyle = CouiTextFieldDefaults.inputTextStyle().merge(textStyle)
    val singleLine = minLines == 1 && maxLines == 1
    val visibleTextIsEmpty = if (visualTransformation == VisualTransformation.None) {
        value.isEmpty()
    } else {
        remember(value, visualTransformation) {
            visualTransformation.filter(AnnotatedString(value)).text.isEmpty()
        }
    }
    UnderlinedTextFieldHost(
        modifier = modifier,
        hasRawText = value.isNotEmpty(),
        visibleTextIsEmpty = visibleTextIsEmpty,
        onClear = { onValueChange("") },
        enabled = enabled,
        readOnly = readOnly,
        autoFocus = autoFocus,
        clearable = clearable,
        singleLine = singleLine,
        maxPlaceholderLines = maxLines,
        colors = colors,
        contentPadding = contentPadding,
        textStyle = resolvedStyle,
        title = title,
        placeholder = placeholder,
        counter = counter,
        counterIsError = counterIsError,
        clearContentDescription = clearContentDescription,
        dimWhenDisabled = true,
        leading = leading,
        trailing = trailing,
    ) { fieldModifier, style, decoration ->
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = fieldModifier,
            enabled = enabled,
            readOnly = readOnly,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = visualTransformation,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(colors.cursor),
            decorationBox = decoration,
        )
    }
}

/**
 * 同一外观的宿主状态重载：编辑事务、选区、光标与撤销栈由 [state] 持有，组件不复制文本。
 * [minLines] 与 [maxLines] 与值回调重载保持同一契约；[inputTransformation] 与 [outputTransformation] 直接交给 Foundation；
 * 清除操作直接编辑 [state]，不经过 [inputTransformation] 并保留焦点。占位提示空态按 [outputTransformation] 变换后的可见文本判定。
 */
@Composable
fun UnderlinedTextField(
    modifier: Modifier = Modifier,
    state: TextFieldState,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    autoFocus: Boolean = false,
    clearable: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = minLines,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    inputTransformation: InputTransformation? = null,
    outputTransformation: OutputTransformation? = null,
    interactionSource: MutableInteractionSource? = null,
    dark: Boolean = CouiTheme.isDark,
    colors: CouiUnderlinedTextFieldColors = CouiTextFieldDefaults.underlinedColors(dark),
    contentPadding: PaddingValues? = null,
    textStyle: TextStyle = TextStyle.Default,
    title: String? = null,
    placeholder: String? = null,
    counter: String? = null,
    counterIsError: Boolean = false,
    clearContentDescription: String = stringResource(R.string.coui_textfield_clear),
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    UnderlinedTextFieldStateCore(
        modifier = modifier,
        state = state,
        enabled = enabled,
        readOnly = readOnly,
        autoFocus = autoFocus,
        clearable = clearable,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        inputTransformation = inputTransformation,
        outputTransformation = outputTransformation,
        interactionSource = interactionSource,
        colors = colors,
        contentPadding = contentPadding,
        textStyle = textStyle,
        title = title,
        placeholder = placeholder,
        counter = counter,
        counterIsError = counterIsError,
        clearContentDescription = clearContentDescription,
        dimWhenDisabled = true,
        leading = leading,
        trailing = trailing,
    )
}

/** 供 InputDialog 复用的内部桥接：弹窗退场期停用交互但不闪变禁用文字色。 */
@Composable
internal fun UnderlinedTextFieldStateCore(
    modifier: Modifier,
    state: TextFieldState,
    enabled: Boolean,
    readOnly: Boolean,
    autoFocus: Boolean,
    clearable: Boolean,
    minLines: Int,
    maxLines: Int,
    keyboardOptions: KeyboardOptions,
    onKeyboardAction: KeyboardActionHandler?,
    inputTransformation: InputTransformation?,
    outputTransformation: OutputTransformation?,
    interactionSource: MutableInteractionSource?,
    colors: CouiUnderlinedTextFieldColors,
    contentPadding: PaddingValues?,
    textStyle: TextStyle,
    title: String?,
    placeholder: String?,
    counter: String?,
    counterIsError: Boolean,
    clearContentDescription: String,
    dimWhenDisabled: Boolean,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
) {
    require(minLines > 0) { "minLines 必须大于 0，当前为 $minLines" }
    require(maxLines >= minLines) { "maxLines ($maxLines) 不能小于 minLines ($minLines)" }
    require(!clearable || clearContentDescription.isNotBlank()) { "清除按钮的无障碍描述不能为空" }
    val resolvedStyle = CouiTextFieldDefaults.inputTextStyle().merge(textStyle)
    val singleLine = minLines == 1 && maxLines == 1
    val lineLimits = if (singleLine) {
        TextFieldLineLimits.SingleLine
    } else {
        TextFieldLineLimits.MultiLine(minHeightInLines = minLines, maxHeightInLines = maxLines)
    }
    val visibleTextIsEmpty = if (outputTransformation == null) {
        state.text.isEmpty()
    } else {
        remember(state.text, outputTransformation) {
            val buffer = state.toTextFieldBuffer()
            with(outputTransformation) { buffer.transformOutput() }
            buffer.length == 0
        }
    }
    UnderlinedTextFieldHost(
        modifier = modifier,
        hasRawText = state.text.isNotEmpty(),
        visibleTextIsEmpty = visibleTextIsEmpty,
        onClear = { state.edit { replace(0, length, "") } },
        enabled = enabled,
        readOnly = readOnly,
        autoFocus = autoFocus,
        clearable = clearable,
        singleLine = singleLine,
        maxPlaceholderLines = maxLines,
        colors = colors,
        contentPadding = contentPadding,
        textStyle = resolvedStyle,
        title = title,
        placeholder = placeholder,
        counter = counter,
        counterIsError = counterIsError,
        clearContentDescription = clearContentDescription,
        dimWhenDisabled = dimWhenDisabled,
        leading = leading,
        trailing = trailing,
    ) { fieldModifier, style, decoration ->
        BasicTextField(
            state = state,
            modifier = fieldModifier,
            enabled = enabled,
            readOnly = readOnly,
            inputTransformation = inputTransformation,
            textStyle = style,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            lineLimits = lineLimits,
            interactionSource = interactionSource,
            cursorBrush = SolidColor(colors.cursor),
            outputTransformation = outputTransformation,
            decorator = { inner -> decoration(inner) },
        )
    }
}

/** 来自 SingleInput 布局、COUIInputView、COUICardSingleInputView、Widget.COUI.InputPreference 与 COUIEditText。 */
private object UnderlinedTextFieldDefaults {
    val textMinHeight = 22.dp
    // 对应 coui_single_input_card_view header_container marginEnd 与录音分组页前置图标到输入区间距。
    val leadingSpacing = CouiPageDefaults.iconSpacing
    val buttonSpacing = 8.dp
    val clearSize = 22.dp
    // 在 52dp 行高内将清除按钮的点击区垂直扩至 48dp，同时保持图标视觉位置不变。
    val maxClearTouchVerticalPadding = 13.dp
    val clearTouchStartPadding = 4.dp
    val clearTouchEndPadding = 4.dp
    val strokeWidth = 0.33000004.dp
    val focusedStrokeWidth = 1.dp
    const val focusDuration = 250
    val focusEasing = CubicBezierEasing(0f, 0f, .1f, 1f)
}

@Composable
private fun UnderlinedTextFieldHost(
    modifier: Modifier,
    hasRawText: Boolean,
    visibleTextIsEmpty: Boolean,
    onClear: () -> Unit,
    enabled: Boolean,
    readOnly: Boolean,
    autoFocus: Boolean,
    clearable: Boolean,
    singleLine: Boolean,
    maxPlaceholderLines: Int,
    colors: CouiUnderlinedTextFieldColors,
    contentPadding: PaddingValues?,
    textStyle: TextStyle,
    title: String?,
    placeholder: String?,
    counter: String?,
    counterIsError: Boolean,
    clearContentDescription: String,
    dimWhenDisabled: Boolean,
    leading: (@Composable () -> Unit)?,
    trailing: (@Composable () -> Unit)?,
    editor: @Composable (Modifier, TextStyle, @Composable (@Composable () -> Unit) -> Unit) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val direction = LocalLayoutDirection.current
    var focused by remember { mutableStateOf(false) }
    val focusLine = remember { Animatable(0f) }
    val resolvedTitle = title?.takeIf { it.isNotEmpty() }
    val hint = placeholder?.takeIf { it.isNotEmpty() }
    val dimmed = !enabled && dimWhenDisabled
    val textColor = if (dimmed) colors.disabled else colors.text
    val placeholderColor = if (dimmed) colors.disabled else colors.placeholder
    val counterColor = when {
        dimmed -> colors.disabled
        counterIsError -> colors.errorCounter
        else -> colors.counter
    }
    val style = textStyle.copy(color = textColor, textAlign = TextAlign.Start)
    val resolvedTitleStyle = if (resolvedTitle != null) {
        CouiTextFieldDefaults.titleStyle().copy(color = textColor, textAlign = TextAlign.Start)
    } else {
        null
    }
    val resolvedPadding = contentPadding
        ?: if (resolvedTitle == null) CouiTextFieldDefaults.underlinedContentPadding else CouiTextFieldDefaults.titledContentPadding
    val topPadding = resolvedPadding.calculateTopPadding()
    val bottomPadding = resolvedPadding.calculateBottomPadding()
    val symmetricVertical = minOf(topPadding, bottomPadding)
    val clearVerticalTouch = ((symmetricVertical * 2 + UnderlinedTextFieldDefaults.textMinHeight - UnderlinedTextFieldDefaults.clearSize) / 2)
        .coerceIn(0.dp, UnderlinedTextFieldDefaults.maxClearTouchVerticalPadding)
    TextFieldFocusEffects(enabled, readOnly, autoFocus, focused, focusRequester)
    LaunchedEffect(enabled, focused) {
        focusLine.snapTo(0f)
        if (enabled && focused) {
            focusLine.animateTo(
                1f,
                tween(UnderlinedTextFieldDefaults.focusDuration, easing = UnderlinedTextFieldDefaults.focusEasing),
            )
        }
    }
    val showClear = clearable && enabled && !readOnly && focused && hasRawText
    val fieldModifier = modifier
        .focusRequester(focusRequester)
        .onFocusChanged { focused = it.hasFocus }
        .then(if (hint == null) Modifier else Modifier.semantics { hintText = hint })
    val indicatorModifier = Modifier.drawBehind {
        // Android getDimensionPixelSize 为正的小尺寸至少取 1px；焦点线从物理左侧展开，
        // 覆盖输入区与右侧计数/清除/尾部区域，不延伸到前置图标下方。
        val normal = UnderlinedTextFieldDefaults.strokeWidth.roundToPx().coerceAtLeast(1).toFloat()
        val active = UnderlinedTextFieldDefaults.focusedStrokeWidth.roundToPx().coerceAtLeast(1).toFloat()
        if (colors.indicator.alpha > 0f) {
            drawRect(colors.indicator, Offset(0f, size.height - normal), Size(size.width, normal))
        }
        if (enabled && focused && colors.focusedIndicator.alpha > 0f) {
            drawRect(colors.focusedIndicator, Offset(0f, size.height - active), Size(size.width * focusLine.value, active))
        }
    }
    val clearAction = {
        onClear()
        focusRequester.requestFocus()
        Unit
    }
    editor(fieldModifier, style) { inner ->
        if (resolvedTitle != null) {
            Row(
                modifier = Modifier.padding(
                    start = resolvedPadding.calculateStartPadding(direction),
                    end = resolvedPadding.calculateEndPadding(direction),
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    Box(
                        modifier = Modifier.padding(end = UnderlinedTextFieldDefaults.leadingSpacing),
                        contentAlignment = Alignment.Center,
                    ) {
                        leading()
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .then(indicatorModifier)
                        .padding(top = topPadding),
                ) {
                    BasicText(
                        text = resolvedTitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = CouiTextFieldDefaults.titleBottomSpacing),
                        style = resolvedTitleStyle ?: style,
                    )
                    // 底部留白落在文本容器，右侧槽位按 COUIInputView$1 向上平移 bottomPadding / 2 对齐文本行中线，
                    // 避免 22dp 清除按钮显隐时撑高单行 15sp 输入区导致跳动。
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = bottomPadding),
                            contentAlignment = Alignment.TopStart,
                        ) {
                            if (visibleTextIsEmpty && hint != null) {
                                BasicText(
                                    text = hint,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .semantics { hideFromAccessibility() },
                                    maxLines = maxPlaceholderLines,
                                    overflow = TextOverflow.Ellipsis,
                                    style = style.copy(color = placeholderColor),
                                )
                            }
                            Box(Modifier.fillMaxWidth()) { inner() }
                        }
                        if (counter != null || showClear || trailing != null) {
                            val titledClearTouch = ((bottomPadding - 4.dp) / 2).coerceIn(0.dp, 4.dp)
                            Box(Modifier.offset(y = -bottomPadding / 2)) {
                                UnderlinedTrailingSlots(
                                    counter = counter,
                                    counterColor = counterColor,
                                    showClear = showClear,
                                    clearContentDescription = clearContentDescription,
                                    clearIconColor = colors.clearIcon,
                                    clearVerticalTouch = titledClearTouch,
                                    onClearClick = clearAction,
                                    trailing = trailing,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.padding(
                    start = resolvedPadding.calculateStartPadding(direction),
                    top = topPadding - symmetricVertical,
                    end = resolvedPadding.calculateEndPadding(direction),
                    bottom = bottomPadding - symmetricVertical,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (leading != null) {
                    Box(
                        modifier = Modifier.padding(end = UnderlinedTextFieldDefaults.leadingSpacing),
                        contentAlignment = Alignment.Center,
                    ) {
                        leading()
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .then(indicatorModifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = symmetricVertical)
                            .heightIn(min = UnderlinedTextFieldDefaults.textMinHeight),
                        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                    ) {
                        if (visibleTextIsEmpty && hint != null) {
                            BasicText(
                                text = hint,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics { hideFromAccessibility() },
                                maxLines = maxPlaceholderLines,
                                overflow = TextOverflow.Ellipsis,
                                style = style.copy(color = placeholderColor),
                            )
                        }
                        Box(Modifier.fillMaxWidth()) { inner() }
                    }
                    if (counter != null || showClear || trailing != null) {
                        UnderlinedTrailingSlots(
                            counter = counter,
                            counterColor = counterColor,
                            showClear = showClear,
                            clearContentDescription = clearContentDescription,
                            clearIconColor = colors.clearIcon,
                            clearVerticalTouch = clearVerticalTouch,
                            onClearClick = clearAction,
                            trailing = trailing,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UnderlinedTrailingSlots(
    counter: String?,
    counterColor: Color,
    showClear: Boolean,
    clearContentDescription: String,
    clearIconColor: Color,
    clearVerticalTouch: Dp,
    onClearClick: () -> Unit,
    trailing: (@Composable () -> Unit)?,
) {
    Row(
        modifier = Modifier.padding(start = UnderlinedTextFieldDefaults.buttonSpacing),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (counter != null) {
            DialogText(
                modifier = Modifier.padding(start = UnderlinedTextFieldDefaults.buttonSpacing),
                text = counter,
                kind = DialogTextKind.Counter,
                color = counterColor,
            )
        }
        if (showClear) {
            Box(
                modifier = Modifier
                    .padding(start = UnderlinedTextFieldDefaults.buttonSpacing - UnderlinedTextFieldDefaults.clearTouchStartPadding)
                    .semantics { contentDescription = clearContentDescription }
                    .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClearClick)
                    .padding(
                        start = UnderlinedTextFieldDefaults.clearTouchStartPadding,
                        end = if (trailing != null) UnderlinedTextFieldDefaults.clearTouchEndPadding else 0.dp,
                        top = clearVerticalTouch,
                        bottom = clearVerticalTouch,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                UnderlinedTextFieldClear(
                    modifier = Modifier.size(UnderlinedTextFieldDefaults.clearSize),
                    color = clearIconColor,
                )
            }
        }
        if (trailing != null) {
            Box(
                modifier = Modifier.padding(
                    start = if (showClear) {
                        UnderlinedTextFieldDefaults.buttonSpacing - UnderlinedTextFieldDefaults.clearTouchEndPadding
                    } else {
                        UnderlinedTextFieldDefaults.buttonSpacing
                    },
                ),
                contentAlignment = Alignment.Center,
            ) {
                trailing()
            }
        }
    }
}

@Composable
private fun UnderlinedTextFieldClear(modifier: Modifier, color: Color) {
    // 以原厂 22dp 图标的圆与镂空交叉几何绘制，不携带 APK 位图或资源依赖。
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val unit = size.width / 22f
        drawCircle(color, 9f * unit)
        drawLine(
            Color.Transparent,
            Offset(8.03f, 8.03f) * unit,
            Offset(13.97f, 13.97f) * unit,
            1.6f * unit,
            StrokeCap.Round,
            blendMode = BlendMode.Clear,
        )
        drawLine(
            Color.Transparent,
            Offset(13.97f, 8.03f) * unit,
            Offset(8.03f, 13.97f) * unit,
            1.6f * unit,
            StrokeCap.Round,
            blendMode = BlendMode.Clear,
        )
    }
}
