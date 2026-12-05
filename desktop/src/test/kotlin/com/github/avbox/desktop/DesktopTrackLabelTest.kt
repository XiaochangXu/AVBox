package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopTrackLabelTest {

    @Test
    fun mapsCommonLanguages() {
        assertEquals("英语", trackLanguageLabel("eng"))
        assertEquals("英语", trackLanguageLabel("en-US"))
        assertEquals("国语", trackLanguageLabel("zho"))
        assertEquals("国语", trackLanguageLabel("cmn"))
        assertEquals("粤语", trackLanguageLabel("yue"))
        assertEquals("日语", trackLanguageLabel("jpn"))
        assertEquals("韩语", trackLanguageLabel("kor"))
        assertEquals("泰语", trackLanguageLabel("tha"))
    }

    @Test
    fun keepsUnknownLanguageAndDropsUndetermined() {
        assertEquals("fre", trackLanguageLabel("fre"))
        assertEquals("", trackLanguageLabel("und"))
        assertEquals("", trackLanguageLabel("unknown"))
        assertEquals("", trackLanguageLabel("  "))
    }

    @Test
    fun describesChannelCounts() {
        assertEquals("", trackChannelLabel(0))
        assertEquals("", trackChannelLabel(-1))
        assertEquals("单声道", trackChannelLabel(1))
        assertEquals("立体声", trackChannelLabel(2))
        assertEquals("6声道", trackChannelLabel(6))
    }

    @Test
    fun describesVideoResolution() {
        assertEquals("1920x1080", trackResolutionLabel(1920, 1080))
        assertEquals("3840x2160", trackResolutionLabel(3840, 2160))
        assertEquals("", trackResolutionLabel(0, 1080))
        assertEquals("", trackResolutionLabel(1920, 0))
    }

    @Test
    fun formatsTrackNamesLikeAndroid() {
        assertEquals("音轨1 - 英语 AAC / 立体声", trackDisplayName("audio", 1, "英语", "AAC / 立体声"))
        assertEquals("视轨1 1920x1080 / H264", trackDisplayName("video", 1, "", "1920x1080 / H264"))
        assertEquals("字幕2 - 国语 ASS", trackDisplayName("sub", 2, "国语", "ASS"))
        assertEquals("音轨3 AAC", trackDisplayName("audio", 3, "", "AAC"))
    }
}
