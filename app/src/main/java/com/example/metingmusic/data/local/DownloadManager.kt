package com.example.metingmusic.data.local

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.metingmusic.data.model.DownloadLibrary
import com.example.metingmusic.data.model.DownloadState
import com.example.metingmusic.data.model.DownloadedSong
import com.example.metingmusic.data.model.Song
import com.example.metingmusic.data.remote.MetingApi
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

/**
 * 音乐下载器。
 *
 * 设计要点：
 *
 * 1. **文件存到应用私有目录** `filesDir/downloads/`。这样不需要任何存储权限，
 *    也不用管 Android 10+ 的分区存储（Scoped Storage）适配，卸载 App 自动清理。
 *
 * 2. **不复用 ExoPlayer 的缓存**。ExoPlayer 的 `CacheDataSource` 是为「边下边播」
 *    设计的，分片存储、无法直接拿到完整文件；而用户要的是能长期离线播放的整首歌。
 *    所以这里用 OkHttp 独立流式下载到独立文件，播放时直接读本地文件。
 *
 * 3. **先下到 .part 再改名**。下载中断时磁盘上只有 `.part` 文件，
 *    不会被误认为是一个可播放的完整音频；下载成功才改成正式名并写入下载库。
 */
class DownloadManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 独立 OkHttpClient：下载走长连接，超时要比接口请求宽松得多。 */
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    private val _library = MutableStateFlow(DownloadLibrary(emptyList()))
    val library: StateFlow<DownloadLibrary> = _library.asStateFlow()

    /**
     * 每个下载任务对应的 Job。
     *
     * 取消下载会同时 cancel OkHttp Call 和协程：前者立刻关闭阻塞中的流，
     * 后者阻止后续分块继续写入。两者缺一，都可能让取消延迟到读超时才生效。
     */
    private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    private val calls = java.util.concurrent.ConcurrentHashMap<String, Call>()

    /** 下载库状态与 SharedPreferences 的所有读改写都在同一把锁内，避免并发完成时互相覆盖。 */
    private val libraryLock = Any()

    /** 下载目录，播放器读本地文件时也用它拼路径。 */
    val downloadDir: File
        get() = File(appContext.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    init {
        // 清理上次异常退出残留的半成品文件
        runCatching {
            downloadDir.listFiles { f -> f.name.endsWith(PART_SUFFIX) }?.forEach { it.delete() }
        }
        _library.value = DownloadLibrary(readLibrary())
    }

    /**
     * 下载一首歌。
     *
     * [streamUrl] 必须已经解析好的真实直链（不是 API 的 type=url 接口地址）。
     * [originPlaylistId] / [originPlaylistName] 用来在下载页按歌单归类；
     * 传 null 表示「单曲下载」。
     */
    fun download(
        song: Song,
        streamUrl: String,
        bitrate: Int,
        originPlaylistId: String? = null,
        originPlaylistName: String? = null
    ): Boolean {
        val id = song.id
        val request = runCatching {
            Request.Builder()
                .url(streamUrl)
                .header("User-Agent", USER_AGENT)
                .build()
        }.getOrElse { e ->
            setTask(id, DownloadState.Failed(e.message ?: "下载地址无效", song))
            return false
        }

        // 检查与占位必须在启动协程之前原子完成；否则快速点两次会启动两个任务写同一个 .part。
        val accepted = synchronized(libraryLock) {
            val lib = _library.value
            val current = lib.taskOf(id)
            if (current is DownloadState.Downloading ||
                current is DownloadState.Done ||
                lib.isDownloaded(id)
            ) {
                false
            } else {
                _library.value = lib.copy(
                    tasks = lib.tasks + (id to DownloadState.Downloading(0, song))
                )
                true
            }
        }
        if (!accepted) return false

        val call = client.newCall(request)
        val partFile = File(downloadDir, buildPartFileName(id))
        val job = scope.launch {
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw java.io.IOException("下载失败：HTTP ${response.code}")
                    }
                    val body = response.body
                        ?: throw java.io.IOException("下载失败：响应为空")
                    val total = body.contentLength()

                    body.byteStream().use { input ->
                        partFile.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var downloaded = 0L
                            var lastPercent = -1
                            while (true) {
                                // 每个数据块之间检查一次；阻塞中的 read 由 cancel() 关闭 Call 唤醒。
                                if (!isActive) throw CancellationException("已取消")
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read
                                if (total > 0) {
                                    val percent = ((downloaded * 100) / total).toInt()
                                    // 只在百分比变化时更新状态，避免每 64KB 就刷一次 UI
                                    if (percent != lastPercent) {
                                        lastPercent = percent
                                        setTask(id, DownloadState.Downloading(percent, song))
                                    }
                                }
                            }
                            output.flush()
                        }
                    }

                    if (!partFile.exists() || partFile.length() == 0L) {
                        throw java.io.IOException("下载失败：文件为空")
                    }

                    // 校验拿到的确实是音频，避免把错误页面存成「歌曲」
                    if (!looksLikeAudio(partFile)) {
                        partFile.delete()
                        throw java.io.IOException("下载失败：拿到的不是音频文件")
                    }

                    val finalFile = File(downloadDir, buildAudioFileName(song, detectAudioExtension(partFile)))
                    if (finalFile.exists()) finalFile.delete()
                    if (!partFile.renameTo(finalFile)) {
                        throw java.io.IOException("下载失败：无法保存文件")
                    }

                    val record = DownloadedSong(
                        song = song,
                        fileName = finalFile.name,
                        bitrate = bitrate,
                        fileSize = finalFile.length(),
                        originPlaylistId = originPlaylistId,
                        originPlaylistName = originPlaylistName
                    )
                    synchronized(libraryLock) {
                        commitRecord(record)
                    }
                }
            } catch (e: CancellationException) {
                // 用户主动取消：清掉半成品，标记为「已取消」而不是「失败」
                runCatching { if (partFile.exists()) partFile.delete() }
                // delete() 会先把 jobs[id] 移除；这种情况下不要把已删除任务重新写回来。
                if (jobs[id] === coroutineContext[Job]) {
                    setTask(id, DownloadState.Cancelled(song))
                }
                throw e
            } catch (e: Exception) {
                runCatching { if (partFile.exists()) partFile.delete() }
                // Call.cancel() 可能先让阻塞的 read 抛出 IOException；此时协程也已被取消，
                // 对用户来说仍是主动取消，不应误报为下载失败。
                if (!isActive) {
                    if (jobs[id] === coroutineContext[Job]) {
                        setTask(id, DownloadState.Cancelled(song))
                    }
                    throw CancellationException("已取消", e)
                }
                setTask(id, DownloadState.Failed(e.message ?: "下载失败", song))
            }
        }
        jobs[id] = job
        calls[id] = call
        job.invokeOnCompletion {
            jobs.remove(id, job)
            calls.remove(id, call)
        }
        return true
    }

    /**
     * 取消某一首的下载。
     *
     * 取消后状态置为 [DownloadState.Cancelled]，而不是直接删掉任务 ——
     * 批量下载里的 `awaitFinished` 正等着这个任务结束，删掉会让它永远等下去。
     */
    fun cancel(songId: String) {
        calls[songId]?.cancel()
        jobs[songId]?.cancel()
    }

    /** 取消全部正在进行的下载。 */
    fun cancelAll() {
        calls.keys.toList().forEach { calls[it]?.cancel() }
        jobs.keys.toList().forEach { jobs[it]?.cancel() }
    }

    /** 当前是否还有下载任务在跑。 */
    val hasActiveDownloads: Boolean get() = jobs.isNotEmpty()


    /** 删除一首已下载的歌（连同音频文件）。 */
    fun delete(songId: String) {
        // 顺带把任务状态清掉：可能是「下载中」被删（先取消），也可能是失败/取消的残留
        val removedCall = calls.remove(songId)
        val removedJob = jobs.remove(songId)
        removedCall?.cancel()
        removedJob?.cancel()
        synchronized(libraryLock) {
            val lib = _library.value
            val record = lib.downloadedOf(songId)
            if (record != null) {
                runCatching { File(downloadDir, record.fileName).delete() }
                if (!record.song.localId.isNullOrBlank()) {
                    runCatching {
                        record.song.pic.takeIf { it.startsWith("file:") }
                            ?.let(Uri::parse)?.path?.let(::File)?.delete()
                    }
                    LocalLyricStore.get(appContext).delete(songId)
                }
            }
            val songs = lib.songs.filterNot { it.song.id == songId }
            writeLibrary(songs)
            _library.value = lib.copy(songs = songs, tasks = lib.tasks - songId)
        }
    }

    /**
     * 把用户选择的音频复制到本地音乐库。
     *
     * 文件先落到 .part，校验确实是音频后再提取标题/歌手/内嵌封面并入库；
     * 导入后 Song.localId 负责稳定寻址，播放时直接读私有音频文件。
     */
    suspend fun importLocal(uri: Uri): Result<DownloadedSong> = withContext(Dispatchers.IO) {
        val localId = "local-${UUID.randomUUID()}"
        val partFile = File(downloadDir, buildPartFileName("upload-$localId"))
        try {
            val source = appContext.contentResolver.openInputStream(uri)
                ?: error("无法读取所选文件")
            source.use { input ->
                partFile.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            if (partFile.length() <= 0L) error("所选文件为空")
            if (!looksLikeAudioFile(partFile)) error("所选文件不是可识别的音频格式")

            val sourceName = queryDisplayName(uri)
            val metadata = extractLocalMetadata(partFile, sourceName, localId)
            val song = Song(
                name = metadata.title,
                artist = metadata.artist,
                url = "",
                pic = metadata.coverUri,
                lrc = "",
                server = "local",
                localId = localId
            )
            val finalFile = File(downloadDir, buildAudioFileName(song, detectAudioExtension(partFile)))
            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) error("无法保存导入的音频")

            val record = DownloadedSong(
                song = song,
                fileName = finalFile.name,
                bitrate = 0,
                fileSize = finalFile.length(),
                downloadedAt = System.currentTimeMillis(),
                originPlaylistId = LOCAL_UPLOAD_GROUP,
                originPlaylistName = "本地导入"
            )
            synchronized(libraryLock) { commitRecord(record) }
            Result.success(record)
        } catch (e: CancellationException) {
            runCatching { if (partFile.exists()) partFile.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { if (partFile.exists()) partFile.delete() }
            Result.failure(e)
        }
    }

    /** 已下载歌曲在本地的绝对路径；未下载返回 null。 */
    fun localPathOf(songId: String): String? {
        val record = _library.value.downloadedOf(songId) ?: return null
        val file = File(downloadDir, record.fileName)
        return if (file.exists()) file.absolutePath else null
    }

    fun isDownloaded(songId: String): Boolean = localPathOf(songId) != null

    /**
     * 清掉失败/取消任务的状态，让按钮恢复可点。
     *
     * 下载中的任务不在这里清 —— 那需要走 [cancel] 才能真正停下来。
     */
    fun clearTask(songId: String) {
        mutateLibrary {
            val task = it.taskOf(songId)
            if (task is DownloadState.Failed || task is DownloadState.Cancelled) {
                it.copy(tasks = it.tasks - songId)
            } else it
        }
    }

    /** 清掉所有失败/取消的任务状态。 */
    fun clearFinishedTasks() {
        mutateLibrary {
            it.copy(
                tasks = it.tasks.filterValues { t ->
                    t !is DownloadState.Failed && t !is DownloadState.Cancelled
                }
            )
        }
    }

    /**
     * 挂起等待某一首下载结束（成功、失败或取消）。
     *
     * 批量下载歌单时用它把并发收敛成串行 —— 一次性并发几百个连接
     * 既容易被 CDN 限速，也会让进度条乱跳。
     *
     * ⚠️ 「已取消」也算结束：否则用户取消后，批量循环会卡在这一首上永远等下去。
     */
    suspend fun awaitFinished(songId: String): DownloadState =
        library.first { lib ->
            val task = lib.taskOf(songId)
            task is DownloadState.Done ||
                task is DownloadState.Failed ||
                task is DownloadState.Cancelled
        }.taskOf(songId)

    // ------------------------------------------------------------ 内部实现

    private fun setTask(songId: String, state: DownloadState) {
        mutateLibrary { it.copy(tasks = it.tasks + (songId to state)) }
    }

    private fun mutateLibrary(block: (DownloadLibrary) -> DownloadLibrary) {
        synchronized(libraryLock) {
            _library.value = block(_library.value)
        }
    }

    /** 调用方需持有 [libraryLock]。 */
    private fun commitRecord(record: DownloadedSong) {
        val lib = _library.value
        val songs = lib.songs.filterNot { it.song.id == record.song.id } + record
        writeLibrary(songs)
        _library.value = lib.copy(
            songs = songs,
            tasks = lib.tasks + (record.song.id to DownloadState.Done(record))
        )
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index) else null
            } else null
        }
    }.getOrNull()

    private fun extractLocalMetadata(
        file: File,
        sourceName: String?,
        localId: String
    ): LocalAudioMetadata {
        val fallbackTitle = sourceName
            ?.substringBeforeLast('.', sourceName)
            ?.trim()
            .orEmpty()
            .ifBlank { "本地音乐" }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim().orEmpty().ifBlank { fallbackTitle }
            val artist = (
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                )?.trim().orEmpty().ifBlank { "未知歌手" }
            val coverBytes = retriever.embeddedPicture
                ?.takeIf { it.isNotEmpty() && it.size <= MAX_COVER_BYTES }
            LocalAudioMetadata(
                title = title,
                artist = artist,
                coverUri = coverBytes?.let { saveLocalCover(localId, it) }.orEmpty()
            )
        } catch (_: Exception) {
            LocalAudioMetadata(fallbackTitle, "未知歌手", "")
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun saveLocalCover(localId: String, bytes: ByteArray): String? = runCatching {
        val dir = File(appContext.filesDir, COVER_DIR).apply { mkdirs() }
        val file = File(dir, "${buildPartFileName(localId).removeSuffix(PART_SUFFIX)}.cover")
        file.writeBytes(bytes)
        Uri.fromFile(file).toString()
    }.getOrNull()

    /**
     * 简单判断文件是不是音频。
     *
     * 只看文件头几个字节的魔数：mp3 可能以 `ID3` 开头（带标签）或直接是帧同步 `0xFF 0xFB`；
     * flac 以 `fLaC` 开头。这样能挡住「接口返回了一段 JSON 错误信息但我们存成了 .mp3」的情况。
     */
    private fun looksLikeAudio(file: File): Boolean = looksLikeAudioFile(file)

    private fun readLibrary(): List<DownloadedSong> {
        val json = prefs.getString(KEY_LIBRARY, null) ?: return emptyList()
        val type = object : TypeToken<List<DownloadedSong>>() {}.type
        val all = runCatching { gson.fromJson<List<DownloadedSong>>(json, type) }
            .getOrNull().orEmpty()
        // 只保留文件仍然存在的记录（用户可能手动清理过目录）
        return all.filter {
            it.fileName.isNotBlank() &&
                File(it.fileName).name == it.fileName &&
                File(downloadDir, it.fileName).exists()
        }
    }

    private fun writeLibrary(list: List<DownloadedSong>) {
        prefs.edit().putString(KEY_LIBRARY, gson.toJson(list)).apply()
    }

    companion object {
        private const val PREFS_NAME = "meting_downloads"
        private const val KEY_LIBRARY = "download_library_json"
        private const val DIR_NAME = "downloads"
        private const val COVER_DIR = "local_covers"
        private const val MAX_COVER_BYTES = 8 * 1024 * 1024
        const val LOCAL_UPLOAD_GROUP = "__local_uploads__"
        private const val PART_SUFFIX = ".part"
        private const val AUDIO_SUFFIX = ".mp3"
        internal val AUDIO_EXTENSIONS = listOf(".mp3", ".aac", ".flac", ".ogg", ".m4a", ".wav")
        private const val MAX_NAME_PART_LEN = 60
        private const val MAX_ARTIST_PART_LEN = 40
        private val ILLEGAL_FILENAME_CHARS = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        /**
         * 生成下载音频文件名：`歌名-歌手-歌曲id.扩展名`。
         * 过滤路径分隔符与非法文件名字符，避免歌手名含 `/` 等符号时写文件失败。
         */
        fun buildAudioFileName(song: Song, suffix: String = AUDIO_SUFFIX): String {
            val safeName = sanitizePart(song.name, "未知歌曲", MAX_NAME_PART_LEN)
            val safeArtist = sanitizePart(song.artist, "未知歌手", MAX_ARTIST_PART_LEN)
            val safeId = sanitizePart(song.id, "0", 40)
            return "$safeName-$safeArtist-$safeId$suffix"
        }

        /** 临时文件只使用固定长度哈希，不把第三方接口返回的歌曲 id 直接拼进路径。 */
        internal fun buildPartFileName(songId: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(songId.toByteArray(Charsets.UTF_8))
            val hash = digest.take(16).joinToString("") { "%02x".format(it) }
            return "$hash$PART_SUFFIX"
        }

        private fun sanitizePart(raw: String, fallback: String, maxLen: Int): String {
            val cleaned = raw
                .replace(ILLEGAL_FILENAME_CHARS, "_")
                .trim()
                .take(maxLen)
                .trim()
            return cleaned.ifEmpty { fallback }
        }

        internal fun looksLikeAudioFile(file: File): Boolean =
            detectAudioContainer(file) != null

        /** 按文件头判断真实容器格式，避免把 FLAC / M4A 等标成 .mp3 误导分享目标。 */
        internal fun detectAudioExtension(file: File): String = when (detectAudioContainer(file)) {
            AudioContainer.AAC -> ".aac"
            AudioContainer.FLAC -> ".flac"
            AudioContainer.OGG -> ".ogg"
            AudioContainer.M4A -> ".m4a"
            AudioContainer.WAV -> ".wav"
            AudioContainer.MP3, null -> AUDIO_SUFFIX
        }

        private fun detectAudioContainer(file: File): AudioContainer? = runCatching {
            if (file.length() < 4) return@runCatching null
            val header = ByteArray(12)
            val read = file.inputStream().use { it.read(header) }
            if (read < 4) return@runCatching null
            val isId3 = header[0] == 0x49.toByte() && header[1] == 0x44.toByte() &&
                header[2] == 0x33.toByte()
            val isAdtsAac = header[0] == 0xFF.toByte() && (header[1].toInt() and 0xF6) == 0xF0
            val isMp3Frame = header[0] == 0xFF.toByte() &&
                (header[1].toInt() and 0xE0) == 0xE0 && !isAdtsAac
            val isFlac = header[0] == 0x66.toByte() && header[1] == 0x4C.toByte() &&
                header[2] == 0x61.toByte() && header[3] == 0x43.toByte()
            val isOgg = header[0] == 0x4F.toByte() && header[1] == 0x67.toByte() &&
                header[2] == 0x67.toByte() && header[3] == 0x53.toByte()
            val isM4a = read >= 8 && header[4] == 0x66.toByte() && header[5] == 0x74.toByte() &&
                header[6] == 0x79.toByte() && header[7] == 0x70.toByte()
            val isWav = read >= 12 &&
                header[0] == 0x52.toByte() && header[1] == 0x49.toByte() &&
                header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
                header[8] == 0x57.toByte() && header[9] == 0x41.toByte() &&
                header[10] == 0x56.toByte() && header[11] == 0x45.toByte()
            when {
                isId3 || isMp3Frame -> AudioContainer.MP3
                isAdtsAac -> AudioContainer.AAC
                isFlac -> AudioContainer.FLAC
                isOgg -> AudioContainer.OGG
                isM4a -> AudioContainer.M4A
                isWav -> AudioContainer.WAV
                else -> null
            }
        }.getOrNull()

        @Volatile
        private var instance: DownloadManager? = null

        fun get(context: Context): DownloadManager =
            instance ?: synchronized(this) {
                instance ?: DownloadManager(context.applicationContext).also { instance = it }
            }
    }
}

private enum class AudioContainer { MP3, AAC, FLAC, OGG, M4A, WAV }

private data class LocalAudioMetadata(
    val title: String,
    val artist: String,
    val coverUri: String
)
