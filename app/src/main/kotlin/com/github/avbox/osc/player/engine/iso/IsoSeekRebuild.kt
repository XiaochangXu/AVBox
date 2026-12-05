package com.github.avbox.osc.player.engine.iso

internal enum class IsoSeekAction {
    ALLOW,
    BLOCK,
    REBUILD,
}

internal fun isoSeekAction(
    isoSession: Boolean,
    seekable: Boolean,
    positionMs: Long,
    currentMs: Long,
    toleranceMs: Long,
    rebuildEnabled: Boolean,
): IsoSeekAction {
    if (!isoSession) return IsoSeekAction.ALLOW
    if (positionMs <= toleranceMs && currentMs <= toleranceMs) return IsoSeekAction.ALLOW
    // 无播放表（mpls 缺失 / BDAV 裸流）时不拦 seek：交回 media3 容器 seek，最差是无效果
    if (!seekable) return IsoSeekAction.ALLOW
    return if (rebuildEnabled) IsoSeekAction.REBUILD else IsoSeekAction.BLOCK
}
