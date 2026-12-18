package com.example.metingmusic

import com.example.metingmusic.data.local.findPlaylistDuplicatePairs
import com.example.metingmusic.data.local.mergePlaylistAdditions
import com.example.metingmusic.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistAddMergeTest {

    private fun online(id: String, name: String = "晴天", artist: String = "周杰伦") = Song(
        name = name,
        artist = artist,
        url = "https://api.qijieya.cn/meting/?server=netease&type=url&id=$id"
    )

    private fun local(localId: String, name: String = "晴天", artist: String = "周杰伦") = Song(
        name = name,
        artist = artist,
        localId = localId
    )

    @Test
    fun `本地歌曲按歌名和歌手识别歌单中的在线重复项`() {
        val existing = online("1001")
        val incoming = local("local-1", name = " 晴天 ", artist = "周杰伦")

        val duplicates = findPlaylistDuplicatePairs(listOf(existing), listOf(incoming))

        assertEquals(1, duplicates.size)
        assertEquals("1001", duplicates.first().existing.id)
        assertEquals("local-1", duplicates.first().incoming.id)
    }

    @Test
    fun `选择跳过重复时只追加不重复的歌曲`() {
        val existing = online("1001")
        val duplicate = local("local-1")
        val fresh = local("local-2", name = "稻香")

        val result = mergePlaylistAdditions(
            existingSongs = listOf(existing),
            manualSongIds = listOf("1001"),
            incomingSongs = listOf(duplicate, fresh),
            replaceDuplicates = false
        )

        assertEquals(1, result.added)
        assertEquals(0, result.replaced)
        assertEquals(1, result.skipped)
        assertEquals("1001", result.songs.first().id)
        assertEquals("local-2", result.songs.last().id)
    }

    @Test
    fun `选择替换重复时用本地歌曲覆盖在线版本并记录手动 id`() {
        val existing = online("1001")
        val duplicate = local("local-1")
        val fresh = local("local-2", name = "稻香")

        val result = mergePlaylistAdditions(
            existingSongs = listOf(existing),
            manualSongIds = listOf("1001"),
            incomingSongs = listOf(duplicate, fresh),
            replaceDuplicates = true
        )

        assertEquals(1, result.added)
        assertEquals(1, result.replaced)
        assertEquals(0, result.skipped)
        assertEquals("local-1", result.songs.first().id)
        assertTrue(result.songs.first().isLocalUpload)
        assertEquals("local-2", result.songs.last().id)
        assertEquals(listOf("local-1", "local-2"), result.manualSongIds)
        assertEquals(mapOf("1001" to "local-1"), result.replacedSongIds)
    }

    @Test
    fun `再次替换本地版本时保留远端歌曲的替换映射`() {
        val existingLocal = local("local-1")
        val newerLocal = local("local-2")

        val result = mergePlaylistAdditions(
            existingSongs = listOf(existingLocal),
            manualSongIds = listOf("local-1"),
            incomingSongs = listOf(newerLocal),
            replaceDuplicates = true,
            replacedSongIds = mapOf("1001" to "local-1")
        )

        assertEquals("local-2", result.songs.single().id)
        assertEquals(mapOf("1001" to "local-2"), result.replacedSongIds)
        assertEquals(listOf("local-2"), result.manualSongIds)
    }

    @Test
    fun `同名但不同歌手不会被误判为重复`() {
        val existing = online("1001", artist = "其他歌手")
        val incoming = local("local-1", artist = "周杰伦")

        assertTrue(findPlaylistDuplicatePairs(listOf(existing), listOf(incoming)).isEmpty())
    }
}