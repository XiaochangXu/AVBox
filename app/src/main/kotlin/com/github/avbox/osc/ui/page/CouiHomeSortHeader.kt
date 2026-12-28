package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.chip.ChipTabButton
import com.itos.coui.chip.ChipTabRow
import com.itos.coui.chip.CouiChipTabItem
import com.itos.coui.icons.CouiIcons
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.topappbar.LocalCouiToolbarBackdrop
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CouiHomeSortHeader(
    sorts: List<MovieSort.SortData>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onApplyFilter: (String, Map<String, String>) -> Unit,
    onOpenFilter: () -> Unit,
    showFilter: Boolean,
    popupActive: Boolean,
    sheetActive: Boolean,
    backdrop: CouiBackdrop,
    dark: Boolean,
    startInset: Dp,
) {
    if (sorts.isEmpty()) {
        Spacer(modifier = Modifier.fillMaxWidth().height(HomeGridTabRowHeight))
        return
    }
    val colors = CouiPageDefaults.themeColors(dark)
    val visibleSorts = remember(sorts) { sorts.distinctBy { it.id } }
    val items = remember(visibleSorts) {
        visibleSorts.map { CouiChipTabItem(key = it.id.orEmpty(), label = it.name.orEmpty()) }
    }
    val selectedKey = items.firstOrNull { it.key == selectedId }?.key ?: items.first().key
    val current = visibleSorts.firstOrNull { it.id.orEmpty() == selectedKey } ?: visibleSorts.first()
    val hasFilter = current.quickFilter() != null
    val hasFilterSheet = showFilter && current.filters.count { !it.values.isNullOrEmpty() } > 1
    val chipBackdrop = LocalCouiToolbarBackdrop.current ?: backdrop
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = startInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChipTabRow(
            modifier = Modifier.weight(1f),
            items = items,
            selectedKey = selectedKey,
            onSelectedKeyChange = { onSelect(it as String) },
            backdrop = chipBackdrop,
            dark = dark,
            leadingAction = if (hasFilter) {
                {
                    CouiHomeFilterMenu(
                        sort = current,
                        active = popupActive,
                        backdrop = chipBackdrop,
                        dark = dark,
                        onApplyFilter = onApplyFilter,
                    )
                }
            } else {
                null
            },
            selectedColor = colors.accent.copy(alpha = if (dark) 0.22f else 0.13f),
            selectedContentColor = colors.accent,
        )
        if (hasFilterSheet) {
            val buttonColor = if (sheetActive) colors.accent else colors.summary
            ChipTabButton(
                modifier = Modifier.padding(end = 12.dp),
                onClick = onOpenFilter,
                contentDescription = stringResource(Res.string.common_filter),
                backdrop = chipBackdrop,
                dark = dark,
                contentColor = buttonColor,
            ) {
                Icon(
                    imageVector = CouiIcons.Outlined.ListFilter,
                    contentDescription = null,
                    tint = buttonColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun CouiHomeFilterMenu(
    sort: MovieSort.SortData,
    active: Boolean,
    backdrop: CouiBackdrop,
    dark: Boolean,
    onApplyFilter: (String, Map<String, String>) -> Unit,
) {
    val filter = sort.quickFilter() ?: return
    val key = filter.key ?: return
    val entries = filter.values.orEmpty()
    val colors = CouiPageDefaults.themeColors(dark)
    val selectedKey = sort.activeFilterSelection()[key]
    val buttonColor = if (active) colors.accent else colors.summary
    val maxMenuHeight = with(LocalConfiguration.current) { (screenHeightDp * 0.6f).dp }
    val anchor = rememberCouiMenuAnchor()
    var expanded by remember { mutableStateOf(false) }
    ChipTabButton(
        modifier = Modifier.couiMenuAnchor(anchor),
        onClick = { anchor.open { expanded = true } },
        contentDescription = stringResource(Res.string.common_filter),
        backdrop = backdrop,
        dark = dark,
        contentColor = buttonColor,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_episode_grid_all),
            contentDescription = null,
            tint = buttonColor,
            modifier = Modifier.size(20.dp),
        )
    }
    Menu(
        modifier = Modifier.heightIn(max = maxMenuHeight),
        expanded = expanded,
        onDismissRequest = { expanded = false },
        items = entries.map { (entryKey, label) ->
            CouiMenuItem(entryKey, label, checked = entryKey == selectedKey)
        },
        onItemClick = { item ->
            expanded = false
            val next = HashMap(sort.filterSelect)
            if (selectedKey == item.value) next.remove(key) else next[key] = item.value
            onApplyFilter(sort.id.orEmpty(), next)
        },
        anchor = anchor,
    )
}