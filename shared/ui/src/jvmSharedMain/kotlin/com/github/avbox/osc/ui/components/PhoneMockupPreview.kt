package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.shape.CornerSize
import com.github.avbox.osc.ui.theme.continuousRoundedRectangle
import com.github.avbox.osc.ui.platform.screenHeightDp
import com.github.avbox.osc.ui.platform.screenWidthDp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

private val MockupScaleBase = 480.dp

private const val MockupMaxScale = 2.2f

private const val MockupMinScale = 1f

private const val MockupHeightBudgetRatio = 0.5f

const val MockupWideMinWidthDp = 600

private val MockupFramePortrait = DpSize(168.dp, 308.dp)

private val MockupFrameLandscape = DpSize(308.dp, 190.dp)

fun phoneMockupLandscape(screenWidthDp: Int, screenHeightDp: Int): Boolean =
    screenWidthDp >= MockupWideMinWidthDp && screenWidthDp > screenHeightDp

fun phoneMockupFrame(landscape: Boolean): DpSize =
    if (landscape) MockupFrameLandscape else MockupFramePortrait

fun phoneMockupScale(containerWidth: Dp, screenHeightDp: Int, frame: DpSize): Float {
    val byWidth = containerWidth / MockupScaleBase
    val byHeight = (screenHeightDp * MockupHeightBudgetRatio).dp / frame.height
    return minOf(byWidth, byHeight).coerceIn(MockupMinScale, MockupMaxScale)
}

private val MockupPadding = 10.dp

private val MockupCorner = 26.dp

private val MockupShape = continuousRoundedRectangle(CornerSize(MockupCorner))

private val SourcePillWidth = 70.dp

private val SourcePillHeight = 16.dp

private val SourcePillLogoSize = 10.dp

private val SourcePillTextWidth = 28.dp

private val SourcePillTextHeight = 5.dp

private val TopButtonSize = 16.dp

private val TopButtonGap = 5.dp

private val TopGap = 8.dp

private val SortRowHeight = 16.dp

private val SortActionSize = 16.dp

private val SortChipHeight = 14.dp

private val SortChipWidth = 32.dp

private val SortChipGap = 5.dp

private val SortChipTextWidth = 16.dp

private val SortChipTextHeight = 3.dp

private val SortGap = 10.dp

private const val SortChipTintAlpha = 0.16f

private val MockupPosterShape = RoundedCornerShape(7.dp)

private val PosterRowGap = 10.dp

private val PosterColumnGap = 5.dp

private const val PosterRowCount = 3

private const val PosterColumnCount = 3

private const val LandscapePosterRowCount = 1

private const val LandscapePosterColumnCount = 5

private val NavHeight = 26.dp

private val NavSlotHeight = 22.dp

private val NavInnerPadding = 2.dp

private val NavSlotGap = 2.dp

private val NavActionGap = 6.dp

private val NavIconSize = 7.dp

private val NavLabelWidth = 11.dp

private val NavLabelHeight = 2.dp

private val NavLabelGap = 2.dp

private val IconDotSize = 4.dp

private const val NavSelectedTintAlpha = 0.14f

@Composable
fun PhoneMockupPreview(modifier: Modifier = Modifier) {
    val landscape = phoneMockupLandscape(screenWidthDp(), screenHeightDp())
    val frame = phoneMockupFrame(landscape)
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val scale = phoneMockupScale(maxWidth, screenHeightDp(), frame)
        Box(
            modifier = Modifier.size(frame.width * scale, frame.height * scale),
            contentAlignment = Alignment.Center,
        ) {
            PhoneMockupBody(
                landscape = landscape,
                frame = frame,
                modifier = Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
    }
}

@Composable
private fun PhoneMockupBody(
    landscape: Boolean,
    frame: DpSize,
    modifier: Modifier = Modifier,
) {
    val colors = phoneMockupColors()
    val cardColor = colors.card
    val ghostColor = colors.onCard.copy(alpha = 0.5f)
    Surface(
        modifier = modifier
            .width(frame.width)
            .height(frame.height),
        shape = MockupShape,
        color = colors.background,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MockupPadding),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(SourcePillWidth)
                            .height(SourcePillHeight)
                            .background(cardColor, CircleShape),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(SourcePillLogoSize)
                                    .background(colors.accent, CircleShape),
                            )
                            Spacer(Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .width(SourcePillTextWidth)
                                    .height(SourcePillTextHeight)
                                    .background(ghostColor, CircleShape),
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(TopButtonGap)) {
                        Box(
                            modifier = Modifier
                                .size(TopButtonSize)
                                .background(cardColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(IconDotSize)
                                    .background(ghostColor, CircleShape),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(TopButtonSize)
                                .background(cardColor, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(IconDotSize)
                                    .background(ghostColor, CircleShape),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(TopGap))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(SortRowHeight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(SortActionSize)
                            .background(cardColor, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(IconDotSize)
                                .background(ghostColor, CircleShape),
                        )
                    }
                    Spacer(Modifier.width(SortChipGap))
                    SortChip(selected = true)
                    Spacer(Modifier.width(SortChipGap))
                    SortChip(selected = false)
                    Spacer(Modifier.width(SortChipGap))
                    SortChip(selected = false)
                    Spacer(Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .size(SortActionSize)
                            .background(cardColor, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(IconDotSize)
                                .background(ghostColor, CircleShape),
                        )
                    }
                }
                Spacer(Modifier.height(SortGap))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(PosterRowGap),
                ) {
                    repeat(if (landscape) LandscapePosterRowCount else PosterRowCount) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(PosterColumnGap),
                        ) {
                            repeat(if (landscape) LandscapePosterColumnCount else PosterColumnCount) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(3f / 4f)
                                        .background(cardColor, MockupPosterShape),
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(MockupPadding)
                    .fillMaxWidth()
                    .height(NavHeight),
                horizontalArrangement = Arrangement.spacedBy(NavActionGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(cardColor, CircleShape)
                        .padding(horizontal = NavInnerPadding),
                    horizontalArrangement = Arrangement.spacedBy(NavSlotGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NavSlot(selected = true, modifier = Modifier.weight(1f))
                    repeat(3) {
                        NavSlot(selected = false, modifier = Modifier.weight(1f))
                    }
                }
                Box(
                    modifier = Modifier
                        .size(NavHeight)
                        .background(cardColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(NavIconSize)
                            .background(ghostColor, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun NavSlot(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = phoneMockupColors()
    val tint = if (selected) colors.accent else colors.onCard.copy(alpha = 0.5f)
    Column(
        modifier = modifier
            .height(NavSlotHeight)
            .then(
                if (selected) {
                    Modifier.background(colors.accent.copy(alpha = NavSelectedTintAlpha), CircleShape)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(NavLabelGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(NavIconSize)
                .background(tint, CircleShape),
        )
        Box(
            modifier = Modifier
                .width(NavLabelWidth)
                .height(NavLabelHeight)
                .background(tint, CircleShape),
        )
    }
}

@Composable
private fun SortChip(selected: Boolean) {
    val colors = phoneMockupColors()
    Box(
        modifier = Modifier
            .width(SortChipWidth)
            .height(SortChipHeight)
            .background(
                if (selected) colors.accent.copy(alpha = SortChipTintAlpha) else colors.card,
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(SortChipTextWidth)
                .height(SortChipTextHeight)
                .background(
                    if (selected) colors.accent else colors.onCard.copy(alpha = 0.5f),
                    CircleShape,
                ),
        )
    }
}
