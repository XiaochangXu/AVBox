package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.ui.components.CouiSelectableChip
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CouiFilterSheet(
    sort: MovieSort.SortData,
    visible: MutableState<Boolean>,
    selection: Map<String, String>,
    onDismiss: () -> Unit,
    onSelectionChange: (Map<String, String>) -> Unit,
    onClear: () -> Unit,
    onConfirm: () -> Unit,
    excludedKeys: Set<String> = emptySet(),
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    BottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        dark = dark,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.filter_title, sort.name ?: ""),
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = onClear,
            label = stringResource(Res.string.filter_clear),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = onConfirm,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = CouiPageDefaults.groupSpacing)) {
            sort.filters.forEach { filter ->
                val filterKey = filter.key.orEmpty()
                if (filterKey in excludedKeys) return@forEach
                if (filter.values.isNullOrEmpty()) return@forEach
                CouiText(
                    text = filter.name ?: "",
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) {
                    filter.values.orEmpty().forEach { (valueKey, valueName) ->
                        CouiSelectableChip(
                            text = valueName,
                            selected = selection[filterKey] == valueKey,
                            shape = CouiCapsuleShape,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            onClick = {
                                onSelectionChange(
                                    if (selection[filterKey] == valueKey) {
                                        selection - filterKey
                                    } else {
                                        selection + (filterKey to valueKey)
                                    },
                                )
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(CouiPageDefaults.groupSpacing))
        }
    }
}