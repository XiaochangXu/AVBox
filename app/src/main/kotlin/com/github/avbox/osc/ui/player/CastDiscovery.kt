package com.github.avbox.osc.ui.player

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.dlna.CastDevice
import com.github.avbox.osc.dlna.DLNACastManager
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.player.thirdparty.RemoteTVBox
import com.github.avbox.osc.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 投屏设备发现：DLNA 初始化/搜索、TVBox 主机监听、15s 扫描超时、局域网权限申请。
 *
 * 从 `CastSheetContent` 抽出的 controller 层。原先权限、协议、UI 混在同一个 Composable 里，
 * 扫描生命周期只能靠 `DisposableEffect` 的 key 组合隐式表达；这里把「扫描代次」显式成
 * [scanToken]，Composable 只在开关面板时驱动 [beginScan] / [endScan]。
 *
 * DLNA 侧的设备列表仍由 `DLNACastManager.devices` 自带，本类只持有 TVBox 那一路。
 */
@Stable
internal class CastDiscovery(private val context: Context) {

    var tvboxDevices by mutableStateOf(emptyList<CastDevice>())
        private set

    var searchFinished by mutableStateOf(false)
        private set

    var canScan by mutableStateOf(PermissionHelper.isLocalNetworkGranted(context))
        private set

    /** 扫描代次：权限刚授予或手动刷新时 +1，作为 Composable 的 effect key 强制重开扫描。 */
    var scanToken by mutableIntStateOf(1)
        private set

    private var scanJob: Job? = null

    /** 每次重新进入扫描都复位「已超时」标记（对应原 DisposableEffect 里的无条件复位）。 */
    fun resetSearchFinished() {
        searchFinished = false
    }

    /** 打开面板时自动补一次权限申请；已授权或没有 Activity 时不做任何事。 */
    fun requestAutoPermission(activity: Activity?) {
        if (canScan || activity == null) return
        PermissionHelper.requestLocalNetworkAuto(activity) { granted, _ ->
            applyGranted(!granted.isNullOrEmpty())
        }
    }

    /** 手动刷新：清掉已发现的 TVBox 设备，再走一遍权限判定。 */
    fun refresh(activity: Activity?) {
        tvboxDevices = emptyList()
        if (PermissionHelper.isLocalNetworkGranted(context)) {
            applyGranted(true)
        } else if (activity != null) {
            PermissionHelper.requestLocalNetwork(activity) { granted, _ ->
                applyGranted(!granted.isNullOrEmpty())
            }
        }
    }

    private fun applyGranted(granted: Boolean) {
        canScan = granted
        if (granted) scanToken++
    }

    /** 开始一趟扫描：DLNA 延迟 1s 起搜、TVBox 持续收集、15s 后标记超时。 */
    fun beginScan(scope: CoroutineScope) {
        scanJob?.cancel()
        DLNACastManager.get().init(context)
        scanJob = scope.launch {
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
    }

    /** 结束扫描：取消收集并释放 DLNA。可重复调用。 */
    fun endScan() {
        scanJob?.cancel()
        scanJob = null
        DLNACastManager.get().release(context)
    }
}
