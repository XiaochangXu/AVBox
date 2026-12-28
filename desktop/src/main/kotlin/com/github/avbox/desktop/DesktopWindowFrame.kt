package com.github.avbox.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import com.github.avbox.osc.ui.components.SheetHost
import com.github.avbox.osc.ui.components.SheetHostState
import com.github.avbox.osc.ui.theme.continuousRoundedRectangle
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.window_close
import com.github.avbox.shared.ui.resources.window_maximize
import com.github.avbox.shared.ui.resources.window_minimize
import com.github.avbox.shared.ui.resources.window_restore
import org.jetbrains.compose.resources.stringResource
import java.awt.Frame
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent

internal val TitleBarHeight = 36.dp

private val TitleBarButtonWidth = 46.dp

private val WindowCornerRadius = 16.dp

private val CloseHoverColor = Color(0xFFC42B1C)

private const val DOUBLE_CLICK_WINDOW_MS = 350L

private const val OverlayHoverAlpha = 0.16f

private const val TitleBarTintAnimationMs = 220

private val TitleBarDarkIcon = Color(0xFF1A1A1A)

private val TitleBarDarkHover = Color.Black.copy(alpha = 0.10f)

@Composable
fun FrameWindowScope.DesktopWindowFrame(
    sheetHost: SheetHostState,
    onMaximizedChange: (Boolean) -> Unit,
    onClose: () -> Unit,
    immersiveTitleBar: Boolean = false,
    titleBarLightContent: Boolean? = null,
    content: @Composable () -> Unit,
) {
    var maximized by remember { mutableStateOf(window.extendedState and Frame.MAXIMIZED_BOTH != 0) }
    DisposableEffect(window) {
        applyMaximizedBounds(window)
        val listener = object : ComponentAdapter() {
            override fun componentResized(event: ComponentEvent) {
                val next = window.extendedState and Frame.MAXIMIZED_BOTH != 0
                if (maximized != next) {
                    maximized = next
                    onMaximizedChange(next)
                }
            }
        }
        window.addComponentListener(listener)
        onDispose { window.removeComponentListener(listener) }
    }
    val sheetOpen = sheetHost.request != null
    LaunchedEffect(sheetOpen) {
        DesktopPlayer.setPipOverlaySuspended(sheetOpen)
    }
    val toggleMaximize = {
        val next = window.extendedState and Frame.MAXIMIZED_BOTH == 0
        window.extendedState = if (next) Frame.MAXIMIZED_BOTH else Frame.NORMAL
    }
    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = continuousRoundedRectangle(CornerSize(if (maximized) 0.dp else WindowCornerRadius)),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Box(Modifier.fillMaxSize()) {
            content()
            Box(Modifier.fillMaxWidth().height(TitleBarHeight)) {
                DesktopTitleBar(
                    maximized = maximized,
                    onToggleMaximize = toggleMaximize,
                    onClose = onClose,
                    overlay = immersiveTitleBar,
                    lightContent = titleBarLightContent,
                )
            }
            SheetHost(sheetHost)
        }
    }
}

private fun applyMaximizedBounds(window: Frame) {
    val configuration = window.graphicsConfiguration ?: return
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(configuration)
    val bounds = configuration.bounds
    window.maximizedBounds = Rectangle(
        bounds.x + insets.left,
        bounds.y + insets.top,
        bounds.width - insets.left - insets.right,
        bounds.height - insets.top - insets.bottom,
    )
}

@Composable
private fun FrameWindowScope.DesktopTitleBar(
    maximized: Boolean,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    overlay: Boolean = false,
    lightContent: Boolean? = null,
) {
    WindowDraggableArea {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TitleBarHeight)
                .doubleClick(onToggleMaximize),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!overlay) {
                Text(
                    text = "AVBox-Desktop",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 14.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            TitleBarButton(
                icon = Icons.Filled.Remove,
                description = stringResource(Res.string.window_minimize),
                onClick = { window.extendedState = window.extendedState or Frame.ICONIFIED },
                overlay = overlay,
                lightContent = lightContent,
            )
            TitleBarButton(
                icon = if (maximized) Icons.Filled.FilterNone else Icons.Filled.CropSquare,
                description = stringResource(
                    if (maximized) Res.string.window_restore else Res.string.window_maximize,
                ),
                onClick = onToggleMaximize,
                overlay = overlay,
                lightContent = lightContent,
            )
            TitleBarButton(
                icon = Icons.Filled.Close,
                description = stringResource(Res.string.window_close),
                danger = true,
                onClick = onClose,
                overlay = overlay,
                lightContent = lightContent,
            )
        }
    }
}

private fun Modifier.doubleClick(onDoubleClick: () -> Unit): Modifier = pointerInput(onDoubleClick) {
    var lastDownAt = 0L
    var lastDownAtPosition = Offset.Zero
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Press) continue
            val change = event.changes.firstOrNull() ?: continue
            val now = System.currentTimeMillis()
            val sameSpot = (change.position - lastDownAtPosition).getDistance() < 8f
            if (sameSpot && now - lastDownAt in 1..DOUBLE_CLICK_WINDOW_MS) {
                onDoubleClick()
                lastDownAt = 0L
            } else {
                lastDownAt = now
                lastDownAtPosition = change.position
            }
        }
    }
}

@Composable
private fun TitleBarButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    overlay: Boolean = false,
    lightContent: Boolean? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val tint by animateColorAsState(
        targetValue = when {
            hovered && danger -> Color.White
            !overlay -> MaterialTheme.colorScheme.onSurfaceVariant
            lightContent == false -> Color.White
            lightContent == true -> TitleBarDarkIcon
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(TitleBarTintAnimationMs),
        label = "titleBarButtonTint",
    )
    val background by animateColorAsState(
        targetValue = when {
            !hovered -> Color.Transparent
            danger -> CloseHoverColor
            !overlay -> MaterialTheme.colorScheme.surfaceVariant
            lightContent == false -> Color.White.copy(alpha = OverlayHoverAlpha)
            lightContent == true -> TitleBarDarkHover
            else -> Color.Black.copy(alpha = 0.08f)
        },
        animationSpec = tween(TitleBarTintAnimationMs),
        label = "titleBarButtonBackground",
    )
    Box(
        modifier = Modifier
            .size(width = TitleBarButtonWidth, height = TitleBarHeight)
            .background(background)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
    }
}
