package com.github.avbox.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.page.ConfigManageScreen
import com.github.avbox.osc.ui.page.ConfigManageUiActions
import com.github.avbox.osc.ui.page.ConfigManageUiState
import com.github.avbox.osc.ui.page.ConfigTmdbState
import com.github.avbox.osc.ui.page.SubscribeMode
import com.github.avbox.osc.ui.page.SubscribeSource
import com.github.avbox.osc.ui.page.TmdbPosterStyle
import com.github.avbox.osc.ui.page.parseSubscribe
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.tmdb_test_api_fail
import com.github.avbox.shared.ui.resources.tmdb_test_api_ok
import com.github.avbox.shared.ui.resources.tmdb_test_image_fail
import com.github.avbox.shared.ui.resources.tmdb_test_image_ok
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val HINT_MILLIS = 5000L

/**
 * 桌面订阅管理页：只剩输入草稿态与渲染。
 * 持久化 / 导入 / TMDB 测试在 [DesktopConfigController]；`desktop/` 不在门禁判定域，改动需人工对照。
 */
@Composable
internal fun DesktopConfigManagePage(
    configVersion: Int,
    onConfigChanged: () -> Unit,
) {
    val config = remember(configVersion) { DesktopConfigStore.current() }
    val activeUrl = config.label
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { DesktopConfigController(scope) }
    var manageMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var editTarget by remember { mutableStateOf<SubscribeSource?>(null) }
    val tmdbApiOk = stringResource(Res.string.tmdb_test_api_ok)
    val tmdbApiFail = stringResource(Res.string.tmdb_test_api_fail)
    val tmdbImageOk = stringResource(Res.string.tmdb_test_image_ok)
    val tmdbImageFail = stringResource(Res.string.tmdb_test_image_fail)
    DisposableEffect(Unit) {
        onDispose { controller.notifyTmdbConfigChanged() }
    }

    LaunchedEffect(controller.hint) {
        if (controller.hint.isNotEmpty()) {
            delay(HINT_MILLIS)
            controller.dismissHint()
        }
    }

    val state = remember(config, controller.listVersion, manageMode, selected, editTarget) {
        ConfigManageUiState(
            vodItems = DesktopConfigStore.subscribes(),
            activeUrl = activeUrl,
            manageMode = manageMode,
            selected = selected,
            editTarget = editTarget,
            tmdb = ConfigTmdbState(
                enabled = false,
                posterStyle = TmdbPosterStyle.Fixed,
                apiKey = "",
                apiBase = "",
                imageBase = "",
            ),
        )
    }
    val actions = remember(config) {
        ConfigManageUiActions(
            clearToast = { controller.clearToast() },
            openEdit = { editTarget = it },
            closeEdit = { editTarget = null },
            onModeChanged = {},
            exitManageMode = {
                manageMode = false
                selected = emptySet()
            },
            toggleSelected = { value ->
                selected = if (value in selected) selected - value else selected + value
            },
            longPressSelect = { value ->
                manageMode = true
                selected = setOf(value)
            },
            requestSwitch = { item, _ ->
                controller.switchTo(item) { onConfigChanged() }
            },
            followLiveNow = {},
            deleteSelected = { mode ->
                if (mode == SubscribeMode.Vod) {
                    val urls = selected.map { parseSubscribe(it).url }
                    controller.deleteSubscribes(urls, activeUrl) {
                        manageMode = false
                        selected = emptySet()
                        onConfigChanged()
                    }
                }
            },
            commitAdd = { vod, name, url ->
                controller.addSubscribe(vod, name, url) { onConfigChanged() }
            },
            commitEdit = { vod, target, name, url ->
                if (controller.renameSubscribe(vod, target, name, url, activeUrl) { onConfigChanged() }) {
                    editTarget = null
                }
            },
            tmdb = controller.tmdbActions(
                apiOk = tmdbApiOk,
                apiFail = tmdbApiFail,
                imageOk = tmdbImageOk,
                imageFail = tmdbImageFail,
            ),
            pickLocalFile = { onPicked ->
                val dialog = java.awt.FileDialog(null as java.awt.Frame?, "选择订阅文件或 js 包 index.js", java.awt.FileDialog.LOAD)
                dialog.isVisible = true
                val pickedName = dialog.file
                val directory = dialog.directory
                if (pickedName != null && directory != null) {
                    onPicked(pickedName, java.io.File(directory, pickedName).absolutePath)
                }
            },
        )
    }
    Box(
        Modifier
            .fillMaxSize()
            .testTag(DesktopTags.CONFIG_PAGE),
    ) {
        ConfigManageScreen(
            state = state.copy(
                tmdb = controller.tmdbState,
                tmdbTesting = controller.tmdbTesting,
                toastEvent = controller.tmdbToast,
            ),
            actions = actions,
            showLive = false,
        )
        if (controller.hint.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp),
            ) {
                Text(
                    text = controller.hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}
