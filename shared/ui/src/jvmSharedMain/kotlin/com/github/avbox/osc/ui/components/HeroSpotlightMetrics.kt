package com.github.avbox.osc.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val HERO_SPOTLIGHT_HEIGHT_RATIO = 0.58f

val HeroSpotlightFadeStops = arrayOf(
    0.45f to 0f,
    0.55f to 0.22f,
    0.65f to 0.47f,
    0.75f to 0.70f,
    0.85f to 0.90f,
    0.93f to 0.975f,
    1f to 1f,
)

private val HeroSpotlightMinHeight = 360.dp

private val HeroSpotlightMaxHeight = 560.dp

fun heroSpotlightHeight(screenHeightDp: Int): Dp =
    (screenHeightDp * HERO_SPOTLIGHT_HEIGHT_RATIO).dp
        .coerceIn(HeroSpotlightMinHeight, HeroSpotlightMaxHeight)
