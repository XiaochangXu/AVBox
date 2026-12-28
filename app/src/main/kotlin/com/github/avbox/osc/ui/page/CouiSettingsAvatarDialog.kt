package com.github.avbox.osc.ui.page

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiCardShape
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.layout.CouiPageColors
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import com.itos.coui.theme.LocalCouiContentColor
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val AvatarMaxZoom = 4f

private val AvatarViewportShape = CouiCardShape

private class AvatarCropState {
    var viewport by mutableStateOf(IntSize.Zero)
    var scale by mutableFloatStateOf(1f)
    var minScale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)

    fun updateViewport(size: IntSize, image: ImageBitmap) {
        if (size == viewport || size.width <= 0 || size.height <= 0) return
        viewport = size
        minScale = maxOf(size.width / image.width.toFloat(), size.height / image.height.toFloat())
        scale = minScale
        offset = centered(image)
    }

    fun gesture(centroid: Offset, pan: Offset, zoom: Float, image: ImageBitmap) {
        if (viewport == IntSize.Zero) return
        val next = (scale * zoom).coerceIn(minScale, minScale * AvatarMaxZoom)
        if (next != scale) {
            offset = centroid - (centroid - offset) * (next / scale)
            scale = next
        }
        offset = clamped(offset + pan, image)
    }

    fun sourceRect(image: ImageBitmap): AvatarCrop {
        val side = (viewport.width / scale).roundToInt().coerceAtLeast(1)
        val left = (-offset.x / scale).roundToInt().coerceIn(0, (image.width - side).coerceAtLeast(0))
        val top = (-offset.y / scale).roundToInt().coerceIn(0, (image.height - side).coerceAtLeast(0))
        return AvatarCrop(left, top, side)
    }

    private fun centered(image: ImageBitmap): Offset = clamped(
        Offset(
            (viewport.width - image.width * scale) / 2f,
            (viewport.height - image.height * scale) / 2f,
        ),
        image,
    )

    private fun clamped(candidate: Offset, image: ImageBitmap): Offset {
        val width = image.width * scale
        val height = image.height * scale
        val x = if (width <= viewport.width) {
            (viewport.width - width) / 2f
        } else {
            candidate.x.coerceIn(viewport.width - width, 0f)
        }
        val y = if (height <= viewport.height) {
            (viewport.height - height) / 2f
        } else {
            candidate.y.coerceIn(viewport.height - height, 0f)
        }
        return Offset(x, y)
    }
}

@Composable
fun CouiBrandAvatarDialog(
    visible: MutableState<Boolean>,
    draft: ImageBitmap?,
    dark: Boolean,
    onPick: () -> Unit,
    onConfirm: (AvatarCrop) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = couiSettingsPageColors(dark)
    val cropState = remember(draft) { if (draft == null) null else AvatarCropState() }
    val enabled = visible.value
    val dialogPresentation = rememberCouiDialogPresentation(dark)
    Dialog(
        visible = enabled,
        onDismissRequest = onDismiss,
        dark = dark,
        title = stringResource(Res.string.settings_avatar_title),
        titleLeading = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
        ),
        titleTrailing = CouiSheetButton(
            onClick = onPick,
            icon = {
                Icon(
                    painter = painterResource(Res.drawable.ic_file_choose),
                    contentDescription = stringResource(Res.string.config_pick_local),
                    modifier = Modifier.size(24.dp),
                    tint = LocalCouiContentColor.current,
                )
            },
        ),
        placement = CouiDialogPlacement.Bottom,
        material = dialogPresentation.material,
        backdrop = dialogPresentation.backdrop,
        // 面板保持原厂固定材质，不参与动态色染色：否则会与莫奈下的页面底色糊成一档灰。
        themeTint = Color.Transparent,
        actionRows = listOf(
            listOf(
                CouiDialogAction(
                    text = stringResource(Res.string.theme_reset),
                    onClick = onReset,
                ),
                CouiDialogAction(
                    text = stringResource(Res.string.common_confirm),
                    onClick = {
                        if (draft != null && cropState != null) {
                            onConfirm(cropState.sourceRect(draft))
                        } else {
                            onDismiss()
                        }
                    },
                    style = CouiDialogActionStyle.Primary,
                    colors = CouiDialogDefaults.primaryActionColors(colors.accent),
                ),
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiDialogDefaults.contentPadding)
                .padding(top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (draft == null || cropState == null) {
                AvatarPlaceholder(colors = colors, onPick = onPick)
            } else {
                AvatarCropViewport(image = draft, state = cropState)
                CouiText(
                    text = stringResource(Res.string.settings_avatar_crop_hint),
                    kind = CouiTextKind.ItemSummary,
                    color = colors.summary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun AvatarPlaceholder(colors: CouiPageColors, onPick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(200.dp)
            .clip(AvatarViewportShape)
            .background(couiNativeControlFill())
            .clickable(onClick = onPick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_file_choose),
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = colors.summary,
        )
        CouiText(
            text = stringResource(Res.string.settings_avatar_hint),
            kind = CouiTextKind.ItemSummary,
            color = colors.summary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, start = 24.dp, end = 24.dp),
        )
    }
}

@Composable
private fun AvatarCropViewport(image: ImageBitmap, state: AvatarCropState) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(AvatarViewportShape)
            .onSizeChanged { state.updateViewport(it, image) }
            .pointerInput(image) {
                detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, _ ->
                    state.gesture(centroid, pan, zoom, image)
                }
            },
    ) {
        withTransform({
            translate(state.offset.x, state.offset.y)
            scale(state.scale, state.scale, pivot = Offset.Zero)
        }) {
            drawImage(image)
        }
    }
}
