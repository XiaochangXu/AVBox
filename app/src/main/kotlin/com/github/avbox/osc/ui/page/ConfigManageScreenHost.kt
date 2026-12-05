package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.ui.ConfigManageActivity

@Composable
fun ConfigManageScreenHost(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val vm: ConfigManageViewModel = viewModel(factory = ConfigManageViewModel.defaultFactory())

    val vodItems by vm.vodItems.collectAsState()
    val liveItems by vm.liveItems.collectAsState()
    val activeUrl by vm.activeUrl.collectAsState()
    val liveActiveUrl by vm.liveActiveUrl.collectAsState()
    val liveFollow by vm.liveFollow.collectAsState()
    val disabledUrls by vm.disabledUrls.collectAsState()
    val selected by vm.selected.collectAsState()
    val manageMode by vm.manageMode.collectAsState()
    val editTarget by vm.editTarget.collectAsState()
    val pendingSwitch by vm.pendingSwitch.collectAsState()
    val toastEvent by vm.toastEvent.collectAsState()
    val tmdbState by vm.tmdbState().collectAsState()
    val tmdbTesting by vm.tmdbTesting().collectAsState()

    ConfigManageScreen(
        state = ConfigManageUiState(
            vodItems = vodItems,
            liveItems = liveItems,
            activeUrl = activeUrl,
            liveActiveUrl = liveActiveUrl,
            liveFollow = liveFollow,
            disabledUrls = disabledUrls,
            selected = selected,
            manageMode = manageMode,
            editTarget = editTarget,
            pendingSwitch = pendingSwitch,
            toastEvent = toastEvent,
            tmdb = tmdbState,
            tmdbTesting = tmdbTesting,
            liveApiLineMode = vm.isLiveApiLineMode,
        ),
        actions = ConfigManageUiActions(
            clearToast = { vm.clearToast() },
            cancelPendingSwitch = { vm.cancelPendingSwitch() },
            openEdit = { vm.openEdit(it) },
            closeEdit = { vm.closeEdit() },
            onModeChanged = { vm.onModeChanged() },
            exitManageMode = { vm.exitManageMode() },
            toggleSelected = { vm.toggleSelected(it) },
            longPressSelect = { vm.longPressSelect(it) },
            requestSwitch = { item, vod -> vm.requestSwitch(item, vod) },
            enableAndSwitch = { vm.enableAndSwitch() },
            followLiveNow = { vm.followLiveNow() },
            deleteSelected = { vm.deleteSelected(it) },
            commitAdd = { vod, name, url -> vm.commitAdd(vod, name, url) },
            commitEdit = { vod, target, name, url -> vm.commitEdit(vod, target, name, url) },
            tmdb = remember(vm) { vm.tmdbActions() },
            pickLocalFile = { onPicked ->
                (context as? ConfigManageActivity)?.launchLocalConfig { pickedName, pickedApi ->
                    onPicked(pickedName, pickedApi)
                }
            },
        ),
        onNavigateBack = onNavigateBack,
    )
}
