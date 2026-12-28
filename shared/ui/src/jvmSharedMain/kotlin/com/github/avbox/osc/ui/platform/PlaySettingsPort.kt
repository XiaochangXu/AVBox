package com.github.avbox.osc.ui.platform

object PlaySettingsPort {

    var playerTypes: () -> List<Int> = { listOf(2) }

    var playerName: (Int) -> String = { it.toString() }

    var renderName: (Int) -> String = { if (it == 1) "SurfaceView" else "TextureView" }

    var scaleName: (Int) -> String = { it.toString() }
}
