package com.example.metingmusic

import com.example.metingmusic.data.local.DownloadManager
import com.example.metingmusic.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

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
    fun `歌名或歌手为空时使用兜底名称`() {
        val s = song("   ", "", "12345")
        assertEquals("未知歌曲-未知歌手-12345.mp3", DownloadManager.buildAudioFileName(s))
    }
}
