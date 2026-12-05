package com.github.avbox.osc.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun DetailPage(
    state: DetailUiState,
    host: DetailHost,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    inlineInset: Dp = 0.dp,
    loadingText: String? = null,
    showMusicCast: Boolean = true,
    detailSeed: Int? = null,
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
                    if (loadingText != null) {
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = loadingText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            is DetailPageState.Empty -> {
                LoadStateBox(
                    state = LoadState.Empty,
                    emptyText = page.msg ?: stringResource(Res.string.detail_empty_source),
                    errorText = "",
                    retryText = "",
                    modifier = Modifier.fillMaxSize(),
                )
                if (state.currentSourceName != null ||
                    state.sourceChips.isNotEmpty() ||
                    state.sourcesSearching
                ) {
                    DetailSourceCapsule(
                        sourceChips = state.sourceChips,
                        currentSourceName = state.currentSourceName,
                        sourcesSearching = state.sourcesSearching,
                        onSourceSwitch = host::onSourceSwitch,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(statusBarInsetsIgnoringVisibility())
                            .padding(top = 6.dp + topInset, end = 16.dp),
                    )
                }
            }

            DetailPageState.Ready -> CompositionLocalProvider(
                LocalDetailMusicCast provides showMusicCast,
                LocalDetailSeed provides detailSeed,
            ) {
                DetailContent(
                    state = state,
                    host = host,
                    listState = listState,
                    topInset = topInset,
                    inlineInset = inlineInset,
                )
            }
        }
    }
}
