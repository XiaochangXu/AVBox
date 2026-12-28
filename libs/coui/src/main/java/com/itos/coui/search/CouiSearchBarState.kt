package com.itos.coui.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.itos.coui.motion.CouiSpring
import kotlin.math.pow

/** 查询和展开目标由宿主控制；各动画独立持有通道，随创建 state 的组合释放。 */
@Stable
class CouiSearchBarState internal constructor(expanded: Boolean) {
    var expanded by mutableStateOf(expanded)
        private set
    private val width = CouiSpring(if (expanded) 1000f else 0f, onUpdate = ::updateActiveIfCollapsing)
    private val cancel = CouiSpring(if (expanded) 1000f else 0f, onUpdate = ::updateActiveIfCollapsing)
    private val page = CouiSpring(if (expanded) 1000f else 0f, onUpdate = ::updateActiveIfCollapsing)
    private val results = CouiSpring(if (expanded) 1000f else 0f, onUpdate = ::updateActiveIfCollapsing)
    internal val widthProgress: Float get() = width.value / 1000f
    internal val cancelProgress: Float get() = cancel.value / 1000f
    internal val pageProgress: Float get() = page.value / 1000f
    internal var running by mutableStateOf(false)
        private set
    /** 折叠顶栏在搜索退场时决定保持折叠态（例如底层正文已滚离顶部），供 SearchBar 延续滚动投影。 */
    internal var retainScrollShadow: () -> Boolean = { false }
    /**
     * 搜索覆盖层与退场过渡是否在场；供结果层挂载、底层正文交互/滚动门控与折叠顶栏滚动锁共用。
     * 收起时仅在结果层淡出、取消胶囊归零且页面回落至阈值内后单向结束，不等待胶囊欠阻尼回弹尾声。
     */
    var active by mutableStateOf(expanded)
        private set
    /** 原首页在进入时使用立方淡出，退出使用线性淡入。 */
    val contentAlpha: Float get() = (1f - pageProgress).coerceIn(0f, 1f).let { if (expanded) it.pow(3) else it }
    val resultsAlpha: Float get() = (results.value / 1000f).coerceIn(0f, 1f)

    internal fun updateTarget(target: Boolean) {
        if (expanded == target) return
        expanded = target
        if (target) active = true
        running = true
        val end = if (target) 1000f else 0f
        // COUISearchBar 的宽度/取消路径运行中只修改目标，保留当前位置和速度。
        width.animateTo(end, .5f, .25f, onEnd = ::updateMotionState)
        cancel.animateTo(end, .5f, .25f, onEnd = ::updateMotionState)
        // 页面/结果保留共享弹簧适配；OEM setStartValue 的运行中语义及默认阈值尚缺实现材料。
        page.animateTo(end, .35f, onEnd = ::updateMotionState)
        results.animateTo(end, if (target) .35f else .1f, onEnd = ::updateMotionState)
    }

    internal fun dispose() {
        val end = if (expanded) 1000f else 0f
        width.snapTo(end)
        cancel.snapTo(end)
        page.snapTo(end)
        results.snapTo(end)
        running = false
        active = expanded
        retainScrollShadow = { false }
    }

    private fun updateMotionState() {
        running = width.isRunning || cancel.isRunning || page.isRunning || results.isRunning
        if (!expanded && !running) active = false
        else updateActiveIfCollapsing()
    }

    private fun updateActiveIfCollapsing() {
        if (expanded || !active) return
        // 收起阶段各通道须真正进入回落或已停止，避免快速展开后立即取消因初速度或 pending 半帧冲高反复翻转。
        val widthDone = !width.isRunning || width.value < 0f || (width.value <= 0f && width.velocity < 0f)
        val cancelDone = !cancel.isRunning || cancel.value < 0f || (cancel.value <= 0f && cancel.velocity < 0f)
        val pageDone = !page.isRunning || page.value < 0f ||
            (page.value <= PageExitActiveThreshold && page.velocity < 0f)
        val resultsDone = !results.isRunning && results.value <= 0f
        if (widthDone && cancelDone && pageDone && resultsDone) active = false
    }

    private companion object {
        const val PageExitActiveThreshold = 50f
    }
}

@Composable
fun rememberCouiSearchBarState(expanded: Boolean): CouiSearchBarState {
    val state = remember { CouiSearchBarState(expanded) }
    SideEffect { state.updateTarget(expanded) }
    DisposableEffect(state) { onDispose { state.dispose() } }
    return state
}
