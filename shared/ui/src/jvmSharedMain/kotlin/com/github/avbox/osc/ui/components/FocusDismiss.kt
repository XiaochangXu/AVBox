package com.github.avbox.osc.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalViewConfiguration

@Composable
fun Modifier.clearFocusOnDrag(focusManager: FocusManager): Modifier {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    return pointerInput(focusManager, touchSlop) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var dragged = false
            var distance = 0f
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                distance += change.positionChange().getDistance()
                if (!dragged && distance > touchSlop) {
                    dragged = true
                    focusManager.clearFocus()
                }
            }
        }
    }
}
