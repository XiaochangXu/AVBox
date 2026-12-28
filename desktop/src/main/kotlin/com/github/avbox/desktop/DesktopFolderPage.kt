package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.common_empty_content
import com.github.avbox.shared.ui.resources.common_load_failed_network
import com.github.avbox.shared.ui.resources.common_retry
import com.github.avbox.shared.ui.resources.ic_arrow_left
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopFolderPage(
    folder: DesktopFolderController,
    folderId: String,
    title: String,
    sourceKey: String?,
    onBack: () -> Unit,
    onOpenCard: (Movie.Video) -> Unit,
    onLongPressCard: (Movie.Video) -> Unit,
) {
    LaunchedEffect(folderId, sourceKey) { folder.open(folderId, title, sourceKey) }
    val gridState = rememberLazyGridState()
    LaunchedEffect(gridState, folder) {
        snapshotFlow {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            last >= info.totalItemsCount - LoadMoreThreshold
        }
            .distinctUntilChanged()
            .collect { nearEnd -> if (nearEnd) folder.loadMore() }
    }
    AppTopBarScaffold(
        collapseEnabled = false,
        navigationIcon = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_left),
                    contentDescription = stringResource(Res.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        titleContent = {
            Text(
                text = folder.title.ifEmpty { title },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    ) { topPad, _ ->
        Box(
            Modifier
                .fillMaxSize()
                .testTag(DesktopTags.FOLDER_CONTENT),
        ) {
            when (folder.state) {
                DesktopFolderState.Loading -> LoadStateBox(
                    state = LoadState.Loading,
                    emptyText = "",
                    errorText = "",
                    retryText = stringResource(Res.string.common_retry),
                    modifier = Modifier.fillMaxSize(),
                )

                DesktopFolderState.Empty -> LoadStateBox(
                    state = LoadState.Empty,
                    emptyText = stringResource(Res.string.common_empty_content),
                    errorText = "",
                    retryText = stringResource(Res.string.common_retry),
                    modifier = Modifier.fillMaxSize(),
                )

                DesktopFolderState.Error -> LoadStateBox(
                    state = LoadState.Error(),
                    emptyText = "",
                    errorText = stringResource(Res.string.common_load_failed_network),
                    retryText = stringResource(Res.string.common_retry),
                    onRetry = folder::retry,
                    modifier = Modifier.fillMaxSize(),
                )

                DesktopFolderState.Ready -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    val columns = WindowSize.gridColumns(
                        availableWidthDp = (maxWidth - 48.dp).value.toInt(),
                        minColumns = 3,
                    )
                    val videoKeys = remember(folder.videos) {
                        folder.videos.uniqueLazyKeys { it.id.orEmpty() }
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(columns),
                        state = gridState,
                        contentPadding = PaddingValues(
                            start = 24.dp,
                            end = 24.dp,
                            top = topPad + 8.dp,
                            bottom = 24.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(WindowSize.GRID_COLUMN_SPACING_DP.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(
                            folder.videos,
                            key = { index, _ -> videoKeys.getOrElse(index) { "__idx_$index" } },
                        ) { _, video ->
                            VodCard(
                                video = video,
                                onClick = { onOpenCard(video) },
                                onLongClick = { onLongPressCard(video) },
                                style = VodCardStyle.Stacked,
                            )
                        }
                        if (folder.loadingMore) {
                            item(key = "folder_loading_more") {
                                Box(
                                    Modifier.padding(vertical = 16.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    PlatformLoadingIndicator(Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val LoadMoreThreshold = 6
