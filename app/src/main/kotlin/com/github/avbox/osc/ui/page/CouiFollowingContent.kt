package com.github.avbox.osc.ui.page

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.CouiMediaProgressBar
import com.github.avbox.osc.ui.components.CouiMediaProgressHeight
import com.github.avbox.osc.ui.components.CouiMediaProgressLabel
import com.github.avbox.osc.ui.components.CouiSelectBadge
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.ui.components.WeekdayRes
import com.github.avbox.osc.ui.components.couiOnAccent
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.formatReminderTime
import com.github.avbox.osc.ui.components.joinedDaysText
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.theme.SuccessGreen
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.util.FollowDays
import com.github.avbox.osc.util.VodKeys
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.menu.CouiMenuItem
import com.itos.coui.menu.Menu
import com.itos.coui.menu.couiMenuAnchor
import com.itos.coui.menu.rememberCouiMenuAnchor
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val FollowPosterShape = CouiShape(12.dp, 2.5f)

private val FollowChipShape = CouiShape(12.dp, 2.5f)

private val FollowStatusDotSize = 10.dp

private val FollowMenuIconSize = 22.dp

private val FollowScheduleIconSize = 16.dp

private val FollowScheduleTextIndent = 22.dp

private val FollowDayEmptyMinHeight = 260.dp

@Composable
fun CouiFollowingHeader(
    items: List<FollowEntry>,
    today: Int,
    selectedDay: Int?,
    dayLabels: List<String>,
    weekLabel: String,
    sectionText: String,
    onSelectDay: (Int?) -> Unit,
) {
    val counts = remember(items) { FollowListRules.dayCounts(items) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = CouiPageDefaults.groupSpacing),
        ) {
            CouiWeekdayChip(
                label = weekLabel,
                selected = selectedDay == null,
                onClick = { onSelectDay(null) },
                modifier = Modifier.weight(1f),
            )
            dayLabels.forEachIndexed { index, label ->
                CouiWeekdayChip(
                    label = label,
                    selected = selectedDay == index,
                    badgeCount = counts[index] ?: 0,
                    todayOutline = index == today,
                    onClick = { onSelectDay(index) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        CouiText(
            text = sectionText,
            kind = CouiTextKind.ItemTitle,
            color = couiSettingsPageColors().title,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
        )
    }
}

@Composable
private fun CouiWeekdayChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
    todayOutline: Boolean = false,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    val contentColor = if (selected) couiOnAccent(colors.accent) else colors.title
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(FollowChipShape)
                .background(if (selected) colors.accent else colors.card)
                .then(
                    if (todayOutline && !selected) {
                        Modifier.border(1.dp, colors.accent, FollowChipShape)
                    } else {
                        Modifier
                    },
                )
                .couiButtonFeedback(dark, interaction, true)
                .clickable(interaction, null, role = Role.Button, onClick = onClick)
                .padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = label,
                style = LocalCouiTextStyle.current.copy(
                    fontSize = 12.sp,
                    color = contentColor,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .defaultMinSize(minWidth = 16.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(if (selected) contentColor else colors.accent)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = if (badgeCount > 9) "9+" else badgeCount.toString(),
                    style = LocalCouiTextStyle.current.copy(
                        fontSize = 10.sp,
                        color = if (selected) colors.accent else couiOnAccent(colors.accent),
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CouiFollowGrid(
    visible: List<FollowEntry>,
    episodeTotals: Map<String, Int>,
    playedPercents: Map<String, Int>,
    today: Int,
    selectedDay: Int?,
    editMode: Boolean,
    selected: Set<Int>,
    listState: LazyGridState,
    contentPadding: PaddingValues,
    navStart: Dp,
    navBottom: Dp,
    dayEmptyText: String,
    weekLabel: String,
    allowDayEmpty: Boolean,
    header: @Composable () -> Unit,
    onSelectDay: (Int?) -> Unit,
    onToggleSelected: (Int) -> Unit,
    onRequestDelete: (FollowRowModel) -> Unit,
    onOpenItem: (FollowRowModel) -> Unit,
    onWatchedChange: (Int, Boolean) -> Unit,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<IntOffset>()
    val itemKeys = remember(visible) { visible.uniqueLazyKeys { it.follow.id.toString() } }
    val gridPadding = remember(contentPadding, navStart, navBottom) {
        CouiGridPadding(contentPadding, 16.dp + navStart, 16.dp, 8.dp + navBottom)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = WindowSize.rowColumns((maxWidth - 32.dp - navStart).value.toInt(), 3)
        LazyVerticalGrid(
            state = listState,
            columns = GridCells.Fixed(columns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { header() }
            if (visible.isEmpty()) {
                if (allowDayEmpty) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        CouiFollowingDayEmpty(
                            text = dayEmptyText,
                            actionText = weekLabel,
                            onAction = { onSelectDay(null) },
                        )
                    }
                }
            } else {
                itemsIndexed(visible, key = { index, _ -> itemKeys.getOrElse(index) { "__idx_$index" } }) { _, entry ->
                    val follow = entry.follow
                    CouiFollowCard(
                        follow = follow,
                        history = entry.history,
                        totalEpisodes = episodeTotals[VodKeys.of(follow.sourceKey, follow.vodId)],
                        playedPercent = playedPercents[VodKeys.of(follow.sourceKey, follow.vodId)],
                        watched = FollowListRules.isWatched(entry, selectedDay),
                        editMode = editMode,
                        selected = follow.id in selected,
                        selectedDay = selectedDay,
                        today = today,
                        modifier = Modifier.animateItem(
                            fadeInSpec = effectsSpec,
                            placementSpec = spatialSpec,
                            fadeOutSpec = effectsSpec,
                        ),
                        onClick = {
                            if (editMode) onToggleSelected(follow.id) else onOpenItem(follow)
                        },
                        onLongClick = {
                            if (editMode) onToggleSelected(follow.id) else onRequestDelete(follow)
                        },
                        onWatchedChange = { onWatchedChange(follow.id, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CouiFollowingDayEmpty(
    text: String,
    actionText: String,
    onAction: () -> Unit,
) {
    val colors = couiSettingsPageColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FollowDayEmptyMinHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CouiText(
            text = text,
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
        )
        Spacer(modifier = Modifier.height(8.dp))
        BasicText(
            text = actionText,
            style = LocalCouiTextStyle.current.copy(
                fontSize = 14.sp,
                color = colors.accent,
            ),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAction)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CouiFollowCard(
    follow: FollowRowModel,
    history: VodInfo?,
    totalEpisodes: Int?,
    playedPercent: Int?,
    watched: Boolean,
    editMode: Boolean,
    selected: Boolean,
    selectedDay: Int?,
    today: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onWatchedChange: (Boolean) -> Unit,
) {
    val days = FollowDays.decode(follow.updateDays)
    val daysText = if (days.isEmpty()) {
        ""
    } else {
        joinedDaysText(
            WeekdayRes.map { stringResource(it) },
            days,
            stringResource(Res.string.follow_days_separator),
        )
    }
    val hourText = formatReminderTime(follow.updateHour)
    val scopedDay = selectedDay?.takeIf { it in days }
    val scheduleText = when {
        days.isEmpty() -> stringResource(Res.string.following_no_schedule)
        scopedDay == today -> stringResource(Res.string.following_update_today_time, hourText)
        scopedDay != null -> stringResource(
            Res.string.following_update_time,
            stringResource(WeekdayRes[scopedDay]) + " " + hourText,
        )
        else -> stringResource(Res.string.following_update_days, daysText)
    }
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CouiCardShape)
            .background(colors.card)
            .couiButtonFeedback(dark, interaction, true)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(64.dp)
                .aspectRatio(2f / 3f),
        ) {
            VodPoster(
                name = follow.name,
                pic = follow.pic,
                sourceKey = follow.sourceKey,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(FollowPosterShape),
            )
            if (editMode) {
                CouiSelectBadge(
                    selected = selected,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiText(
                    text = follow.name ?: "",
                    kind = CouiTextKind.ItemTitle,
                    color = colors.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                val statusText = stringResource(
                    if (watched) Res.string.following_watched else Res.string.following_not_watched,
                )
                Box(
                    modifier = Modifier
                        .size(FollowStatusDotSize)
                        .clip(CircleShape)
                        .background(if (watched) SuccessGreen else MaterialTheme.colorScheme.error)
                        .semantics { contentDescription = statusText },
                )
                Spacer(modifier = Modifier.width(8.dp))
                CouiFollowStatusMenu(
                    watched = watched,
                    onWatchedChange = onWatchedChange,
                    contentDescription = stringResource(Res.string.player_menu_more),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter = painterResource(Res.drawable.ic_follow_update_time),
                    contentDescription = null,
                    tint = colors.summary,
                    modifier = Modifier.size(FollowScheduleIconSize),
                )
                Spacer(modifier = Modifier.width(6.dp))
                CouiText(
                    text = scheduleText,
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            if (days.isNotEmpty() && scopedDay == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.width(FollowScheduleTextIndent))
                    CouiText(
                        text = stringResource(Res.string.following_update_time, hourText),
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            val progressState = MediaProgress.follow(history, totalEpisodes, playedPercent)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiMediaProgressBar(
                    progress = progressState.fraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(CouiMediaProgressHeight),
                )
                val progressText = when (val label = progressState.label) {
                    is MediaProgressLabel.Episode -> stringResource(
                        Res.string.history_episode_progress,
                        label.current,
                        label.total,
                    )
                    is MediaProgressLabel.Percent -> stringResource(Res.string.history_watched_percent, label.percent)
                    MediaProgressLabel.NotWatched -> stringResource(Res.string.following_not_watched)
                    null -> null
                }
                if (progressText != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    CouiMediaProgressLabel(progressText)
                }
            }
        }
    }
}

@Composable
private fun CouiFollowStatusMenu(
    watched: Boolean,
    onWatchedChange: (Boolean) -> Unit,
    contentDescription: String?,
) {
    var expanded by remember { mutableStateOf(false) }
    val anchor = rememberCouiMenuAnchor()
    val colors = couiSettingsPageColors()
    val notWatchedText = stringResource(Res.string.following_not_watched)
    val watchedText = stringResource(Res.string.following_watched)
    val items = remember(notWatchedText, watchedText, watched) {
        listOf(
            CouiMenuItem(false, notWatchedText, selected = !watched),
            CouiMenuItem(true, watchedText, selected = watched),
        )
    }
    Box {
        Icon(
            painter = painterResource(Res.drawable.ic_more_vert),
            contentDescription = contentDescription,
            tint = colors.title,
            modifier = Modifier
                .couiMenuAnchor(anchor)
                .clip(CircleShape)
                .clickable { anchor.open { expanded = true } }
                .padding(4.dp)
                .size(FollowMenuIconSize),
        )
        Menu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            items = items,
            onItemClick = { item ->
                expanded = false
                onWatchedChange(item.value)
            },
            anchor = anchor,
        )
    }
}
