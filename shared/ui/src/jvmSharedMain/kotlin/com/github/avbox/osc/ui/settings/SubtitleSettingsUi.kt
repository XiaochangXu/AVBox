package com.github.avbox.osc.ui.settings

data class SubtitleSettingsUi(
    val textStyle: Int = 0,
    val textSize: Int? = null,
    val timeDelay: Int = 0,
    val exoScale: Int = 100,
    val exoPosition: Float = 0f,
) {

    fun textSizeOr(autoSize: Int): Int = textSize ?: autoSize
}

data class SubtitleSettingsActions(
    val setTextStyle: (Int) -> Unit = {},
    val setTextSize: (Int) -> Unit = {},
    val setTimeDelay: (Int) -> Unit = {},
    val setExoScale: (Int) -> Unit = {},
    val setExoPosition: (Float) -> Unit = {},
)
