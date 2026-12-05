package com.github.avbox.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.ui.page.HomeGridLayout
import com.github.avbox.osc.ui.page.HomePartitionState
import com.github.avbox.osc.ui.page.HomePartitionUi
import com.github.avbox.osc.ui.page.HomePullIndicatorTag
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeGridPullRefreshTest {

    @get:Rule
    val rule = createComposeRule()

    private fun sort(id: String): MovieSort.SortData = MovieSort.SortData().apply {
        this.id = id
        name = "分类$id"
    }

    private fun content(onRefresh: () -> Unit) {
        rule.setContent {
            var refreshing by remember { mutableStateOf(false) }
            MaterialTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(PULL_TEST_ROOT),
                ) {
                    HomeGridLayout(
                        sorts = listOf(sort("a")),
                        partitions = listOf(
                            HomePartitionUi(
                                sort = sort("a"),
                                state = HomePartitionState.Empty,
                                videos = emptyList(),
                                nextPage = HomePartitionUi.FIRST_PAGE,
                                maxPage = 0,
                            ),
                        ),
                        activeSortId = "a",
                        sortLoadFailed = false,
                        sourceKey = "demo",
                        topPadding = 0.dp,
                        contentPadding = PaddingValues(0.dp),
                        onCardClick = {},
                        onCardLongClick = {},
                        onSelectSort = {},
                        onApplyFilter = { _, _ -> },
                        onRetrySort = {},
                        onRetryPartition = {},
                        onLoadMore = {},
                        pullRefreshing = refreshing,
                        onPullRefresh = {
                            refreshing = true
                            onRefresh()
                        },
                    )
                }
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun indicatorShowsWhileDraggingAndRefreshTriggersOnRelease() {
        var refreshCount = 0
        content { refreshCount += 1 }

        rule.onNodeWithTag(PULL_TEST_ROOT).performMouseInput {
            moveTo(center)
            press()
            moveBy(Offset(0f, 200f))
        }
        rule.waitForIdle()
        rule.onNodeWithTag(HomePullIndicatorTag, useUnmergedTree = true).assertExists()

        rule.onNodeWithTag(PULL_TEST_ROOT).performMouseInput { release() }
        rule.waitForIdle()

        assertEquals(1, refreshCount)
        rule.onNodeWithTag(HomePullIndicatorTag, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun shortDragDoesNotTriggerRefresh() {
        var refreshCount = 0
        content { refreshCount += 1 }

        dragBy(20f)

        assertEquals(0, refreshCount)
    }

    private fun dragBy(distance: Float) {
        rule.onNodeWithTag(PULL_TEST_ROOT).performMouseInput {
            moveTo(center)
            press()
            moveBy(Offset(0f, distance))
            release()
        }
        rule.waitForIdle()
    }

    private companion object {
        const val PULL_TEST_ROOT = "home_pull_test_root"
    }
}
