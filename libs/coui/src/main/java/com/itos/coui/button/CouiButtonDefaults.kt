package com.itos.coui.button

import android.graphics.BlendMode
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.itos.coui.effect.CouiFloatingMaterial
import com.itos.coui.effect.resolveCouiThemeTint
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.shape.CouiShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.rememberCouiTextStyle
import com.itos.coui.theme.CouiTheme

/** COUI 胶囊操作按钮的视觉层级，对应原厂 `COUIButton.ButtonType` 的主、次与透明三档。 */
enum class CouiButtonStyle { Secondary, Primary, Transparent }

/**
 * [Button] 的表面与内容配色角色。
 * 省略颜色覆盖时由 [CouiButtonDefaults.primaryColors]、[CouiButtonDefaults.secondaryColors]
 * 或 [CouiButtonDefaults.transparentColors] 按主题解析。
 */
@Immutable
data class CouiButtonColors(
    val surface: Color,
    val content: Color,
    val disabledSurface: Color,
    val disabledContent: Color,
)

/** [Button] 的固定度量、形状、默认排版与主题配色预设。 */
object CouiButtonDefaults {
    /** 单行按钮的默认最小宽高。 */
    val minHeight = 44.dp

    /** 按钮文字两侧的默认水平内边距。 */
    val horizontalPadding = 12.dp

    /** 按钮默认内容内边距（水平 `12.dp`、垂直 `4.dp`）；纯图标正圆按钮可传入 `PaddingValues(0.dp)`。 */
    val contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 4.dp)

    /** 按钮内容槽默认排版，与 [CouiTextKind.Button] 同源并默认居中对齐。 */
    @Composable
    fun textStyle(): TextStyle {
        val base = rememberCouiTextStyle(CouiTextKind.Button)
        return remember(base) { base.copy(textAlign = TextAlign.Center) }
    }

    /** COUIButton 自动圆角：等宽高为圆，其他尺寸采用项目平滑胶囊。 */
    val shape: Shape = object : Shape {
        private val circle = CouiShape(999.dp, 2f)
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
            (if (size.width == size.height) circle else CouiCapsuleShape).createOutline(size, layoutDirection, density)
    }

    /** 用显式强调色生成主操作按钮配色；文字始终使用白色以匹配强调填色。 */
    fun primaryColors(accent: Color): CouiButtonColors = CouiButtonColors(
        surface = accent,
        content = Color.White,
        disabledSurface = accent.copy(alpha = 77f / 255f),
        disabledContent = Color(0x4DFFFFFF),
    )

    /** 读取当前主题的 `controlAccent` 生成主操作按钮配色。 */
    @Composable
    fun primaryColors(dark: Boolean = CouiTheme.isDark): CouiButtonColors =
        primaryColors(CouiTheme.colorSchemeFor(dark).controlAccent)

    /** 读取当前主题生成次操作按钮的普通填色配色。 */
    @Composable
    fun secondaryColors(dark: Boolean = CouiTheme.isDark): CouiButtonColors {
        val content = CouiTheme.colorSchemeFor(dark).onSurface
        val disabledContent = if (dark) Color(0x28FFFFFF) else Color(0x42000000)
        val surface = if (dark) Color(0x1AFFFFFF) else Color(0x14000000)
        return CouiButtonColors(surface, content, surface, disabledContent)
    }

    /** 读取当前主题生成透明按钮配色；无 `backdrop` 时保持透明表面，传入 `backdrop` 时启用原厂玻璃材质。 */
    @Composable
    fun transparentColors(dark: Boolean = CouiTheme.isDark): CouiButtonColors {
        val content = CouiTheme.colorSchemeFor(dark).onSurface
        val disabledContent = if (dark) Color(0x28FFFFFF) else Color(0x42000000)
        return CouiButtonColors(Color.Transparent, content, Color.Transparent, disabledContent)
    }

    /** 弹窗内次按钮（原厂 `mIsDrawMaterialEffect = true`）：未染色模糊弹窗用半透明白底，其余透出弹窗背景。 */
    internal fun dialogSecondaryColors(
        content: Color,
        disabledContent: Color,
        dark: Boolean,
        material: Boolean,
        themeTint: Color,
    ): CouiButtonColors {
        val neutralLayer = if (dark) Color(0x1AFFFFFF) else Color(0x14000000)
        val surface = when {
            !material || resolveCouiThemeTint(themeTint).alpha > 0f -> neutralLayer
            dark -> Color(0x33FFFFFF)
            else -> Color(0xA6FFFFFF)
        }
        return CouiButtonColors(surface, content, neutralLayer, disabledContent)
    }

    /** 弹窗内透明按钮（原厂 `mIsDrawMaterialEffect = true`）：未染色模糊弹窗使用原厂微白层。 */
    internal fun dialogTransparentColors(
        content: Color,
        disabledContent: Color,
        dark: Boolean,
        material: Boolean,
        themeTint: Color,
    ): CouiButtonColors {
        val surface = when {
            !material || resolveCouiThemeTint(themeTint).alpha > 0f -> Color.Transparent
            dark -> Color(0x19FFFFFF)
            else -> Color(0x33FFFFFF)
        }
        return CouiButtonColors(surface, content, Color.Transparent, disabledContent)
    }

    /**
     * 独立按钮自身背景模糊材质（原厂 `COUIButton` `mIsDrawMaterialEffect = false`）。
     * `Primary` 对应 `COUIMaterialThemeBlurEffect` + `TYPE_CONTENT_CAPSULE_1`；
     * `Secondary` / `Transparent` 对应 `COUIMaterialBlurEffect` + `TYPE_CONTENT_CAPSULE_2 / 3`。
     */
    @RequiresApi(34)
    internal fun material(
        style: CouiButtonStyle,
        dark: Boolean,
        enabled: Boolean,
        surfaceColor: Color,
        themeTint: Color,
    ): CouiFloatingMaterial = when (style) {
        CouiButtonStyle.Primary -> {
            // 启用态按原厂 229/255（浅）或 230/255（深）叠加强调色，禁用态直接复用 disabledSurface（默认 77/255）。
            val firstColor = if (enabled) {
                surfaceColor.copy(alpha = surfaceColor.alpha * (if (dark) 230f else 229f) / 255f)
            } else {
                surfaceColor
            }
            val secondColor = if (enabled && !dark) Color(0x00FFFFFF) else Color(0x19FFFFFF)
            CouiFloatingMaterial(
                firstColor = firstColor,
                firstBlendMode = BlendMode.SRC_OVER,
                secondColor = secondColor,
                secondBlendMode = BlendMode.OVERLAY,
                blurRadius = 10f,
                strokeType = 1,
                edgeAlpha = if (dark) (if (enabled) 0.26f else 0.18f) else (if (enabled) 0.3f else 0.12f),
                innerGlowAlpha = if (dark) (if (enabled) 0.08f else 0.024f) else (if (enabled) 0.1f else 0.03f),
                themeTint = Color.Transparent,
                edgeWidthDp = 2.8f,
                innerGlowScale = if (dark) 0.8f else 1f,
            )
        }
        CouiButtonStyle.Secondary -> CouiFloatingMaterial(
            firstColor = Color(if (dark) 0x33FFFFFF else 0xCCFFFFFF),
            firstBlendMode = BlendMode.SRC_OVER,
            secondColor = Color(0x00FFFFFF),
            secondBlendMode = BlendMode.SRC_OVER,
            blurRadius = 25f,
            strokeType = 1,
            edgeAlpha = if (enabled) 0.5f else 0.15f,
            innerGlowAlpha = if (dark) (if (enabled) 0.05f else 0.015f) else (if (enabled) 0.1f else 0.03f),
            themeTint = themeTint,
            edgeWidthDp = 2.8f,
            innerGlowScale = 1f,
        )
        CouiButtonStyle.Transparent -> CouiFloatingMaterial(
            firstColor = Color(0x3F333333),
            firstBlendMode = BlendMode.OVERLAY,
            secondColor = Color(0x3FFFFFFF),
            secondBlendMode = BlendMode.LUMINOSITY,
            blurRadius = 25f,
            strokeType = 1,
            edgeAlpha = if (enabled) 0.5f else 0.15f,
            innerGlowAlpha = if (enabled) 0.05f else 0.015f,
            themeTint = themeTint,
            edgeWidthDp = 2.8f,
            innerGlowScale = 1f,
        )
    }
}
