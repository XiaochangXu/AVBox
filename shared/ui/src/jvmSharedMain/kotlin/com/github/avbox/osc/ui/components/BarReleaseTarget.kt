package com.github.avbox.osc.ui.components

internal fun barReleaseTarget(
    preview: Int,
    pending: Int?,
    down: Int?,
    up: Int?,
    dragged: Boolean,
    dragSkipIndex: Int?,
): Int? {
    val targetUp = up?.takeUnless { dragged && it == dragSkipIndex }
    val targetPending = pending?.takeUnless { dragged && it == dragSkipIndex }
    if (targetUp != null && targetUp != down && targetUp != preview) return targetUp
    if (targetPending != null && targetPending == preview) return targetPending
    if (targetUp != null && targetUp == down && targetUp != preview) return targetUp
    return null
}
