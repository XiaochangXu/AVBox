package com.github.avbox.osc.ui

import androidx.compose.ui.graphics.Color
import com.github.avbox.osc.bean.DetailTmdbPersonState
import com.github.avbox.osc.bean.TmdbPerson
import com.github.avbox.osc.ui.components.isRatingNote
import com.github.avbox.osc.util.FollowDays
import java.util.Locale

const val DetailMetaSeparator = " · "

const val DetailHeroLogoTimeoutMs = 1200L

private val DetailTypeSeparators = Regex("[,，、/|;；]+")

fun detailShowSourceSwitcher(
    currentSourceName: String?,
    sourceChips: List<DetailSourceChip>,
    sourcesSearching: Boolean,
): Boolean = currentSourceName != null || sourceChips.isNotEmpty() || sourcesSearching

fun detailInlineMeta(note: String?, year: Int, area: String?): String = listOfNotNull(
    note?.trim().takeIf { !it.isNullOrEmpty() },
    year.takeIf { it > 0 }?.toString(),
    area?.trim().takeIf { !it.isNullOrEmpty() },
).joinToString(DetailMetaSeparator)

fun detailHeroHeightCapture(progress: Float, measuredHeight: Int, currentHeightPx: Int): Boolean =
    measuredHeight > 0 && (progress == 0f || progress >= 1f || currentHeightPx == 0)

fun detailFollowInitialDays(encodedDays: String?): Set<Int> =
    encodedDays?.let { FollowDays.decode(it) }?.takeIf { it.isNotEmpty() } ?: setOf(0)

fun detailHeroRatingText(rating: Double?): String? =
    rating?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "%.1f", it) }

fun detailHeroTypeTokens(type: String?): List<String> =
    type.orEmpty()
        .split(DetailTypeSeparators)
        .map { it.trim() }
        .filter { it.isNotEmpty() }

fun detailHeroMetaLine(note: String?, year: Int, area: String?, extra: String? = null): String =
    listOfNotNull(
        note?.trim().orEmpty().takeIf { it.isNotEmpty() && !isRatingNote(it) },
        year.takeIf { it > 0 }?.toString(),
        area?.takeIf { it.isNotBlank() },
        extra?.takeIf { it.isNotBlank() },
    ).joinToString(DetailMetaSeparator)

fun detailHeroDescriptionText(overview: String?, fallback: String?): String? =
    overview?.takeIf { it.isNotBlank() } ?: fallback?.takeIf { it.isNotBlank() }

fun detailCaptionColor(dark: Boolean, flat: Boolean): Color =
    if (flat || dark) Color.White else Color.Black

enum class DetailLogoMode { Hidden, FallbackText, Image }

data class DetailLogoPresentation(val mode: DetailLogoMode, val logoPath: String)

fun detailLogoMode(logoPath: String?, waitExpired: Boolean): DetailLogoMode = when {
    logoPath == null -> if (waitExpired) DetailLogoMode.FallbackText else DetailLogoMode.Hidden
    logoPath.isEmpty() -> DetailLogoMode.FallbackText
    else -> DetailLogoMode.Image
}

sealed interface CastPersonState {
    data object Loading : CastPersonState

    data class Ready(val person: TmdbPerson?) : CastPersonState
}

fun castPersonState(current: DetailTmdbPersonState?, id: Int, epoch: Int): CastPersonState {
    if (id <= 0) return CastPersonState.Ready(null)
    val matched = current?.takeIf { it.id == id && it.epoch == epoch }
    return if (matched == null || matched.loading) {
        CastPersonState.Loading
    } else {
        CastPersonState.Ready(matched.person)
    }
}

fun castPersonMeta(birthday: String?, placeOfBirth: String?): String = listOfNotNull(
    birthday?.takeIf { it.isNotBlank() },
    placeOfBirth?.takeIf { it.isNotBlank() },
).joinToString(DetailMetaSeparator)

fun castPersonDisplayName(personName: String?, fallbackName: String): String =
    personName?.takeIf { it.isNotBlank() } ?: fallbackName

fun castPersonAvatarPath(personPath: String?, fallbackPath: String): String =
    personPath?.takeIf { it.isNotEmpty() } ?: fallbackPath
