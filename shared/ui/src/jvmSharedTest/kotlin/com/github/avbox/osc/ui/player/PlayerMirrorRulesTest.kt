package com.github.avbox.osc.ui.player

import com.github.avbox.osc.player.effect.PictureEffectUnavailableReason
import com.github.avbox.osc.player.effect.PicturePreset
import com.github.avbox.osc.player.effect.PictureProfile
import com.github.avbox.osc.ui.settings.DanmuSettingsUi
import com.github.avbox.shared.ui.resources.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMirrorRulesTest {

    @Test
    fun danmuDraftMapsSettingsValues() {
        val draft = danmuSettingsDraft(
            DanmuSettingsUi(
                maxLine = 8,
                speed = 1.8f,
                alpha = 0.65f,
                sizeScale = 0.9f,
                randomColor = true,
            ),
        )
        assertTrue(draft.useRandomColor)
        assertEquals(1, draft.speedIndex)
        assertEquals(1.8f, draft.speedValue, 0.0001f)
        assertEquals(9, draft.sizeTenths)
        assertEquals(8, draft.maxLine)
        assertEquals(65, draft.alphaPercent)
    }

    @Test
    fun danmuDraftFallsBackToFirstSpeedWhenUnknown() {
        val draft = danmuSettingsDraft(DanmuSettingsUi(speed = 3.0f))
        assertEquals(0, draft.speedIndex)
        assertEquals(2.4f, draft.speedValue, 0.0001f)
    }

    @Test
    fun danmuAdjustersClampToAllowedBounds() {
        val base = DanmuSettingsDraft(false, 0, 6, 1, 10)
        assertEquals(base, base.adjustSize(-1))
        assertEquals(base, base.adjustLine(-1))
        assertEquals(base, base.adjustAlpha(-10))

        val max = DanmuSettingsDraft(false, 0, 20, 15, 100)
        assertEquals(max, max.adjustSize(1))
        assertEquals(max, max.adjustLine(1))
        assertEquals(max, max.adjustAlpha(10))

        val moved = DanmuSettingsDraft(false, 0, 12, 5, 40)
            .adjustSize(1)
            .adjustLine(1)
            .adjustAlpha(10)
        assertEquals(DanmuSettingsDraft(false, 0, 13, 6, 50), moved)
        assertEquals(1.3f, moved.sizeScale, 0.0001f)
        assertEquals(0.5f, moved.alpha, 0.0001f)
        assertEquals(DanmuSettingsDraft(true, 2, 13, 6, 50), moved.withRandomColor(true).withSpeedIndex(2))
        assertEquals(3, moved.withSpeedIndex(99).speedIndex)
    }

    @Test
    fun pictureLabelsAndHintsMatchSharedResources() {
        assertEquals(Res.string.player_scale_origin, picturePresetLabelRes(PicturePreset.Original))
        assertEquals(Res.string.player_picture_preset_custom, picturePresetLabelRes(PicturePreset.Custom))
        assertNull(pictureUnavailableHintRes(PictureEffectUnavailableReason.None))
        assertEquals(
            Res.string.player_picture_unavailable_tunnel,
            pictureUnavailableHintRes(PictureEffectUnavailableReason.Tunneling),
        )
        assertEquals(
            Res.string.player_picture_unavailable_hdr,
            pictureUnavailableHintRes(PictureEffectUnavailableReason.Hdr),
        )
        assertEquals(
            Res.string.player_picture_unavailable_decoder,
            pictureUnavailableHintRes(PictureEffectUnavailableReason.DecoderUnsupported),
        )
    }

    @Test
    fun tuningSpecsCoverAllFieldsInDisplayOrder() {
        assertEquals(
            listOf(
                PictureTuningField.Saturation,
                PictureTuningField.Contrast,
                PictureTuningField.Brightness,
                PictureTuningField.Gamma,
                PictureTuningField.Hue,
                PictureTuningField.Temperature,
                PictureTuningField.Sharpness,
                PictureTuningField.ShadowLift,
            ),
            PictureTuningSpecs.map { it.field },
        )
        val profiles = PictureTuningSpecs.fold(PictureProfile.OFF) { profile, spec ->
            val target = spec.range.endInclusive
            val next = spec.apply(profile, target)
            assertEquals(target, spec.valueOf(next), 0.0001f)
            next
        }
        assertEquals(PictureProfile.MAX_SATURATION, profiles.saturation, 0.0001f)
        assertEquals(PictureProfile.MAX_BRIGHTNESS, profiles.brightness, 0.0001f)
        assertEquals(PictureProfile.MAX_SHADOW_LIFT, profiles.shadowLift, 0.0001f)
    }

    @Test
    fun paramsSliderHelpersClampIndexAndComputeRange() {
        assertEquals(0, paramsSliderSteps(2))
        assertEquals(0, paramsSliderSteps(1))
        assertEquals(1, paramsSliderSteps(3))
        assertEquals(0f..2f, paramsSliderRange(3))
        assertEquals(0f..0f, paramsSliderRange(1))
        assertEquals(0, paramsSliderIndex(-1f, 3))
        assertEquals(2, paramsSliderIndex(9f, 3))
        assertEquals(1, paramsSliderIndex(1.4f, 3))
        assertEquals(0, paramsSliderIndex(1f, 0))
    }

    @Test
    fun overlayPredicatesMatchOriginalConditions() {
        assertTrue(playerTopBarVisible(true, false, previewMode = true))
        assertTrue(playerTopBarVisible(false, true, previewMode = false))
        assertFalse(playerTopBarVisible(false, true, previewMode = true))
        assertFalse(playerTopBarVisible(false, false, previewMode = false))
        assertTrue(playerGestureSessionBlocked(true, 100, 100))
        assertTrue(playerGestureSessionBlocked(false, 0, 100))
        assertTrue(playerGestureSessionBlocked(false, 100, 0))
        assertFalse(playerGestureSessionBlocked(false, 100, 100))
    }
}
