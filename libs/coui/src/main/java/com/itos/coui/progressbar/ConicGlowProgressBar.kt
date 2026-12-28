package com.itos.coui.progressbar

import android.animation.ValueAnimator
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import com.itos.coui.input.isCouiTouchCancelled
import com.itos.coui.motion.CouiTouchMotion
import com.itos.coui.motion.CouiVelocityTracker
import com.itos.coui.theme.CouiTheme
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 流体云歌曲进度样式。宿主持有归一化 [progress]（0 到 1，须为有限值）和 [playing]。
 *
 * [onSeek] 为空时只展示进度，不注册交互与无障碍禁用态；非空且 [enabled] 为 false 时进入禁用态。
 * 点击跳转在动画到达目标后提交一次归一化进度，慢拖在松手时提交，快甩在惯性结束时提交，
 * 键盘和无障碍调节即时提交；取消后恢复宿主值。
 * [renderer] 由节点独立持有；需要提前处理 `RuntimeShader` 创建失败时，可由宿主在 `remember` 中预创建并传入。
 * [elapsedText] 与 [durationText] 分别在起止侧渲染单行时间文案并与轨道同步横移；
 * [elapsedText] 在横拖与惯性期间接收预览进度（0 到 1），点击跳转在到达目标时更新。
 * [textStyle] 未指定颜色时自动回退为 [CouiConicProgressDefaults.textColor]。
 * 锥光会画到轨道外，外层容器可按需要留白并裁剪。
 */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
fun ConicGlowProgressBar(
    modifier: Modifier = Modifier,
    progress: Float,
    playing: Boolean,
    onSeek: ((Float) -> Unit)? = null,
    enabled: Boolean = true,
    renderer: CouiConicProgressRenderer = remember { CouiConicProgressRenderer() },
    color: Color = CouiTheme.colorScheme.controlAccent,
    trackColor: Color = CouiConicProgressDefaults.trackColor(),
    textStyle: TextStyle = CouiConicProgressDefaults.textStyle(),
    elapsedText: ((Float) -> String)? = null,
    durationText: String? = null,
) {
    require(progress.isFinite()) { "进度必须为有限值" }
    val value = progress.coerceIn(0f, 1f)
    val seekable = onSeek != null
    val interactive = seekable && enabled
    val resolvedTextStyle = if (textStyle.color.isSpecified) {
        textStyle
    } else {
        textStyle.copy(color = CouiConicProgressDefaults.textColor())
    }
    val commit by rememberUpdatedState(onSeek)
    val latestProgress by rememberUpdatedState(value)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val density = LocalDensity.current.density
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val motion = remember { ConicProgressMotion() }
    val touch = remember(scope, density) { CouiTouchMotion(scope, density, deformationEnabled = false) }
    SideEffect {
        motion.sync(playing, interactive, value, ValueAnimator.areAnimatorsEnabled())
    }
    DisposableEffect(motion) {
        onDispose { motion.dispose() }
    }
    DisposableEffect(touch) {
        onDispose { touch.dispose() }
    }

    val seekActions = when {
        interactive -> Modifier
            .semantics {
                setProgress { next ->
                    if (!next.isFinite()) false else {
                        motion.stopPlaybackMotion()
                        commit?.invoke(next.coerceIn(0f, 1f))
                        true
                    }
                }
            }
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val step = CouiConicProgressDefaults.keyIncrement
                val current = motion.animatedProgress ?: latestProgress
                val next = when (event.key) {
                    Key.DirectionLeft -> current + if (rtl) step else -step
                    Key.DirectionRight -> current + if (rtl) -step else step
                    Key.DirectionUp -> current + step
                    Key.DirectionDown -> current - step
                    Key.MoveHome -> 0f
                    Key.MoveEnd -> 1f
                    else -> return@onKeyEvent false
                }
                motion.stopPlaybackMotion()
                commit?.invoke(next.coerceIn(0f, 1f))
                true
            }
            .focusable()
        seekable -> Modifier.semantics {
            disabled()
            setProgress { false }
        }
        else -> Modifier
    }
    val seekInput = if (interactive) {
        Modifier
            .onGloballyPositioned { touch.coordinates = it }
            .pointerInput(rtl, touch, view) {
                val inputContext = currentCoroutineContext()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (size.width <= 0) return@awaitEachGesture
                    val coordinates = touch.coordinates?.takeIf { it.isAttached }
                    fun touchPosition(local: Offset): Offset =
                        coordinates?.takeIf { it.isAttached }?.localToWindow(local) ?: local
                    fun startTracker(pointer: PointerInputChange): CouiVelocityTracker? {
                        val layout = coordinates?.takeIf { it.isAttached } ?: return null
                        return CouiVelocityTracker(pointer.uptimeMillis).also { it.add(pointer, layout, start = true) }
                    }
                    var tracker = startTracker(down)
                    var seekVelocity = startTracker(down)
                    var active = down.id
                    var releaseVelocity = Offset.Zero
                    var expanded = false
                    fun fraction(x: Float): Float {
                        val physical = (x - touch.translationX.value) / size.width
                        return if (rtl) 1f - physical else physical
                    }
                    try {
                        var start = down.position
                        val downWindow = touchPosition(start)
                        var touchY = downWindow.y
                        if (ValueAnimator.areAnimatorsEnabled()) touch.begin(downWindow, size) else touch.reset()
                        while (size.width > 0) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == active } ?: break
                            if (event.isCouiTouchCancelled() || change.isConsumed) break
                            if (!change.pressed && event.changes.any { it.pressed }) {
                                val next = event.changes.first { it.pressed }
                                val prevWindow = touchPosition(change.position)
                                val nextWindow = touchPosition(next.position)
                                touch.switchPointer(prevWindow, nextWindow)
                                start += next.position - change.position
                                touchY += nextWindow.y - prevWindow.y
                                active = next.id
                                tracker?.recycle()
                                seekVelocity?.recycle()
                                tracker = startTracker(next)
                                seekVelocity = startTracker(next)
                                continue
                            }
                            if (change.pressed && event.type != PointerEventType.Move) continue
                            if (coordinates?.isAttached == true) tracker?.add(change, coordinates)
                            val position = change.position
                            val localX = position.x
                            if (!change.pressed) {
                                releaseVelocity = Offset(tracker?.releaseVelocity()?.x ?: 0f, 0f)
                                val hitX = localX - touch.translationX.value
                                if (motion.isDragging ||
                                    (hitX in 0f..size.width.toFloat() && position.y in 0f..size.height.toFloat())
                                ) {
                                    change.consume()
                                    val animate = ValueAnimator.areAnimatorsEnabled()
                                    val target = quantizeSeek(fraction(localX).coerceIn(0f, 1f))
                                    if (motion.isDragging) {
                                        val speed = if (animate) seekVelocity?.calculateVelocity(1000, 8000f)?.x ?: 0f else 0f
                                        val hz = view.display?.refreshRate?.takeIf { it > 0f } ?: 60f
                                        motion.releaseDrag(target, size.width, if (rtl) -speed else speed, 1f / hz) {
                                            commit?.invoke(it)
                                        }
                                    } else {
                                        motion.expand(animate)
                                        expanded = true
                                        motion.moveTap(latestProgress, target, size.width, animate) {
                                            commit?.invoke(it)
                                        }
                                    }
                                }
                                break
                            }
                            val animate = ValueAnimator.areAnimatorsEnabled()
                            if (animate) {
                                val moveWindow = touchPosition(position)
                                touch.move(Offset(moveWindow.x, touchY))
                            } else {
                                touch.reset()
                            }
                            val dragStart = if (motion.isDragging) null else {
                                val delta = position - start
                                val horizontal = abs(delta.x)
                                val vertical = abs(delta.y)
                                if (maxOf(horizontal, vertical) <= viewConfiguration.touchSlop) {
                                    // 主事件阶段之后，父级仍可能消费这次移动。
                                    if (awaitPointerEvent(PointerEventPass.Final).changes.any {
                                            it.id == active && it.isConsumed
                                        }
                                    ) break
                                    continue
                                }
                                if (horizontal <= vertical) break
                                val current = motion.animatedProgress ?: latestProgress
                                motion.expand(animate)
                                expanded = true
                                current
                            }
                            val raw = fraction(localX)
                            val target = if (dragStart == null) raw.coerceIn(-1f, 2f) else raw.coerceIn(0f, 1f)
                            // 轨道平移观察全部事件，进度惯性只采集方向仲裁实际转发的 MOVE。
                            if (coordinates?.isAttached == true) seekVelocity?.add(change, coordinates)
                            motion.moveDrag(dragStart, target, size.width, animate)
                            change.consume()
                        }
                    } finally {
                        val animate = inputContext.isActive && ValueAnimator.areAnimatorsEnabled()
                        if (motion.isDragging) motion.stopDrag(animate)
                        if (expanded) motion.release(animate)
                        if (animate) touch.release(releaseVelocity) else touch.reset()
                        tracker?.recycle()
                        seekVelocity?.recycle()
                    }
                }
            }
    } else Modifier

    Layout(
        modifier = modifier.progressSemantics(value).then(seekActions),
        content = {
            if (elapsedText != null) {
                ElapsedTextSlot(
                    modifier = Modifier.layoutId(ProgressSlot.Elapsed),
                    motion = motion,
                    touch = touch,
                    progress = value,
                    interactive = interactive,
                    textStyle = resolvedTextStyle,
                    elapsedText = elapsedText,
                )
            }
            Box(Modifier.layoutId(ProgressSlot.Rail).then(seekInput)) {
                Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = touch.translationX.value }) {
                    renderer.draw(
                        canvas = drawContext.canvas.nativeCanvas,
                        width = size.width,
                        centerY = (size.height.toInt() / 2).toFloat(),
                        height = minOf(
                            size.height,
                            CouiConicProgressDefaults.trackHeight.toPx() +
                                CouiConicProgressDefaults.trackExpansion.toPx() * motion.expansion,
                        ),
                        progress = motion.visibleProgress(value, interactive),
                        playing = playing,
                        dragging = motion.isTracking(interactive),
                        rtl = rtl,
                        color = color,
                        trackColor = trackColor,
                        motion = motion,
                    )
                }
            }
            if (durationText != null) {
                DurationTextSlot(
                    modifier = Modifier.layoutId(ProgressSlot.Duration),
                    touch = touch,
                    textStyle = resolvedTextStyle,
                    durationText = durationText,
                )
            }
        },
    ) { measurables, constraints ->
        val minRailWidthPx = CouiConicProgressDefaults.minWidth.roundToPx()
        val minHeightPx = CouiConicProgressDefaults.minHeight.roundToPx()
        val labelGapPx = CouiConicProgressDefaults.labelGap.roundToPx()
        val elapsedMeasurable = measurables.firstOrNull { it.layoutId == ProgressSlot.Elapsed }
        val durationMeasurable = measurables.firstOrNull { it.layoutId == ProgressSlot.Duration }
        val railMeasurable = measurables.first { it.layoutId == ProgressSlot.Rail }

        val elapsedPlaceable = elapsedMeasurable?.measure(constraints.copy(minWidth = 0, minHeight = 0))
        val elapsedW = elapsedPlaceable?.width ?: 0
        val elapsedH = elapsedPlaceable?.height ?: 0
        val gapStart = if (elapsedPlaceable != null) labelGapPx else 0
        val durationPlaceable = durationMeasurable?.let { measurable ->
            val maxDurationWidth = if (constraints.hasBoundedWidth) {
                (constraints.maxWidth - elapsedW - gapStart - labelGapPx).coerceAtLeast(0)
            } else {
                Constraints.Infinity
            }
            measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = maxDurationWidth))
        }
        val durationW = durationPlaceable?.width ?: 0
        val durationH = durationPlaceable?.height ?: 0
        val gapEnd = if (durationPlaceable != null) labelGapPx else 0

        val labelsWidth = elapsedW + gapStart + durationW + gapEnd
        val layoutWidth = constraints.constrainWidth(labelsWidth + minRailWidthPx)
        val railWidth = (layoutWidth - labelsWidth).coerceAtLeast(0)
        val layoutHeight = constraints.constrainHeight(maxOf(minHeightPx, elapsedH, durationH))
        val railPlaceable = railMeasurable.measure(Constraints.fixed(railWidth, layoutHeight))

        layout(layoutWidth, layoutHeight) {
            elapsedPlaceable?.placeRelative(0, (layoutHeight - elapsedH) / 2)
            railPlaceable.placeRelative(elapsedW + gapStart, 0)
            durationPlaceable?.placeRelative(elapsedW + gapStart + railWidth + gapEnd, (layoutHeight - durationH) / 2)
        }
    }
}

private enum class ProgressSlot { Elapsed, Rail, Duration }

/** 独立组合作用域：仅在量化后的标签进度变化时重组左侧时间，避免触发整条进度条重组。 */
@Composable
private fun ElapsedTextSlot(
    modifier: Modifier,
    motion: ConicProgressMotion,
    touch: CouiTouchMotion,
    progress: Float,
    interactive: Boolean,
    textStyle: TextStyle,
    elapsedText: (Float) -> String,
) {
    BasicText(
        text = elapsedText(motion.elapsedProgress(progress, interactive)),
        modifier = modifier.graphicsLayer { translationX = touch.translationX.value },
        style = textStyle,
        maxLines = 1,
        softWrap = false,
    )
}

/** 独立组合作用域：与轨道共享横向弹性平移。 */
@Composable
private fun DurationTextSlot(
    modifier: Modifier,
    touch: CouiTouchMotion,
    textStyle: TextStyle,
    durationText: String,
) {
    BasicText(
        text = durationText,
        modifier = modifier.graphicsLayer { translationX = touch.translationX.value },
        style = textStyle,
        maxLines = 1,
        softWrap = false,
    )
}

internal fun quantizeSeek(progress: Float): Float {
    val steps = CouiConicProgressDefaults.seekUnits
    return (progress * steps).roundToInt() / steps.toFloat()
}
