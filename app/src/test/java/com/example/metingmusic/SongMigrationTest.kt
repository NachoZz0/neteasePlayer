package com.example.metingmusic

import com.example.metingmusic.data.model.Song
import com.example.metingmusic.data.model.filterAvailableLocalSongs
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SongMigrationTest {

    @Test
    fun `旧歌单 JSON 缺少 localId 时仍能从 URL 解析 id`() {
        val song = Gson().fromJson(
            """
            {
              "name": "晴天",
              "artist": "周杰伦",
              "url": "https://api.qijieya.cn/meting/?server=netease&type=url&id=186016"
            }
            """.trimIndent(),
            Song::class.java
        )

        assertNull(song.localId)
        assertEquals("186016", song.id)
    }

    @Test
    fun `本地导入歌曲优先使用稳定 localId`() {
        val song = Gson().fromJson(
            """
            {
              "name": "本地录音",
              "artist": "未知歌手",
              "url": "",
              "localId": "local-abc"
            }
            """.trimIndent(),
            Song::class.java
        )

        assertEquals("local-abc", song.id)
    }

    @Test
    fun `没有 URL 与 localId 时使用歌名歌手兜底`() {
        val song = Song(name = "无链接", artist = "测试歌手")
        assertEquals(("无链接" + "测试歌手").hashCode().toString(), song.id)
    }

    @Test
    fun `恢复数据时只清理文件已丢失的本地歌曲`() {
        val online = Song(
            name = "在线歌曲",
            artist = "歌手",
            url = "https://api.qijieya.cn/meting/?type=url&id=1"
        )
        val localExists = Song(name = "本地一", artist = "歌手", localId = "local-1")
        val localMissing = Song(name = "本地二", artist = "歌手", localId = "local-2")

        val result = listOf(online, localExists, localMissing)
            .filterAvailableLocalSongs { it == "local-1" }

        assertEquals(listOf(online, localExists), result)
    }
}
