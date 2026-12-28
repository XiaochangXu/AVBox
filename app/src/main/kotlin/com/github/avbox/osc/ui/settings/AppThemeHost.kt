package com.github.avbox.osc.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.github.avbox.osc.ui.theme.AVBoxTheme

@Composable
internal fun AppThemeHost(
    manageStatusBarIcons: Boolean = true,
    content: @Composable () -> Unit,
) {
    val config by ThemeSettingsFlows.theme.collectAsState(initial = ThemeSettingsFlows.currentTheme)
    AVBoxTheme(
        config = config,
        manageStatusBarIcons = manageStatusBarIcons,
        content = content,
    )
}
