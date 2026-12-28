package com.github.avbox.osc.ui

/**
 * 底栏条目模型：页面项按 pager 顺序排列，直播入口插在中间槽 [liveIndex]。
 * 直播项不参与选中态，因此 [selectedIndex] 恒指向某个页面项。
 */
internal data class CouiNavBarState(
    val selectedIndex: Int,
    val itemCount: Int,
    val liveVisible: Boolean,
    val liveIndex: Int,
)

internal enum class NavPageSource { TRANSITION, HOME, PAGE }

internal object CouiNavContract {

    /** 直播插在页面列表的中间位：4 个页面时落在「记录」与「追剧」之间。 */
    fun liveSlot(pageCount: Int): Int = pageCount / 2

    fun navBarState(page: Int, pageCount: Int, navLiveHidden: Boolean): CouiNavBarState {
        val safePage = page.coerceIn(0, pageCount - 1)
        val slot = liveSlot(pageCount)
        return if (navLiveHidden) {
            CouiNavBarState(
                selectedIndex = safePage,
                itemCount = pageCount,
                liveVisible = false,
                liveIndex = pageCount,
            )
        } else {
            CouiNavBarState(
                selectedIndex = if (safePage < slot) safePage else safePage + 1,
                itemCount = pageCount + 1,
                liveVisible = true,
                liveIndex = slot,
            )
        }
    }

    /** 条目下标 → pager 页下标；直播位与越界返回 null。 */
    fun pageForItemIndex(index: Int, pageCount: Int, liveVisible: Boolean): Int? {
        if (index < 0) return null
        if (!liveVisible) return index.takeIf { it < pageCount }
        val slot = liveSlot(pageCount)
        return when {
            index < slot -> index
            index == slot -> null
            index <= pageCount -> index - 1
            else -> null
        }
    }

    fun pageChangeIsAnimated(navAnimationDisabled: Boolean): Boolean = !navAnimationDisabled

    fun dragSkipIndex(state: CouiNavBarState): Int? = state.liveIndex.takeIf { state.liveVisible }

    /** 过渡中或目标页源尚未 recorded 时用过渡源；稳态按是否首页分流。 */
    fun navPageSource(
        isHome: Boolean,
        transitioning: Boolean,
        targetRecorded: Boolean = true,
    ): NavPageSource = when {
        transitioning || !targetRecorded -> NavPageSource.TRANSITION
        isHome -> NavPageSource.HOME
        else -> NavPageSource.PAGE
    }
}
