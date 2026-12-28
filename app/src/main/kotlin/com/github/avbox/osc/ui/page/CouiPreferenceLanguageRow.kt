package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import com.github.avbox.osc.ui.components.CouiSettingsOptionMenuRow
import com.github.avbox.osc.util.AppLanguage
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.restartApp
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiPreferenceLanguageRow() {
    val available = LanguageManager.available()
    val current = LanguageManager.current()
    val context = LocalContext.current
    var pending by remember { mutableStateOf<AppLanguage?>(null) }
    var rollback by remember { mutableStateOf(AppLanguage.System) }
    var restarting by remember { mutableStateOf(false) }
    CouiSettingsOptionMenuRow(
        title = stringResource(Res.string.settings_language),
        valueText = stringResource(languageLabelRes(current)),
        options = available.map { stringResource(languageLabelRes(it)) },
        selectedIndex = available.indexOf(current),
        onSelect = { idx ->
            val target = available.getOrNull(idx)
            if (target != null && target != current) {
                rollback = current
                LanguageManager.set(target)
                pending = target
            }
        },
    )
    val cancel = {
        LanguageManager.set(rollback)
        pending = null
    }
    CouiConfirmDialog(
        visible = pending != null,
        title = stringResource(Res.string.settings_language_restart_title),
        message = stringResource(Res.string.settings_language_restart_message),
        confirmText = stringResource(Res.string.common_confirm),
        dismissText = stringResource(Res.string.common_cancel),
        onConfirm = {
            pending = null
            restarting = true
        },
        onDismiss = cancel,
        onDismissRequest = cancel,
    )
    if (restarting) {
        LaunchedEffect(Unit) {
            withFrameNanos { }
            withFrameNanos { }
            restartApp(context.applicationContext)
        }
    }
}

private fun languageLabelRes(lang: AppLanguage): StringResource = when (lang) {
    AppLanguage.System -> Res.string.settings_language_system
    AppLanguage.SimplifiedChinese -> Res.string.settings_language_zh_hans
    AppLanguage.English -> Res.string.settings_language_en
    AppLanguage.TraditionalTW -> Res.string.settings_language_zh_hant_tw
    AppLanguage.TraditionalHK -> Res.string.settings_language_zh_hant_hk
}