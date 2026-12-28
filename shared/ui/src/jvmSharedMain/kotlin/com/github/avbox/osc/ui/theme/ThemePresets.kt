package com.github.avbox.osc.ui.theme

import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.theme_seed_blue
import com.github.avbox.shared.ui.resources.theme_spec_2021
import com.github.avbox.shared.ui.resources.theme_spec_2026
import com.github.avbox.shared.ui.resources.theme_seed_cyan
import com.github.avbox.shared.ui.resources.theme_seed_green
import com.github.avbox.shared.ui.resources.theme_seed_orange
import com.github.avbox.shared.ui.resources.theme_seed_pink
import com.github.avbox.shared.ui.resources.theme_seed_purple
import com.github.avbox.shared.ui.resources.theme_seed_red
import com.github.avbox.shared.ui.resources.theme_seed_yellow
import com.github.avbox.shared.ui.resources.theme_style_cmf
import com.github.avbox.shared.ui.resources.theme_style_content
import com.github.avbox.shared.ui.resources.theme_style_expressive
import com.github.avbox.shared.ui.resources.theme_style_fidelity
import com.github.avbox.shared.ui.resources.theme_style_fruit_salad
import com.github.avbox.shared.ui.resources.theme_style_monochrome
import com.github.avbox.shared.ui.resources.theme_style_neutral
import com.github.avbox.shared.ui.resources.theme_style_rainbow
import com.github.avbox.shared.ui.resources.theme_style_tonal_spot
import com.github.avbox.shared.ui.resources.theme_style_vibrant
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import org.jetbrains.compose.resources.StringResource

val BlueSeedArgb: Int = 0xFF1B6EF3.toInt()

val PresetSeeds: List<Pair<StringResource, Int>> = listOf(
    Res.string.theme_seed_red to 0xFFD02020.toInt(),
    Res.string.theme_seed_orange to 0xFFE07A00.toInt(),
    Res.string.theme_seed_yellow to 0xFFB08000.toInt(),
    Res.string.theme_seed_green to 0xFF208040.toInt(),
    Res.string.theme_seed_cyan to 0xFF008080.toInt(),
    Res.string.theme_seed_blue to BlueSeedArgb,
    Res.string.theme_seed_purple to 0xFF6750A4.toInt(),
    Res.string.theme_seed_pink to 0xFFB04080.toInt(),
)

val PaletteStyles: List<Pair<PaletteStyle, StringResource>> = listOf(
    PaletteStyle.TonalSpot to Res.string.theme_style_tonal_spot,
    PaletteStyle.Vibrant to Res.string.theme_style_vibrant,
    PaletteStyle.Expressive to Res.string.theme_style_expressive,
    PaletteStyle.Neutral to Res.string.theme_style_neutral,
    PaletteStyle.Monochrome to Res.string.theme_style_monochrome,
    PaletteStyle.Fidelity to Res.string.theme_style_fidelity,
    PaletteStyle.Content to Res.string.theme_style_content,
    PaletteStyle.Rainbow to Res.string.theme_style_rainbow,
    PaletteStyle.FruitSalad to Res.string.theme_style_fruit_salad,
    PaletteStyle.Cmf() to Res.string.theme_style_cmf,
)

val ColorSpecs: List<Pair<ColorSpec.SpecVersion, StringResource>> = listOf(
    ColorSpec.SpecVersion.SPEC_2026 to Res.string.theme_spec_2026,
    ColorSpec.SpecVersion.SPEC_2021 to Res.string.theme_spec_2021,
)
