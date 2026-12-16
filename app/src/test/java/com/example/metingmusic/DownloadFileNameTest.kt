package com.example.metingmusic

import com.example.metingmusic.data.local.DownloadManager
import com.example.metingmusic.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DownloadFileNameTest {

    private fun song(name: String, artist: String, id: String) = Song(
        name = name,
        artist = artist,
        url = "https://api.qijieya.cn/meting/?type=url&id=$id"
    )

    @Test
    fun `标准歌曲按歌名-歌手-歌曲id命名`() {
        val s = song("晴天", "周杰伦", "186016")
        assertEquals("晴天-周杰伦-186016.mp3", DownloadManager.buildAudioFileName(s))
    }

    @Test
    fun `包含斜杠与非法字符时自动替换为下划线`() {
        val s = song("A/B:C?*", "歌手甲/歌手乙", "9988")
        assertEquals("A_B_C__-歌手甲_歌手乙-9988.mp3", DownloadManager.buildAudioFileName(s))
    }

    @Test
    fun `按实际音频格式生成扩展名`() {
        val s = song("晴天", "周杰伦", "186016")
        assertEquals("晴天-周杰伦-186016.flac", DownloadManager.buildAudioFileName(s, ".flac"))
    }

    @Test
    fun `歌名或歌手为空时使用兜底名称`() {
        val s = song("   ", "", "12345")
        assertEquals("未知歌曲-未知歌手-12345.mp3", DownloadManager.buildAudioFileName(s))
    }

    @Test
    fun `临时文件名使用哈希且不包含路径分隔符`() {
        val id = "../../shared_prefs/evil&id=1"
        val name = DownloadManager.buildPartFileName(id)

        assertEquals(name, DownloadManager.buildPartFileName(id))
        assertTrue(name.endsWith(".part"))
        assertFalse(name.contains('/'))
        assertFalse(name.contains('\\'))
        assertFalse(name.contains(".."))
    }

    @Test
    fun `识别常见音频文件头`() {
        val dir = File(System.getProperty("java.io.tmpdir"), "meting-audio-test").apply { mkdirs() }
        try {
            val ogg = File(dir, "sample.part").apply {
                writeBytes(byteArrayOf(0x4F, 0x67, 0x67, 0x53, 0x00, 0x02))
            }
            assertTrue(DownloadManager.looksLikeAudioFile(ogg))
            assertEquals(".ogg", DownloadManager.detectAudioExtension(ogg))

            val m4a = File(dir, "sample-m4a.part").apply {
                writeBytes(
                    byteArrayOf(
                        0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70,
                        0x4D, 0x34, 0x41, 0x20
                    )
                )
            }
            assertTrue(DownloadManager.looksLikeAudioFile(m4a))
            assertEquals(".m4a", DownloadManager.detectAudioExtension(m4a))

            val flac = File(dir, "sample-flac.part").apply {
                writeBytes(byteArrayOf(0x66, 0x4C, 0x61, 0x43, 0x00, 0x00, 0x00, 0x22))
            }
            assertTrue(DownloadManager.looksLikeAudioFile(flac))
            assertEquals(".flac", DownloadManager.detectAudioExtension(flac))

            val id3 = File(dir, "sample-id3.part").apply {
                writeBytes(byteArrayOf(0x49, 0x44, 0x33, 0x04, 0x00, 0x00))
            }
            assertTrue(DownloadManager.looksLikeAudioFile(id3))
            assertEquals(".mp3", DownloadManager.detectAudioExtension(id3))

            val wav = File(dir, "sample-wav.part").apply {
                writeBytes(
                    byteArrayOf(
                        0x52, 0x49, 0x46, 0x46, 0x24, 0x00, 0x00, 0x00,
                        0x57, 0x41, 0x56, 0x45
                    )
                )
            }
            assertTrue(DownloadManager.looksLikeAudioFile(wav))
            assertEquals(".wav", DownloadManager.detectAudioExtension(wav))

            val text = File(dir, "sample-text.part").apply { writeText("{\"error\":\"bad\"}") }
            assertFalse(DownloadManager.looksLikeAudioFile(text))
            assertEquals(".mp3", DownloadManager.detectAudioExtension(text))
        } finally {
            dir.deleteRecursively()
        }
    }
}
