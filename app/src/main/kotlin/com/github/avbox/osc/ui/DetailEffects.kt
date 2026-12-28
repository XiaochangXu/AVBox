package com.github.avbox.osc.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import com.github.avbox.osc.ui.components.motionFastSpatialSpec
import com.github.avbox.osc.ui.components.motionSlowSpatialSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformToast
import kotlinx.coroutines.flow.first

/**
 * 详情页杂项 effect：状态栏图标、加载态复位、WebView 预热、Toast、结束页。
 * 全部为无条件调用，effect 相对顺序与原实现一致。
 */
@Composable
internal fun DetailPageEffects(
    vm: DetailViewModel,
    activity: DetailActivity,
    pageState: DetailPageState,
    playMode: DetailPlayMode,
    heroGone: Boolean,
    flatHero: Boolean,
    onResetBackdrop: () -> Unit,
) {
    LaunchedEffect(heroGone, flatHero, playMode) {
        activity.setStatusBarIconsLight(heroGone && !flatHero && playMode != DetailPlayMode.Inline)
    }

    LaunchedEffect(pageState) {
        if (pageState is DetailPageState.Loading) {
            onResetBackdrop()
        }
    }

    LaunchedEffect(pageState) {
        if (pageState is DetailPageState.Ready) {
            withFrameNanos { }
            withFrameNanos { }
            activity.preheatWebView()
        }
    }

    LaunchedEffect(Unit) {
        vm.toastEvent.collect { message ->
            PlatformToast.show(message)
        }
    }

    LaunchedEffect(Unit) {
        vm.finishEvent.collect {
            activity.finish()
        }
    }
}

/**
 * 播放容器生命周期：延迟建容器、起播、播放命令转发。
 * 小窗起播前先等海报落位，避免 PlayContainer 的 inflate 抢掉转场首帧。
 */
@Composable
internal fun DetailPlaybackEffects(
    vm: DetailViewModel,
    activity: DetailActivity,
    morph: Animatable<Float, AnimationVector1D>,
    full: Boolean,
    playSignal: Int,
    pipMode: Boolean,
) {
    // 返回 false 表示落位途中已被取消（通常用户按了返回），本次不应再起播。
    suspend fun awaitInlineLanding(): Boolean {
        if (vm.playMode.value != DetailPlayMode.Inline) return true
        snapshotFlow { morph.value }.first { it >= DetailInlineSettleProgress }
        return vm.playMode.value != DetailPlayMode.Detail
    }

    LaunchedEffect(full, playSignal, pipMode) {
        if (pipMode) return@LaunchedEffect
        if (activity.playContainer == null && (full || playSignal > 0)) {
            if (!awaitInlineLanding()) return@LaunchedEffect
            activity.ensurePlayContainer()
        }
    }

    LaunchedEffect(vm) {
        vm.playbackCommands.collect { command ->
            val c = activity.playContainer ?: return@collect
            when (command) {
                is PlaybackCommand.StopForContentSwitch -> {
                    c.stopForContentSwitch()
                    vm.collapseInline()
                }

                is PlaybackCommand.StopForSourceSwitch -> c.stopForSourceSwitch(command.tip)
                is PlaybackCommand.ClearSourceSwitchTip -> c.clearSourceSwitchTip()
                is PlaybackCommand.SetEpisodeSheetOpen -> c.setEpisodeSheetOpen(command.open)
                is PlaybackCommand.SelectQuality -> c.selectQuality(command.position)
            }
        }
    }

    LaunchedEffect(playSignal, pipMode) {
        if (pipMode) return@LaunchedEffect
        if (playSignal > 0) {
            if (!awaitInlineLanding()) return@LaunchedEffect
            activity.playCurrent()
        }
    }
}

/**
 * 全屏与转场：morph / slide 两条动画的驱动，以及旋转收尾与触摸屏蔽。
 * 三套 spatial spec 与 lastPlayMode 只被这里使用，随 effect 一起内聚。
 */
@Composable
internal fun DetailTransitionEffects(
    vm: DetailViewModel,
    activity: DetailActivity,
    playMode: DetailPlayMode,
    full: Boolean,
    enteringFullscreen: Boolean,
    exitingFullscreen: Boolean,
    fullscreenOrigin: DetailPlayMode,
    pipMode: Boolean,
    flatHero: Boolean,
    listState: LazyListState,
    morph: Animatable<Float, AnimationVector1D>,
    slideAnim: Animatable<Float, AnimationVector1D>,
    inTransition: Boolean,
) {
    val fastSpatialSpec = motionFastSpatialSpec<Float>()
    val spatialSpec = motionSpatialSpec<Float>()
    val slowSpatialSpec = motionSlowSpatialSpec<Float>()
    var lastPlayMode by remember { mutableStateOf(playMode) }

    LaunchedEffect(playMode, pipMode) {
        if (pipMode) return@LaunchedEffect
        activity.applyPlayMode()
        val from = lastPlayMode
        lastPlayMode = playMode
        val atTop = listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        val animate = atTop && !flatHero
        when {
            playMode == DetailPlayMode.Inline && morph.value < 1f -> {
                if (from == DetailPlayMode.Detail && !atTop) listState.scrollToItem(0)
                if (animate) {
                    morph.animateTo(
                        targetValue = 1f,
                        animationSpec = slowSpatialSpec,
                    )
                } else {
                    morph.snapTo(1f)
                }
            }

            playMode == DetailPlayMode.Detail && morph.value > 0f -> {
                if (from == DetailPlayMode.Inline && !atTop) listState.scrollToItem(0)
                if (animate) {
                    morph.animateTo(
                        targetValue = 0f,
                        animationSpec = spatialSpec,
                    )
                } else {
                    morph.snapTo(0f)
                }
            }

            playMode == DetailPlayMode.Fullscreen -> {
                val target = if (from == DetailPlayMode.Inline) 1f else 0f
                if (morph.value != target) {
                    morph.animateTo(target, fastSpatialSpec)
                }
            }
        }
    }

    LaunchedEffect(playMode, full, exitingFullscreen, pipMode) {
        if (pipMode) return@LaunchedEffect
        if (playMode == DetailPlayMode.Inline && !full && !exitingFullscreen) slideAnim.snapTo(0f)
    }

    LaunchedEffect(enteringFullscreen, exitingFullscreen, pipMode) {
        if (pipMode) return@LaunchedEffect
        when {
            exitingFullscreen -> {
                slideAnim.animateTo(0f, slowSpatialSpec)
                try {
                    vm.onExitSlideFinished()
                } finally {
                    activity.settleRotationAfterExit()
                }
            }

            enteringFullscreen -> {
                activity.settleRotationAfterExit()
                slideAnim.animateTo(1f, slowSpatialSpec)
                vm.onEntrySlideFinished()
            }
        }
    }

    val container = activity.playContainer
    LaunchedEffect(inTransition, container) {
        activity.setPlayerTouchBlocked(inTransition)
    }

    LaunchedEffect(full, pipMode) {
        if (pipMode) return@LaunchedEffect
        if (fullscreenOrigin != DetailPlayMode.Inline) activity.applyFullscreen(full)
    }

    LaunchedEffect(full, enteringFullscreen, pipMode) {
        if (pipMode) return@LaunchedEffect
        if (fullscreenOrigin == DetailPlayMode.Inline) {
            activity.applyFullscreen(full || enteringFullscreen)
        }
    }
}
