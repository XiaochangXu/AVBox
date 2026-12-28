package com.github.avbox.osc.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.github.avbox.osc.util.ThemeSource
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.theme.CouiPresets
import com.itos.coui.theme.CouiStyle
import com.itos.coui.theme.CouiThemeDefaults

internal class AvboxCouiStyle : CouiStyle {

    private val base = CouiMaterial3Style()

    @Composable
    override fun themeDefaults(dark: Boolean): CouiThemeDefaults {
        val defaults = base.themeDefaults(dark)
        val config = LocalThemeConfig.current
        if (!config.monet && config.source != ThemeSource.CUSTOM) {
            return CouiThemeDefaults(
                colorScheme = if (dark) CouiPresets.Dark else CouiPresets.Light,
                typography = defaults.typography,
                materialTint = Color.Transparent,
            )
        }
        val surface = MaterialTheme.colorScheme.surfaceContainer
        return defaults.copy(
            colorScheme = defaults.colorScheme.copy(
                surface = surface,
                background = surface,
                menuSurface = surface,
            ),
            materialTint = surface,
        )
    }

    @Composable
    override fun ProvideContent(
        color: Color,
        textStyle: TextStyle?,
        mergeTextStyle: Boolean,
        content: @Composable () -> Unit,
    ) {
        base.ProvideContent(color, textStyle, mergeTextStyle, content)
    }

    @Composable
    override fun minimumInteractiveComponentSize(): Modifier = base.minimumInteractiveComponentSize()
}