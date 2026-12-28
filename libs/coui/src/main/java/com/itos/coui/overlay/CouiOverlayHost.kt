package com.itos.coui.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.itos.coui.menu.ProvideCouiMenuBackdrop

/** 当前窗口的浮层宿主；未挂宿主时为 null。同一窗口内可能存在条件挂载的宿主（播放器全屏态），故用动态局部而非静态。 */
val LocalCouiOverlayHost = compositionLocalOf<CouiOverlayController?> { null }

/**
 * 窗口根浮层宿主。
 *
 * isolateSampling 为 true/false 时由宿主建立采样源: 页面内容进入采样, 浮层栈其兄弟节点不进入。
 * 为 null 时宿主不建立采样源, 由调用方自行提供（采样修饰符需要与页面自身的绘制修饰符同节点时使用）。
 */
@Composable
fun CouiOverlayHost(
    modifier: Modifier = Modifier,
    isolateSampling: Boolean? = true,
    content: @Composable () -> Unit,
) {
    val controller = remember { CouiOverlayController() }
    val body: @Composable (Modifier) -> Unit = { windowModifier ->
        CompositionLocalProvider(LocalCouiOverlayHost provides controller) {
            Box(modifier.fillMaxSize()) {
                Box(Modifier.fillMaxSize().then(windowModifier)) { content() }
                controller.Render()
            }
        }
    }
    if (isolateSampling == null) {
        body(Modifier)
    } else {
        ProvideCouiMenuBackdrop(isolateContent = isolateSampling) { windowModifier ->
            body(windowModifier)
        }
    }
    BackHandler(enabled = controller.hasEntries) { controller.dismissTop() }
}
