package com.github.avbox.osc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiDetailSourceSwitcher
import com.github.avbox.osc.ui.components.CouiLoadStateBox
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.backdrop.CouiBackdrop
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiDetailPage(
    state: DetailUiState,
    host: DetailHost,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    inlineInset: Dp = 0.dp,
    detailSeed: Int? = null,
    fallbackBackdrop: CouiBackdrop? = null,
    flatHeroBackdrop: CouiBackdrop? = null,
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (val page = state.pageState) {
            DetailPageState.Loading -> {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    PlatformLoadingIndicator(Modifier.size(64.dp))
                }
            }

            is DetailPageState.Empty -> {
                CouiLoadStateBox(
                    state = LoadState.Empty,
                    emptyText = page.msg ?: stringResource(Res.string.detail_empty_source),
                    errorText = "",
                    retryText = "",
                    emptyIconRes = Res.drawable.ic_empty_record,
                    modifier = Modifier.fillMaxSize(),
                )
                if (detailShowSourceSwitcher(state.currentSourceName, state.sourceChips, state.sourcesSearching)) {
                    CouiDetailSourceSwitcher(
                        sourceChips = state.sourceChips,
                        currentSourceName = state.currentSourceName,
                        onSourceSwitch = host::onSourceSwitch,
                        backdrop = null,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(statusBarInsetsIgnoringVisibility())
                            .padding(top = 6.dp + topInset, end = 16.dp),
                    )
                }
            }

            DetailPageState.Ready -> CompositionLocalProvider(
                LocalDetailMusicCast provides true,
                LocalDetailSeed provides detailSeed,
            ) {
                CouiDetailContent(
                    state = state,
                    host = host,
                    listState = listState,
                    topInset = topInset,
                    inlineInset = inlineInset,
                    fallbackBackdrop = fallbackBackdrop,
                    flatHeroBackdrop = flatHeroBackdrop,
                )
            }
        }
    }
}