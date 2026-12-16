package com.example.metingmusic

import com.example.metingmusic.data.local.decodeLrcText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.charset.Charset

class LocalLyricTextTest {

    @Test
    fun `UTF8 BOM 歌词可以正确解码`() {
        val expected = "[00:01.00]第一句"
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            expected.toByteArray(Charsets.UTF_8)

        assertEquals(expected, decodeLrcText(bytes))
    }

    @Test
    fun `GB18030 编码的中文歌词可以回退解码`() {
        val expected = "[00:03.50]中文歌词"
        val bytes = expected.toByteArray(Charset.forName("GB18030"))

        assertEquals(expected, decodeLrcText(bytes))
    }
}