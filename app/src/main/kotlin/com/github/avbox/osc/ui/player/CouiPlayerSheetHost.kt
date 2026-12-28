package com.github.avbox.osc.ui.player

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.settings.AppThemeHost
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_cancel
import com.github.avbox.shared.ui.resources.common_confirm
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.sheet.CouiSheetOrientation
import org.jetbrains.compose.resources.stringResource

@Composable
fun <T : Any> CouiPlayerSheetHost(
    payload: T?,
    onDismiss: () -> Unit,
    resetOnNewPayload: Boolean = true,
    content: @Composable (payload: T, visible: MutableState<Boolean>, dismiss: () -> Unit) -> Unit,
) {
    var retained by remember { mutableStateOf<T?>(null) }
    if (payload != null && payload !== retained) retained = payload
    val current = retained ?: return
    val visible = remember { mutableStateOf(false) }
    LaunchedEffect(payload) {
        visible.value = payload != null
    }
    val dismiss: () -> Unit = {
        visible.value = false
        onDismiss()
    }
    if (resetOnNewPayload) {
        key(current) {
            AppThemeHost(manageStatusBarIcons = false) {
                content(current, visible, dismiss)
            }
        }
    } else {
        AppThemeHost(manageStatusBarIcons = false) {
            content(current, visible, dismiss)
        }
    }
}

@Composable
internal fun playerSheetOrientation(): CouiSheetOrientation =
    if (screenOrientationLandscape()) CouiSheetOrientation.End else CouiSheetOrientation.Bottom

@Composable
internal fun playerSheetHeight(fraction: Float): Dp? =
    if (screenOrientationLandscape()) null else (LocalConfiguration.current.screenHeightDp * fraction).dp

@Composable
internal fun PlayerSheetLoading(modifier: Modifier = Modifier.size(40.dp)) {
    PlatformLoadingIndicator(modifier)
}

@Composable
internal fun playerCancelButton(enabled: Boolean, onDismiss: () -> Unit): CouiSheetButton =
    CouiSheetButton(onClick = onDismiss, label = stringResource(Res.string.common_cancel), enabled = enabled)

@Composable
internal fun playerConfirmButton(enabled: Boolean, onDismiss: () -> Unit): CouiSheetButton =
    CouiSheetButton(onClick = onDismiss, label = stringResource(Res.string.common_confirm), enabled = enabled)