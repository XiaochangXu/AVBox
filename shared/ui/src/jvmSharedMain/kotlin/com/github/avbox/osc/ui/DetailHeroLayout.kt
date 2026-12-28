package com.github.avbox.osc.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

const val FlatHeroMinSmallestWidthDp = 600

const val DetailHeroImageHeightRatio = 0.50f

val DetailHeroImageMinHeight = 280.dp

val DetailHeroImageMaxHeight = 460.dp

fun detailHeroImageHeight(screenHeightDp: Int): Dp =
    (screenHeightDp * DetailHeroImageHeightRatio).dp.coerceIn(
        DetailHeroImageMinHeight,
        DetailHeroImageMaxHeight,
    )

fun flatHeroLayout(smallestWidthDp: Int, widthDp: Int, heightDp: Int): Boolean =
    smallestWidthDp >= FlatHeroMinSmallestWidthDp && widthDp > heightDp
