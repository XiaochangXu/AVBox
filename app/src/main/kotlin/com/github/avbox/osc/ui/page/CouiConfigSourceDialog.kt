package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_cancel
import com.github.avbox.shared.ui.resources.common_clear
import com.github.avbox.shared.ui.resources.common_save
import com.github.avbox.shared.ui.resources.config_add_live_source
import com.github.avbox.shared.ui.resources.config_add_subscribe
import com.github.avbox.shared.ui.resources.config_edit_live_source
import com.github.avbox.shared.ui.resources.config_edit_subscribe
import com.github.avbox.shared.ui.resources.config_field_name
import com.github.avbox.shared.ui.resources.config_pick_local
import com.github.avbox.shared.ui.resources.config_url_placeholder
import com.github.avbox.shared.ui.resources.ic_file_choose
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.theme.LocalCouiContentColor
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiAddSourceDialog(
    visible: MutableState<Boolean>,
    name: String,
    url: String,
    editing: SubscribeSource?,
    isVod: Boolean,
    dark: Boolean,
    onNameChange: (String) -> Unit,
    onUrlChange: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (name: String, url: String) -> Unit,
    onPickFile: ((name: String, api: String) -> Unit) -> Unit,
) {
    val colors = couiSettingsPageColors(dark)
    val enabled = visible.value
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(enabled) {
        if (!enabled) {
            keyboard?.hide()
            focusManager.clearFocus()
        }
    }
    val dialogPresentation = rememberCouiDialogPresentation(dark)
    val title = stringResource(configSourceDialogTitleRes(editing != null, isVod))
    Dialog(
        visible = enabled,
        onDismissRequest = onDismiss,
        dark = dark,
        title = title,
        titleLeading = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
        ),
        titleTrailing = CouiSheetButton(
            onClick = {
                onPickFile { pickedName, pickedApi ->
                    onUrlChange(pickedApi)
                    if (name.isBlank()) onNameChange(pickedName)
                }
            },
            icon = {
                Icon(
                    painter = painterResource(Res.drawable.ic_file_choose),
                    contentDescription = stringResource(Res.string.config_pick_local),
                    modifier = Modifier.size(24.dp),
                    tint = LocalCouiContentColor.current,
                )
            },
        ),
        placement = CouiDialogPlacement.Bottom,
        material = dialogPresentation.material,
        backdrop = dialogPresentation.backdrop,
        // 面板保持原厂固定材质，不参与动态色染色：否则会与莫奈下的页面底色糊成一档灰。
        themeTint = Color.Transparent,
        imeFollow = true,
        actionRows = listOf(
            listOf(
                CouiDialogAction(
                    text = stringResource(Res.string.common_clear),
                    onClick = onClear,
                ),
                CouiDialogAction(
                    text = stringResource(Res.string.common_save),
                    onClick = {
                        if (url.isNotBlank()) {
                            onSave(name.trim(), url.trim().replace("\n", "").replace("\r", ""))
                        }
                    },
                    style = CouiDialogActionStyle.Primary,
                    colors = CouiDialogDefaults.primaryActionColors(colors.accent),
                ),
            ),
        ),
    ) {
        CouiDialogStackedFields(
            namePlaceholder = stringResource(Res.string.config_field_name),
            name = name,
            onNameChange = onNameChange,
            urlPlaceholder = stringResource(Res.string.config_url_placeholder),
            url = url,
            onUrlChange = onUrlChange,
            dark = dark,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiDialogDefaults.contentPadding)
                .padding(top = 8.dp, bottom = 16.dp),
        )
    }
}
