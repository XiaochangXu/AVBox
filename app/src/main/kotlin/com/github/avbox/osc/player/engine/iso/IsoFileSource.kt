package com.github.avbox.osc.player.engine.iso


interface IsoFileSource {
    fun root(): IsoEntry
    fun list(directory: IsoEntry): List<IsoEntry>
    fun find(directory: IsoEntry, name: String): IsoEntry?
    fun readEntry(entry: IsoEntry): ByteArray
    fun prefetch(offset: Long, length: Int): Boolean = false
}
