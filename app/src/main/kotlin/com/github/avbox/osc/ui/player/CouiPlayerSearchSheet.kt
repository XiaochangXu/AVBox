package com.github.avbox.osc.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.CouiSheetSearchAction
import com.github.avbox.osc.ui.components.CouiSheetSearchField
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_search
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun <T> CouiPlayerSearchSheet(
    visible: MutableState<Boolean>,
    dismiss: () -> Unit,
    dark: Boolean,
    title: String,
    hint: String,
    word: String,
    onWordChange: (String) -> Unit,
    onSearch: () -> Unit,
    loading: Boolean,
    items: List<T>,
    listState: LazyListState,
    sheetHeightFraction: Float,
    itemTitle: (T) -> String,
    onItemClick: (T) -> Unit,
    header: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = couiSettingsPageColors(dark)
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    LaunchedEffect(visible.value) {
        if (visible.value) listState.scrollToItem(0)
    }
    BottomSheet(
        visible = visible,
        onDismissRequest = dismiss,
        dark = dark,
        material = null,
        colors = couiSheetColors(dark),
        showDragHandle = true,
        scrollableContent = false,
        sheetHeight = playerSheetHeight(sheetHeightFraction),
        orientation = playerSheetOrientation(),
        leadingButton = playerCancelButton(visible.value, dismiss),
        trailingButton = playerConfirmButton(visible.value, dismiss),
        titleContent = {
            CouiText(
                text = title,
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = CouiPageDefaults.groupSpacing, bottom = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CouiSheetSearchField(
                    value = word,
                    onValueChange = onWordChange,
                    hint = hint,
                    dark = dark,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                CouiSheetSearchAction(
                    contentDescription = stringResource(Res.string.common_search),
                    onClick = onSearch,
                )
            }
            Spacer(Modifier.height(12.dp))
            header()
            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    PlayerSheetLoading()
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = CouiPageDefaults.horizontalMargin)
                        .clip(CouiCardShape)
                        .background(colors.card),
                ) {
                    itemsIndexed(items) { index, item ->
                        if (index > 0) {
                            CouiSettingsDivider(
                                startIndent = CouiPageDefaults.rowPadding,
                                endIndent = CouiPageDefaults.rowPadding,
                            )
                        }
                        CouiSettingsRow(
                            title = itemTitle(item),
                            showChevron = true,
                            onClick = { onItemClick(item) },
                        )
                    }
                }
            }
        }
    }
}
