package com.github.avbox.desktop

import com.github.avbox.osc.bean.Movie

internal sealed interface DesktopCardTarget {

    data class Action(val video: Movie.Video, val action: String) : DesktopCardTarget

    data class Folder(val video: Movie.Video) : DesktopCardTarget

    data class Search(val title: String) : DesktopCardTarget

    data class Detail(val video: Movie.Video) : DesktopCardTarget
}

internal fun Movie.Video.isFolderCard(): Boolean = tag == "folder"

internal fun Movie.Video.hasOpenableDetailId(): Boolean {
    val value = id.orEmpty()
    return value.isNotEmpty() && !value.startsWith("msearch:")
}

internal fun desktopSourceIsSearchOnly(sourceKey: String): Boolean =
    DesktopConfigStore.current().source(sourceKey)?.isIndexSource == true

private const val LEGACY_CONFIG_KEY = "baseset"

internal fun Movie.Video.legacyConfigAction(): String? {
    if (sourceKey != LEGACY_CONFIG_KEY) return null
    return action?.takeIf { it.isNotEmpty() } ?: id?.takeIf { it.isNotEmpty() }
}

internal fun resolveDesktopCardTarget(
    video: Movie.Video,
    isSearchOnly: (String) -> Boolean = ::desktopSourceIsSearchOnly,
): DesktopCardTarget {
    if (!video.action.isNullOrEmpty()) return DesktopCardTarget.Action(video, video.action.orEmpty())
    if (video.isFolderCard()) return DesktopCardTarget.Folder(video)
    video.legacyConfigAction()?.let { return DesktopCardTarget.Action(video, it) }
    val key = video.sourceKey
    if (!key.isNullOrEmpty() && !isSearchOnly(key) && video.hasOpenableDetailId()) {
        return DesktopCardTarget.Detail(video)
    }
    return DesktopCardTarget.Search(video.name.orEmpty())
}
