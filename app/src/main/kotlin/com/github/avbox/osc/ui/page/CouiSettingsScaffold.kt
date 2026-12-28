package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.platform.navigationBarInsetsIgnoringVisibility
import com.github.avbox.osc.ui.platform.statusBarInsetsIgnoringVisibility
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.ic_arrow_left
import com.itos.coui.backdrop.CouiBackdrop
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogMaterial
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Scaffold
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.scroll.couiVerticalScroll
import com.itos.coui.theme.CouiTheme
import com.itos.coui.theme.LocalCouiTextStyle
import com.itos.coui.topappbar.CouiTopAppBarDefaults
import com.itos.coui.topappbar.LargeTopAppBar
import com.itos.coui.topappbar.TopAppBarButton
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

class CouiDialogPresentation(
    val backdrop: CouiBackdrop?,
    val material: CouiDialogMaterial?,
)

@Composable
internal fun CouiSettingsScaffold(
    title: String,
    onNavigateBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = couiSettingsPageColors()
    val scrollState = rememberScrollState()
    val scrollBehavior = CouiTopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        canScroll = { scrollState.maxValue > 0 },
    )
    val density = LocalDensity.current
    val contentInsets = statusBarInsetsIgnoringVisibility()
        .union(navigationBarInsetsIgnoringVisibility())
        .union(WindowInsets.displayCutout)
    Scaffold(
        modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colors.background,
        windowInsets = contentInsets,
        topBar = {
            LargeTopAppBar(
                title = {
                    BasicText(
                        text = title,
                        style = LocalCouiTextStyle.current,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TopAppBarButton(onClick = onNavigateBack) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_left),
                            contentDescription = stringResource(Res.string.common_back),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
                windowInsets = contentInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
        },
    ) { padding ->
        val contentPadding = remember(scrollBehavior, padding, density) {
            scrollBehavior.state.contentPadding(padding, density)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .couiVerticalScroll(scrollState)
                .padding(contentPadding)
                .consumeWindowInsets(padding)
                .padding(bottom = CouiPageDefaults.groupSpacing),
            content = content,
        )
    }
}

@Composable
fun rememberCouiDialogPresentation(dark: Boolean = CouiTheme.isDark): CouiDialogPresentation {
    val backdrop = rememberCouiWindowBackdrop()
    val material = if (CouiDialogDefaults.isMaterialSupported() && backdrop != null) {
        CouiDialogDefaults.material(dark)
    } else {
        null
    }
    return CouiDialogPresentation(backdrop = backdrop, material = material)
}

fun couiPrimaryDialogAction(
    text: String,
    accent: Color,
    onClick: () -> Unit,
): CouiDialogAction = CouiDialogAction(
    text = text,
    onClick = onClick,
    style = CouiDialogActionStyle.Primary,
    colors = CouiDialogDefaults.primaryActionColors(accent),
)

@Composable
fun CouiConfirmDialog(
    visible: Boolean,
    title: String?,
    message: String?,
    confirmText: String,
    dismissText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dark: Boolean = CouiTheme.isDark,
    onDismissRequest: () -> Unit = onDismiss,
) {
    val colors = couiSettingsPageColors(dark)
    val presentation = rememberCouiDialogPresentation(dark)
    Dialog(
        visible = visible,
        onDismissRequest = onDismissRequest,
        dark = dark,
        title = title,
        message = message,
        confirmAction = couiPrimaryDialogAction(
            text = confirmText,
            accent = colors.accent,
            onClick = onConfirm,
        ),
        dismissAction = CouiDialogAction(
            text = dismissText,
            onClick = onDismiss,
        ),
        material = presentation.material,
        backdrop = presentation.backdrop,
    )
}
