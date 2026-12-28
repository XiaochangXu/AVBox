package com.github.avbox.osc.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ripple
import com.github.avbox.osc.bean.Movie
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme

private val CouiPosterShape = CouiShape(16.dp, 2.5f)

private val CouiPosterBadgeShape = CouiShape(12.dp, 2.5f)

private const val CouiPosterPressScale = 0.97f

@Composable
fun CouiPosterCard(
    video: Movie.Video,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: PosterShape = PosterShape.Portrait,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(shape.aspectRatio)
                .pressScale(interaction, CouiPosterPressScale)
                .clip(CouiPosterShape)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = ripple(),
                    onClick = onClick,
                    onLongClick = onLongClick,
                ),
        ) {
            VodPoster(
                name = video.name,
                pic = video.pic,
                year = video.year,
                sourceKey = video.sourceKey,
                altName = video.en,
                modifier = Modifier.fillMaxSize(),
            )
            val badge = ratingBadgeText(video.note)
            if (badge != null) {
                CouiText(
                    text = badge,
                    kind = CouiTextKind.GroupFooter,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(CouiPosterBadgeShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        CouiText(
            text = video.name ?: "",
            kind = CouiTextKind.ItemSummary,
            color = colors.title,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}
