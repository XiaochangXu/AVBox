package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Immutable
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.StringResource

data class SubscribeSource(val name: String, val url: String)

enum class ConfigMode { Vod, Tmdb, Live }

enum class SubscribeMode { Vod, Live }

const val SUBSCRIBE_SPLIT = "\t"

fun sanitizeConfigText(value: String): String =
    value.filterNot { it.isISOControl() }.trim()

fun parseSubscribe(value: String): SubscribeSource {
    val index = value.indexOf(SUBSCRIBE_SPLIT)
    return if (index < 0) {
        val cleaned = sanitizeConfigText(value)
        SubscribeSource(cleaned, cleaned)
    } else {
        SubscribeSource(
            sanitizeConfigText(value.substring(0, index)),
            sanitizeConfigText(value.substring(index + SUBSCRIBE_SPLIT.length)),
        )
    }
}

fun configBadgeText(name: String, url: String, emptyText: String): String = when {
    name.isNotEmpty() -> name
    url.isEmpty() -> emptyText
    else -> url.substringAfter("://").substringBefore('/').ifEmpty { url }
}

fun configSubscribeInUse(
    url: String,
    vodMode: Boolean,
    activeUrl: String,
    liveActiveUrl: String,
    liveFollow: Boolean,
): Boolean = if (vodMode) {
    url == activeUrl ||
        HistoryHelper.isApiLineSourceOf(url, activeUrl)
} else {
    !liveFollow && (
        url == liveActiveUrl ||
            HistoryHelper.isLiveApiLineSourceOf(url, liveActiveUrl)
        )
}

fun configOrderSubscribes(
    items: List<String>,
    vodMode: Boolean,
    activeUrl: String,
    liveActiveUrl: String,
    liveFollow: Boolean,
): List<String> = items.sortedByDescending {
    configSubscribeInUse(parseSubscribe(it).url, vodMode, activeUrl, liveActiveUrl, liveFollow)
}

fun configActiveSubscribeName(
    items: List<String>,
    activeUrl: String,
    emptyText: String,
): String = configBadgeText(
    items.firstOrNull { item ->
        val url = parseSubscribe(item).url
        url == activeUrl || HistoryHelper.isApiLineSourceOf(url, activeUrl)
    }?.let { parseSubscribe(it).name }.orEmpty(),
    activeUrl,
    emptyText,
)

fun configCanSwitchRepo(
    isVod: Boolean,
    isTmdb: Boolean,
    activeUrl: String,
    liveActiveUrl: String,
    liveApiLineMode: Boolean,
): Boolean = !isTmdb && if (isVod) {
    HistoryHelper.isApiLineUrl(activeUrl)
} else {
    liveApiLineMode && HistoryHelper.isLiveApiLineUrl(liveActiveUrl)
}

fun configSourceDialogTitleRes(editing: Boolean, isVod: Boolean): StringResource = when {
    editing && isVod -> Res.string.config_edit_subscribe
    editing -> Res.string.config_edit_live_source
    isVod -> Res.string.config_add_subscribe
    else -> Res.string.config_add_live_source
}

fun configModeTitleRes(mode: ConfigMode): StringResource = when (mode) {
    ConfigMode.Vod -> Res.string.common_vod
    ConfigMode.Live -> Res.string.common_live
    ConfigMode.Tmdb -> Res.string.common_tmdb
}

@Immutable
data class ConfigManageUiState(
    val vodItems: List<String> = emptyList(),
    val liveItems: List<String> = emptyList(),
    val activeUrl: String = "",
    val liveActiveUrl: String = "",
    val liveFollow: Boolean = false,
    val selected: Set<String> = emptySet(),
    val manageMode: Boolean = false,
    val editTarget: SubscribeSource? = null,
    val toastEvent: String? = null,
    val tmdb: ConfigTmdbState = ConfigTmdbState(
        enabled = false,
        posterStyle = TmdbPosterStyle.Fixed,
        apiKey = "",
        apiBase = "",
        imageBase = "",
    ),
    val tmdbTesting: TmdbTest = TmdbTest.None,
    val liveApiLineMode: Boolean = false,
)

@Immutable
data class ConfigManageUiActions(
    val clearToast: () -> Unit,
    val openEdit: (SubscribeSource?) -> Unit,
    val closeEdit: () -> Unit,
    val onModeChanged: () -> Unit,
    val exitManageMode: () -> Unit,
    val toggleSelected: (String) -> Unit,
    val longPressSelect: (String) -> Unit,
    val requestSwitch: (SubscribeSource, Boolean) -> Unit,
    val followLiveNow: () -> Unit,
    val deleteSelected: (SubscribeMode) -> Unit,
    val commitAdd: (Boolean, String, String) -> Unit,
    val commitEdit: (Boolean, SubscribeSource, String, String) -> Unit,
    val tmdb: ConfigTmdbActions,
    val pickLocalFile: ((name: String, api: String) -> Unit) -> Unit,
)
