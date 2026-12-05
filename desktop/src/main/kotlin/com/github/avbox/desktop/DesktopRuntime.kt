package com.github.avbox.desktop

import com.github.avbox.desktop.node.DesktopNodeArtifacts
import com.github.avbox.desktop.node.DesktopNodeBridge
import com.github.avbox.desktop.node.DesktopNodeMarks
import com.github.avbox.desktop.node.DesktopNodeSource
import com.github.catvod.crawler.js.JsHosts
import com.whl.quickjs.wrapper.QuickJsNative
import com.github.avbox.osc.player.danmu.DanmakuApi
import com.github.avbox.osc.player.danmu.DanmakuEnv
import com.github.avbox.osc.player.danmu.DanmakuMessage
import com.github.avbox.osc.data.AppDataManager
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SourceRegistry
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.ui.platform.DanmuSource
import com.github.avbox.osc.util.AppLog
import com.github.avbox.shared.core.PlatformEnv
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

object DesktopRuntime {

    private const val TAG = "DesktopRuntime"

    private val nodeWeb = MutableStateFlow<DesktopWebRequest?>(null)

    val pendingWeb: StateFlow<DesktopWebRequest?> = nodeWeb.asStateFlow()

    @Volatile
    private var bridge: DesktopNodeBridge? = null

    @Volatile
    private var py: DesktopPySource? = null

    @Volatile
    private var node: DesktopNodeSource? = null

    @Volatile
    private var js: DesktopJsSource? = null

    @Volatile
    private var spiderRouter: DesktopSpiderRouter? = null

    fun install(
        runtime: DesktopPyRuntime = DesktopPyRuntime.fromEnvironment(),
        nodeRuntime: DesktopNodeRuntime = DesktopNodeRuntime.fromEnvironment(),
    ) {
        installCryptoProvider()
        installData()
        bindHistoryCid()
        DesktopImageLoader.install()
        DesktopCookies.install()
        installDanmaku()
        val pySource = if (runtime.isAvailable()) {
            val process = runtime.createProcess { sites() }
            val created = DesktopPySource(process)
            process.localServer().proxy = { params -> created.proxyLocal(params) }
            created
        } else {
            AppLog.e(TAG, "CPython runtime missing, py sources disabled", null)
            null
        }
        val nodeBridge = DesktopNodeBridge()
        if (nodeBridge.startBridge() > 0) {
            nodeBridge.webSink = { request -> nodeWeb.value = request }
            nodeBridge.danmuSink = { url -> DesktopPlayer.pushDanmaku(url) }
            nodeBridge.playInfoSink = { DesktopPlayer.nodePlayInfo() }
            nodeBridge.clearDanmuSink = { DesktopPlayer.clearDanmaku() }
            bridge = nodeBridge
        } else {
            AppLog.e(TAG, "node bridge unavailable, node web requests disabled", null)
        }
        val nodeSource = if (nodeRuntime.isAvailable()) {
            DesktopNodeSource(nodeRuntime, bridge = nodeBridge)
        } else {
            AppLog.e(TAG, "node runtime missing, node sources disabled", null)
            null
        }
        nodeBridge.normalize = { url -> nodeSource?.normalizeRuntimeUrl(url) ?: url }
        val modules = DesktopModuleSource()
        JsHosts.install(DesktopJsHost(modules, DesktopCookies.store))
        if (!runCatching { QuickJsNative.load() }.getOrDefault(false)) {
            AppLog.e(TAG, "quickjs native missing, client js sources disabled", null)
        }
        val jsSource = DesktopJsSource(modules)
        py = pySource
        node = nodeSource
        js = jsSource
        DesktopConfigStore.siteCatalogProvider = { api ->
            val source = nodeSource ?: throw IllegalStateException(DesktopNodeMarks.RUNTIME_MISSING)
            source.catalog(api)
        }
        DesktopConfigStore.clientJsVerifier = { api, key -> jsSource?.verify(api, key) == true }
        DesktopConfigStore.siteEntryDropper = { api -> nodeSource?.dropEntry(api) }
        DesktopConfigStore.nodeStampProvider = { url -> DesktopNodeArtifacts.remoteVersion(url) }
        val router = DesktopSpiderRouter(pySource, nodeSource, jsSource)
        spiderRouter = router
        SourceRegistry.install { DesktopSourceRegistry({ bean -> router.spider(bean) }) }
        val config = DesktopConfigStore.current()
        val sources = config.sources
        val hasPySite = sources.any { DesktopSourceSupport.spiderKind(it.api) == DesktopSpiderKind.Py }
        pySource?.takeIf { hasPySite }?.let { source ->
            Thread {
                runCatching { source.process().ensureStarted() }
            }.apply {
                name = "py-warmup"
                isDaemon = true
            }.start()
        }
        nodeSource?.preload(listOfNotNull(config.homeSourceBean()))
    }

    fun isAvailable(): Boolean = py != null || node != null || js != null

    private fun installData() {
        val dir = File(PlatformEnv.current().files.filesDir, "databases")
        dir.mkdirs()
        AppDataManager.init(dir)
    }

    private fun bindHistoryCid() {
        val cid = CurrentSubscription.cid()
        if (cid.isEmpty()) return
        Thread({
            runCatching { runBlocking { AppGraph.historyRepository.bindEmptyCid(cid) } }
                .onFailure { AppLog.e(TAG, it) }
        }, "history-cid-bind").start()
    }

    private fun installDanmaku() {
        DanmakuApi.env = object : DanmakuEnv {
            override fun enabled(): Boolean = DanmuSettingsStore.current.open

            override fun configApi(): String = DesktopConfigStore.current().danmaku

            override fun message(key: DanmakuMessage): String = when (key) {
                DanmakuMessage.SEARCH_API_EMPTY -> "弹幕搜索接口为空"
                DanmakuMessage.URL_EMPTY -> "弹幕地址为空"
                DanmakuMessage.CONTENT_EMPTY -> "弹幕内容为空"
                DanmakuMessage.SEARCH_FAILED -> "弹幕搜索失败"
            }
        }
        DanmuSource.search = { word, episode -> runCatching { DanmakuApi.searchList(word, episode) } }
        DanmuSource.load = { item -> runCatching { DanmakuApi.loadSearchResult(item) } }
        DanmuSource.cancel = { DanmakuApi.cancel() }
    }

    fun proxyLocal(params: MutableMap<String, String>): ProxyPayload? = spiderRouter?.proxyLocal(params)

    fun consumePendingWeb() {
        nodeWeb.value = null
    }

    private fun installCryptoProvider() {
        try {
            if (java.security.Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
                java.security.Security.addProvider(BouncyCastleProvider())
                AppLog.i("$TAG bouncycastle provider installed")
            }
        } catch (th: Throwable) {
            AppLog.e(TAG, "bouncycastle provider install failed", th)
        }
    }

    fun removeSourceCache(api: String?) {
        node?.removeCache(api)
    }

    fun preloadHome() {
        node?.preload(listOfNotNull(DesktopConfigStore.current().homeSourceBean()))
    }

    fun autoRefreshSubscribe(): Boolean {
        if (DesktopPlayer.isBusy()) {
            AppLog.i("$TAG config auto refresh skipped: player busy")
            return false
        }
        val candidate = DesktopConfigStore.fetchActiveChangedBody()
        if (candidate != null) {
            if (DesktopPlayer.isBusy()) {
                AppLog.i("$TAG config auto refresh dropped: player busy during fetch")
                return false
            }
            return DesktopConfigStore.applyRefreshedBody(candidate.first, candidate.second)
        }
        // 普通 JSON 订阅不适用（未变化/非远程）时，再试 node md5 订阅的 catalog 重建
        val nodeCandidate = DesktopConfigStore.fetchNodeCatalogChanged() ?: return false
        if (DesktopPlayer.isBusy()) {
            AppLog.i("$TAG node catalog auto refresh dropped: player busy during fetch")
            return false
        }
        return DesktopConfigStore.applyNodeCatalogRefresh(nodeCandidate)
    }

    fun refreshConfig() {
        DesktopNodePlay.clear()
        py?.let { active ->
            active.invalidate()
            active.process().refreshConfig()
        }
        node?.let { active ->
            active.invalidate()
            active.preload(listOfNotNull(DesktopConfigStore.current().homeSourceBean()))
        }
        js?.invalidate()
        spiderRouter?.reset()
    }

    fun close() {
        val activePy = py
        val activeNode = node
        val activeJs = js
        py = null
        node = null
        js = null
        spiderRouter = null
        DesktopConfigStore.siteCatalogProvider = null
        DesktopConfigStore.clientJsVerifier = null
        DesktopConfigStore.siteEntryDropper = null
        DesktopConfigStore.nodeStampProvider = null
        try {
            activePy?.close()
        } catch (th: Throwable) {
            AppLog.e(TAG, "close py source failed", th)
        }
        try {
            activeNode?.close()
        } catch (th: Throwable) {
            AppLog.e(TAG, "close node source failed", th)
        }
        try {
            activeJs?.close()
        } catch (th: Throwable) {
            AppLog.e(TAG, "close js source failed", th)
        }
        runCatching { bridge?.stop() }
        bridge = null
        AppDataManager.close()
    }

    private fun sites(): List<Map<String, Any?>> {
        return DesktopConfigStore.current().sources.map { site ->
            mapOf<String, Any?>(
                "api" to site.api,
                "key" to site.key,
                "ext" to site.ext,
            )
        }
    }
}
