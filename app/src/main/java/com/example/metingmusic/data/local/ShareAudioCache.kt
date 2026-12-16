package com.example.metingmusic.data.local

import android.content.Context
import com.example.metingmusic.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException

/**
 * 分享音频的临时缓存目录管理。
 *
 * 与 [DownloadManager] 完全隔离：
 * - 文件存放在 `cacheDir/share_audio/`，不会写入下载库，不会出现在「下载」页面。
 * - 文件名同样采用 `歌名-歌手-歌曲id.mp3`。
 * - 超过 1 小时自动删除；进程下次冷启动时再清理遗留文件。
 * - 不在 Activity 销毁时立即删除，避免分享目标还没读完 URI 文件就消失。
 */
class ShareAudioCache(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val expiryJobs = ConcurrentHashMap<String, Job>()
    private val downloadMutex = Mutex()

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    val shareDir: File
        get() = File(appContext.cacheDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    init {
        // 冷启动时清理上次进程遗留的临时分享文件
        clearAll()
    }

    /** 若存在未过期的临时分享文件则直接返回，否则返回 null。 */
    fun getValidFile(song: Song): File? {
        cleanExpired()
        val file = DownloadManager.AUDIO_EXTENSIONS
            .asSequence()
            .map { suffix -> File(shareDir, DownloadManager.buildAudioFileName(song, suffix)) }
            .firstOrNull { it.exists() && it.length() > 0L }
            ?: return null
        return if (isExpired(file)) {
            runCatching { file.delete() }
            null
        } else {
            file
        }
    }

    /** 下载音频到临时分享目录，并安排 1 小时后自动删除。 */
    suspend fun downloadForShare(song: Song, streamUrl: String): File = downloadMutex.withLock {
        // 同一个文件可能被连续点两次分享；拿到锁后先复查，避免并发写同一个临时文件。
        getValidFile(song)?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            cleanExpired()
            val partFile = File(shareDir, DownloadManager.buildPartFileName(song.id))

            try {
                val request = Request.Builder()
                    .url(streamUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()
                val call = client.newCall(request)
                val cancellationHandle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                    if (cause is CancellationException) runCatching { call.cancel() }
                }

                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IOException("下载失败：HTTP ${response.code}")
                        }
                        val body = response.body ?: throw IOException("下载失败：响应为空")
                        body.byteStream().use { input ->
                            partFile.outputStream().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    output.write(buffer, 0, read)
                                }
                                output.flush()
                            }
                        }
                    }
                } finally {
                    cancellationHandle?.dispose()
                }

                if (!partFile.exists() || partFile.length() == 0L) {
                    throw IOException("下载失败：文件为空")
                }
                if (!DownloadManager.looksLikeAudioFile(partFile)) {
                    partFile.delete()
                    throw IOException("下载失败：拿到的不是音频文件")
                }

                val targetFile = File(
                    shareDir,
                    DownloadManager.buildAudioFileName(song, DownloadManager.detectAudioExtension(partFile))
                )
                if (targetFile.exists()) targetFile.delete()
                if (!partFile.renameTo(targetFile)) {
                    throw IOException("下载失败：无法保存临时文件")
                }
                targetFile.setLastModified(System.currentTimeMillis())
                scheduleExpiry(targetFile)
                targetFile
            } catch (e: Exception) {
                runCatching { if (partFile.exists()) partFile.delete() }
                throw e
            }
        }
    }

    /** 删除所有临时分享文件并取消定时清理任务（关闭应用时调用）。 */
    fun clearAll() {
        expiryJobs.values.forEach { it.cancel() }
        expiryJobs.clear()
        runCatching {
            shareDir.listFiles()?.forEach { it.delete() }
        }
    }

    /** 清理已过期（超过 1 小时）或残留的半成品文件。 */
    fun cleanExpired() {
        runCatching {
            shareDir.listFiles()?.forEach { file ->
                if (file.name.endsWith(PART_SUFFIX) || isExpired(file)) {
                    expiryJobs.remove(file.name)?.cancel()
                    file.delete()
                }
            }
        }
    }

    private fun isExpired(file: File): Boolean =
        System.currentTimeMillis() - file.lastModified() >= EXPIRE_MS

    private fun scheduleExpiry(file: File) {
        expiryJobs.remove(file.name)?.cancel()
        expiryJobs[file.name] = scope.launch {
            delay(EXPIRE_MS)
            runCatching { if (file.exists()) file.delete() }
            expiryJobs.remove(file.name)
        }
    }

    companion object {
        private const val DIR_NAME = "share_audio"
        private const val PART_SUFFIX = ".part"
        private const val EXPIRE_MS = 60L * 60L * 1000L // 1 小时
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        @Volatile
        private var instance: ShareAudioCache? = null

        fun get(context: Context): ShareAudioCache =
            instance ?: synchronized(this) {
                instance ?: ShareAudioCache(context.applicationContext).also { instance = it }
            }
    }
}
