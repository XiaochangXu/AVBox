package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.avbox.osc.R
import com.github.avbox.osc.ui.ConfigManageActivity
import com.github.avbox.osc.ui.PageRoute
import com.github.avbox.osc.ui.platform.DohOptions
import com.github.avbox.osc.ui.platform.PlatformNavigator
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.settings.SettingsLinks
import com.github.avbox.osc.util.DefaultConfig
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_off
import com.github.avbox.shared.ui.resources.settings_history_limit_value
import com.itos.coui.backdrop.CouiBackdrop
import org.jetbrains.compose.resources.stringResource

@Composable
fun SettingsPageHost(contentPadding: PaddingValues = PaddingValues(0.dp), backdrop: CouiBackdrop) {
    val vm: SettingsViewModel = viewModel()
    val state by vm.state
    val avatar by vm.avatar
    val searchSettings by vm.searchSettings.collectAsStateWithLifecycle()
    val ui by vm.uiSettings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val versionName = remember { DefaultConfig.appVersionName(context) ?: "" }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshState()
        vm.refreshCacheSizeIfStale()
    }

    val offLabel = stringResource(Res.string.common_off)
    val dohOptions = remember(offLabel) {
        DohOptions.provider().mapIndexed { index, name -> if (index == 0) offLabel else name }
    }
    val noAppForLink = context.getString(R.string.toast_no_app_for_link)
    val historyLimitOptions = listOf(0, 1, 2).map {
        stringResource(Res.string.settings_history_limit_value, HistoryHelper.getHisNum(it))
    }
    val historyLimitLabel = stringResource(
        Res.string.settings_history_limit_value,
        HistoryHelper.getHisNum(searchSettings.historyNumIndex),
    )

    CouiSettingsPage(
        ui = SettingsPageUi(
            versionName = versionName,
            appIcon = painterResource(R.drawable.brand_avatar_default),
            cacheSizeText = state.cacheSizeText,
            defaultLoadLive = ui.defaultLoadLive,
            historyLimitLabel = historyLimitLabel,
            historyLimitOptions = historyLimitOptions,
            historyNumIndex = searchSettings.historyNumIndex,
            dohOptions = dohOptions,
            dohIndex = ui.dohIndex,
        ),
        actions = SettingsPageActions(
            openConfigManage = { ConfigManageActivity.start(context) },
            openTheme = { PageRoute.THEME_SETTINGS.start(context) },
            openPlaySettings = { PageRoute.PLAY_SETTINGS.start(context) },
            openPreference = { PageRoute.PREFERENCE_SETTINGS.start(context) },
            openGithub = {
                if (!PlatformNavigator.openUrl(SettingsLinks.GITHUB_REPO)) {
                    PlatformToast.show(noAppForLink)
                }
            },
            setDefaultLoadLive = vm.uiActions.setDefaultLoadLive,
            setHistoryLimit = vm::setHistoryNumIndex,
            setDohIndex = vm.uiActions.setDohIndex,
            clearCache = { onCleared -> vm.clearCache(onCleared) },
        ),
        openConfigPage = { mode -> ConfigManageActivity.start(context, mode) },
        avatar = avatar,
        onPickAvatar = vm::loadAvatarDraft,
        onSaveAvatar = vm::saveAvatar,
        onResetAvatar = vm::resetAvatar,
        onDiscardAvatar = vm::discardAvatarDraft,
        contentPadding = contentPadding,
        backdrop = backdrop,
    )
}
