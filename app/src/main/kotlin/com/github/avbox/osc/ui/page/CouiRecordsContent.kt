package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.components.CouiLoadStateBox
import com.github.avbox.osc.ui.components.CouiMediaProgressBar
import com.github.avbox.osc.ui.components.CouiMediaProgressHeight
import com.github.avbox.osc.ui.components.CouiMediaProgressLabel
import com.github.avbox.osc.ui.components.CouiSelectBadge
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateOverlayData
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.ui.components.couiOnAccent
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.components.pressScale
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.util.TimeAgoUnit
import com.github.avbox.osc.util.VodKeys
import com.github.avbox.osc.util.timeAgoValueOf
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val RecordsCardShape = CouiShape(24.dp, 2.5f)

private val RecordsPosterShape = CouiShape(12.dp, 2.5f)

private val CollectPosterShape = CouiShape(16.dp, 2.5f)

private const val CollectPosterPressScale = 0.97f

private val RecordsPlayBadgeSize = 34.dp

private val RecordsPlayIconSize = 22.dp

private val RecordsUnavailableTagShape = CouiShape(8.dp, 2.5f)

private const val RecordsMetaSeparator = " · "

private const val RecordsMinuteMs = 60_000L

internal class CouiGridPadding(
    private val inner: PaddingValues,
    private val start: Dp,
    private val end: Dp,
    private val bottom: Dp,
) : PaddingValues {
    override fun calculateTopPadding(): Dp = inner.calculateTopPadding()

    override fun calculateBottomPadding(): Dp = bottom

    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = start

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = end
}

internal class CouiTopOnlyPadding(private val inner: PaddingValues) : PaddingValues {
    override fun calculateTopPadding(): Dp = inner.calculateTopPadding()

    override fun calculateBottomPadding(): Dp = 0.dp

    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = 0.dp

    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = 0.dp
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CouiRecordsHistoryGrid(
    items: List<VodInfo>,
    episodeTotals: Map<String, Int>,
    playedPercents: Map<String, Int>,
    placementAnim: Boolean,
    listState: LazyGridState,
    editMode: Boolean,
    selected: Set<String>,
    onToggleSelected: (String) -> Unit,
    onRequestDelete: (VodInfo) -> Unit,
    onOpenItem: (VodInfo) -> Unit,
    contentPadding: PaddingValues,
    navStart: Dp,
    navBottom: Dp,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<IntOffset>()
    val nowMs = rememberRecordsMinuteTick()
    val itemKeys = remember(items) { items.uniqueLazyKeys(::historyKey) }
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
            itemsIndexed(items, key = { index, _ -> itemKeys.getOrElse(index) { "__idx_$index" } }) { _, item ->
                val itemKey = historyKey(item)
                CouiRecordsHistoryCard(
                    item = item,
                    totalEpisodes = episodeTotals[VodKeys.of(item.sourceKey, item.id)],
                    playedPercent = playedPercents[VodKeys.of(item.sourceKey, item.id)],
                    nowMs = nowMs,
                    editMode = editMode,
                    selected = itemKey in selected,
                    modifier = Modifier.animateItem(
                        fadeInSpec = effectsSpec,
                        placementSpec = if (placementAnim) spatialSpec else null,
                        fadeOutSpec = effectsSpec,
                    ),
                    onClick = {
                        if (editMode) onToggleSelected(itemKey) else onOpenItem(item)
                    },
                    onLongClick = {
                        if (editMode) onToggleSelected(itemKey) else onRequestDelete(item)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CouiRecordsCollectGrid(
    items: List<CollectRowModel>,
    placementAnim: Boolean,
    unavailableKeys: Set<String>,
    columns: Int,
    listState: LazyGridState,
    editMode: Boolean,
    selected: Set<Int>,
    onToggleSelected: (Int) -> Unit,
    onRequestDelete: (CollectRowModel) -> Unit,
    onOpenItem: (CollectRowModel) -> Unit,
    contentPadding: PaddingValues,
    navStart: Dp,
    navBottom: Dp,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<IntOffset>()
    val itemKeys = remember(items) { items.uniqueLazyKeys { it.id.toString() } }
    val gridPadding = remember(contentPadding, navStart, navBottom) {
        CouiGridPadding(contentPadding, 16.dp + navStart, 16.dp, 8.dp + navBottom)
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val gridColumns = WindowSize.gridColumns(
            availableWidthDp = (maxWidth - 32.dp - navStart).value.toInt(),
            minColumns = columns,
        )
        LazyVerticalGrid(
            state = listState,
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier.fillMaxSize(),
            contentPadding = gridPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            itemsIndexed(items, key = { index, _ -> itemKeys.getOrElse(index) { "__idx_$index" } }) { _, item ->
                CouiRecordsCollectCard(
                    item = item,
                    unavailable = item.sourceKey?.let { unavailableKeys.contains(it) } == true,
                    editMode = editMode,
                    selected = item.id in selected,
                    modifier = Modifier.animateItem(
                        fadeInSpec = effectsSpec,
                        placementSpec = if (placementAnim) spatialSpec else null,
                        fadeOutSpec = effectsSpec,
                    ),
                    onClick = {
                        if (editMode) onToggleSelected(item.id) else onOpenItem(item)
                    },
                    onLongClick = {
                        if (editMode) onToggleSelected(item.id) else onRequestDelete(item)
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CouiRecordsHistoryCard(
    item: VodInfo,
    totalEpisodes: Int?,
    playedPercent: Int?,
    nowMs: State<Long>,
    editMode: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    val numberedEpisode = MediaProgress.isNumberedEpisode(item.playNote)
    val episodeLabel = when {
        item.playNote.isNullOrEmpty() -> item.note ?: ""
        numberedEpisode -> stringResource(Res.string.history_episode_num, item.playIndex + 1)
        else -> item.playNote
    }
    val watchedLabel = playedPercent?.let { stringResource(Res.string.history_see_percent, it) }
    val progressState = MediaProgress.history(
        playIndex = item.playIndex,
        playNote = item.playNote,
        note = item.note,
        state = item.state,
        totalEpisodes = totalEpisodes,
        playedPercent = playedPercent,
    )
    val barProgress = progressState.fraction
    val timeText = recordsTimeAgo(item.updateTime, nowMs.value)
    val siteText = if (item.sourceUnavailable && item.sourceName.isNotEmpty()) {
        item.sourceName + RecordsMetaSeparator + stringResource(Res.string.source_unavailable)
    } else {
        item.sourceName
    }
    val metaText = listOf(timeText, siteText)
        .filter { it.isNotEmpty() }
        .joinToString(RecordsMetaSeparator)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RecordsCardShape)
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
                name = item.name,
                pic = item.pic,
                year = item.year,
                sourceKey = item.sourceKey,
                altName = item.en,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RecordsPosterShape),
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
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            CouiText(
                text = item.name ?: "",
                kind = CouiTextKind.ItemTitle,
                color = colors.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CouiText(
                text = listOf(episodeLabel, watchedLabel.orEmpty())
                    .filter { it.isNotEmpty() }
                    .joinToString(RecordsMetaSeparator),
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                CouiMediaProgressBar(
                    progress = barProgress,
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
                    else -> null
                }
                if (progressText != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    CouiMediaProgressLabel(progressText)
                }
            }
            if (metaText.isNotEmpty()) {
                CouiText(
                    text = metaText,
                    kind = CouiTextKind.ItemSummary,
                    color = if (item.sourceUnavailable) MaterialTheme.colorScheme.error else colors.summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(RecordsPlayBadgeSize)
                .clip(CircleShape)
                .background(colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(Res.drawable.player_ic_play),
                contentDescription = null,
                colorFilter = ColorFilter.tint(couiOnAccent(colors.accent)),
                modifier = Modifier.size(RecordsPlayIconSize),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CouiRecordsCollectCard(
    item: CollectRowModel,
    unavailable: Boolean,
    editMode: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .pressScale(interaction, CollectPosterPressScale)
                .clip(CollectPosterShape)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            VodPoster(
                name = item.name,
                pic = item.pic,
                sourceKey = item.sourceKey,
                modifier = Modifier.fillMaxSize(),
            )
            if (editMode) {
                CouiSelectBadge(
                    selected = selected,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            }
            if (unavailable) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RecordsUnavailableTagShape)
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    BasicText(
                        text = stringResource(Res.string.source_unavailable),
                        style = LocalCouiTextStyle.current.copy(
                            fontSize = 11.sp,
                            color = Color.White,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
        CouiText(
            text = item.name ?: "",
            kind = CouiTextKind.ItemSummary,
            color = colors.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}

@Composable
fun CouiEmptyState(
    text: String,
    iconRes: DrawableResource,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    CouiLoadStateBox(
        state = LoadState.Empty,
        emptyText = text,
        errorText = "",
        retryText = "",
        modifier = modifier,
        emptyIconRes = iconRes,
        emptyAction = action,
    )
}

@Composable
fun CouiPageLoading(modifier: Modifier = Modifier) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        PlatformLoadingIndicator(modifier = Modifier.size(64.dp))
    }
}

@Composable
fun CouiLoadStateOverlay(
    data: LoadStateOverlayData?,
    modifier: Modifier = Modifier,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    AnimatedContent(
        targetState = data,
        modifier = modifier,
        transitionSpec = {
            fadeIn(animationSpec = effectsSpec) togetherWith fadeOut(animationSpec = effectsSpec)
        },
        contentKey = { it?.contentKey },
        label = "couiLoadStateOverlay",
    ) { current ->
        when {
            current == null -> Unit
            current.state == LoadState.Loading -> CouiPageLoading(modifier = Modifier.fillMaxSize())
            else -> CouiEmptyState(
                text = current.emptyText,
                iconRes = current.emptyIconRes ?: Res.drawable.ic_empty_record,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun rememberRecordsMinuteTick(): State<Long> {
    val nowMs = remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(RecordsMinuteMs - System.currentTimeMillis() % RecordsMinuteMs)
            nowMs.value = System.currentTimeMillis()
        }
    }
    return nowMs
}

@Composable
private fun recordsTimeAgo(atMs: Long, nowMs: Long): String {
    if (atMs <= 0L) return ""
    val ago = timeAgoValueOf(atMs, nowMs)
    return when (ago.unit) {
        TimeAgoUnit.JustNow -> stringResource(Res.string.time_ago_just_now)
        TimeAgoUnit.Minutes -> stringResource(Res.string.time_ago_minutes, ago.value)
        TimeAgoUnit.Hours -> stringResource(Res.string.time_ago_hours, ago.value)
        TimeAgoUnit.Days -> stringResource(Res.string.time_ago_days, ago.value)
        TimeAgoUnit.Months -> stringResource(Res.string.time_ago_months, ago.value)
    }
}
