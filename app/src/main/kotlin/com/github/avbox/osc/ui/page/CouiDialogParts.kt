package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.HoistedBasicTextField
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiTheme

/**
 * COUI 原厂的控件填充色。动态色（莫奈）/自定义色下 `surfaceContainerHighest` 会变成与弹窗面板
 * 同族的灰紫，输入框、占位块因此失去层次；这两个弹窗统一回退到原厂容器色，跟随深浅色而不跟随壁纸。
 */
@Composable
internal fun couiNativeControlFill(dark: Boolean = CouiTheme.isDark): Color =
    (if (dark) CouiPresets.Dark else CouiPresets.Light).container

/**
 * 单字段卡片（直播密码弹窗）：与订阅弹窗同一张圆角容器，只放一行输入，提示交给占位文字。
 */
@Composable
internal fun CouiDialogFieldCard(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    dark: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    masked: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: (() -> Unit)? = null,
) {
    val colors = couiSettingsPageColors(dark)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CouiCardShape)
            .background(couiNativeControlFill(dark))
            .padding(horizontal = 16.dp),
    ) {
        CouiDialogFieldSection(
            placeholder = placeholder,
            value = value,
            onValueChange = onValueChange,
            textColor = colors.title,
            placeholderColor = colors.summary,
            accent = colors.accent,
            enabled = enabled,
            singleLine = true,
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.height(56.dp),
            keyboardOptions = keyboardOptions,
            masked = masked,
            onKeyboardAction = onKeyboardAction,
        )
    }
}

/**
 * 名字 / 链接合并进同一张圆角容器：名字占上三分之一，链接占下方并在容器内自动换行，中间一条 1dp 分隔线。
 * 段标题不再渲染（名字 / 链接只作占位文字），聚焦也不给整张容器描边，仅保留光标色。
 */
@Composable
internal fun CouiDialogStackedFields(
    namePlaceholder: String,
    name: String,
    onNameChange: (String) -> Unit,
    urlPlaceholder: String,
    url: String,
    onUrlChange: (String) -> Unit,
    dark: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = couiSettingsPageColors(dark)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CouiCardShape)
            .background(couiNativeControlFill(dark))
            .padding(horizontal = 16.dp),
    ) {
        CouiDialogFieldSection(
            placeholder = namePlaceholder,
            value = name,
            onValueChange = onNameChange,
            textColor = colors.title,
            placeholderColor = colors.summary,
            accent = colors.accent,
            enabled = enabled,
            singleLine = true,
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier.height(60.dp),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(colors.divider),
        )
        CouiDialogFieldSection(
            placeholder = urlPlaceholder,
            value = url,
            onValueChange = onUrlChange,
            textColor = colors.title,
            placeholderColor = colors.summary,
            accent = colors.accent,
            enabled = enabled,
            singleLine = false,
            contentAlignment = Alignment.TopStart,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Done,
            ),
            modifier = Modifier
                .height(119.dp)
                .padding(vertical = 14.dp),
        )
    }
}

@Composable
private fun CouiDialogFieldSection(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    textColor: Color,
    placeholderColor: Color,
    accent: Color,
    enabled: Boolean,
    singleLine: Boolean,
    contentAlignment: Alignment,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    masked: Boolean = false,
    onKeyboardAction: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = contentAlignment,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium,
                color = placeholderColor,
            )
        }
        HoistedBasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            modifier = if (singleLine) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = textColor),
            cursorBrush = SolidColor(accent),
            keyboardOptions = keyboardOptions,
            onKeyboardAction = onKeyboardAction,
            masked = masked,
            singleLine = singleLine,
        )
    }
}
