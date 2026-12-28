package com.github.avbox.osc.ui.page

import androidx.compose.runtime.Immutable
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.tmdb_poster_style_fixed
import com.github.avbox.shared.ui.resources.tmdb_poster_style_random
import com.github.avbox.shared.ui.resources.tmdb_poster_style_roll
import org.jetbrains.compose.resources.StringResource

enum class TmdbPosterStyle {
    Fixed, Random, Roll;

    fun labelRes(): StringResource = when (this) {
        Fixed -> Res.string.tmdb_poster_style_fixed
        Random -> Res.string.tmdb_poster_style_random
        Roll -> Res.string.tmdb_poster_style_roll
    }

    companion object {
        fun of(value: Int): TmdbPosterStyle = entries.getOrElse(value) { Fixed }
    }
}

@Immutable
data class ConfigTmdbState(
    val enabled: Boolean,
    val posterStyle: TmdbPosterStyle,
    val apiKey: String,
    val apiBase: String,
    val imageBase: String,
    val apiBaseError: Boolean = false,
    val imageBaseError: Boolean = false,
)

@Immutable
data class ConfigTmdbActions(
    val setEnabled: (Boolean) -> Unit,
    val setPosterStyle: (TmdbPosterStyle) -> Unit,
    val setApiKey: (String) -> Unit,
    val setApiBase: (String) -> Unit,
    val setImageBase: (String) -> Unit,
    val commitApiBase: () -> Unit,
    val commitImageBase: () -> Unit,
    val testApi: () -> Unit,
    val testImage: () -> Unit,
)

enum class TmdbTest { None, Api, Image }
