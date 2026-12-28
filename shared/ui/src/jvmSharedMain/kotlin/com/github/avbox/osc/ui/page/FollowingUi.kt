package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Immutable

/**
 * 追番页数据（桌面 Material 版与安卓 Coui 版共用同一份边界）。
 *
 * 只装数据，不放派生量：`visible` / `follows` 仍由页面 `remember` 计算，
 * 避免出现两份缓存口径。新增字段时两侧页面同时可见，不会只改一侧。
 */
@Immutable
data class FollowingUiState(
    val items: List<FollowEntry> = emptyList(),
    val loading: Boolean = false,
    val today: Int = 0,
    val selectedDay: Int? = null,
    val editMode: Boolean = false,
    val selected: Set<Int> = emptySet(),
    val episodeTotals: Map<String, Int> = emptyMap(),
    val playedPercents: Map<String, Int> = emptyMap(),
)

/**
 * 追番页动作（两侧共用边界，材质与承载各自分叉）。
 *
 * 20 参 → 4 参的意义在这里：`onOpenItem` 这类需要在宿主侧做深链判断的回调，
 * 现在只在一处装配，两侧页面不再各自重复一遍签名。
 */
data class FollowingUiActions(
    val onSelectDay: (Int?) -> Unit,
    val onEnterEdit: (Int?) -> Unit,
    val onExitEdit: () -> Unit,
    val onToggleSelected: (Int) -> Unit,
    val onPruneSelection: (Set<Int>) -> Unit,
    val onSetWatched: (Int, Boolean) -> Unit,
    val onDeleteSelected: () -> Unit,
    val onDeleteItem: (Int) -> Unit,
    val onClearAll: () -> Unit,
    val onOpenItem: (FollowRowModel) -> Unit,
)
