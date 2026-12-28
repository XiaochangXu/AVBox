package com.github.avbox.osc.ui.components

object HomeBackdrop {

    private val seeds = PosterSeedCache()

    fun has(pic: String?): Boolean = !pic.isNullOrEmpty() && seeds.has(pic)

    fun seedOf(pic: String?): Int? = pic?.takeIf { it.isNotEmpty() }?.let { seeds.get(it) }

    fun put(pic: String?, seed: Int?) {
        val key = pic?.takeIf { it.isNotEmpty() } ?: return
        seeds.put(key, seed)
    }
}
