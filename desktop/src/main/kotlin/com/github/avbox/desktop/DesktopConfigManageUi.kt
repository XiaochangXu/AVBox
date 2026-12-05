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
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.ui.page.ConfigManageScreen
import com.github.avbox.osc.ui.page.ConfigManageUiActions
import com.github.avbox.osc.ui.page.ConfigManageUiState
import com.github.avbox.osc.ui.page.ConfigTmdbActions
import com.github.avbox.osc.ui.page.ConfigTmdbState
import com.github.avbox.osc.ui.page.SubscribeMode
import com.github.avbox.osc.ui.page.SubscribeSource
import com.github.avbox.osc.ui.page.TmdbPosterStyle
import com.github.avbox.osc.ui.page.TmdbTest
import com.github.avbox.osc.ui.page.parseSubscribe
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.TmdbImages
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.tmdb_test_api_fail
import com.github.avbox.shared.ui.resources.tmdb_test_api_ok
import com.github.avbox.shared.ui.resources.tmdb_test_image_fail
import com.github.avbox.shared.ui.resources.tmdb_test_image_ok
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

private const val HINT_MILLIS = 5000L

private const val IMPORTING_HINT = "正在读取源…"

private fun notifyTmdbConfigChanged() {
    runCatching {
        Thread {
            runCatching { TmdbPoster.notifyConfigChanged() }
        }.apply {
            name = "tmdb-config-change"
            isDaemon = true
        }.start()
    }
}

@Composable
internal fun DesktopConfigManagePage(
    configVersion: Int,
    onNavigateBack: () -> Unit,
    onConfigChanged: () -> Unit,
) {
    val config = remember(configVersion) { DesktopConfigStore.current() }
    val activeUrl = config.label
    var listVersion by remember { mutableStateOf(0) }
    var hint by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    var manageMode by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var editTarget by remember { mutableStateOf<SubscribeSource?>(null) }
    var tmdbState by remember {
        mutableStateOf(
            ConfigTmdbState(
                enabled = TmdbImages.isEnabled(),
                posterStyle = TmdbPosterStyle.of(KV.get(KVKeys.TMDB_POSTER_STYLE, 0)),
                apiKey = TmdbImages.configuredApiKey(),
                apiBase = KV.get(KVKeys.TMDB_API_BASE, ""),
                imageBase = KV.get(KVKeys.TMDB_IMAGE_BASE, ""),
            ),
        )
    }
    var tmdbTesting by remember { mutableStateOf(TmdbTest.None) }
    var tmdbToast by remember { mutableStateOf<String?>(null) }
    val tmdbApiOk = stringResource(Res.string.tmdb_test_api_ok)
    val tmdbApiFail = stringResource(Res.string.tmdb_test_api_fail)
    val tmdbImageOk = stringResource(Res.string.tmdb_test_image_ok)
    val tmdbImageFail = stringResource(Res.string.tmdb_test_image_fail)
    DisposableEffect(Unit) {
        onDispose { notifyTmdbConfigChanged() }
    }

    LaunchedEffect(hint) {
        if (hint.isNotEmpty()) {
            delay(HINT_MILLIS)
            hint = ""
        }
    }

    val state = remember(config, listVersion, manageMode, selected, editTarget) {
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
            clearToast = { tmdbToast = null },
            cancelPendingSwitch = {},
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
                scope.launch {
                    hint = IMPORTING_HINT
                    val outcome = withContext(Dispatchers.IO) { importVodSubscribe(item.url, item.name) }
                    hint = outcome.message.orEmpty()
                    if (!outcome.failed) onConfigChanged()
                }
            },
            enableAndSwitch = {},
            followLiveNow = {},
            deleteSelected = { mode ->
                if (mode == SubscribeMode.Vod) {
                    val urls = selected.map { parseSubscribe(it).url }
                    val removingActive = urls.isNotEmpty() && urls.contains(activeUrl)
                    val sources = if (removingActive) DesktopConfigStore.current().sources else emptyList()
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            sources.forEach { source ->
                                DesktopLocalSource.removeForApi(source.api)
                                DesktopRuntime.removeSourceCache(source.api)
                            }
                            urls.forEach {
                                DesktopLocalSource.removeForOrigin(it)
                                DesktopConfigStore.removeSubscribe(it)
                            }
                            if (removingActive) DesktopConfigStore.clear()
                        }
                        listVersion++
                        manageMode = false
                        selected = emptySet()
                        onConfigChanged()
                    }
                }
            },
            commitAdd = { vod, name, url ->
                if (vod && url.isNotBlank()) {
                    val target = url.trim()
                    val items = DesktopConfigStore.addSubscribe(name, target)
                    listVersion++
                    if (items.size == 1) {
                        scope.launch {
                            hint = IMPORTING_HINT
                            val outcome = withContext(Dispatchers.IO) { importVodSubscribe(target, name) }
                            hint = outcome.message.orEmpty()
                            if (!outcome.failed) onConfigChanged()
                        }
                    }
                }
            },
            commitEdit = { vod, target, name, url ->
                if (vod && url.isNotBlank()) {
                    val newUrl = url.trim()
                    DesktopConfigStore.renameSubscribe(target.url, name, newUrl)
                    listVersion++
                    editTarget = null
                    if (target.url == activeUrl && newUrl != activeUrl) {
                        scope.launch {
                            hint = IMPORTING_HINT
                            val outcome = withContext(Dispatchers.IO) { importVodSubscribe(newUrl, name) }
                            hint = outcome.message.orEmpty()
                            if (!outcome.failed) onConfigChanged()
                        }
                    }
                }
            },
            tmdb = ConfigTmdbActions(
                setEnabled = { enabled ->
                    KV.put(KVKeys.TMDB_ENABLE, enabled)
                    tmdbState = tmdbState.copy(enabled = enabled)
                    notifyTmdbConfigChanged()
                },
                setPosterStyle = { style ->
                    KV.put(KVKeys.TMDB_POSTER_STYLE, style.ordinal)
                    tmdbState = tmdbState.copy(posterStyle = style)
                    notifyTmdbConfigChanged()
                },
                setApiKey = { value ->
                    KV.put(KVKeys.TMDB_API_KEY, value)
                    tmdbState = tmdbState.copy(apiKey = value)
                },
                setApiBase = { value -> tmdbState = tmdbState.copy(apiBase = value) },
                setImageBase = { value -> tmdbState = tmdbState.copy(imageBase = value) },
                commitApiBase = {
                    val normalized = TmdbApi.normalizeBaseUrl(tmdbState.apiBase)
                    KV.put(KVKeys.TMDB_API_BASE, normalized)
                    tmdbState = tmdbState.copy(
                        apiBase = normalized,
                        apiBaseError = normalized.isNotEmpty() && !TmdbApi.isValidBaseUrl(normalized),
                    )
                    notifyTmdbConfigChanged()
                },
                commitImageBase = {
                    val normalized = TmdbApi.normalizeBaseUrl(tmdbState.imageBase)
                    KV.put(KVKeys.TMDB_IMAGE_BASE, normalized)
                    tmdbState = tmdbState.copy(
                        imageBase = normalized,
                        imageBaseError = normalized.isNotEmpty() && !TmdbApi.isValidBaseUrl(normalized),
                    )
                    notifyTmdbConfigChanged()
                },
                testApi = {
                    if (tmdbTesting == TmdbTest.None) {
                        tmdbState = tmdbState.copy(apiBaseError = false)
                        tmdbTesting = TmdbTest.Api
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    TmdbApi.DefaultTmdbClient().testApi(TmdbImages.effectiveApiKey(), tmdbState.apiBase)
                                }.getOrDefault(false)
                            }
                            tmdbToast = if (ok) tmdbApiOk else tmdbApiFail
                            tmdbTesting = TmdbTest.None
                        }
                    }
                },
                testImage = {
                    if (tmdbTesting == TmdbTest.None) {
                        tmdbState = tmdbState.copy(imageBaseError = false)
                        tmdbTesting = TmdbTest.Image
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { TmdbApi.DefaultTmdbClient().testImage(tmdbState.imageBase) }
                                    .getOrDefault(false)
                            }
                            tmdbToast = if (ok) tmdbImageOk else tmdbImageFail
                            tmdbTesting = TmdbTest.None
                        }
                    }
                },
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
            state = state.copy(tmdb = tmdbState, tmdbTesting = tmdbTesting, toastEvent = tmdbToast),
            actions = actions,
            onNavigateBack = onNavigateBack,
            showLive = false,
        )
        if (hint.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp),
            ) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }
}

private class ImportOutcome(val failed: Boolean, val message: String?)

private fun importVodSubscribe(url: String, name: String): ImportOutcome =
    when (val result = DesktopConfigStore.importChecked(url, name)) {
        is ConfigImport.Ready -> ImportOutcome(false, result.note)
        is ConfigImport.Failed -> ImportOutcome(true, result.reason)
    }
