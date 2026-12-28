package com.github.avbox.osc.ui.components

import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 把外层持有的 String 状态桥接到 TextFieldState，供 state-based BasicTextField 使用。
 */
@Composable
fun HoistedBasicTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textStyle: TextStyle,
    cursorBrush: Brush,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: (() -> Unit)? = null,
    masked: Boolean = false,
    revealSecret: Boolean = false,
    singleLine: Boolean = true,
    decorator: TextFieldDecorator? = null,
) {
    val state = rememberTextFieldState(value)
    val hoistedValue by rememberUpdatedState(value)
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                // 首帧会先发射一次当前文本；若外部在同一帧刚把 value 换成新值，
                // 这次旧文本回写会把新值冲掉（表现为有结果但输入框空白），因此同值回声不回传。
                if (text != hoistedValue) onValueChange(text)
            }
    }
    LaunchedEffect(value) {
        if (state.text.toString() != value) {
            state.setTextAndPlaceCursorAtEnd(value)
        }
    }
    val actionHandler = onKeyboardAction?.let { submit -> KeyboardActionHandler { submit() } }
    if (masked) {
        BasicSecureTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            textObfuscationMode = if (revealSecret) {
                TextObfuscationMode.Visible
            } else {
                TextObfuscationMode.Hidden
            },
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = actionHandler,
            cursorBrush = cursorBrush,
            decorator = decorator,
        )
    } else {
        BasicTextField(
            state = state,
            modifier = modifier,
            enabled = enabled,
            textStyle = textStyle,
            keyboardOptions = keyboardOptions,
            onKeyboardAction = actionHandler,
            lineLimits = if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
            cursorBrush = cursorBrush,
            decorator = decorator,
        )
    }
}
