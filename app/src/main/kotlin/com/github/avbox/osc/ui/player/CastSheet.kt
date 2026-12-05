package com.github.avbox.osc.ui.player

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.R
import com.github.avbox.osc.dlna.CastDevice
import com.github.avbox.osc.dlna.DLNACastManager
import com.github.avbox.osc.player.state.CastSheetState
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.player.thirdparty.RemoteTVBox
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.osc.util.PermissionHelper
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.cast_hint
import com.github.avbox.shared.ui.resources.cast_no_device
import com.github.avbox.shared.ui.resources.cast_permission_hint
import com.github.avbox.shared.ui.resources.cast_searching
import com.github.avbox.shared.ui.resources.cast_title
import com.github.avbox.shared.ui.resources.common_cancel
import com.github.avbox.shared.ui.resources.common_refresh
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
fun CastSheet(sheet: CastSheetState, onDismiss: () -> Unit) {
    AVBoxTheme(manageStatusBarIcons = false) {
        CastSheetContent(sheet, onDismiss)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CastSheetContent(sheet: CastSheetState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivityOrNull() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var searchFinished by remember { mutableStateOf(false) }
    var scanToken by remember { mutableIntStateOf(1) }
    var canScan by remember { mutableStateOf(PermissionHelper.isLocalNetworkGranted(context)) }
    val dlnaDevices by DLNACastManager.get().devices.collectAsState()
    var tvboxDevices by remember { mutableStateOf(emptyList<CastDevice>()) }
    val deviceList = remember(dlnaDevices, tvboxDevices) { (dlnaDevices + tvboxDevices).distinct() }

    val applyGranted: (Boolean) -> Unit = { granted ->
        canScan = granted
        if (granted) scanToken++
    }

    LaunchedEffect(Unit) {
        val act = activity
        if (!canScan && act != null) {
            PermissionHelper.requestLocalNetworkAuto(act) { granted, _ ->
                applyGranted(!granted.isNullOrEmpty())
            }
        }
    }

    DisposableEffect(scanToken, canScan) {
        searchFinished = false
        val scanning = canScan
        if (!scanning) return@DisposableEffect onDispose { }
        DLNACastManager.get().init(context)
        onDispose {
            mainHandler.removeCallbacksAndMessages(null)
            DLNACastManager.get().release(context)
        }
    }

    LaunchedEffect(scanToken, canScan) {
        if (!canScan) return@LaunchedEffect
        launch {
            delay(1000)
            DLNACastManager.get().search()
        }
        launch {
            RemoteTVBox.searchAvailable().collect { host ->
                if (RemoteTVBox.avalible == null) {
                    RemoteTVBox.avalible = host
                    PlayerCatalog.invalidateCache()
                }
                tvboxDevices = tvboxDevices + CastDevice.tvbox(host)
            }
        }
        delay(15000)
        searchFinished = true
    }

    val castToDevice: (CastDevice, () -> Unit) -> Unit = { device, dismiss ->
        if (device.type == CastDevice.TYPE_TVBOX) {
            try {
                val headers = sheet.video.headers
                val url = if (headers.isEmpty()) sheet.video.url
                else sheet.video.url + "@Headers=" +
                        java.net.URLEncoder.encode(org.json.JSONObject(headers).toString(), "UTF-8") + "@"
                val params = HashMap<String, String>()
                params["do"] = "push"
                params["url"] = url
                RemoteTVBox.post("http://" + device.id + "/action", params, object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                        mainHandler.post {
                            PlatformToast.show(context.getString(R.string.toast_cast_tvbox_failed))
                        }
                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        val ok = try {
                            response.body.string() == "ok"
                        } finally {
                            response.close()
                        }
                        mainHandler.post {
                            if (ok) {
                                RemoteTVBox.avalible = requireNotNull(device.id)
                                PlayerCatalog.invalidateCache()
                                PlatformToast.show(context.getString(R.string.toast_cast_success))
                                sheet.onCastSuccess()
                                dismiss()
                            } else {
                                PlatformToast.show(context.getString(R.string.toast_cast_tvbox_failed))
                            }
                        }
                    }
                })
            } catch (e: Exception) {
                PlatformToast.show(context.getString(R.string.toast_cast_tvbox_failed))
            }
        } else {
            DLNACastManager.get().cast(device, sheet.video, object : DLNACastManager.CastCallback {
                override fun onResult(success: Boolean, msg: String?) {
                    mainHandler.post {
                        if (success) {
                            PlatformToast.show(context.getString(R.string.toast_cast_success))
                            sheet.onCastSuccess()
                            dismiss()
                        } else {
                            PlatformToast.show(if (msg.isNullOrEmpty()) context.getString(R.string.toast_cast_failed) else msg)
                        }
                    }
                }
            })
        }
    }

    PlayerDialog(onDismiss = onDismiss) {
        val dismiss = LocalPlayerSheetDismiss.current
        SheetPanel(width = playerDim(PlayerDims.VS_520)) {
                Spacer(Modifier.height(playerDim(PlayerDims.VS_24)))
                SheetTitle(stringResource(Res.string.cast_title))
                Spacer(Modifier.height(playerDim(PlayerDims.VS_15)))
                Text(
                    text = stringResource(Res.string.cast_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = playerTextSize(PlayerDims.TS_18),
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = playerDim(PlayerDims.VS_30)),
                )
                Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
                Box(
                    Modifier
                        .padding(horizontal = playerDim(PlayerDims.VS_30))
                        .fillMaxWidth()
                        .height(playerDim(PlayerDims.VS_200)),
                ) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10))) {
                        itemsIndexed(deviceList, key = { index, device -> index.toString() + ":" + device.type.toString() + ":" + device.id }) { _, device ->
                            SheetButton(
                                text = "${device.name}  ${if (device.type == CastDevice.TYPE_DLNA) "DLNA  " else "TVBox  "}${device.id}",
                                onClick = { castToDevice(device, dismiss) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    if (!canScan) {
                        Text(
                            text = stringResource(Res.string.cast_permission_hint),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = playerTextSize(PlayerDims.TS_20),
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else if (deviceList.isEmpty() && !searchFinished) {
                        Column(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ContainedLoadingIndicator(Modifier.size(64.dp))
                            Spacer(Modifier.height(playerDim(PlayerDims.VS_10)))
                            Text(
                                text = stringResource(Res.string.cast_searching),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = playerTextSize(PlayerDims.TS_20),
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    } else if (deviceList.isEmpty() && searchFinished) {
                        Text(
                            text = stringResource(Res.string.cast_no_device),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = playerTextSize(PlayerDims.TS_20),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
                Row(
                    Modifier
                        .padding(horizontal = playerDim(PlayerDims.VS_30))
                        .fillMaxWidth()
                        .height(playerDim(PlayerDims.VS_50)),
                    horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_20)),
                ) {
                    SheetButton(text = stringResource(Res.string.common_refresh), onClick = {
                        tvboxDevices = emptyList()
                        if (PermissionHelper.isLocalNetworkGranted(context)) {
                            applyGranted(true)
                        } else {
                            val act = activity
                            if (act != null) {
                                PermissionHelper.requestLocalNetwork(act) { granted, _ ->
                                    applyGranted(!granted.isNullOrEmpty())
                                }
                            }
                        }
                    }, modifier = Modifier.weight(1f))
                    SheetButton(text = stringResource(Res.string.common_cancel), onClick = dismiss, modifier = Modifier.weight(1f))
                }
                Spacer(Modifier.height(playerDim(PlayerDims.VS_24)))
            }
    }
}
