package com.example.metingmusic

import com.example.metingmusic.data.local.noticeFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NoticeDismissTest {

    @Test
    fun `换行和首尾空白归一化后指纹一致`() {
        assertEquals(
            noticeFingerprint("第一行\r\n第二行 "),
            noticeFingerprint("第一行\n第二行")
        )
    }

    @Test
    fun `公告正文变化后指纹不同`() {
        assertNotEquals(
            noticeFingerprint("旧公告：请升级到 1.4.3"),
            noticeFingerprint("新公告：请升级到 1.4.4")
        )
    }
}
