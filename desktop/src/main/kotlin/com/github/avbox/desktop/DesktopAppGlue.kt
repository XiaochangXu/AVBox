package com.github.avbox.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.ui.components.VodCardMenuState
import com.github.avbox.osc.ui.components.rememberVodCardMenuState
import com.github.avbox.osc.ui.components.toVodInfo
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.toast_added_to_collect
import com.github.avbox.shared.ui.resources.toast_removed_from_collect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.event.KeyEvent

internal const val PIP_KEY_SEEK_MS = 10_000L

/**
 * 桌面端全局按键路由：只决定"这一下按到哪条"，动作由调用方注入。
 * ESC 优先级：字幕面板 → 全屏控制 → 浮层 → Web → 返回栈。
 */
internal class DesktopKeyDispatcher(
    private val isSubtitlePanelOpen: () -> Boolean,
    private val closeSubtitlePanel: () -> Unit,
    private val isFullscreen: () -> Boolean,
    private val onFullscreenEscape: () -> Unit,
    private val onFullscreenTogglePause: () -> Unit,
    private val onFullscreenSeek: (Long) -> Unit,
    private val onEscape: () -> Boolean,
) {
    private val manager = KeyboardFocusManager.getCurrentKeyboardFocusManager()

    private val dispatcher = KeyEventDispatcher { event ->
        when {
            event.id != KeyEvent.KEY_PRESSED -> false
            event.keyCode == KeyEvent.VK_ESCAPE && isSubtitlePanelOpen() -> {
                closeSubtitlePanel()
                true
            }

            isFullscreen() -> when (event.keyCode) {
                KeyEvent.VK_ESCAPE -> {
                    onFullscreenEscape()
                    true
                }

                KeyEvent.VK_SPACE -> {
                    onFullscreenTogglePause()
                    true
                }

                KeyEvent.VK_LEFT -> {
                    onFullscreenSeek(-PIP_KEY_SEEK_MS)
                    true
                }

                KeyEvent.VK_RIGHT -> {
                    onFullscreenSeek(PIP_KEY_SEEK_MS)
                    true
                }

                else -> false
            }

            event.keyCode == KeyEvent.VK_ESCAPE -> onEscape()
            else -> false
        }
    }

    fun install() {
        manager.addKeyEventDispatcher(dispatcher)
    }

    fun dispose() {
        manager.removeKeyEventDispatcher(dispatcher)
    }
}

/** 卡片点击分派：动作 / 文件夹 / 搜索 / 详情 四种目标。 */
internal fun dispatchDesktopCard(
    video: Movie.Video,
    queries: SourceQueries,
    navigator: DesktopNavigator,
    search: DesktopSearchController,
    folderMissingText: String,
    onTip: (String) -> Unit,
) {
    DesktopCrashLog.note("card dispatch key=" + video.sourceKey + " id=" + video.id)
    when (val target = resolveDesktopCardTarget(video)) {
        is DesktopCardTarget.Action -> queries.action(video.sourceKey, target.action)

        is DesktopCardTarget.Folder -> {
            val folderId = target.video.id.orEmpty()
            if (folderId.isEmpty()) {
                onTip(folderMissingText)
            } else {
                navigator.push(DesktopRoute.Folder(folderId, target.video.name.orEmpty(), target.video.sourceKey))
            }
        }

        is DesktopCardTarget.Search -> {
            search.reset()
            navigator.push(DesktopRoute.Search(target.title))
        }

        is DesktopCardTarget.Detail -> {
            navigator.push(DesktopRoute.Detail(target.video.id.orEmpty(), target.video.sourceKey))
        }
    }
}

/** 深链打开：订阅不一致时先切订阅，切不到回落搜索页。 */
internal fun openRoutedTarget(
    cid: String?,
    vodId: String?,
    sourceKey: String?,
    name: String?,
    scope: CoroutineScope,
    navigator: DesktopNavigator,
    home: DesktopHomeController,
    library: DesktopLibraryController,
    switchingText: String,
    onTip: (String?) -> Unit,
    onConfigChanged: () -> Unit,
) {
    if (vodId.isNullOrEmpty()) return
    val currentCid = CurrentSubscription.cid()
    val targetCid = cid?.takeIf { it.isNotEmpty() }
    when {
        targetCid != null && targetCid != currentCid -> {
            if (targetCid !in DesktopConfigStore.subscribes()) {
                navigator.push(DesktopRoute.Search(name))
            } else {
                scope.launch {
                    onTip(switchingText)
                    val switched = withContext(Dispatchers.IO) {
                        DesktopConfigStore.switchSubscribe(targetCid)?.also {
                            DesktopRuntime.refreshConfig()
                        }
                    }
                    if (switched == null) {
                        navigator.push(DesktopRoute.Search(name))
                        return@launch
                    }
                    onConfigChanged()
                    home.selectHomeSource(null)
                    library.refreshSourceNames()
                    if (sourceKey.isNullOrEmpty() || DesktopConfigStore.current().source(sourceKey) != null) {
                        navigator.push(DesktopRoute.Detail(vodId, sourceKey))
                    } else {
                        navigator.push(DesktopRoute.Search(name))
                    }
                }
            }
        }

        sourceKey.isNullOrEmpty() || DesktopConfigStore.current().source(sourceKey) != null -> {
            navigator.push(DesktopRoute.Detail(vodId, sourceKey))
        }

        else -> {
            navigator.push(DesktopRoute.Search(name))
        }
    }
}

/** 卡片菜单的收藏读写；文案在组合期解析。 */
@Composable
internal fun rememberDesktopCardMenu(
    scope: CoroutineScope,
    onTip: (String) -> Unit,
): VodCardMenuState {
    val addedText = stringResource(Res.string.toast_added_to_collect)
    val removedText = stringResource(Res.string.toast_removed_from_collect)
    return rememberVodCardMenuState(
        lookupCollected = { video ->
            withContext(Dispatchers.IO) { AppGraph.collectRepository.isVodCollect(video.sourceKey, video.id) }
        },
        onCollectToggle = { video, toCollect ->
            scope.launch(Dispatchers.IO) {
                val info = toVodInfo(video)
                if (toCollect) {
                    AppGraph.collectRepository.insertVodCollect(video.sourceKey, info)
                } else {
                    AppGraph.collectRepository.deleteVodCollect(video.sourceKey, info)
                }
            }
            onTip(if (toCollect) addedText else removedText)
        },
    )
}
