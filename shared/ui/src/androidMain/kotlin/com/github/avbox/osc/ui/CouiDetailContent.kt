package com.github.avbox.osc.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.components.CouiDetailSecondaryActions
import com.github.avbox.osc.ui.components.CouiDetailSourceSwitcher
import com.github.avbox.osc.ui.components.CouiFollowReminderSheet
import com.github.avbox.osc.ui.components.PosterSize
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun CouiDetailContent(
    state: DetailUiState,
    host: DetailHost,
    listState: LazyListState,
    topInset: Dp = 0.dp,
    inlineInset: Dp = 0.dp,
    fallbackBackdrop: CouiBackdrop? = null,
    flatHeroBackdrop: CouiBackdrop? = null,
) {
    val info = state.info ?: return

    val currentFlag = info.playFlag
    val episodes = info.seriesMap?.get(currentFlag).orEmpty()
    val playIndex = info.playIndex
    val description = remember(info.des) { removeHtmlTag(info.des) }
    val followOpen = rememberSaveable { mutableStateOf(false) }
    var followDays by rememberSaveable { mutableStateOf(setOf(0)) }
    var followHour by rememberSaveable { mutableStateOf(21) }

    fun openFollowSheet() {
        followDays = detailFollowInitialDays(state.followUpdateDays)
        followHour = state.followUpdateHour
        followOpen.value = true
    }

    val progress = LocalDetailPlayProgress.current
    var heroHeightPx by remember { mutableIntStateOf(0) }
    var inlineHeightPx by remember { mutableIntStateOf(0) }
    val heroActive by remember { derivedStateOf { detailHeroActive(progress()) } }
    val inlinePosterVisible by remember {
        derivedStateOf { detailInlinePosterVisible(progress()) }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        item(key = "detail_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clipToBounds()
                    .detailHeaderMorphHeight(progress, inlineInset, { heroHeightPx }, { inlineHeightPx }),
            ) {
                CouiDetailHero(
                    title = info.name ?: "TVBox",
                    altTitle = info.en,
                    picture = info.pic,
                    year = info.year,
                    area = info.area,
                    type = info.type,
                    note = info.note,
                    description = description,
                    collected = state.collected,
                    onPosterPic = host::onPosterPicture,
                    onSeed = host::onSeedColor,
                    onBack = host::onBack,
                    onPlay = host::onPlay,
                    onMusic = host::onMusic,
                    onCast = host::onCast,
                    onCollect = host::onCollectToggle,
                    onFollow = { openFollowSheet() },
                    state = state,
                    host = host,
                    rollPaused = state.fullScreen || state.playMode == DetailPlayMode.Inline,
                    topInset = topInset,
                    fallbackBackdrop = fallbackBackdrop,
                    flatHeroBackdrop = flatHeroBackdrop,
                    sourceCapsule = { backdrop ->
                        if (detailShowSourceSwitcher(state.currentSourceName, state.sourceChips, state.sourcesSearching)) {
                            CouiDetailSourceSwitcher(
                                sourceChips = state.sourceChips,
                                currentSourceName = state.currentSourceName,
                                onSourceSwitch = host::onSourceSwitch,
                                backdrop = backdrop,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            if (heroActive) IntOffset.Zero else IntOffset(0, DetailHiddenOffsetPx)
                        }
                        .onSizeChanged {
                            if (detailHeroHeightCapture(progress(), it.height, heroHeightPx)) {
                                heroHeightPx = it.height
                            }
                        }
                        .graphicsLayer {
                            alpha = detailHeroFadeAlpha(progress())
                        }
                        .drawWithContent {
                            if (detailHeroActive(progress())) drawContent()
                        },
                )
                CouiDetailInlineHeader(
                    info = info,
                    state = state,
                    description = description,
                    host = host,
                    onFollow = { openFollowSheet() },
                    posterUrl = LocalDetailHeroImage.current,
                    posterAlpha = if (inlinePosterVisible) 1f else 0f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset {
                            val base = inlineInset.toPx().roundToInt()
                            IntOffset(0, if (heroActive) base + DetailHiddenOffsetPx else base)
                        }
                        .onSizeChanged { inlineHeightPx = it.height }
                        .graphicsLayer {
                            alpha = detailInlineHeaderAlpha(progress())
                        }
                        .drawWithContent {
                            if (detailInlineHeaderVisible(progress())) drawContent()
                        },
                )
            }
        }

        if (episodes.isNotEmpty()) {
            item(key = "episodes") {
                CouiDetailEpisodeRow(state, host, info, episodes, playIndex, currentFlag)
            }
        }

        item(key = "tmdb_info") {
            CouiTmdbCastSection(state, host, info.name, info.en, info.year)
        }
    }

    CouiFollowReminderSheet(
        visible = followOpen,
        days = followDays,
        hour = followHour,
        onDaysChange = { followDays = it },
        onHourChange = { followHour = it },
        onSave = {
            host.onFollowSave(followDays, followHour)
            followOpen.value = false
        },
        onDismiss = { followOpen.value = false },
    )
}

@Composable
private fun CouiDetailInlineHeader(
    info: VodInfo,
    state: DetailUiState,
    description: String?,
    host: DetailHost,
    onFollow: () -> Unit,
    posterUrl: String,
    posterAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val colors = CouiPageDefaults.themeColors()
    val meta = detailInlineMeta(info.note, info.year, info.area)
    val posterShape = CouiShape(10.dp, 2.5f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = DetailInlineHeaderHorizontalPadding,
                vertical = DetailInlineHeaderVerticalPadding,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.Top) {
            VodPoster(
                name = info.name,
                pic = posterUrl.ifEmpty { info.pic },
                year = info.year,
                altName = info.en,
                size = PosterSize.THUMB,
                modifier = Modifier
                    .width(DetailInlinePosterWidth)
                    .height(DetailInlinePosterHeight)
                    .graphicsLayer { alpha = posterAlpha }
                    .shadow(2.dp, posterShape)
                    .border(
                        1.dp,
                        colors.divider,
                        posterShape,
                    )
                    .clip(posterShape),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                CouiText(
                    text = info.name ?: "TVBox",
                    kind = CouiTextKind.TopBar,
                    color = colors.title,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) {
                    CouiText(
                        text = meta,
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                if (!description.isNullOrEmpty()) {
                    CouiText(
                        text = description,
                        kind = CouiTextKind.ItemSummary,
                        color = colors.summary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        CouiDetailSecondaryActions(
            onMusic = host::onMusic,
            onCast = host::onCast,
            onFollow = onFollow,
            collected = state.collected,
            onCollect = host::onCollectToggle,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}
