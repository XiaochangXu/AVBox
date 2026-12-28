package com.github.avbox.osc.player.effect.anime4k

import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.StringResource

const val ANIME4K_ASSET_DIR = "Anime4K/"

const val ANIME4K_CLAMP_HIGHLIGHTS = "Anime4K_Clamp_Highlights.glsl"

const val ANIME4K_DEBLUR_DOG = "Anime4K_Deblur_DoG.glsl"

private const val RESTORE_CNN_S = "Anime4K_Restore_CNN_S.glsl"
private const val RESTORE_CNN_M = "Anime4K_Restore_CNN_M.glsl"
private const val RESTORE_CNN_L = "Anime4K_Restore_CNN_L.glsl"
private const val UPSCALE_CNN_X2_S = "Anime4K_Upscale_CNN_x2_S.glsl"
private const val UPSCALE_CNN_X2_M = "Anime4K_Upscale_CNN_x2_M.glsl"
private const val UPSCALE_CNN_X2_L = "Anime4K_Upscale_CNN_x2_L.glsl"

enum class Anime4kTier(
    val labelRes: StringResource,
    val restore: String?,
    val upscale: String?,
) {
    Light(Res.string.player_anime4k_tier_light, RESTORE_CNN_S, null),
    Standard(Res.string.player_anime4k_tier_standard, RESTORE_CNN_S, UPSCALE_CNN_X2_S),
    High(Res.string.player_anime4k_tier_high, RESTORE_CNN_M, UPSCALE_CNN_X2_M),
    Ultra(Res.string.player_anime4k_tier_ultra, RESTORE_CNN_L, UPSCALE_CNN_X2_L),
    UpscaleOnly(Res.string.player_anime4k_tier_upscale, null, UPSCALE_CNN_X2_S),
    ;

    val assets: List<String> get() = listOfNotNull(restore, upscale)

    companion object {

        val default: Anime4kTier = Standard

        fun byName(name: String): Anime4kTier = entries.firstOrNull { it.name == name } ?: default
    }
}

object Anime4kStatus {

    @Volatile
    private var failed = false

    fun unavailable(): Boolean = failed

    fun onBuildSucceeded() {
        failed = false
    }

    fun onBuildFailed() {
        failed = true
    }

    @Volatile
    var bypassed = false

    fun bypass(): Boolean = bypassed

}
