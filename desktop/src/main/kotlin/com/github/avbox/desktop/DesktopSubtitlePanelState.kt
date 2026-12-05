package com.github.avbox.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.avbox.osc.bean.SourceSubtitle

internal class DesktopSubtitlePanelState {

    var open: Boolean by mutableStateOf(false)

    var sheetOpen: Boolean by mutableStateOf(false)

    var sheetDismiss: (() -> Unit)? = null

    var word: String by mutableStateOf("")

    var items: List<SourceSubtitle> by mutableStateOf(emptyList())

    var release: SourceSubtitle? by mutableStateOf(null)

    var loading: Boolean by mutableStateOf(false)

    var error: String by mutableStateOf("")

    var generation: Int = 0

    val inFiles: Boolean get() = release != null
}
