package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionMenuRow
import com.github.avbox.osc.ui.components.CouiSettingsOptionRow
import com.github.avbox.osc.ui.components.CouiSettingsSwitchRow
import com.github.avbox.osc.ui.components.PhoneMockupPreview
import com.github.avbox.osc.ui.settings.ThemeSettingsActions
import com.github.avbox.osc.ui.theme.ColorSpecs
import com.github.avbox.osc.ui.theme.DefaultPaletteStyle
import com.github.avbox.osc.ui.theme.DefaultThemeSpecVersion
import com.github.avbox.osc.ui.theme.PaletteStyles
import com.github.avbox.osc.ui.theme.PresetSeeds
import com.github.avbox.osc.ui.theme.ThemeConfig
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.effect.couiButtonFeedback
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.theme.CouiTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val SwatchCellSize = 48.dp

/** 圆盘相对外框的每边留白，用于让选中描边不压住色块。 */
private val SwatchDotInset = 5.dp

private val SwatchRingWidth = 2.5.dp

private val SwatchMinGap = 12.dp

/** gap 上限：宽屏下不让剩余宽度摊满整张卡片，超出部分靠居中吸收。 */
private val SwatchMaxGap = 16.dp

/** 固定列数：10 个与 11 个色块都占两行，切换动态/自定义取色时卡片高度不变。 */
private const val SwatchColumns = 6

/** 两个图标同源 Material Symbols，但墨迹占比不同：add 14/24、replay 约 20/24。 */
private const val AddGlyphInkRatio = 14f / 24f

private const val ReplayGlyphInkRatio = 20f / 24f

/** 图标可见墨迹相对圆盘直径的目标占比，用来把两个图标的光学大小拉齐。 */
private const val SwatchGlyphInk = 0.40f

private val DynamicSeedBrush = Brush.sweepGradient(
    listOf(
        Color(0xFFE5484D),
        Color(0xFFF76B15),
        Color(0xFFF5D90A),
        Color(0xFF30A46C),
        Color(0xFF0091FF),
        Color(0xFF8E4EC6),
        Color(0xFFE5484D),
    ),
)

private data class SeedSwatchItem(val argb: Int, val labelRes: StringResource)

@Composable
fun CouiThemeSettingsScreen(
    theme: ThemeConfig,
    themeActions: ThemeSettingsActions,
    onNavigateBack: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val isCustom = theme.source == ThemeSource.CUSTOM
    val seedPickerVisible = rememberSaveable { mutableStateOf(false) }
    val modeLabels = listOf(
        stringResource(Res.string.theme_mode_auto),
        stringResource(Res.string.theme_mode_light),
        stringResource(Res.string.theme_mode_dark),
    )
    val styleLabels = PaletteStyles.map { stringResource(it.second) }
    val styleIndex = PaletteStyles.indexOfFirst { it.first == theme.style }.coerceAtLeast(0)
    val specLabels = ColorSpecs.map { stringResource(it.second) }
    val specIndex = ColorSpecs.indexOfFirst { it.first == theme.specVersion }.coerceAtLeast(0)

    CouiSettingsScaffold(
        title = stringResource(Res.string.settings_theme),
        onNavigateBack = onNavigateBack,
    ) {
        CouiSettingsGroup(title = null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                PhoneMockupPreview()
            }
        }

        CouiSettingsGroup(title = stringResource(Res.string.theme_dynamic_color)) {
            CouiSettingsSwitchRow(
                title = stringResource(Res.string.theme_monet),
                checked = theme.monet,
                subtitle = stringResource(Res.string.theme_monet_hint),
                enabled = !isCustom,
                onCheckedChange = themeActions.setMonet,
            )
        }

        CouiSettingsGroup(title = stringResource(Res.string.theme_mode)) {
            CouiThemeModeRow(
                labels = modeLabels,
                currentMode = theme.mode,
                onModeSelected = themeActions.setMode,
            )
        }

        CouiSettingsGroup(title = stringResource(Res.string.theme_color)) {
            CouiSeedSwatchGrid(
                currentSeed = theme.seedArgb,
                dynamicSelected = !isCustom,
                onDynamicSelected = { themeActions.setSource(ThemeSource.SYSTEM) },
                onSeedSelected = { seedArgb ->
                    themeActions.setSource(ThemeSource.CUSTOM)
                    themeActions.setSeed(seedArgb)
                },
                onCustomSeedClick = { seedPickerVisible.value = true },
                // 重置回彩色圆盘（动态取色）并把配色风格恢复为默认的柔和。
                onResetClick = {
                    themeActions.setSource(ThemeSource.SYSTEM)
                    themeActions.setStyle(DefaultPaletteStyle)
                    themeActions.setSpec(DefaultThemeSpecVersion)
                },
            )
        }

        CouiSettingsGroup(title = null) {
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.theme_palette_style),
                options = styleLabels,
                selectedIndex = styleIndex,
                onSelect = { index -> themeActions.setStyle(PaletteStyles[index].first) },
                valueText = styleLabels[styleIndex],
                subtitle = stringResource(Res.string.theme_palette_style_hint),
            )
        }

        CouiSettingsGroup(title = null) {
            CouiSettingsOptionMenuRow(
                title = stringResource(Res.string.theme_color_spec),
                options = specLabels,
                selectedIndex = specIndex,
                onSelect = { index -> themeActions.setSpec(ColorSpecs[index].first) },
                valueText = specLabels[specIndex],
                subtitle = stringResource(Res.string.theme_color_spec_hint),
            )
        }
    }

    CouiThemeColorPickerDialog(
        visible = seedPickerVisible,
        title = stringResource(Res.string.theme_custom_color),
        initialColor = theme.seedArgb,
        dark = dark,
        onConfirm = { seedArgb ->
            themeActions.setSource(ThemeSource.CUSTOM)
            themeActions.setSeed(seedArgb)
        },
        onDismiss = { seedPickerVisible.value = false },
    )
}

@Composable
private fun CouiThemeModeRow(
    labels: List<String>,
    currentMode: Int,
    onModeSelected: (Int) -> Unit,
) {
    val selectedIndex = currentMode.coerceIn(ThemeMode.FOLLOW_SYSTEM, ThemeMode.DARK)
    Column(modifier = Modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            if (index > 0) CouiSettingsDivider(startIndent = CouiPageDefaults.rowPadding)
            CouiSettingsOptionRow(
                title = label,
                selected = index == selectedIndex,
                onClick = { onModeSelected(index) },
            )
        }
    }
}

@Composable
private fun CouiSeedSwatchGrid(
    currentSeed: Int,
    dynamicSelected: Boolean,
    onDynamicSelected: () -> Unit,
    onSeedSelected: (Int) -> Unit,
    onCustomSeedClick: () -> Unit,
    onResetClick: () -> Unit,
) {
    val dark = CouiTheme.isDark
    val swatches = remember(currentSeed, dynamicSelected) {
        val presets = PresetSeeds.map { SeedSwatchItem(it.second, it.first) }
        // 动态取色生效时不展示自定义色块；seed 仍保留，切回自定义色时会重新出现。
        if (dynamicSelected || presets.any { it.argb == currentSeed }) presets
        else presets + SeedSwatchItem(currentSeed, Res.string.theme_custom_color)
    }
    val cellCount = swatches.size + 3
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.rowPadding, vertical = 16.dp),
    ) {
        // 固定 6 列，圆盘按可用宽度收缩到能放下 6 个：10 个与 11 个色块都占两行，切换时不重排。
        val cell = ((maxWidth - SwatchMinGap * (SwatchColumns - 1)) / SwatchColumns)
            .coerceAtMost(SwatchCellSize)
        val dot = cell - SwatchDotInset * 2
        val gap = ((maxWidth - cell * SwatchColumns) / (SwatchColumns - 1))
            .coerceIn(SwatchMinGap, SwatchMaxGap)
        val gridWidth = cell * SwatchColumns + gap * (SwatchColumns - 1)
        // 固定宽度避免宽屏把 gap 撑开；与卡片内其他内容一样左对齐。
        Column(
            modifier = Modifier.width(gridWidth),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            (0 until cellCount).chunked(SwatchColumns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { index ->
                        when {
                            index == 0 -> CouiDynamicSeedSwatch(
                                cell = cell,
                                dot = dot,
                                label = stringResource(Res.string.theme_dynamic_color),
                                selected = dynamicSelected,
                                dark = dark,
                                onClick = onDynamicSelected,
                            )
                            index <= swatches.size -> {
                                val item = swatches[index - 1]
                                CouiSeedSwatch(
                                    cell = cell,
                                    dot = dot,
                                    argb = item.argb,
                                    label = stringResource(item.labelRes),
                                    selected = !dynamicSelected && item.argb == currentSeed,
                                    dark = dark,
                                    onClick = { onSeedSelected(item.argb) },
                                )
                            }
                            index == swatches.size + 1 -> CouiCustomSeedSwatch(
                                cell = cell,
                                dot = dot,
                                label = stringResource(Res.string.theme_custom_color),
                                dark = dark,
                                onClick = onCustomSeedClick,
                            )
                            else -> CouiResetSeedSwatch(
                                cell = cell,
                                dot = dot,
                                label = stringResource(Res.string.theme_reset),
                                dark = dark,
                                onClick = onResetClick,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CouiDynamicSeedSwatch(
    cell: Dp,
    dot: Dp,
    label: String,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(cell)
            .clip(CircleShape)
            .then(if (selected) Modifier.border(SwatchRingWidth, colors.accent, CircleShape) else Modifier)
            .couiButtonFeedback(dark, source, true)
            .clickable(source, null, true, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dot)
                .clip(CircleShape)
                .background(DynamicSeedBrush),
        )
    }
}

@Composable
private fun CouiSeedSwatch(
    cell: Dp,
    dot: Dp,
    argb: Int,
    label: String,
    selected: Boolean,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(cell)
            .clip(CircleShape)
            .then(if (selected) Modifier.border(SwatchRingWidth, colors.accent, CircleShape) else Modifier)
            .couiButtonFeedback(dark, source, true)
            .clickable(source, null, true, role = Role.RadioButton, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dot)
                .clip(CircleShape)
                .background(Color(argb)),
        )
    }
}

@Composable
private fun CouiCustomSeedSwatch(
    cell: Dp,
    dot: Dp,
    label: String,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(cell)
            .clip(CircleShape)
            .clickable(source, null, true, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dot)
                .clip(CircleShape)
                .background(colors.background)
                // 蒙层用 drawBehind 绘制，必须排在底色之后、图标之前，否则会被不透明底色盖住。
                // list = true 走最短按压进度，快速点按也能看到蒙层闪一下。
                .couiButtonFeedback(dark, source, true, list = true),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_theme_add),
                contentDescription = null,
                tint = colors.title,
                modifier = Modifier.size(dot * SwatchGlyphInk / AddGlyphInkRatio),
            )
        }
    }
}
@Composable
private fun CouiResetSeedSwatch(
    cell: Dp,
    dot: Dp,
    label: String,
    dark: Boolean,
    onClick: () -> Unit,
) {
    val colors = CouiPageDefaults.themeColors(dark)
    val source = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(cell)
            .clip(CircleShape)
            .clickable(source, null, true, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(dot)
                .clip(CircleShape)
                .background(colors.background)
                .couiButtonFeedback(dark, source, true, list = true),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_theme_reset),
                contentDescription = null,
                tint = colors.title,
                modifier = Modifier.size(dot * SwatchGlyphInk / ReplayGlyphInkRatio),
            )
        }
    }
}
