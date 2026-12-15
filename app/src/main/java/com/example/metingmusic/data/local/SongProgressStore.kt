package com.example.metingmusic.data.local

import android.content.Context

/**
 * 按歌曲保存播放进度，供设置页的「保留上次进度」使用。
 *
 * 只保存毫秒数，不保存直链或队列；数据量很小，仍沿用项目里的 SharedPreferences。
 */
class SongProgressStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun get(songId: String): Long {
        if (songId.isBlank()) return 0L
        return prefs.getLong(KEY_PREFIX + songId, 0L).coerceAtLeast(0L)
    }

    @Synchronized
    fun save(songId: String, positionMs: Long) {
        if (songId.isBlank() || positionMs <= 0L) return
        prefs.edit().putLong(KEY_PREFIX + songId, positionMs).apply()
    }

    @Synchronized
    fun remove(songId: String) {
        if (songId.isBlank()) return
        prefs.edit().remove(KEY_PREFIX + songId).apply()
    }

    @Synchronized
    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "meting_song_progress"
        private const val KEY_PREFIX = "song_"

        @Volatile
        private var instance: SongProgressStore? = null

        fun get(context: Context): SongProgressStore =
            instance ?: synchronized(this) {
                instance ?: SongProgressStore(context.applicationContext).also { instance = it }
            }
    }
}
