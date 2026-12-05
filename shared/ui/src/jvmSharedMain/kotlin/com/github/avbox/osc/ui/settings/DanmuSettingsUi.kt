package com.github.avbox.osc.ui.settings

data class DanmuSettingsUi(
    val open: Boolean = true,
    val maxLine: Int = 6,
    val speed: Float = 1.5f,
    val alpha: Float = 1.0f,
    val sizeScale: Float = 0.8f,
    val randomColor: Boolean = false,
    val api: String = "",
)

data class DanmuSettingsActions(
    val setOpen: (Boolean) -> Unit = {},
    val setMaxLine: (Int) -> Unit = {},
    val setSpeed: (Float) -> Unit = {},
    val setAlpha: (Float) -> Unit = {},
    val setSizeScale: (Float) -> Unit = {},
    val setRandomColor: (Boolean) -> Unit = {},
    val setApi: (String) -> Unit = {},
)
