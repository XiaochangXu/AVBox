package com.github.avbox.osc.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.theme.LocalCouiTextStyle
import org.jetbrains.compose.resources.painterResource

private val SelectBadgeSize = 24.dp

private val SelectIconSize = 14.dp

val CouiMediaProgressHeight = 5.dp

fun couiOnAccent(accent: Color): Color =
    if (accent.luminance() > 0.5f) Color.Black else Color.White

@Composable
fun CouiSelectBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = couiSettingsPageColors()
    Box(
        modifier = modifier
            .size(SelectBadgeSize)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Black.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                painter = painterResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = couiOnAccent(colors.accent),
                modifier = Modifier.size(SelectIconSize),
            )
        }
    }
}

@Composable
fun CouiMediaProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val colors = couiSettingsPageColors()
    var entered by rememberSaveable { mutableStateOf(false) }
    val animated = remember {
        Animatable(if (entered) progress.coerceIn(0f, 1f) else 0f)
    }
    LaunchedEffect(progress) {
        val spec = if (entered) {
            ProgressIndicatorDefaults.ProgressAnimationSpec
        } else {
            tween(PROGRESS_ENTER_DURATION_MS)
        }
        entered = true
        animated.animateTo(progress.coerceIn(0f, 1f), spec)
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.divider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(animated.value)
                .clip(CircleShape)
                .background(colors.accent),
        )
    }
}

@Composable
fun CouiMediaProgressLabel(text: String) {
    val colors = couiSettingsPageColors()
    BasicText(
        text = text,
        style = LocalCouiTextStyle.current.copy(
            fontSize = 11.sp,
            color = colors.accent,
        ),
        maxLines = 1,
    )
}
