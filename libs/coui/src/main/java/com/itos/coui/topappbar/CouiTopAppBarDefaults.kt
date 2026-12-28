package com.itos.coui.topappbar

import android.view.WindowInsets.Type
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import com.itos.coui.layout.LocalScaffoldTopBarContainerColor
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiSystemTextStyle
import com.itos.coui.theme.CouiTheme

@Immutable
data class CouiTopAppBarColors(
    val backgroundColor: Color,
    val titleColor: Color,
    val navigationIconColor: Color,
    val actionIconColor: Color,
)

object CouiTopAppBarDefaults {
    val height = 52.dp
    val expandedHeight = CouiCollapsingAppBarDefaults.titleOnlyHeight
    val collapsedHeight = CouiCollapsingAppBarDefaults.collapsedTitleHeight
    internal val titleOnlyCollapsedSize = 24.sp
    internal val expandedTitleStart = CouiCollapsingAppBarDefaults.titleStart
    internal val horizontalPadding = 12.dp
    internal val titleGap = 8.dp
    val windowInsets: WindowInsets
        @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
            .withMultiWindowStatusBar()

    /** 普通顶栏标题样式，跟随系统字体大小和字重补偿。 */
    @Composable
    fun titleTextStyle(): TextStyle =
        rememberCouiSystemTextStyle(CouiTextKind.HomeTitle, size = CouiTextKind.TopBar.size)

    @Composable
    internal fun expandedTitleTextStyle(): TextStyle =
        rememberCouiSystemTextStyle(CouiTextKind.HomeTitle)

    /** 背景色未指定时取 Scaffold 的不透明页面底色，其次取当前主题的页面底色。 */
    @Composable
    fun colors(backgroundColor: Color = Color.Unspecified, titleColor: Color = Color.Unspecified,
        navigationIconColor: Color = Color.Unspecified, actionIconColor: Color = Color.Unspecified,
        dark: Boolean = CouiTheme.isDark): CouiTopAppBarColors {
        val scheme = CouiTheme.colorSchemeFor(dark)
        return CouiTopAppBarColors(backgroundColor.takeOrElse { defaultBackgroundColor(scheme.background) },
            titleColor.takeOrElse { scheme.onSurface }, navigationIconColor.takeOrElse { scheme.onSurface },
            actionIconColor.takeOrElse { scheme.onSurface })
    }

    @Composable
    internal fun defaultBackgroundColor(themeBackground: Color): Color =
        LocalScaffoldTopBarContainerColor.current.takeOrElse { themeBackground }

    /** 记住可恢复的折叠状态；canScroll 读取正文实际滚动范围。 */
    @Composable
    fun exitUntilCollapsedScrollBehavior(canScroll: () -> Boolean = { true }): CouiTopAppBarScrollBehavior {
        val state = rememberCouiCollapsingAppBarState(canScroll)
        return remember(state) { CouiTopAppBarScrollBehavior(state) }
    }

    /** 记住可恢复的折叠状态，并从标准滚动状态同步读取滚动范围与是否已滚离顶部。 */
    @Composable
    fun exitUntilCollapsedScrollBehavior(scrollState: ScrollableState): CouiTopAppBarScrollBehavior {
        val state = rememberCouiCollapsingAppBarState(scrollState)
        return remember(state) { CouiTopAppBarScrollBehavior(state) }
    }

    val fadeHeight = 96.dp
    val referenceBlurRadius = 10.8.dp
    val bottomExtension = 12.dp
    internal const val systemBlurRadiusPx = 30f
    internal const val systemGradientSpeed = 3f
    internal val searchActionGap = 12.dp
    internal val searchActionMinWidth = 40.dp
    internal val searchActionMaxWidth = 152.dp
    internal val searchActionPadding = 16.dp
}

@Composable
internal fun WindowInsets.withMultiWindowStatusBar(): WindowInsets {
    val activity = LocalActivity.current ?: return this
    val view = LocalView.current
    val insets = this
    return remember(insets, activity, view) {
        object : WindowInsets by insets {
            override fun getTop(density: Density): Int {
                val top = insets.getTop(density)
                if (top != 0 || !activity.isInMultiWindowMode) return top
                // ColorOS 小窗的 IME 动画帧会丢失状态栏占位，根窗口仍保留当前可见高度。
                return view.rootWindowInsets?.getInsets(Type.statusBars())?.top ?: 0
            }
        }
    }
}
