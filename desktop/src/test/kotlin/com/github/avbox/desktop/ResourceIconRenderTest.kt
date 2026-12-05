package com.github.avbox.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.ic_check
import com.github.avbox.shared.ui.resources.ic_detail_actors
import com.github.avbox.shared.ui.resources.ic_tab_home
import com.github.avbox.shared.ui.resources.ic_tab_log
import com.github.avbox.shared.ui.resources.ic_theme_liquid_glass
import com.github.avbox.shared.ui.resources.player_ic_params_compare
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ResourceIconRenderTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun paintsSinglePathIcon() = assertPainted("single", Res.drawable.ic_check)

    @Test
    fun paintsIconWithAndroidColorLiteral() = assertPainted("tab", Res.drawable.ic_tab_home)

    @Test
    fun paintsLogTabIcon() = assertPainted("log", Res.drawable.ic_tab_log)

    @Test
    fun paintsMultiPathIcon() = assertPainted("glass", Res.drawable.ic_theme_liquid_glass)

    @Test
    fun paintsDetailIcon() = assertPainted("actors", Res.drawable.ic_detail_actors)

    @Test
    fun paintsPlayerIcon() = assertPainted("params", Res.drawable.player_ic_params_compare)

    private fun assertPainted(tag: String, icon: DrawableResource) {
        rule.setContent {
            Image(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(48.dp).testTag(tag),
            )
        }
        rule.waitForIdle()
        val pixels = rule.onNodeWithTag(tag).captureToImage().toPixelMap()
        var painted = 0
        for (y in 0 until pixels.height) {
            for (x in 0 until pixels.width) {
                if (pixels[x, y].alpha > 0f) painted++
            }
        }
        assertTrue("$tag painted=$painted", painted > 0)
    }
}
