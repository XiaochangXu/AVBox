package com.github.avbox.osc.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.avbox.osc.player.state.LockVisibility
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.testing.TestApplication
import com.github.avbox.osc.ui.ComposeTestActivity
import com.github.avbox.osc.util.PlayerTime.stringForTime
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.player_lock
import org.jetbrains.compose.resources.stringResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = TestApplication::class)
class PlayerSeekProgressTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComposeTestActivity>()

    private class RecordingActions : PlayerActions {
        val previews = mutableListOf<Int>()
        val finished = mutableListOf<Int>()
        var started = 0
        var cancelled = 0
        var lockClicks = 0

        override fun toggleControls() = Unit
        override fun keepControlsAlive() = Unit
        override fun onNextClicked() = Unit
        override fun onPreClicked() = Unit
        override fun onPlayPauseClicked() = Unit
        override fun onScaleClicked() = Unit
        override fun onScaleLongClicked() = Unit
        override fun onSpeedClicked() = Unit
        override fun onSpeedLongClicked() = Unit
        override fun onPlayerClicked() = Unit
        override fun onPlayerLongClicked() = Unit
        override fun onTimeStartClicked() = Unit
        override fun onTimeStartLongClicked() = Unit
        override fun onTimeEndClicked() = Unit
        override fun onTimeEndLongClicked() = Unit
        override fun onTimeResetClicked() = Unit
        override fun onEpisodeClicked() = Unit
        override fun onCastClicked() = Unit
        override fun onSubtitleClicked() = Unit
        override fun onAudioTrackClicked() = Unit
        override fun onVideoTrackClicked() = Unit
        override fun onDanmuSettingClicked() = Unit
        override fun onDanmuSettingLongClicked() = Unit
        override fun onDanmuSearchClicked() = Unit
        override fun onDanmuSearchLongClicked() = Unit
        override fun onRotateClicked() = Unit
        override fun onParamsClicked() = Unit
        override fun onInfoOsdClicked() = Unit
        override fun onBackClicked() = Unit
        override fun onLockClicked() { lockClicks++ }
        override fun onParseSelected(position: Int) = Unit
        override fun onSeekStarted() { started++ }
        override fun onSeekPreview(progress: Int) { previews += progress }
        override fun onSeekFinished(progress: Int) { finished += progress }
        override fun onSeekCancelled() { cancelled++ }
        override fun onSeekStep(dir: Int) = Unit
        override fun refreshSystemInfo() = Unit
        override fun hideSeekHint() = Unit
        override fun hideSlideHint() = Unit
    }

    @Test
    fun unloadedHiddenBottomBarLeavesComposition() {
        val state = PlayerUiState().apply {
            updateDuration(100_000)
            updatePosition(10_000)
            updateControlsVisible(true)
        }
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                PlayerSlideVisibility(
                    visible = state.controlsVisible,
                    fromTop = false,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    unloadWhenHidden = true,
                ) {
                    PlayerBottomBar(state, RecordingActions())
                }
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()
        rule.onNodeWithTag(TRANSPORT_PLAY_PAUSE_TAG).assertExists()
        rule.onNodeWithTag(PLAYER_SEEK_CANVAS_TAG).assertExists()

        state.updateControlsVisible(false)
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()

        rule.onNodeWithTag(TRANSPORT_PLAY_PAUSE_TAG).assertDoesNotExist()
        rule.onNodeWithTag(PLAYER_SEEK_CANVAS_TAG).assertDoesNotExist()
    }

    @Test
    fun dragKeepsPreviewingAndCommitsOnceOnRelease() {
        val state = PlayerUiState().apply {
            updateDuration(100_000)
            updatePosition(10_000)
            updateControlsVisible(true)
        }
        val actions = RecordingActions()
        rule.setContent {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                PlayerBottomBar(state, actions)
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()

        rule.onNodeWithTag(PLAYER_SEEK_CANVAS_TAG).performTouchInput {
            val y = centerY
            val startX = width * 0.2f
            down(androidx.compose.ui.geometry.Offset(startX, y))
            repeat(6) { step ->
                moveTo(androidx.compose.ui.geometry.Offset(startX + (step + 1) * 20f, y))
            }
            up()
        }
        rule.waitForIdle()

        assertEquals(1, actions.started)
        assertTrue("拖动过程应连续回传预览进度, 实际 ${actions.previews}", actions.previews.size >= 3)
        assertEquals(1, actions.finished.size)
        assertEquals(0, actions.cancelled)
        val lastPreview = actions.previews.last()
        assertTrue(
            "松手落点应与最后一次预览一致, lastPreview=$lastPreview finished=${actions.finished}",
            actions.finished.single() == lastPreview,
        )
    }

    @Test
    fun keptHiddenBottomBarStaysInComposition() {
        val state = PlayerUiState().apply {
            updateDuration(100_000)
            updatePosition(10_000)
            updateControlsVisible(true)
        }
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                PlayerSlideVisibility(
                    visible = state.controlsVisible,
                    fromTop = false,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    unloadWhenHidden = false,
                ) {
                    PlayerBottomBar(state, RecordingActions())
                }
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()

        state.updateControlsVisible(false)
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()

        rule.onNodeWithTag(TRANSPORT_PLAY_PAUSE_TAG).assertExists()
        rule.onNodeWithTag(PLAYER_SEEK_CANVAS_TAG).assertExists()
    }

    @Test
    fun netSpeedPillRespectsFlagAndNonBlankText() {
        val state = PlayerUiState().apply {
            updateDuration(100_000)
            updatePosition(10_000)
            updateNetSpeedTopRightVisible(true)
            updateNetSpeedTopRight("1.25 MB/s")
        }
        rule.setContent {
            Box(Modifier.fillMaxSize()) {
                PlayerBottomBar(state, RecordingActions())
            }
        }
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithText("1.25 MB/s").assertExists()

        state.updateNetSpeedTopRight("")
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithText("1.25 MB/s").assertDoesNotExist()
        val timeText = stringForTime(10_000) + " / " + stringForTime(100_000)
        rule.onNodeWithText(timeText).assertExists()

        state.updateNetSpeedTopRight("2.50 MB/s")
        state.updateNetSpeedTopRightVisible(false)
        rule.mainClock.advanceTimeBy(500)
        rule.waitForIdle()
        rule.onNodeWithText("2.50 MB/s").assertDoesNotExist()
    }

    @Test
    fun fadedOutSideLockButtonDoesNotFireClick() {
        val state = PlayerUiState().apply {
            updateLockState(LockVisibility.SHOWN)
        }
        val actions = RecordingActions()
        lateinit var lockLabel: String
        rule.setContent {
            lockLabel = stringResource(Res.string.player_lock)
            Box(Modifier.fillMaxSize()) {
                PlayerSideButtons(state, actions, iconBox = 48.dp)
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.waitForIdle()

        rule.onNodeWithContentDescription(lockLabel).performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(1, actions.lockClicks)

        state.updateLockState(LockVisibility.HIDDEN)
        rule.mainClock.advanceTimeBy(2000)
        rule.waitForIdle()

        rule.onNodeWithContentDescription(lockLabel).performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(1, actions.lockClicks)
    }
}
