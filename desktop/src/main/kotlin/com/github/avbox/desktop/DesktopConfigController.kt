package com.github.avbox.desktop

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.api.TmdbApi
import com.github.avbox.osc.api.TmdbPoster
import com.github.avbox.osc.ui.page.ConfigTmdbActions
import com.github.avbox.osc.ui.page.ConfigTmdbState
import com.github.avbox.osc.ui.page.SubscribeSource
import com.github.avbox.osc.ui.page.TmdbPosterStyle
import com.github.avbox.osc.ui.page.TmdbTest
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.TmdbImages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val IMPORTING_HINT = "正在读取源…"

/**
 * 桌面订阅管理页的 controller：订阅增删改、导入、TMDB 配置与连通性测试。
 * 桌面端不在门禁判定域内，改动需人工核对分层与渲染边界。
 */
@Stable
internal class DesktopConfigController(private val scope: CoroutineScope) {

    /** 订阅列表代次：增删改后 +1，作为页面 `state` 的 remember key。 */
    var listVersion by mutableStateOf(0)
        private set

    /** 底部提示条文案（导入中 / 导入结果），由页面在 5s 后清空。 */
    var hint by mutableStateOf("")
        private set

    var tmdbState by mutableStateOf(loadTmdbState())
        private set

    var tmdbTesting by mutableStateOf(TmdbTest.None)
        private set

    var tmdbToast by mutableStateOf<String?>(null)
        private set

    fun dismissHint() {
        hint = ""
    }

    fun clearToast() {
        tmdbToast = null
    }

    fun notifyTmdbConfigChanged() {
        runCatching {
            Thread {
                runCatching { TmdbPoster.notifyConfigChanged() }
            }.apply {
                name = "tmdb-config-change"
                isDaemon = true
            }.start()
        }
    }

    /** 切换订阅源：导入并回报结果，未失败时由页面刷新配置。 */
    fun switchTo(item: SubscribeSource, onApplied: () -> Unit) {
        importSubscribe(url = item.url, name = item.name, onApplied = onApplied)
    }

    /** 删除所选订阅；删除包含当前源的条目时顺带清空订阅（与原实现一致）。 */
    fun deleteSubscribes(urls: List<String>, activeUrl: String, onFinished: () -> Unit) {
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
            onFinished()
        }
    }

    /** 新增订阅：首个订阅会顺带触发一次导入。 */
    fun addSubscribe(vod: Boolean, name: String, url: String, onApplied: () -> Unit) {
        if (!vod || url.isBlank()) return
        val target = url.trim()
        val items = DesktopConfigStore.addSubscribe(name, target)
        listVersion++
        if (items.size == 1) {
            importSubscribe(url = target, name = name, onApplied = onApplied)
        }
    }

    /** 重命名/改址；改的是当前源时重新导入。返回 false 表示入参不成立、未做任何写入。 */
    fun renameSubscribe(
        vod: Boolean,
        target: SubscribeSource,
        name: String,
        url: String,
        activeUrl: String,
        onApplied: () -> Unit,
    ): Boolean {
        if (!vod || url.isBlank()) return false
        val newUrl = url.trim()
        DesktopConfigStore.renameSubscribe(target.url, name, newUrl)
        listVersion++
        if (target.url == activeUrl && newUrl != activeUrl) {
            importSubscribe(url = newUrl, name = name, onApplied = onApplied)
        }
        return true
    }

    private fun importSubscribe(url: String, name: String, onApplied: () -> Unit) {
        scope.launch {
            hint = IMPORTING_HINT
            val outcome = withContext(Dispatchers.IO) { importVodSubscribe(url, name) }
            hint = outcome.message.orEmpty()
            if (!outcome.failed) onApplied()
        }
    }

    /** TMDB 配置动作；成功/失败文案由页面从资源取，controller 不依赖 `R`。 */
    fun tmdbActions(
        apiOk: String,
        apiFail: String,
        imageOk: String,
        imageFail: String,
    ): ConfigTmdbActions = ConfigTmdbActions(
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
                    tmdbToast = if (ok) apiOk else apiFail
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
                    tmdbToast = if (ok) imageOk else imageFail
                    tmdbTesting = TmdbTest.None
                }
            }
        },
    )
}

private fun loadTmdbState(): ConfigTmdbState = ConfigTmdbState(
    enabled = TmdbImages.isEnabled(),
    posterStyle = TmdbPosterStyle.of(KV.get(KVKeys.TMDB_POSTER_STYLE, 0)),
    apiKey = TmdbImages.configuredApiKey(),
    apiBase = KV.get(KVKeys.TMDB_API_BASE, ""),
    imageBase = KV.get(KVKeys.TMDB_IMAGE_BASE, ""),
)

private class ImportOutcome(val failed: Boolean, val message: String?)

private fun importVodSubscribe(url: String, name: String): ImportOutcome =
    when (val result = DesktopConfigStore.importChecked(url, name)) {
        is ConfigImport.Ready -> ImportOutcome(false, result.note)
        is ConfigImport.Failed -> ImportOutcome(true, result.reason)
    }
