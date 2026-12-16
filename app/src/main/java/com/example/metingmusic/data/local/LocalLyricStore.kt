package com.example.metingmusic.data.local

import android.content.Context
import android.net.Uri
import com.example.metingmusic.data.model.LrcParser
import com.example.metingmusic.data.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException

/**
 * 本地导入歌曲的自定义 LRC 歌词存储。
 *
 * 歌词按歌曲稳定 id 存在应用私有目录，和 Song.lrc 的网络地址互不干扰；
 * 即使歌曲被加入多个歌单或恢复到播放会话，也能共用同一份自定义歌词。
 */
class LocalLyricStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val dir = File(appContext.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun hasLyrics(songId: String): Boolean {
        val file = fileFor(songId)
        return file.exists() && file.length() > 0L
    }

    suspend fun load(songId: String): List<LyricLine>? = withContext(Dispatchers.IO) {
        val file = fileFor(songId)
        if (!file.exists()) return@withContext null
        runCatching { LrcParser.parse(file.readText(Charsets.UTF_8)) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }

    suspend fun importFrom(songId: String, uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val bytes = appContext.contentResolver.openInputStream(uri)
                ?.use { it.readBytes() }
                ?: error("无法读取所选 LRC 文件")
            if (bytes.isEmpty()) error("LRC 文件为空")
            if (bytes.size > MAX_LRC_BYTES) error("LRC 文件过大")
            val text = decodeLrcText(bytes).trimStart('\uFEFF').trim()
            val lines = LrcParser.parse(text)
            if (lines.isEmpty()) error("没有识别到带时间轴的歌词")

            val target = fileFor(songId)
            val part = File(target.parentFile, "${target.name}.part")
            part.writeText(text, Charsets.UTF_8)
            if (target.exists() && !target.delete()) {
                part.delete()
                error("无法替换已有歌词文件")
            }
            if (!part.renameTo(target)) {
                part.delete()
                error("无法保存歌词文件")
            }
            Result.success(lines.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun delete(songId: String) {
        runCatching { fileFor(songId).delete() }
    }

    private fun fileFor(songId: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(songId.toByteArray(Charsets.UTF_8))
        val hash = digest.take(16).joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.lrc")
    }

    companion object {
        private const val DIR_NAME = "local_lyrics"
        private const val MAX_LRC_BYTES = 2 * 1024 * 1024

        @Volatile
        private var instance: LocalLyricStore? = null

        fun get(context: Context): LocalLyricStore =
            instance ?: synchronized(this) {
                instance ?: LocalLyricStore(context.applicationContext).also { instance = it }
            }
    }
}

/** 兼容常见 LRC 编码：UTF-8 / UTF-16 BOM，以及中文歌词常见的 GB18030。 */
internal fun decodeLrcText(bytes: ByteArray): String {
    if (bytes.size >= 3 &&
        bytes[0] == 0xEF.toByte() &&
        bytes[1] == 0xBB.toByte() &&
        bytes[2] == 0xBF.toByte()
    ) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
    }
    if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
        return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
    }
    return try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        val fallback = runCatching { Charset.forName("GB18030") }
            .getOrElse { Charset.forName("GBK") }
        String(bytes, fallback)
    }
}