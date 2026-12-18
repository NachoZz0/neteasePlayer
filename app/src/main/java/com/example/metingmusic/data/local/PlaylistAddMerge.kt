package com.example.metingmusic.data.local

import com.example.metingmusic.data.model.Song
import java.util.Locale

/** 待加入歌曲与歌单内已有歌曲的重复配对。 */
data class PlaylistDuplicatePair(
    val incoming: Song,
    val existing: Song
)

/** 一次加入歌单操作的结果。 */
data class PlaylistAddResult(
    val songs: List<Song>,
    val manualSongIds: List<String>,
    val added: Int,
    val replaced: Int,
    val skipped: Int,
    /** 被本地歌曲替换掉的远端歌曲 id -> 当前替换它的歌曲 id。 */
    val replacedSongIds: Map<String, String> = emptyMap()
)

/**
 * 找出本次要加入的歌曲里，已经在歌单中存在的重复项。
 *
 * 在线歌曲按稳定 id 匹配；本地导入歌曲还会按「歌名 + 歌手」匹配，
 * 这样可以用本地文件替换歌单里同名的在线版本。
 */
internal fun findPlaylistDuplicatePairs(
    existingSongs: List<Song>,
    incomingSongs: List<Song>
): List<PlaylistDuplicatePair> {
    if (existingSongs.isEmpty() || incomingSongs.isEmpty()) return emptyList()
    return incomingSongs.mapNotNull { incoming ->
        val existing = existingSongs.firstOrNull { isDuplicateSong(it, incoming) }
        existing?.let { PlaylistDuplicatePair(incoming, it) }
    }.distinctBy { it.incoming.id }
}

/**
 * 合并一次歌单添加。
 *
 * - [replaceDuplicates] 为 false：跳过重复歌曲，只追加重名/新 id 的歌曲。
 * - 为 true：用本次歌曲替换歌单里的重复项，并删除同身份的多余重复记录。
 * - 手动加入（包含替换）的歌曲 id 会记入 manualSongIds，刷新远端歌单时不会被冲掉。
 */
internal fun mergePlaylistAdditions(
    existingSongs: List<Song>,
    manualSongIds: List<String>?,
    incomingSongs: List<Song>,
    replaceDuplicates: Boolean,
    replacedSongIds: Map<String, String>? = null
): PlaylistAddResult {
    val replacedMap = replacedSongIds.orEmpty().toMutableMap()
    if (incomingSongs.isEmpty()) {
        return PlaylistAddResult(existingSongs, manualSongIds.orEmpty(), 0, 0, 0, replacedMap)
    }

    val songs = existingSongs.toMutableList()
    val manual = manualSongIds.orEmpty().toMutableList()
    var added = 0
    var replaced = 0
    var skipped = 0

    incomingSongs.forEach { incoming ->
        val matches = songs.indices.filter { isDuplicateSong(songs[it], incoming) }
        when {
            matches.isEmpty() -> {
                songs += incoming
                if (incoming.id !in manual) manual += incoming.id
                added++
            }

            !replaceDuplicates -> skipped++

            else -> {
                val first = matches.first()
                val matchedOldIds = matches.map { songs[it].id }
                matches.drop(1).asReversed().forEach { duplicateIndex ->
                    manual.remove(songs[duplicateIndex].id)
                    songs.removeAt(duplicateIndex)
                }
                val oldId = songs[first].id
                if (oldId != incoming.id) manual.removeAll { it == oldId }
                matchedOldIds.forEach { matchedId ->
                    val inheritedKeys = replacedMap.filterValues { it == matchedId }.keys.toList()
                    if (inheritedKeys.isNotEmpty()) {
                        inheritedKeys.forEach { replacedMap[it] = incoming.id }
                    } else if (matchedId != incoming.id) {
                        replacedMap[matchedId] = incoming.id
                    }
                }
                songs[first] = incoming
                if (incoming.id !in manual) manual += incoming.id
                replaced++
            }
        }
    }

    return PlaylistAddResult(
        songs = songs,
        manualSongIds = manual.distinct(),
        added = added,
        replaced = replaced,
        skipped = skipped,
        replacedSongIds = replacedMap
    )
}

private fun isDuplicateSong(existing: Song, incoming: Song): Boolean {
    if (existing.id == incoming.id) return true
    if (!incoming.isLocalUpload) return false
    val incomingName = normalizeIdentityPart(incoming.name)
    val existingName = normalizeIdentityPart(existing.name)
    return incomingName.isNotEmpty() &&
        incomingName == existingName &&
        normalizeIdentityPart(incoming.artist) == normalizeIdentityPart(existing.artist)
}

private fun normalizeIdentityPart(raw: String): String =
    raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")