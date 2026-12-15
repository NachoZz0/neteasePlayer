package com.example.metingmusic

import com.example.metingmusic.data.remote.MetingApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSettingsTest {

    @Test
    fun `音质设置与播放器码率双向映射`() {
        assertEquals(MetingApi.BR_128, MetingApi.bitrateFromQuality("128"))
        assertEquals(MetingApi.BR_192, MetingApi.bitrateFromQuality("192"))
        assertEquals(MetingApi.BR_320, MetingApi.bitrateFromQuality("320"))
        assertEquals(MetingApi.BR_FLAC, MetingApi.bitrateFromQuality("flac"))

        assertEquals("128", MetingApi.qualityFromBitrate(MetingApi.BR_128))
        assertEquals("192", MetingApi.qualityFromBitrate(MetingApi.BR_192))
        assertEquals("320", MetingApi.qualityFromBitrate(MetingApi.BR_320))
        assertEquals("flac", MetingApi.qualityFromBitrate(MetingApi.BR_FLAC))
    }

    @Test
    fun `播放地址重建不会破坏首个参数且不会重复 br`() {
        val result = MetingApi.streamUrl(
            "https://api.qijieya.cn/meting/?br=128&server=netease&type=url&id=42",
            MetingApi.BR_320
        )

        assertTrue(result.contains("?"))
        assertTrue(result.contains("server=netease"))
        assertTrue(result.contains("id=42"))
        assertTrue(result.endsWith("br=320"))
        assertFalse(result.contains("br=128"))
        assertFalse(result.contains("?&"))
    }
}
