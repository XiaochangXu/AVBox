package com.itos.coui.overlay

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex

/** 当前条目所在的浮层层级; null 表示页面层。面板内容里再打开的菜单/弹窗必须叠在打开它的那一层之上。 */
internal val LocalCouiOverlayLevel = compositionLocalOf<Float?> { null }

/** 同一窗口内的浮层登记表。条目按 zIndex 排序, 最上层独占返回键与外部点击。 */
class CouiOverlayController internal constructor() {

    private val entries = mutableStateListOf<CouiOverlayEntry>()

    val depth: Int get() = entries.size

    val hasEntries: Boolean get() = entries.isNotEmpty()

    internal fun attach(entry: CouiOverlayEntry) {
        entries.add(entry)
        entries.sortBy { it.zIndex }
    }

    internal fun detach(entry: CouiOverlayEntry) {
        entries.remove(entry)
    }

    /** 请求关闭最上层条目；无条目时返回 false, 把返回键交还宿主。不响应返回的条目只拦截不关闭。 */
    fun dismissTop(): Boolean {
        val top = entries.lastOrNull() ?: return false
        if (!top.allowBackDismiss()) return true
        top.onDismissRequest()
        return true
    }

    @Composable
    internal fun Render(modifier: Modifier = Modifier) {
        if (entries.isEmpty()) return
        Box(modifier.fillMaxSize()) {
            entries.forEach { entry ->
                key(entry) {
                    Box(Modifier.fillMaxSize().zIndex(entry.zIndex)) {
                        CompositionLocalProvider(LocalCouiOverlayLevel provides entry.zIndex) {
                            entry.content()
                        }
                    }
                }
            }
        }
    }
}

internal class CouiOverlayEntry(
    val zIndex: Float,
    val onDismissRequest: () -> Unit,
    val allowBackDismiss: () -> Boolean,
    val content: @Composable () -> Unit,
)

/** 把内容登记到最近的 [CouiOverlayHost]。缺少宿主直接失败, 不允许静默不显示。 */
@Composable
fun rememberCouiOverlayEntry(
    zIndex: Float = CouiOverlayZ.Sheet,
    dismissOnBackPress: Boolean = true,
    onDismissRequest: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val controller = checkNotNull(LocalCouiOverlayHost.current) { "缺少 CouiOverlayHost" }
    val parentLevel = LocalCouiOverlayLevel.current
    val resolvedZIndex = parentLevel?.plus(1f) ?: zIndex
    val currentDismiss by rememberUpdatedState(onDismissRequest)
    val currentBackDismiss by rememberUpdatedState(dismissOnBackPress)
    val currentContent by rememberUpdatedState(content)
    val movable = remember { movableContentOf { currentContent() } }
    DisposableEffect(controller, resolvedZIndex) {
        val entry = CouiOverlayEntry(resolvedZIndex, { currentDismiss() }, { currentBackDismiss }) { movable() }
        controller.attach(entry)
        onDispose { controller.detach(entry) }
    }
}
