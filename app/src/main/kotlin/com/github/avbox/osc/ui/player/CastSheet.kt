package com.github.avbox.osc.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.R
import com.github.avbox.osc.dlna.CastDevice
import com.github.avbox.osc.dlna.DLNACastManager
import com.github.avbox.osc.player.state.CastSheetState
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.couiSheetColors
import com.github.avbox.osc.ui.components.couiSheetMaterial
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.cast_no_device
import com.github.avbox.shared.ui.resources.cast_permission_hint
import com.github.avbox.shared.ui.resources.cast_searching
import com.github.avbox.shared.ui.resources.cast_title
import com.github.avbox.shared.ui.resources.common_cancel
import com.github.avbox.shared.ui.resources.common_refresh
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.sheet.BottomSheet
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetOrientation
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.stringResource

private const val CastSheetHeightFraction = 0.72f

@Composable
fun CastSheet(
    payload: CastSheetState?,
    onDismiss: () -> Unit,
    orientation: CouiSheetOrientation = CouiSheetOrientation.Bottom,
) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CouiPlayerSheetHost(payload, onDismiss) { sheet, visible, dismiss ->
            CastSheetContent(sheet, visible, dismiss, orientation)
        }
    }
}

@Composable
private fun CastSheetContent(
    sheet: CastSheetState,
    visible: androidx.compose.runtime.MutableState<Boolean>,
    dismiss: () -> Unit,
    orientation: CouiSheetOrientation,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val dialogColors = CouiDialogDefaults.themeColors(dark)
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val discovery = remember(context) { CastDiscovery(context) }
    val scope = rememberCoroutineScope()

    val dlnaDevices by DLNACastManager.get().devices.collectAsState()
    val deviceList = remember(dlnaDevices, discovery.tvboxDevices) {
        (dlnaDevices + discovery.tvboxDevices).distinct()
    }

    LaunchedEffect(visible.value) {
        if (!visible.value) return@LaunchedEffect
        discovery.requestAutoPermission(activity)
    }

    DisposableEffect(discovery, discovery.scanToken, discovery.canScan, visible.value) {
        discovery.resetSearchFinished()
        if (discovery.canScan && visible.value) discovery.beginScan(scope)
        onDispose {
            discovery.endScan()
            CastDispatcher.cancelPendingResults()
        }
    }

    val castToDevice: (CastDevice, () -> Unit) -> Unit = { device, dismissSheet ->
        CastDispatcher.cast(device, sheet.video) { result ->
            when (result) {
                CastResult.Success -> {
                    PlatformToast.show(context.getString(R.string.toast_cast_success))
                    sheet.onCastSuccess()
                    dismissSheet()
                }

                CastResult.TvBoxFailed ->
                    PlatformToast.show(context.getString(R.string.toast_cast_tvbox_failed))

                is CastResult.DlnaFailed -> PlatformToast.show(
                    result.message?.takeIf { it.isNotEmpty() }
                        ?: context.getString(R.string.toast_cast_failed),
                )
            }
        }
    }

    BottomSheet(
        visible = visible,
        onDismissRequest = dismiss,
        dark = dark,
        material = couiSheetMaterial(orientation, dark),
        colors = couiSheetColors(dark),
        showDragHandle = true,
        scrollableContent = false,
        sheetHeight = if (orientation == CouiSheetOrientation.End) null
            else (LocalConfiguration.current.screenHeightDp * CastSheetHeightFraction).dp,
        orientation = orientation,
        titleContent = {
            CouiText(
                text = stringResource(Res.string.cast_title),
                kind = CouiTextKind.SheetTitle,
                color = dialogColors.title,
            )
        },
        leadingButton = CouiSheetButton(
            onClick = { discovery.refresh(activity) },
            label = stringResource(Res.string.common_refresh),
            enabled = visible.value,
        ),
        trailingButton = CouiSheetButton(
            onClick = dismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(top = CouiPageDefaults.groupSpacing, bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = CouiPageDefaults.horizontalMargin),
            ) {
                if (deviceList.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CouiCardShape)
                            .background(colors.card),
                    ) {
                        itemsIndexed(
                            deviceList,
                            key = { index, device -> index.toString() + ":" + device.type.toString() + ":" + device.id },
                        ) { index, device ->
                            if (index > 0) {
                                CouiSettingsDivider(
                                    startIndent = CouiPageDefaults.rowPadding,
                                    endIndent = CouiPageDefaults.rowPadding,
                                )
                            }
                            CouiSettingsRow(
                                title = "${device.name}  ${if (device.type == CastDevice.TYPE_DLNA) "DLNA  " else "TVBox  "}${device.id}",
                                showChevron = true,
                                onClick = { castToDevice(device, dismiss) },
                            )
                        }
                    }
                }
                if (!discovery.canScan) {
                    CouiText(
                        text = stringResource(Res.string.cast_permission_hint),
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else if (deviceList.isEmpty() && !discovery.searchFinished) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PlayerSheetLoading()
                        Spacer(Modifier.height(8.dp))
                        CouiText(
                            text = stringResource(Res.string.cast_searching),
                            kind = CouiTextKind.ItemSummary,
                            color = colors.summary,
                        )
                    }
                } else if (deviceList.isEmpty() && discovery.searchFinished) {
                    CouiText(
                        text = stringResource(Res.string.cast_no_device),
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
            }
        }
    }
}
