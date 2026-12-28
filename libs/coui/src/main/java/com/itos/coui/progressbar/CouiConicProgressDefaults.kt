package com.itos.coui.progressbar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 流体云锥光进度条的外观与布局预设。 */
object CouiConicProgressDefaults {
    /** 轨道默认最小高度（视觉轨道 4dp，按压增高至 6dp）。 */
    val minHeight: Dp = 24.dp

    /** 轨道默认最小宽度。 */
    val minWidth: Dp = 144.dp

    /** 两侧时间文案与轨道的默认间距。 */
    val labelGap: Dp = 4.dp

    /**
     * 未播放底轨默认色。默认面向流体云深色媒体卡片（`dark = true` 返回半透明白）；
     * 浅色表面可传入 `dark = false` 或当前主题深浅状态。
     */
    fun trackColor(dark: Boolean = true): Color = Color(if (dark) 0x26FFFFFF else 0x1F000000)

    /**
     * 两侧时间文案默认文字色。默认面向流体云深色媒体卡片（`dark = true` 返回半透明白）；
     * 浅色表面可传入 `dark = false`。
     */
    fun textColor(dark: Boolean = true): Color = Color(if (dark) 0x8AFFFFFF else 0x8A000000)

    /** 流体云时间文案参考样式：10dp 固定字号并启用等宽数字（`tnum`），避免数字变化导致轨道宽度抖动。 */
    @Composable
    fun textStyle(color: Color = textColor()): TextStyle {
        val size = with(LocalDensity.current) { 10.dp.toSp() }
        return remember(size, color) {
            TextStyle(color = color, fontSize = size, fontFeatureSettings = "tnum")
        }
    }

    internal val trackHeight = 4.dp
    internal val trackExpansion = 2.dp
    internal const val seekUnits = 1000
    internal const val keyIncrement = .05f
    internal const val playingHighlight = .2f
    internal const val draggingHighlight = .1f
    internal const val lightHeight = 450f
    internal const val lightPadding = 300f
    internal const val spotRadius = 500f
}
