package com.github.avbox.osc.ui.page

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_all
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.icons.CouiIcons
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiSectionAllAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = CouiTheme.isDark
    val colors = couiSettingsPageColors(dark)
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .clip(CouiCapsuleShape)
            .couiButtonFeedback(dark, interaction, true)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = stringResource(Res.string.common_all),
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(2.dp))
        Icon(
            imageVector = CouiIcons.Filled.Next,
            contentDescription = null,
            tint = colors.summary,
            modifier = Modifier.size(width = 12.dp, height = 20.dp),
        )
    }
}
