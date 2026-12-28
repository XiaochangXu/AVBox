package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionRow
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_cancel
import com.github.avbox.shared.ui.resources.common_confirm
import com.github.avbox.shared.ui.resources.config_switch_repo
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiRepoSwitchSheet(
    visible: MutableState<Boolean>,
    entries: List<String>,
    activeUrl: String,
    dark: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val colors = couiSettingsPageColors(dark)
    var accepted by remember { mutableStateOf(false) }
    LaunchedEffect(visible.value) {
        if (visible.value) accepted = false
    }
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.config_switch_repo),
                kind = CouiTextKind.SheetTitle,
                color = CouiDialogDefaults.themeColors(dark).title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
            CouiSettingsGroup(title = null, colors = colors) {
                entries.forEachIndexed { index, entry ->
                    val url = HistoryHelper.apiLineUrl(entry)
                    if (index > 0) {
                        CouiSettingsDivider(
                            startIndent = CouiPageDefaults.rowPadding,
                            endIndent = CouiPageDefaults.rowPadding,
                        )
                    }
                    CouiSettingsOptionRow(
                        title = HistoryHelper.apiLineName(entry),
                        summary = url,
                        selected = url == activeUrl,
                        onClick = {
                            if (!accepted) {
                                accepted = true
                                if (url.isNotEmpty() && url != activeUrl) onSelect(url)
                                onDismiss()
                            }
                        },
                    )
                }
            }
        }
    }
}
