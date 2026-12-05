package com.github.avbox.desktop

internal interface DesktopSubtitleSheetHost {

    fun onSheetClose()

    fun onSheetDismissReady(dismiss: () -> Unit)

    fun onSheetSelectInternal()

    fun onSheetSelectLocal()

    fun onSheetSelectRemote()

    fun onSheetApplyStyle()
}
