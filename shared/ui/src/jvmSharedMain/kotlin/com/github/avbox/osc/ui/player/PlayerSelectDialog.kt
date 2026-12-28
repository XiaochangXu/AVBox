package com.github.avbox.osc.ui.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.avbox.osc.player.state.SelectDialogState

@Composable
fun PlayerSelectDialog(
    dialogState: SelectDialogState,
    onDismiss: () -> Unit,
) {
    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        SheetPanel(width = playerDim(PlayerDims.VS_480)) {
            Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
            SheetTitle(dialogState.tip)
            Spacer(Modifier.height(playerDim(PlayerDims.VS_10)))
            LazyColumn(
                Modifier
                    .padding(horizontal = playerDim(PlayerDims.VS_30))
                    .heightIn(max = playerDim(PlayerDims.VS_410)),
                verticalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
            ) {
                items(dialogState.items.size) { index ->
                    SelectDialogItem(
                        text = dialogState.items[index],
                        selected = index == dialogState.defaultIndex,
                        onClick = {
                            if (index != dialogState.defaultIndex) {
                                dialogState.onSelected(index)
                                dismiss()
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(playerDim(PlayerDims.VS_30)))
        }
    }
}

@Composable
private fun SelectDialogItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    SheetButton(
        text = text,
        selected = selected,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    )
}