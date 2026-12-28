package com.itos.coui.overlay

import androidx.compose.runtime.Immutable

/** 覆盖层的通用属性。窗口级标志（安全策略、窗口类型、窗口 token、平台默认宽度）不在其中。 */
@Immutable
class CouiOverlayProperties(
    val dismissOnBackPress: Boolean = true,
    val dismissOnClickOutside: Boolean = true,
)

/** 覆盖层层级。同一层内后登记者在上, 跨层顺序固定。 */
object CouiOverlayZ {
    const val Menu = 100f
    const val Sheet = 200f
    const val Dialog = 300f
}
