package com.github.avbox.osc.ui.page

import android.content.Context
import com.github.avbox.osc.R
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.boot.AppBootstrap
import com.github.avbox.osc.ui.platform.PlatformToast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

private const val SWITCH_SUBSCRIBE_TIMEOUT_MS = 20_000L

internal suspend fun reopenViaSubscription(
    context: Context,
    cid: String,
    sourceKey: String?,
    vodId: String?,
    name: String?,
    pic: String?,
    collect: Boolean = false,
) {
    PlatformToast.show(context.getString(R.string.detail_switching_source))
    AppBootstrap.switchVodSubscription(cid)
    val ready = withTimeoutOrNull(SWITCH_SUBSCRIBE_TIMEOUT_MS) {
        AppBootstrap.state.first { it is AppBootstrap.Boot.Ready || it is AppBootstrap.Boot.Error }
    } is AppBootstrap.Boot.Ready
    if (ready && ApiConfig.get().getSource(sourceKey) != null) {
        context.jumpToDetail(vodId, sourceKey, name, pic, collect)
    } else {
        context.jumpToSearch(name.orEmpty())
    }
}
