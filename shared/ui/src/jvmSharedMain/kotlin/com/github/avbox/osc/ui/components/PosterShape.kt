package com.github.avbox.osc.ui.components

// 横屏分支是预留能力(后续可能适配横屏海报),当前没有调用方传 Landscape,勿按死代码删除。
enum class PosterShape(val aspectRatio: Float) {
    Portrait(2f / 3f),
    Landscape(3f / 2f),
}
