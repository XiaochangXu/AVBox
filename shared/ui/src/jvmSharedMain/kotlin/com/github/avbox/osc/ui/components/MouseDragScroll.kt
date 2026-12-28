package com.github.avbox.osc.ui.components

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

private val MouseDragSlop = 4.dp

internal fun Modifier.mouseDragScroll(state: LazyListState): Modifier =
    mouseDragScrollBy(state) { state.dispatchRawDelta(it) }

internal fun Modifier.mouseDragScroll(state: ScrollState): Modifier =
    mouseDragScrollBy(state) { state.dispatchRawDelta(it) }

private fun Modifier.mouseDragScrollBy(key: Any, dispatch: (Float) -> Float): Modifier =
    pointerInput(key) {
        val slop = MouseDragSlop.toPx()
        val minVelocity = viewConfiguration.minimumFlingVelocity.toFloat()
        val maxVelocity = viewConfiguration.maximumFlingVelocity.toFloat()
        val decay = splineBasedDecay<Float>(this)
        coroutineScope {
            val scope = this
            var flingJob: Job? = null
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type != PointerType.Mouse) return@awaitEachGesture
                flingJob?.cancel()
                val tracker = VelocityTracker()
                tracker.addPosition(down.uptimeMillis, down.position)
                var lastX = down.position.x
                var dragging = false
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial)
                        .changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val x = change.position.x
                    if (!dragging) {
                        if (abs(x - down.position.x) < slop) continue
                        dragging = true
                    }
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    dispatch(lastX - x)
                    lastX = x
                }
                if (!dragging) return@awaitEachGesture
                val velocity = tracker.calculateVelocity().x.coerceIn(-maxVelocity, maxVelocity)
                if (abs(velocity) < minVelocity) return@awaitEachGesture
                flingJob = scope.launch {
                    var last = 0f
                    AnimationState(initialValue = 0f, initialVelocity = -velocity).animateDecay(decay) {
                        val delta = value - last
                        last = value
                        if (delta == 0f) return@animateDecay
                        if (dispatch(delta) == 0f) cancelAnimation()
                    }
                }
            }
        }
    }
