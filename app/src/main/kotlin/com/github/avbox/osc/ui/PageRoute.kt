package com.github.avbox.osc.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.view.WindowManager

enum class PageRoute(
    val key: String,
    val sheetHost: Boolean,
    val immersive: Boolean,
    val softInput: Int? = null,
) {
    SEARCH(
        key = "search",
        sheetHost = true,
        immersive = false,
        softInput = WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
    ),
    THEME_SETTINGS(key = "theme", sheetHost = false, immersive = false),
    PLAY_SETTINGS(key = "play", sheetHost = false, immersive = false),
    PREFERENCE_SETTINGS(key = "preference", sheetHost = false, immersive = false);

    fun start(context: Context, title: String? = null) {
        val intent = Intent(context, PageContainerActivity::class.java).putExtra(EXTRA_ROUTE, key)
        if (this == SEARCH && title != null) {
            intent.putExtra(EXTRA_SEARCH_TITLE, title)
        }
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        const val EXTRA_ROUTE = "page_route"
        const val EXTRA_SEARCH_TITLE = "title"

        fun fromKey(key: String?): PageRoute? = entries.firstOrNull { it.key == key }
    }
}
