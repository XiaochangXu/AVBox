package com.github.avbox.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.common_default
import com.github.avbox.shared.ui.resources.ic_arrow_left
import com.github.avbox.shared.ui.resources.ic_cache_size
import com.github.avbox.shared.ui.resources.ic_play_decode
import com.github.avbox.shared.ui.resources.ic_play_kernel
import com.github.avbox.shared.ui.resources.ic_play_scale
import com.github.avbox.shared.ui.resources.player_decode_hard
import com.github.avbox.shared.ui.resources.player_decode_soft
import com.github.avbox.shared.ui.resources.player_scale_crop
import com.github.avbox.shared.ui.resources.player_scale_fill
import com.github.avbox.shared.ui.resources.player_scale_origin
import com.github.avbox.shared.ui.resources.preload_cache_size
import com.github.avbox.shared.ui.resources.settings_group_play_picture
import com.github.avbox.shared.ui.resources.settings_group_preload_cache
import com.github.avbox.shared.ui.resources.settings_play
import com.github.avbox.shared.ui.resources.settings_play_decode
import com.github.avbox.shared.ui.resources.settings_play_kernel
import com.github.avbox.shared.ui.resources.settings_play_scale
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopPlaySettingsPage(onBack: () -> Unit) {
    var hardwareDecode by remember { mutableStateOf(KV.get(KVKeys.DESKTOP_HWDEC, true)) }
    var videoScale by remember { mutableStateOf(DesktopVideoScale.current()) }
    var bufferMb by remember { mutableStateOf(KV.get(KVKeys.DESKTOP_BUFFER_MB, 64)) }
    val listState = rememberScrollState()

    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(Res.string.settings_play),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(Res.drawable.ic_arrow_left, stringResource(Res.string.common_back), onClick = onBack)
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(listState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        ) {
            Spacer(Modifier.height(topPad + 8.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_play_picture)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_kernel),
                        leadingIconRes = Res.drawable.ic_play_kernel,
                        valueText = KernelLabel,
                        options = listOf(KernelLabel),
                        selectedIndex = 0,
                        onSelect = {},
                    )
                }
                SettingsCard(SettingsCardPosition.MIDDLE) {
                    val decodeLabels = listOf(
                        stringResource(Res.string.player_decode_hard),
                        stringResource(Res.string.player_decode_soft),
                    )
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_decode),
                        leadingIconRes = Res.drawable.ic_play_decode,
                        valueText = decodeLabels[if (hardwareDecode) 0 else 1],
                        options = decodeLabels,
                        selectedIndex = if (hardwareDecode) 0 else 1,
                        onSelect = { index ->
                            hardwareDecode = index == 0
                            DesktopPlayer.setGlobalDecode(hardwareDecode)
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    val scaleLabels = videoScaleLabels()
                    val index = DesktopVideoScale.entries.indexOf(videoScale).coerceAtLeast(0)
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.settings_play_scale),
                        leadingIconRes = Res.drawable.ic_play_scale,
                        valueText = scaleLabels[index],
                        options = scaleLabels,
                        selectedIndex = index,
                        onSelect = { chosen ->
                            DesktopVideoScale.entries.getOrNull(chosen)?.let { target ->
                                videoScale = target
                                DesktopPlayer.setGlobalVideoScale(target)
                            }
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_preload_cache)) {
                SettingsCard(SettingsCardPosition.SINGLE) {
                    val bufferLabels = BufferOptions.map { "${it}MB" }
                    val index = BufferOptions.indexOf(bufferMb).coerceAtLeast(0)
                    SettingsOptionMenuRow(
                        title = stringResource(Res.string.preload_cache_size),
                        leadingIconRes = Res.drawable.ic_cache_size,
                        valueText = bufferLabels[index],
                        options = bufferLabels,
                        selectedIndex = index,
                        onSelect = { chosen ->
                            val target = BufferOptions.getOrElse(chosen) { BufferOptions.first() }
                            bufferMb = target
                            KV.put(KVKeys.DESKTOP_BUFFER_MB, target)
                        },
                    )
                }
            }

            Spacer(Modifier.height(64.dp))
        }
    }
}

@Composable
internal fun videoScaleLabels(): List<String> = listOf(
    stringResource(Res.string.common_default),
    "16:9",
    "4:3",
    stringResource(Res.string.player_scale_fill),
    stringResource(Res.string.player_scale_origin),
    stringResource(Res.string.player_scale_crop),
)

private const val KernelLabel = "MPV"

private val BufferOptions = listOf(32, 64, 128, 256, 512)
