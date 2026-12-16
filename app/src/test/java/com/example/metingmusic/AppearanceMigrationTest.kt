package com.example.metingmusic

import com.example.metingmusic.data.local.ThemeMode
import com.example.metingmusic.data.local.parseAppearanceJson
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceMigrationTest {

    @Test
    fun `旧设置缺少新字段时保留旧值并补齐默认值`() {
        val loaded = parseAppearanceJson(
            Gson(),
            """{"themeMode":"DARK","audioQuality":"flac","fadeEnabled":false}"""
        )

        assertEquals(ThemeMode.DARK, loaded.themeMode)
        assertEquals("flac", loaded.audioQuality)
        assertFalse(loaded.fadeEnabled)
        assertTrue(loaded.autoCheckUpdate)
        assertEquals(1f, loaded.lyricFontScale, 0.0001f)

    }

    @Test
    fun `新字段已有显式值时不会被默认值覆盖`() {
        val loaded = parseAppearanceJson(
            Gson(),
            """{"autoCheckUpdate":false,"lyricFontScale":1.4}"""
        )

        assertFalse(loaded.autoCheckUpdate)
        assertEquals(1.4f, loaded.lyricFontScale, 0.0001f)

    }
}
