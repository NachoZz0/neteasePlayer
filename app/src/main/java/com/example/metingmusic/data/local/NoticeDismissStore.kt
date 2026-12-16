package com.example.metingmusic.data.local

import android.content.Context
import java.security.MessageDigest

/**
 * 记住用户选择「不再显示」的公告内容指纹。
 *
 * 只隐藏同一份内容；远端公告文本一旦变化，指纹不同就会重新弹出。
 */
class NoticeDismissStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isDismissed(text: String): Boolean =
        prefs.getString(KEY_FINGERPRINT, null) == noticeFingerprint(text)

    fun dismiss(text: String) {
        prefs.edit().putString(KEY_FINGERPRINT, noticeFingerprint(text)).apply()
    }

    companion object {
        private const val PREFS_NAME = "meting_notice"
        private const val KEY_FINGERPRINT = "dismissed_fingerprint"

        @Volatile
        private var instance: NoticeDismissStore? = null

        fun get(context: Context): NoticeDismissStore =
            instance ?: synchronized(this) {
                instance ?: NoticeDismissStore(context.applicationContext).also { instance = it }
            }
    }
}

internal fun noticeFingerprint(text: String): String {
    val normalized = text.replace("\r\n", "\n").replace('\r', '\n').trim()
    val digest = MessageDigest.getInstance("SHA-256")
        .digest(normalized.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte ->
        (byte.toInt() and 0xFF).toString(16).padStart(2, '0')
    }
}
