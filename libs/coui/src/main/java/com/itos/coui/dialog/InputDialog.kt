package com.itos.coui.dialog

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.itos.coui.R
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.overlay.CouiOverlayProperties
import com.itos.coui.textfield.CouiTextFieldDefaults
import com.itos.coui.textfield.UnderlinedTextFieldStateCore
import com.itos.coui.theme.CouiTheme

/**
 * 单输入弹窗预设，由 [Dialog] 和 [com.itos.coui.textfield.UnderlinedTextField] 组合，对应 Settings 17 的 SingleInput。
 *
 * 宿主持有 [state]、计数文案、错误状态和确认条件。[inputTransformation] 接收粘贴等用户编辑的实际替换范围。
 * 清除直接编辑 [state] 并保留焦点。[accent] 用于焦点线和光标，[clearContentDescription] 默认使用库内本地化文案。
 * 默认在窗口获焦后请求输入焦点和键盘。关闭 [autoFocus] 后由用户点击输入区开始编辑。
 * 覆盖层承载由 [LocalCouiDialogImeFollow] 统一做键盘避让，宿主勿再叠加 imePadding。
 * [themeTint] 为材质染色基准色，强度由库统一控制。使用 Color.Transparent 可关闭染色。
 */
@Composable
fun InputDialog(
    modifier: Modifier = Modifier,
    state: TextFieldState,
    onDismissRequest: () -> Unit,
    confirmAction: CouiDialogAction,
    dark: Boolean = CouiTheme.isDark,
    accent: Color = CouiTheme.colorSchemeFor(dark).accent,
    clearContentDescription: String = stringResource(R.string.coui_textfield_clear),
    title: String? = null,
    message: String? = null,
    placeholder: String? = null,
    counter: String? = null,
    counterIsError: Boolean = false,
    dismissAction: CouiDialogAction? = null,
    placement: CouiDialogPlacement = CouiDialogPlacement.Bottom,
    colors: CouiDialogColors = CouiDialogDefaults.themeColors(dark),
    material: CouiDialogMaterial? = null,
    backdrop: CouiBackdrop? = null,
    autoFocus: Boolean = true,
    properties: CouiOverlayProperties = CouiOverlayProperties(),
    inputTransformation: InputTransformation? = null,
    visible: Boolean? = null,
    themeTint: Color = CouiTheme.materialTintFor(dark),
) {
    CompositionLocalProvider(LocalCouiDialogImeFollow provides true) {
        Dialog(modifier = modifier, onDismissRequest = onDismissRequest, confirmAction = confirmAction,
            dark = dark, title = title, dismissAction = dismissAction, placement = placement,
            colors = colors, material = material, backdrop = backdrop, properties = properties,
            visible = visible, themeTint = themeTint) {
            // SingleInput 属于 BottomAssignment：正文到 customPanel 是 4dp，不沿用普通警告的 16dp。
            if (!message.isNullOrEmpty()) DialogText(Modifier.fillMaxWidth()
                .padding(horizontal = CouiDialogDefaults.contentPadding)
                .padding(bottom = CouiDialogDefaults.inputMessageBottom), message, DialogTextKind.Message, colors.message)
            val inputHintColor = CouiDialogDefaults.inputHintColor(dark)
            val fieldColors = CouiTextFieldDefaults.underlinedColors(dark).copy(
                text = colors.title,
                placeholder = inputHintColor,
                cursor = accent,
                focusedIndicator = accent,
                clearIcon = colors.message,
                counter = inputHintColor,
                errorCounter = colors.destructive,
            )
            UnderlinedTextFieldStateCore(
                modifier = Modifier.fillMaxWidth().padding(horizontal = CouiDialogDefaults.contentPadding)
                    .padding(bottom = CouiDialogDefaults.inputBottomMargin),
                state = state,
                enabled = visible != false,
                readOnly = false,
                autoFocus = autoFocus,
                clearable = true,
                minLines = 1,
                maxLines = 1,
                keyboardOptions = KeyboardOptions.Default,
                onKeyboardAction = null,
                inputTransformation = inputTransformation,
                outputTransformation = null,
                interactionSource = null,
                colors = fieldColors,
                contentPadding = PaddingValues(vertical = CouiTextFieldDefaults.underlinedVerticalPadding),
                textStyle = rememberDialogTextStyle(DialogTextKind.Input),
                title = null,
                placeholder = placeholder,
                counter = counter,
                counterIsError = counterIsError,
                clearContentDescription = clearContentDescription,
                dimWhenDisabled = false,
                leading = null,
                trailing = null,
            )
        }
    }
}
