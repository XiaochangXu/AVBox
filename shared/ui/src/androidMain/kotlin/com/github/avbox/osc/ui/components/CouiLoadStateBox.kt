package com.github.avbox.osc.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

private val CouiStateBadgeShape = CouiShape(28.dp, 2.5f)

private val CouiStateBadgeSize = 96.dp

private val CouiStateBadgeIconSize = 40.dp

private const val CouiStateBadgeEnterScale = 0.8f

private val CouiStateBadgeSpring = spring<Float>(dampingRatio = 0.8f, stiffness = 24f)

@Composable
fun CouiLoadStateBox(
    state: LoadState,
    emptyText: String,
    errorText: String,
    retryText: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    emptyIconRes: DrawableResource? = null,
    emptyAction: (@Composable () -> Unit)? = null,
    errorIconRes: DrawableResource? = null,
    loadingContent: @Composable () -> Unit = { PlatformLoadingIndicator(Modifier.size(64.dp)) },
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        when (state) {
            LoadState.Loading -> loadingContent()

            LoadState.Empty -> CouiStateColumn {
                emptyIconRes?.let { CouiStateBadge(it) }
                CouiStateText(emptyText)
                when {
                    emptyAction != null -> emptyAction()
                    onRetry != null -> CouiActionCapsule(text = retryText, onClick = onRetry)
                }
            }

            is LoadState.Error -> CouiStateColumn(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            ) {
                errorIconRes?.let { CouiStateBadge(it) }
                CouiStateText(state.message ?: errorText)
                if (onRetry != null) {
                    CouiActionCapsule(text = retryText, onClick = onRetry)
                }
            }
        }
    }
}

@Composable
fun CouiActionCapsule(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .clip(CouiCapsuleShape)
            .background(colors.card)
            .couiButtonFeedback(dark, interaction, true)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = text,
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            maxLines = 1,
        )
    }
}

@Composable
private fun CouiStateColumn(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
    }
}

@Composable
private fun CouiStateText(text: String) {
    CouiText(
        text = text,
        kind = CouiTextKind.ItemSummary,
        color = couiSettingsPageColors().summary,
    )
}

@Composable
private fun CouiStateBadge(iconRes: DrawableResource) {
    val colors = couiSettingsPageColors()
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, CouiStateBadgeSpring)
    }
    Box(
        modifier = Modifier
            .size(CouiStateBadgeSize)
            .graphicsLayer {
                val scale = CouiStateBadgeEnterScale + (1f - CouiStateBadgeEnterScale) * appear.value
                scaleX = scale
                scaleY = scale
                alpha = appear.value
            }
            .clip(CouiStateBadgeShape)
            .background(colors.card),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.summary,
            modifier = Modifier.size(CouiStateBadgeIconSize),
        )
    }
}
