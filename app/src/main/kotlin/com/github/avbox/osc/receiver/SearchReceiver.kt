package com.github.avbox.osc.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

import com.github.avbox.osc.ui.PageRoute
import com.github.avbox.osc.util.ActivityStack


class SearchReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val extras = intent.extras
        if (action == intent.action && extras != null) {
            val routeKey = PageRoute.SEARCH.key
            if (ActivityStack.getInstance().getActivityByRoute(routeKey) != null) {
                ActivityStack.getInstance().backActivityByRoute(routeKey)
            } else {
                PageRoute.SEARCH.start(context, extras.getString(PageRoute.EXTRA_SEARCH_TITLE))
            }
        }
    }

    companion object {
        @JvmField
        var action = "android.content.movie.search.Action"
    }
}
