package com.github.avbox.osc.player.danmu

import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import com.github.avbox.osc.player.danmu.DanmakuApi
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.player.controller.PlayerControlApi
import com.github.avbox.osc.ui.settings.toUi
import com.github.avbox.osc.util.AppLog
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private const val DANMU_PLACEHOLDER_MAX_COUNT = 2
private const val DANMU_PLACEHOLDER_MAX_CHARS = 512
private const val DANMU_PLACEHOLDER_MAX_RETRY = 1
private const val DANMU_PLACEHOLDER_RETRY_BASE_MS = 3000L

class DanmuLoadController(private val controller: PlayerControlApi?) {

    fun interface LoadCallback {
        fun onFailed()
    }

    private val handler = Handler(Looper.getMainLooper())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val loadSeq = AtomicInteger()

    private var executor: ExecutorService? = null

    private var items: List<DanmuItem> = emptyList()

    private var danmuText: String = ""

    private var danmuTitle: String = ""

    private var danmuEpisode: String = ""

    private var temporarilyClosed: Boolean = false

    private var overlayHidden: Boolean = false

    private var placeholderRetryCount: Int = 0

    private var parseFailed: Boolean = false

    private var loadCallback: LoadCallback? = null

    init {
        applySettings(false)
        scope.launch {
            DanmuSettingsStore.state.collect { publish() }
        }
        scope.launch {
            DanmuSettingsStore.state
                .map { it.open }
                .distinctUntilChanged()
                .drop(1)
                .filter { it }
                .collect { reopen() }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun applySettings(reload: Boolean) {
        if (DanmuSettingsStore.current.open && items.isEmpty() && !parseFailed && danmuText.isNotEmpty()) {
            placeholderRetryCount = 0
            parse(danmuText)
            return
        }
        publish()
    }

    private fun reopen() {
        temporarilyClosed = false
        if (items.isEmpty() && danmuText.isNotEmpty()) {
            placeholderRetryCount = 0
            parseFailed = false
            parse(danmuText)
            return
        }
        publish()
    }

    fun check(danmu: String?) {
        check(danmu, "", "")
    }

    fun check(danmu: String?, title: String?, episode: String?) {
        check(danmu, title, episode, null)
    }

    fun check(danmu: String?, title: String?, episode: String?, callback: LoadCallback?) {
        DanmuSourceText.cancel()
        loadCallback = callback
        temporarilyClosed = false
        placeholderRetryCount = 0
        parseFailed = false
        danmuText = if (danmu.isNullOrEmpty()) "" else danmu.trim { it <= ' ' }
        danmuTitle = if (title.isNullOrEmpty()) "" else title
        danmuEpisode = if (episode.isNullOrEmpty()) "" else episode
        loadSeq.incrementAndGet()
        items = emptyList()
        val hasDanmu = !TextUtils.isEmpty(danmuText)
        controller?.setHasDanmu(hasDanmu)
        publish()
        if (!hasDanmu || !DanmuSettingsStore.current.open) return
        parse(danmuText)
    }

    fun reset() {
        DanmakuApi.cancel()
        loadSeq.incrementAndGet()
        temporarilyClosed = false
        placeholderRetryCount = 0
        parseFailed = false
        danmuText = ""
        danmuTitle = ""
        danmuEpisode = ""
        items = emptyList()
        loadCallback = null
        controller?.setHasDanmu(false)
        publish()
    }

    fun reloadForPlayback() {
        publish()
    }

    fun toggle(): Boolean {
        temporarilyClosed = !temporarilyClosed
        if (!temporarilyClosed && items.isEmpty() && danmuText.isNotEmpty() && DanmuSettingsStore.current.open) {
            placeholderRetryCount = 0
            parseFailed = false
            parse(danmuText)
        }
        publish()
        return !temporarilyClosed
    }

    fun setOverlayHidden(hidden: Boolean) {
        if (overlayHidden == hidden) return
        overlayHidden = hidden
        publish()
    }

    fun destroy() {
        scope.cancel()
        reset()
        handler.removeCallbacksAndMessages(null)
        executor?.shutdownNow()
        executor = null
    }

    private fun parse(danmu: String) {
        val seq = loadSeq.incrementAndGet()
        AppLog.i("echo-danmu load title: " + danmuTitle + ", episode: " + danmuEpisode + ", source: " + sourceSummary(danmu))
        var worker = executor
        if (worker == null || worker.isShutdown) {
            worker = Executors.newSingleThreadExecutor()
            executor = worker
        }
        worker.execute {
            val text = if (danmu.startsWith("file")) {
                FileUtils.read(danmu)
            } else {
                DanmuSourceText.fetch(danmu) { seq != loadSeq.get() }
            }
            if (seq != loadSeq.get()) return@execute
            val parsed = DanmuParser.parseXml(text)
            if (seq != loadSeq.get()) return@execute
            AppLog.i("echo-danmu parsed count: " + parsed.size)
            handler.post {
                if (seq != loadSeq.get()) return@post
                if (retryPlaceholderLoad(seq, danmu, text, parsed.size)) return@post
                placeholderRetryCount = 0
                items = parsed
                if (parsed.isEmpty()) {
                    AppLog.e("echo-danmu empty after parse")
                    parseFailed = true
                    notifyLoadFailed(seq)
                } else {
                    parseFailed = false
                    clearLoadCallback(seq)
                }
                publish()
            }
        }
    }

    private fun retryPlaceholderLoad(seq: Int, danmu: String, text: String, count: Int): Boolean {
        if (!danmu.startsWith("http")) return false
        if (count > DANMU_PLACEHOLDER_MAX_COUNT) return false
        if (count == 0 && (text.isEmpty() || text.length > DANMU_PLACEHOLDER_MAX_CHARS)) return false
        if (placeholderRetryCount >= DANMU_PLACEHOLDER_MAX_RETRY) return false
        placeholderRetryCount++
        val delayMs = DANMU_PLACEHOLDER_RETRY_BASE_MS * placeholderRetryCount
        AppLog.i("echo-danmu placeholder retry=$placeholderRetryCount delay=$delayMs count=$count")
        handler.postDelayed({
            if (seq != loadSeq.get()) return@postDelayed
            parse(danmu)
        }, delayMs)
        return true
    }

    private fun publish() {
        val state = controller?.getUiState() ?: return
        val visible = DanmuSettingsStore.current.open &&
            !temporarilyClosed &&
            !overlayHidden &&
            items.isNotEmpty()
        state.updateDanmuItems(items)
        state.updateDanmuSettings(DanmuSettingsStore.current.toUi())
        state.updateDanmuVisible(visible)
    }

    private fun clearLoadCallback(seq: Int) {
        if (seq == loadSeq.get()) loadCallback = null
    }

    private fun notifyLoadFailed(seq: Int) {
        if (seq != loadSeq.get() || loadCallback == null) return
        val callback = loadCallback
        loadCallback = null
        callback?.onFailed()
    }

    private fun sourceSummary(danmu: String?): String {
        if (danmu.isNullOrEmpty()) return ""
        if (danmu.startsWith("http") || danmu.startsWith("file")) return danmu
        return "inline xml length=" + danmu.length
    }
}
