package com.github.avbox.osc.ui.page

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_cancel
import com.github.avbox.shared.ui.resources.common_confirm
import com.github.avbox.shared.ui.resources.common_save
import com.github.avbox.shared.ui.resources.theme_current_color
import com.github.avbox.shared.ui.resources.theme_palette
import com.github.avbox.shared.ui.resources.theme_palette_next
import com.github.avbox.shared.ui.resources.theme_palette_previous
import com.github.avbox.shared.ui.resources.theme_reset
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogActionStyle
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.CouiDialogPlacement
import com.itos.coui.dialog.Dialog
import com.itos.coui.shape.CouiShape
import com.itos.coui.sheet.CouiSheetButton
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

private const val HueColumns = 12
private const val PaletteColumns = HueColumns + 1
private const val PaletteRows = 7

private val SwatchShape = CouiShape(6.dp)
private val PaletteShape = CouiShape(16.dp)

/** 色相按列铺开，末列为无彩色；饱和度与明度按行递减，与原厂调色盘一致。 */
private val Palette = run {
    val saturation = floatArrayOf(.10f, .35f, .70f, 1f, 1f, 1f, 1f)
    val value = floatArrayOf(1f, 1f, 1f, .85f, .65f, .45f, .20f)
    List(PaletteRows * PaletteColumns) { index ->
        val row = index / PaletteColumns
        val column = index % PaletteColumns
        if (column == HueColumns) Color.hsv(0f, 0f, 1f - row / (PaletteRows - 1f))
        else Color.hsv(360f * column / HueColumns, saturation[row], value[row])
    }
}

/**
 * 自定义颜色弹窗。标题行左侧取消、右侧确定，两者只关闭弹窗；底部左侧重置回初始色，右侧保存。
 */
@Composable
fun CouiThemeColorPickerDialog(
    visible: MutableState<Boolean>,
    title: String,
    initialColor: Int,
    dark: Boolean,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var currentColor by remember { mutableStateOf(initialColor) }
    LaunchedEffect(visible.value) {
        if (visible.value) currentColor = initialColor
    }
    val accent = couiSettingsPageColors(dark).accent
    val dialogPresentation = rememberCouiDialogPresentation(dark)
    Dialog(
        visible = visible.value,
        onDismissRequest = onDismiss,
        dark = dark,
        title = title,
        titleLeading = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_cancel),
            enabled = visible.value,
        ),
        titleTrailing = CouiSheetButton(
            onClick = onDismiss,
            label = stringResource(Res.string.common_confirm),
            enabled = visible.value,
        ),
        placement = CouiDialogPlacement.Bottom,
        material = dialogPresentation.material,
        backdrop = dialogPresentation.backdrop,
        themeTint = Color.Transparent,
        actionRows = listOf(
            listOf(
                CouiDialogAction(
                    text = stringResource(Res.string.theme_reset),
                    onClick = { currentColor = initialColor },
                ),
                CouiDialogAction(
                    text = stringResource(Res.string.common_save),
                    onClick = {
                        onConfirm(currentColor)
                        onDismiss()
                    },
                    style = CouiDialogActionStyle.Primary,
                    colors = CouiDialogDefaults.primaryActionColors(accent),
                ),
            ),
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CouiDialogDefaults.contentPadding)
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            CouiColorPaletteGrid(
                color = Color(currentColor),
                dark = dark,
                onColorChanged = { currentColor = it.toArgb() },
            )
        }
    }
}

@Composable
private fun CouiColorPaletteGrid(
    color: Color,
    dark: Boolean,
    onColorChanged: (Color) -> Unit,
) {
    val change = rememberUpdatedState(onColorChanged)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = couiSettingsPageColors(dark)
    val paletteDescription = stringResource(Res.string.theme_palette)
    val previousLabel = stringResource(Res.string.theme_palette_previous)
    val nextLabel = stringResource(Res.string.theme_palette_next)
    val selected = remember(color) {
        val rgb = color.copy(alpha = 1f)
        Palette.indices.minBy { index ->
            val cell = Palette[index]
            val dr = rgb.red - cell.red
            val dg = rgb.green - cell.green
            val db = rgb.blue - cell.blue
            dr * dr + dg * dg + db * db
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CouiText(
                text = stringResource(Res.string.theme_current_color),
                kind = CouiTextKind.ItemSummary,
                color = colors.summary,
            )
            Box(Modifier.size(32.dp, 20.dp).background(color, SwatchShape))
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(PaletteColumns.toFloat() / PaletteRows)
                .clip(PaletteShape)
                .semantics {
                    contentDescription = paletteDescription
                    stateDescription = "#" + (color.toArgb() and 0xFFFFFF).toString(16).padStart(6, '0').uppercase()
                    customActions = listOf(
                        CustomAccessibilityAction(previousLabel) {
                            change.value(Palette[(selected + Palette.lastIndex) % Palette.size]); true
                        },
                        CustomAccessibilityAction(nextLabel) {
                            change.value(Palette[(selected + 1) % Palette.size]); true
                        },
                    )
                }
                .pointerInput(rtl) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun cell(point: Offset): Int {
                            val x = (point.x * PaletteColumns / size.width).toInt().coerceIn(0, PaletteColumns - 1)
                            val y = (point.y * PaletteRows / size.height).toInt().coerceIn(0, PaletteRows - 1)
                            return y * PaletteColumns + if (rtl) PaletteColumns - 1 - x else x
                        }
                        var last = cell(down.position)
                        change.value(Palette[last])
                        down.consume()
                        while (true) {
                            val move = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!move.pressed || move.isConsumed) break
                            val next = cell(move.position)
                            if (next != last) {
                                last = next
                                change.value(Palette[next])
                            }
                            move.consume()
                        }
                    }
                },
        ) {
            val w = size.width / PaletteColumns
            val h = size.height / PaletteRows
            fun visualColumn(index: Int) = if (rtl) PaletteColumns - 1 - index % PaletteColumns else index % PaletteColumns
            Palette.forEachIndexed { i, cell ->
                val column = visualColumn(i)
                val row = i / PaletteColumns
                val left = (w * column).roundToInt().toFloat()
                val top = (h * row).roundToInt().toFloat()
                drawRect(
                    color = cell,
                    topLeft = Offset(left, top),
                    size = Size((w * (column + 1)).roundToInt() - left, (h * (row + 1)).roundToInt() - top),
                )
            }
            val center = Offset(w * (visualColumn(selected) + .5f), h * (selected / PaletteColumns + .5f))
            val radius = minOf(w, h) * .34f
            drawCircle(Color.Black.copy(alpha = .35f), radius + 1.dp.toPx(), center, style = Stroke(2.dp.toPx()))
            drawCircle(Color.White, radius, center, style = Stroke(2.dp.toPx()))
        }
    }
}
