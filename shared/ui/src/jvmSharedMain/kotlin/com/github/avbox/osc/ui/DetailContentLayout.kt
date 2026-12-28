package com.github.avbox.osc.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt

const val DetailHiddenOffsetPx = -20_000

fun detailHeroActive(progress: Float): Boolean = progress < DetailHeroFadeOutProgress

fun detailInlinePosterVisible(progress: Float): Boolean = progress >= DetailInlineSettleProgress

fun detailInlineHeaderVisible(progress: Float): Boolean = progress > DetailHeroFadeOutProgress

fun detailHeroFadeAlpha(progress: Float): Float =
    (1f - progress / DetailHeroFadeOutProgress).coerceIn(0f, 1f)

fun detailInlineHeaderAlpha(progress: Float): Float =
    ((progress - DetailHeroFadeOutProgress) /
        (DetailInlineSettleProgress - DetailHeroFadeOutProgress)).coerceIn(0f, 1f)

fun detailMorphBaseline(measuredPx: Int, naturalHeight: Int): Int =
    measuredPx.takeIf { it > 0 } ?: naturalHeight

fun detailHeaderMorphHeight(
    settle: Float,
    naturalHeight: Int,
    insetPx: Float,
    fromPx: Int,
    toPx: Int,
): Int = when {
    settle <= 0f -> naturalHeight
    settle >= 1f -> (insetPx + toPx).roundToInt()
    else -> (insetPx * settle + fromPx + (toPx - fromPx) * settle).roundToInt()
}.coerceAtLeast(0)

fun Modifier.detailHeaderMorphHeight(
    progress: () -> Float,
    inset: Dp,
    heroHeightPx: () -> Int,
    inlineHeightPx: () -> Int,
): Modifier = layout { measurable, constraints ->
    val settle = inlineSettleProgress(progress())
    val childConstraints = Constraints(
        minWidth = 0,
        maxWidth = constraints.maxWidth,
        minHeight = 0,
        maxHeight = Constraints.Infinity,
    )
    val natural = measurable.measure(childConstraints)
    val from = detailMorphBaseline(heroHeightPx(), natural.height)
    val to = detailMorphBaseline(inlineHeightPx(), natural.height)
    val height = detailHeaderMorphHeight(settle, natural.height, inset.toPx(), from, to)
    val width = if (constraints.maxWidth == Constraints.Infinity) natural.width else constraints.maxWidth
    layout(width, height) {
        natural.place(0, 0)
    }
}
