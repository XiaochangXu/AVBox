package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.ui.components.couiOnAccent
import com.github.avbox.osc.ui.components.CouiSelectableChip
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.shared.ui.resources.Res
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

internal val SearchRailItemShape = CouiShape(24.dp, 2.5f)

internal val SearchRailItemHeight = 48.dp

private val SearchResultCardShape = CouiShape(24.dp, 2.5f)

private val SearchResultPosterShape = CouiShape(12.dp, 2.5f)

private val SearchSiteTagShape = CouiShape(8.dp, 2.5f)

private val SearchTitleSize = 14.sp

private val SearchTagSize = 12.sp

@Composable
private fun SearchCompactText(
    text: String,
    kind: CouiTextKind,
    fontSize: TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = rememberCouiTextStyle(kind).copy(
            color = color,
            fontSize = fontSize,
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
fun CouiSearchRailItem(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconRes: DrawableResource? = null,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    val contentColor = if (selected) couiOnAccent(colors.accent) else colors.title
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(SearchRailItemHeight)
            .clip(SearchRailItemShape)
            .background(if (selected) colors.accent else colors.card)
            .couiButtonFeedback(dark, interaction, true)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 10.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconRes != null) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        SearchCompactText(
            text = name,
            kind = CouiTextKind.ItemTitle,
            fontSize = SearchTitleSize,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
fun CouiSearchResultRow(
    video: Movie.Video,
    siteName: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(SearchResultCardShape)
            .background(colors.card)
            .couiButtonFeedback(dark, interaction, true)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(56.dp)
                .aspectRatio(2f / 3f),
        ) {
            VodPoster(
                name = video.name,
                pic = video.pic,
                year = video.year,
                sourceKey = video.sourceKey,
                altName = video.en,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(SearchResultPosterShape),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            SearchCompactText(
                text = video.name ?: "",
                kind = CouiTextKind.ItemTitle,
                fontSize = SearchTitleSize,
                color = colors.title,
            )
            if (!video.note.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                CouiText(
                    text = video.note.orEmpty(),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (siteName != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.weight(1f))
                    SearchCompactText(
                        text = siteName,
                        kind = CouiTextKind.ItemSummary,
                        fontSize = SearchTagSize,
                        color = colors.summary,
                        modifier = Modifier
                            .widthIn(max = 96.dp)
                            .clip(SearchSiteTagShape)
                            .background(colors.background)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun CouiSearchSourceChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    CouiSelectableChip(
        text = name,
        selected = selected,
        onClick = onClick,
        shape = CouiCapsuleShape,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    )
}

@Composable
fun CouiSearchSourceHeader(
    name: String,
    onOpenAll: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = name,
            kind = CouiTextKind.TopBar,
            color = colors.title,
            textAlign = TextAlign.Start,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        CouiSectionAllAction(onClick = onOpenAll)
    }
}


