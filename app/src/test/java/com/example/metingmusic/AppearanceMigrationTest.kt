package com.example.metingmusic

import com.example.metingmusic.data.local.Appearance
import com.example.metingmusic.data.local.BottomBarStyle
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
        assertEquals(BottomBarStyle.FLOATING, loaded.navBarStyle)
        assertEquals("flac", loaded.audioQuality)
        assertFalse(loaded.fadeEnabled)
        assertTrue(loaded.autoCheckUpdate)
        assertEquals(1f, loaded.lyricFontScale, 0.0001f)
        assertFalse(loaded.bottomFrosted)
        assertFalse(loaded.globalBlur)
        assertEquals(10f, loaded.bgBlurDp, 0.0001f)
        assertEquals(2f, loaded.liquidGlassBlurDp, 0.0001f)
        assertEquals(35f, loaded.liquidGlassRefractionHeightDp, 0.0001f)
        assertEquals(30f, loaded.liquidGlassRefractionAmountDp, 0.0001f)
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

    @Test
    fun `旧版关闭悬浮底栏时迁移为经典底栏`() {
        val loaded = parseAppearanceJson(
            Gson(),
            """{"floatingNavBar":false,"navBarFrosted":false}"""
        )

        assertEquals(BottomBarStyle.CLASSIC, loaded.navBarStyle)
        assertFalse(loaded.floatingNavBar)
        assertFalse(loaded.bottomFrosted)
    }

    @Test
    fun `已保存的 Liquid Glass 样式优先于旧悬浮字段`() {
        val loaded = parseAppearanceJson(
            Gson(),
            """{"floatingNavBar":false,"navBarStyle":"LIQUID_GLASS"}"""
        )

        assertEquals(BottomBarStyle.LIQUID_GLASS, loaded.navBarStyle)
    }

    @Test
    fun `二级菜单自适应玻璃开关可持久化`() {
        val disabled = parseAppearanceJson(Gson(), """{"adaptiveGlassMenus":false}""")
        assertFalse(disabled.adaptiveGlassMenus)
        val enabled = parseAppearanceJson(Gson(), """{"adaptiveGlassMenus":true}""")
        assertTrue(enabled.adaptiveGlassMenus)
    }

    @Test
    fun `液态玻璃参数独立于旧悬浮底栏模糊`() {
        val loaded = parseAppearanceJson(
            Gson(),
            """{"blurRadiusDp":60,"liquidGlassBlurDp":12,"liquidGlassRefractionHeightDp":16,"liquidGlassRefractionAmountDp":20}"""
        )

        assertEquals(60f, loaded.blurRadiusDp, 0.0001f)
        assertEquals(12f, loaded.liquidGlassBlurDp, 0.0001f)
        assertEquals(16f, loaded.liquidGlassRefractionHeightDp, 0.0001f)
        assertEquals(20f, loaded.liquidGlassRefractionAmountDp, 0.0001f)
    }

    @Test
    fun `全新安装默认使用 Liquid Glass 底栏和实时效果`() {
        val fresh = Appearance()
        assertEquals(BottomBarStyle.LIQUID_GLASS, fresh.navBarStyle)
        assertTrue(fresh.bottomFrosted)
        assertTrue(fresh.globalBlur)
        assertTrue(fresh.adaptiveGlassMenus)
        assertEquals(10f, fresh.bgBlurDp, 0.0001f)
        assertEquals(2f, fresh.liquidGlassBlurDp, 0.0001f)
        assertEquals(35f, fresh.liquidGlassRefractionHeightDp, 0.0001f)
        assertEquals(30f, fresh.liquidGlassRefractionAmountDp, 0.0001f)
    }
}
