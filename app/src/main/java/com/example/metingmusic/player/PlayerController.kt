package com.example.metingmusic.player

import android.content.ComponentName
import android.content.Context
import android.annotation.SuppressLint
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.metingmusic.data.local.DownloadManager
import com.example.metingmusic.data.local.LocalLyricStore
import com.example.metingmusic.data.local.AppearanceStore
import com.example.metingmusic.data.local.PlaybackSession
import com.example.metingmusic.data.local.PlaybackSessionStore
import com.example.metingmusic.data.local.ShareAudioCache
import com.example.metingmusic.data.local.SleepTimerStore
import com.example.metingmusic.data.local.SongProgressStore
import com.example.metingmusic.data.model.DownloadState
import com.example.metingmusic.data.model.LyricLine
import com.example.metingmusic.data.model.Song
import com.example.metingmusic.data.model.filterAvailableLocalSongs
import com.example.metingmusic.data.remote.MetingApi
import com.example.metingmusic.data.repository.MusicRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import com.google.common.util.concurrent.MoreExecutors
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs

/** 单首下载的等待上限；超过就跳过，避免一首卡住拖死整批。 */
private const val DOWNLOAD_ITEM_TIMEOUT_MS = 120_000L

/**
 * 播放模式。
 *
 * 顺序 / 列表循环 / 单曲循环 / 随机 —— 四种模式共用一个按钮循环切换。
 * 虽然「随机」在专业播放器里和「循环」是两个正交维度，但这里按用户要求合并成一个按钮，
 * 用一个四态枚举表达，避免出现「随机 + 单曲循环」这种点不明白的组合。
 */
enum class PlayMode(val label: String) {
    SEQUENTIAL("顺序播放"),
    LIST_LOOP("列表循环"),
    SINGLE_LOOP("单曲循环"),
    SHUFFLE("随机播放");

    /** 下一个模式（循环）。 */
    val next: PlayMode get() = entries[(ordinal + 1) % entries.size]
}

/** 定时播放（睡眠定时）的运行时状态。 */
@Immutable
data class SleepTimerState(
    val enabled: Boolean = false,
    val remainingMs: Long = 0L,
    /** 上次设置的时长，用于回填对话框。 */
    val minutes: Int = SleepTimerStore.DEFAULT_MINUTES,
    /** 到点后是否等当前歌曲播完再暂停。 */
    val finishCurrentSong: Boolean = false
) {
    /** mm:ss 形式的剩余时间；未启用时为空串。 */
    val label: String
        get() {
            if (!enabled) return ""
            val total = (remainingMs / 1000).coerceAtLeast(0L)
            return "%d:%02d".format(total / 60, total % 60)
        }
}

/**
 * 播放进度。
 *
 * 单独抽成一条流：位置每 500ms 变一次，如果和 [PlayerUiState] 混在一起，
 * 整棵 UI 树（含上千条的歌单列表）都会跟着每 500ms 重组一次，滑动必然掉帧。
 * 现在只有真正需要进度的组件（迷你条、播放页）订阅它。
 */
@Immutable
data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

/**
 * 批量下载的进度。
 *
 * 为什么不直接用「下载库里有几首在下载中」来判断？
 * 因为批量下载是「解析直链 → 下载 → 再解析下一首」的循环，
 * 解析那一小段时间里下载库是没有 Downloading 任务的 ——
 * 如果 UI 靠它来决定要不要显示「取消下载」，按钮就会一首一闪地跳，
 * 用户根本点不中。所以批量任务的存在与否必须单独记一份。
 */
@Immutable
data class BatchDownloadState(
    val running: Boolean = false,
    /** 已处理（成功或失败）的首数。 */
    val done: Int = 0,
    val total: Int = 0,
    val succeeded: Int = 0,
    val failed: Int = 0,
    /** 正在下载哪个歌单 / 单曲，用于提示文案。 */
    val label: String = ""
) {
    val fraction: Float
        get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
}

/** 播放器对外暴露的 UI 状态（不含高频变化的进度）。 */
@Immutable
data class PlayerUiState(
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val server: String = "netease",
    val bitrate: Int = 320,
    val playMode: PlayMode = PlayMode.SEQUENTIAL,
    val lyrics: List<LyricLine> = emptyList(),
    val error: String? = null,
    /** 当前播放歌曲是否已下载到本地。 */
    val isCurrentDownloaded: Boolean = false,
    val sleepTimer: SleepTimerState = SleepTimerState()
) {
    val currentSong: Song? get() = queue.getOrNull(currentIndex)
    val hasNext: Boolean get() = currentIndex in 0 until queue.lastIndex
    val hasPrevious: Boolean get() = currentIndex > 0
    val isRepeatOne: Boolean get() = playMode == PlayMode.SINGLE_LOOP
    val isShuffleOn: Boolean get() = playMode == PlayMode.SHUFFLE
}

/**
 * 播放控制中枢。
 *
 * 架构（第 6 轮重构）：
 *
 * **整个队列都作为 MediaItem 交给 ExoPlayer**，播放器的播放列表就是我们的队列。
 * 这样通知栏 / 锁屏 / 蓝牙耳机的「上一首、下一首」按钮才有意义 ——
 * Media3 把这些按钮直接映射成 `seekToNext/PreviousMediaItem()`，
 * 如果播放器里只有一首歌，这两个命令根本不可用（这正是「通知栏切不了歌」的原因）。
 *
 * 之前那套「播放器只持有当前一首 + 自己算 STATE_ENDED 决定下一首」的做法虽然能把
 * 四种模式集中在一处，但代价是牺牲了系统级控制。现在改为把模式映射到
 * Media3 原生的 [Player.setRepeatMode] / [Player.setShuffleModeEnabled]：
 *
 * | 应用模式 | repeatMode | shuffle |
 * |---|---|---|
 * | 顺序播放 | OFF | false |
 * | 列表循环 | ALL | false |
 * | 单曲循环 | ONE | false |
 * | 随机播放 | ALL | true  |
 *
 * 自动续播交给 ExoPlayer 自己完成，不再需要监听 STATE_ENDED。
 *
 * 关于「不预先解析直链」：MediaItem 的 uri 直接给 Meting 的 `type=url` 接口地址，
 * ExoPlayer 拉流时会自己跟随 302 拿到真实音频 —— 所以放进上千首也不会产生上千次解析请求。
 * 歌词仍然是「切到哪首才拉哪首」。
 */
class PlayerController(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // ---- 淡入淡出：时长由设置页决定，0 表示关闭
    var fadeInMs: Int = 200
    var fadeOutMs: Int = 200
    private var fadeJob: Job? = null
    private var pendingPauseAfterFade = false

    /** 把音量从当前值平滑推到 [target]，结束后执行 [onEnd]。 */
    private fun fadeTo(target: Float, durationMs: Int, onEnd: (() -> Unit)? = null) {
        val c = controller
        fadeJob?.cancel()
        if (c == null || durationMs <= 0) {
            c?.volume = target
            onEnd?.invoke()
            return
        }
        fadeJob = scope.launch {
            val from = c.volume
            val steps = (durationMs / 16).coerceAtLeast(1)
            for (i in 1..steps) {
                c.volume = from + (target - from) * (i.toFloat() / steps)
                delay(16L)
            }
            c.volume = target
            onEnd?.invoke()
        }
    }

    /** 任何用户切歌/重新开播动作都要取消未完成的淡出，否则旧回调会暂停新歌。 */
    private fun cancelPendingFade(restoreVolume: Boolean = true) {
        val cancelingPausedFade = pendingPauseAfterFade
        fadeJob?.cancel()
        fadeJob = null
        pendingPauseAfterFade = false
        if (restoreVolume) controller?.volume = 1f
        if (cancelingPausedFade && controller?.playWhenReady == true) {
            _state.update { it.copy(isPlaying = true) }
        }
    }
    private val repository = MusicRepository()
    private val downloadManager = DownloadManager.get(context)
    private val localLyricStore = LocalLyricStore.get(context)
    private val shareCache = ShareAudioCache.get(context)
    private val sessionStore = PlaybackSessionStore.get(context)
    private val sleepStore = SleepTimerStore.get(context)
    private val appearanceStore = AppearanceStore.get(context)
    private val songProgressStore = SongProgressStore.get(context)

    /**
     * 音乐类音频属性。
     *
     * 用 MUSIC / USAGE_MEDIA 才能让系统按「音乐」处理音频焦点（例如其他应用来电或播放时的
     * 暂停 / 压低音量策略）。真正是否接管焦点由 [applyAudioFocusSetting] 按设置决定。
     */
    private val musicAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    private val _batchDownload = MutableStateFlow(BatchDownloadState())
    val batchDownload: StateFlow<BatchDownloadState> = _batchDownload.asStateFlow()

    private var controller: MediaController? = null
    private var progressJob: Job? = null
    private var sessionJob: Job? = null
    private var sleepJob: Job? = null
    private val persistMutex = Mutex()

    /** 只有状态或播放进度确实变化时才写会话，避免暂停时仍每 3 秒序列化整条队列。 */
    private var sessionDirty = false
    private var lastPersistedPositionMs = -1L
    private var keepProgressEnabled = appearanceStore.load().keepProgress

    /** 批量下载的调度协程；取消下载时用它停掉后续解析。 */
    private var downloadAllJob: Job? = null
    private val pendingDownloadIds = ConcurrentHashMap.newKeySet<String>()

    /** 歌词解析中标记，避免快速切歌时对同一首重复发起请求。 */
    private var lyricsLoadingId: String? = null

    /** 冷启动恢复时记录的待恢复进度（毫秒），首次播放前 seek 过去。 */
    private var pendingRestorePosition: Long = 0L

    /**
     * 定时到点、且用户选了「播完当前歌曲再暂停」时置位。
     * 下一首本该自动开始时改为暂停，并清掉定时。
     */
    private var pauseAfterCurrentSong = false

    /** 控制器还没连上时先攒着播放请求，连上后立刻执行。 */
    private var pendingPlay: Pair<List<Song>, Int>? = null

    /** 上一次已知的「已下载集合」，用来发现「刚刚下载完成」的那首歌。 */
    private var knownDownloadedIds: Set<String> = emptySet()

    /**
     * 进入随机播放前的原始顺序。
     *
     * 随机模式是「真打乱队列」，队列一旦被打乱就回不去了，
     * 所以进随机时先存一份原始顺序，切回顺序播放时恢复。
     */
    private var originalQueue: List<Song>? = null

    init {
        val defaultBitrate = MetingApi.bitrateFromQuality(appearanceStore.load().audioQuality)
        _state.update { it.copy(bitrate = defaultBitrate) }
        // 回填上次的定时设置（时长 + 是否播完再停）
        _state.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    minutes = sleepStore.minutes,
                    finishCurrentSong = sleepStore.finishCurrentSong
                )
            )
        }
        restoreSession()
        connectSession()
        scope.launch {
            downloadManager.library.collect { lib ->
                val ids = lib.songs.map { it.song.id }.toSet()
                val newlyDownloaded = ids - knownDownloadedIds
                val removedDownloads = knownDownloadedIds - ids
                knownDownloadedIds = ids
                syncDownloadedFlag()
                // 下载完成 -> 换成本地文件；删除下载 -> 在线歌曲回退到流地址。
                // 本地导入歌曲由 removeSongsFromQueue 提前从队列移除，不会走到失效回退。
                if ((newlyDownloaded + removedDownloads).any { id ->
                        _state.value.queue.any { it.id == id }
                    }
                ) {
                    rebuildQueueInPlayer()
                }
            }
        }
    }

    // ------------------------------------------------------------ 会话恢复 / 持久化

    /** 从本地恢复上次的队列与播放模式（不自动播放，等用户手动点）。 */
    private fun restoreSession() {
        val rawSaved = sessionStore.load() ?: return
        val queue = rawSaved.queue.filterAvailableLocalSongs(downloadManager::isDownloaded)
        if (queue.isEmpty()) {
            sessionStore.clear()
            return
        }
        val oldIndex = rawSaved.currentIndex.coerceIn(0, rawSaved.queue.lastIndex)
        val availableBefore = rawSaved.queue.take(oldIndex).count {
            it.localId.isNullOrBlank() || downloadManager.isDownloaded(it.id)
        }
        val saved = rawSaved.copy(
            queue = queue,
            currentIndex = availableBefore.coerceIn(0, queue.lastIndex)
        )
        pendingRestorePosition = if (keepProgressEnabled) saved.positionMs else 0L
        val mode = runCatching { PlayMode.valueOf(saved.playMode) }.getOrDefault(PlayMode.SEQUENTIAL)
        _state.update {
            it.copy(
                queue = saved.queue,
                currentIndex = saved.currentIndex,
                playMode = mode,
                bitrate = saved.bitrate
            )
        }
        _progress.update { it.copy(positionMs = pendingRestorePosition) }
        lastPersistedPositionMs = pendingRestorePosition
        sessionDirty = false
    }

    /**
     * 把队列与播放模式写回磁盘。
     *
     * 用一个 debounce 循环而不是「每次状态变化就写」—— 只有 dirty 时才落盘，
     * 真正的 JSON 序列化和写盘放到 IO 线程。
     */
    private fun startSessionLoop() {
        sessionJob?.cancel()
        sessionJob = scope.launch {
            while (true) {
                delay(3_000)
                persistSession()
            }
        }
    }

    private fun persistSession(force: Boolean = false) {
        val s = _state.value
        if (s.queue.isEmpty()) return
        if (!force && !sessionDirty) return

        val c = controller
        val livePosition = (c?.currentPosition ?: _progress.value.positionMs).coerceAtLeast(0L)
        val duration = c?.duration?.coerceAtLeast(0L) ?: 0L
        val nearEnd = duration > 0L && livePosition >= duration - 5_000L
        val resumePosition = if (keepProgressEnabled && !nearEnd) livePosition else 0L
        val session = PlaybackSession(
            queue = s.queue,
            currentIndex = s.currentIndex.coerceIn(0, s.queue.lastIndex),
            positionMs = resumePosition,
            playMode = s.playMode.name,
            bitrate = s.bitrate
        )
        val progressSongId = s.currentSong?.id
        val progressToSave = if (keepProgressEnabled && !nearEnd) livePosition else 0L
        val removeFinishedProgress = keepProgressEnabled && progressSongId != null && nearEnd

        sessionDirty = false
        lastPersistedPositionMs = livePosition
        scope.launch(Dispatchers.IO) {
            persistMutex.withLock {
                sessionStore.save(session)
                if (progressSongId != null) {
                    when {
                        removeFinishedProgress -> songProgressStore.remove(progressSongId)
                        progressToSave > 0L -> songProgressStore.save(progressSongId, progressToSave)
                    }
                }
            }
        }
    }

    private fun removeStoredProgress(songId: String) {
        if (!keepProgressEnabled) return
        scope.launch(Dispatchers.IO) {
            persistMutex.withLock { songProgressStore.remove(songId) }
        }
    }

    // ------------------------------------------------------------ 连接 MediaSession

    private fun connectSession() {
        val token = SessionToken(
            context,
            ComponentName(context, PlaybackService::class.java)
        )
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener({
            controller = runCatching { future.get() }.getOrNull()
            controller?.addListener(playerListener)
            applyAudioFocusSetting()
            applyPlayMode()
            // 恢复上次队列：只灌进播放器不播放，等用户按播放键
            val s = _state.value
            if (s.queue.isNotEmpty()) {
                controller?.setMediaItems(
                    buildMediaItems(s.queue),
                    s.currentIndex.coerceIn(0, s.queue.lastIndex),
                    pendingRestorePosition
                )
                // 起始位置已经交给 setMediaItems 了，别再让进度循环重复 seek
                pendingRestorePosition = 0L
            }
            sessionDirty = false
            // 连接完成前用户就点了歌 —— 现在补上
            pendingPlay?.let { (songs, index) ->
                pendingPlay = null
                playAll(songs, index)
            }
            syncState()
            startProgressLoop()
            startSessionLoop()
        }, MoreExecutors.directExecutor())
    }

    /**
     * 按「允许与其他应用同时播放音频」设置下发音频焦点策略到播放器。
     *
     * 通过 [MediaController.setAudioAttributes] 会经 MediaSession 转交给服务里的 ExoPlayer，
     * 因此无需重启服务即可即时生效：allowConcurrent = true 时不接管焦点（可与他人混音），
     * 否则接管焦点（遵循系统音频规则）。
     */
    fun applyAudioFocusSetting() {
        val allowConcurrent = appearanceStore.load().allowConcurrentAudio
        controller?.setAudioAttributes(musicAudioAttributes, /* handleAudioFocus = */ !allowConcurrent)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) {
                // 暂停/播完时立即落一次盘，不必等 3 秒循环。
                sessionDirty = true
                persistSession()
            }
            syncState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update { it.copy(isBuffering = playbackState == Player.STATE_BUFFERING) }
            if (playbackState == Player.STATE_ENDED) {
                pauseIfFinishingCurrentSong()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId ?: return
            val previousSongId = _state.value.currentSong?.id
            if (previousSongId != null &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                // 自然播完的歌曲下次从 0 开始，而不是续播到结尾。
                removeStoredProgress(previousSongId)
            }
            if (pendingPauseAfterFade &&
                reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            ) {
                cancelPendingFade()
            }
            val queue = _state.value.queue
            val liveIndex = controller?.currentMediaItemIndex ?: -1
            val index = if (liveIndex in queue.indices && queue[liveIndex].id == id) {
                liveIndex
            } else {
                // 兼容极少数回调时序异常；正常情况下不再用 indexOfFirst，避免重复歌曲定位到第一项。
                queue.indexOfFirst { it.id == id }
            }
            if (index >= 0) {
                val song = _state.value.queue[index]
                _state.update { it.copy(currentIndex = index) }
                _progress.update { it.copy(positionMs = 0L) }
                loadLyrics(song)
            }
            sessionDirty = true
            lastPersistedPositionMs = 0L
            syncDownloadedFlag()
            syncState()

            // 定时到点且要求「播完当前歌曲再暂停」：此刻正好是那一首的结尾
            if (pauseAfterCurrentSong &&
                (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT)
            ) {
                pauseIfFinishingCurrentSong()
            }
        }

        /**
         * 某首歌放不出来时只负责「告诉用户」，**不在这里跳歌**。
         *
         * 真正的跳过逻辑在 [PlaybackService] 的 continuityListener 里 ——
         * 因为应用退到后台后 Controller 可能已经随 Activity 被回收，
         * 而服务还在放；跳过必须由服务侧兜底才能保证后台不断播。
         * 如果两边都跳，一首坏歌会被跳掉两首，所以这里只更新提示文案。
         */
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val failedName = _state.value.currentSong?.name ?: "当前歌曲"
            val willTryNext = appearanceStore.load().skipOnError && _state.value.queue.size > 1
            val message = if (willTryNext) {
                "「$failedName」无法播放，将自动尝试下一首"
            } else {
                "「$failedName」无法播放，已暂停"
            }
            _state.update { it.copy(error = message) }
        }
    }

    // ------------------------------------------------------------ 队列构建

    /**
     * 把 [songs] 转成播放器的播放列表。
     *
     * 已下载的歌直接指向本地文件（离线可听）；其余指向 Meting 的 `type=url` 接口地址，
     * 由 ExoPlayer 自己跟随 302 拿真实音频。
     */
    private fun buildMediaItems(songs: List<Song>): List<MediaItem> {
        val br = _state.value.bitrate
        return songs.map { song ->
            val localPath = downloadManager.localPathOf(song.id)
            val uri = if (localPath != null) {
                Uri.fromFile(File(localPath))
            } else {
                Uri.parse(MetingApi.streamUrl(song.url, br))
            }
            MediaItem.Builder()
                .setMediaId(song.id)
                .setUri(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(song.name)
                        .setArtist(song.artist)
                        .setArtworkUri(song.pic.takeIf { it.isNotBlank() }?.let(Uri::parse))
                        .build()
                )
                .build()
        }
    }

    /** 播放模式 -> Media3 原生 repeatMode / shuffleMode。 */
    private fun applyPlayMode() {
        val c = controller ?: return
        when (_state.value.playMode) {
            PlayMode.SEQUENTIAL -> {
                c.repeatMode = Player.REPEAT_MODE_OFF
                c.shuffleModeEnabled = false
                restoreOriginalOrderIfNeeded()
            }
            PlayMode.LIST_LOOP -> {
                c.repeatMode = Player.REPEAT_MODE_ALL
                c.shuffleModeEnabled = false
                restoreOriginalOrderIfNeeded()
            }
            PlayMode.SINGLE_LOOP -> {
                c.repeatMode = Player.REPEAT_MODE_ONE
                c.shuffleModeEnabled = false
                restoreOriginalOrderIfNeeded()
            }
            PlayMode.SHUFFLE -> {
                // 不用播放器的 shuffleModeEnabled：那只是「播完这首随机挑下一首」，
                // 队列本身没变，用户看到的列表顺序和实际播放顺序对不上。
                // 这里直接把队列打乱，之后就是普通的顺序播放。
                c.repeatMode = Player.REPEAT_MODE_ALL
                c.shuffleModeEnabled = false
                enterShuffleOrderIfNeeded()
            }
        }
    }

    /**
     * 把队列打乱一次，当前播放的歌留在最前面。
     *
     * 只有播放器里已经有内容时才动手 —— 会话刚连上时队列还没灌进去，
     * 这时打乱会和 [connectSession] 里的 setMediaItems 打架。
     */
    private fun enterShuffleOrderIfNeeded() {
        val c = controller ?: return
        if (originalQueue != null) return
        val s = _state.value
        if (c.mediaItemCount <= 1 || s.queue.size <= 1) return

        originalQueue = s.queue
        val current = s.queue.getOrNull(s.currentIndex) ?: return
        val rest = s.queue.filterIndexed { i, _ -> i != s.currentIndex }.shuffled()
        val ordered = listOf(current) + rest

        swapQueue(ordered, anchorIndex = 0)
    }

    /** 退出随机时恢复原始顺序，当前播放的歌位置跟着重算。 */
    private fun restoreOriginalOrderIfNeeded() {
        val original = originalQueue ?: return
        originalQueue = null
        val c = controller ?: return
        if (c.mediaItemCount <= 1) return

        val currentId = _state.value.currentSong?.id
        val newIndex = original.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
        swapQueue(original, anchorIndex = newIndex)
    }

    /**
     * 换掉播放器的整条队列，保持「当前这首继续播、进度不跳」。
     *
     * setMediaItems 会重建播放列表，所以要显式记住播放位置和播放状态再补回去。
     */
    private fun swapQueue(ordered: List<Song>, anchorIndex: Int) {
        val c = controller ?: return
        val wasPlaying = c.playWhenReady
        val pos = c.currentPosition.coerceAtLeast(0L)

        _state.update { it.copy(queue = ordered, currentIndex = anchorIndex) }
        c.setMediaItems(buildMediaItems(ordered), anchorIndex, pos)
        if (wasPlaying) c.play()
    }

    /** 把 [songs] 打乱，但让 [startIndex] 那首排在最前。 */
    private fun shuffledWithFirst(songs: List<Song>, startIndex: Int): List<Song> {
        if (songs.size <= 1) return songs
        val first = songs[startIndex]
        val rest = songs.filterIndexed { i, _ -> i != startIndex }.shuffled()
        return listOf(first) + rest
    }

    private fun resumePositionFor(song: Song): Long =
        if (keepProgressEnabled) songProgressStore.get(song.id) else 0L

    private fun persistBeforeQueueChange() {
        if (_state.value.queue.isNotEmpty()) {
            sessionDirty = true
            persistSession()
        }
    }

    /** 保持当前曲目与进度，重建播放列表（音质变更、某首歌刚下载完时用）。 */
    private fun rebuildQueueInPlayer() {
        val c = controller ?: return
        val s = _state.value
        if (s.queue.isEmpty()) return
        val index = s.currentIndex.coerceIn(0, s.queue.lastIndex)
        val position = c.currentPosition.coerceAtLeast(0L)
        val wasPlaying = c.playWhenReady
        c.setMediaItems(buildMediaItems(s.queue), index, position)
        c.prepare()
        if (wasPlaying) c.play()
        applyPlayMode()
    }

    // ------------------------------------------------------------ 对外操作方法

    /** 用一批歌曲替换整个播放队列，并从 [startIndex] 开始播放。 */
    fun playAll(songs: List<Song>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val c = controller
        if (c == null) {
            // 会话还没连上，先记下来，连上后立刻执行
            pendingPlay = songs to startIndex
            _state.update { it.copy(queue = songs, currentIndex = startIndex, error = null) }
            sessionDirty = true
            return
        }
        persistBeforeQueueChange()
        cancelPendingFade(restoreVolume = false)
        val start = startIndex.coerceIn(0, songs.lastIndex)
        pendingRestorePosition = 0L

        // 随机模式下「播放全部」= 打乱歌单后从头顺序播；点某首歌则那首排第一
        val ordered: List<Song>
        val index: Int
        if (_state.value.playMode == PlayMode.SHUFFLE) {
            originalQueue = songs
            ordered = shuffledWithFirst(songs, start)
            index = 0
        } else {
            originalQueue = null
            ordered = songs
            index = start
        }

        val startPosition = resumePositionFor(ordered[index])
        _state.update { it.copy(queue = ordered, currentIndex = index, error = null, isPlaying = true) }
        _progress.update { it.copy(positionMs = startPosition, durationMs = 0L) }

        c.setMediaItems(buildMediaItems(ordered), index, startPosition)
        c.prepare()
        c.volume = 0f
        c.play()
        fadeTo(1f, fadeInMs)
        applyPlayMode()
        loadLyrics(ordered[index])
        sessionDirty = true
    }

    fun playAt(index: Int) {
        val c = controller ?: return
        val song = _state.value.queue.getOrNull(index) ?: return
        persistBeforeQueueChange()
        cancelPendingFade(restoreVolume = false)
        val startPosition = resumePositionFor(song)

        // 随机模式下点列表里的某首：把它挪到最前，后面的顺序保持不变
        if (_state.value.playMode == PlayMode.SHUFFLE && index != 0) {
            val s = _state.value
            val reordered = listOf(song) + s.queue.filterIndexed { i, _ -> i != index }
            originalQueue?.let { orig ->
                // 原始顺序里也把它提到最前，退出随机时不会跳回去
                val origIndex = orig.indexOfFirst { it.id == song.id }
                if (origIndex > 0) {
                    originalQueue = listOf(song) + orig.filterIndexed { i, _ -> i != origIndex }
                }
            }
            _state.update { it.copy(queue = reordered, currentIndex = 0, error = null, isPlaying = true) }
            _progress.update { it.copy(positionMs = startPosition, durationMs = 0L) }
            c.setMediaItems(buildMediaItems(reordered), 0, startPosition)
            c.prepare()
            c.volume = 0f
            c.play()
            fadeTo(1f, fadeInMs)
            loadLyrics(song)
            sessionDirty = true
            return
        }

        _state.update { it.copy(currentIndex = index, error = null, isPlaying = true) }
        _progress.update { it.copy(positionMs = startPosition, durationMs = 0L) }
        // 播放列表和队列是一一对应的，直接按索引 seek 即可
        c.seekTo(index, startPosition)
        c.prepare()
        c.volume = 0f
        c.play()
        fadeTo(1f, fadeInMs)
        loadLyrics(song)
        sessionDirty = true
    }

    fun togglePlayPause() {
        val c = controller ?: return
        // 淡出还没结束时用户又点了一次：取消暂停，平滑回到正在播放。
        if (pendingPauseAfterFade) {
            pendingPauseAfterFade = false
            _state.update { it.copy(isPlaying = true) }
            fadeTo(1f, fadeInMs)
            return
        }
        when {
            // 淡出后再真正暂停，避免"啪"一下静音
            c.playWhenReady -> {
                pendingPauseAfterFade = true
                // 按钮立即切换为「播放」，音量淡出在后台继续完成。
                _state.update { it.copy(isPlaying = false) }
                fadeTo(0f, fadeOutMs) {
                    if (pendingPauseAfterFade && controller === c) {
                        pendingPauseAfterFade = false
                        c.pause()
                        // 恢复音量，否则下次播放会从静音开始
                        c.volume = 1f
                        sessionDirty = true
                        persistSession()
                        syncState()
                    }
                }
                syncState()
                return
            }
            // 还没准备好任何媒体 —— 重新灌一遍当前队列
            c.playbackState == Player.STATE_IDLE -> {
                val s = _state.value
                if (s.queue.isNotEmpty()) {
                    c.setMediaItems(
                        buildMediaItems(s.queue),
                        s.currentIndex.coerceIn(0, s.queue.lastIndex),
                        _progress.value.positionMs
                    )
                }
                c.prepare()
                c.volume = 0f
                c.play()
                _state.update { it.copy(isPlaying = true) }
                fadeTo(1f, fadeInMs)
            }
            // 上一首已经放完了：从 0 重新开始，而不是「继续播结尾的静音」
            c.playbackState == Player.STATE_ENDED -> {
                c.seekTo(0)
                c.volume = 0f
                c.play()
                _state.update { it.copy(isPlaying = true) }
                fadeTo(1f, fadeInMs)
            }
            else -> {
                c.volume = 0f
                c.play()
                _state.update { it.copy(isPlaying = true) }
                fadeTo(1f, fadeInMs)
            }
        }
        syncState()
    }

    /**
     * 播放下一首。
     *
     * 委托给播放器自身的 [Player.seekToNextMediaItem] —— 随机模式下它会按 shuffle 顺序走，
     * 列表循环到队尾会自动绕回第一首。这同时也保证了通知栏按钮走的是同一条逻辑。
     */
    fun next() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        cancelPendingFade()
        sessionDirty = true
        persistSession()
        when {
            // 单曲循环下点「下一首」= 重播当前曲（保持与旧版一致）
            _state.value.playMode == PlayMode.SINGLE_LOOP -> replayCurrent()
            c.hasNextMediaItem() -> c.seekToNextMediaItem()
            else -> replayCurrent()
        }
    }

    /**
     * 播放上一首。
     *
     * 「已播过 3 秒先回到本曲开头」这条规则保留 —— 这是主流播放器的通用手感。
     */
    fun previous() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return
        cancelPendingFade()
        sessionDirty = true
        persistSession()
        when {
            c.currentPosition > 3_000 -> c.seekTo(0)
            c.hasPreviousMediaItem() -> c.seekToPreviousMediaItem()
            else -> c.seekTo(0)
        }
    }

    /** 回到当前曲开头重播。 */
    private fun replayCurrent() {
        val c = controller ?: return
        c.seekTo(0)
        c.play()
        _state.update { it.copy(isPlaying = true) }
    }

    /** 点击播放队列里的某一项。 */
    fun playQueueItem(index: Int) = playAt(index)

    /** 队列编辑：移除非当前项。当前曲不在此处删除，避免正在播放时出现无提示跳歌。 */
    fun removeQueueItem(index: Int) {
        val c = controller ?: return
        val s = _state.value
        if (index !in s.queue.indices || index == s.currentIndex || c.mediaItemCount <= 1) return
        val removed = s.queue[index]
        c.removeMediaItem(index)
        val queue = s.queue.toMutableList().apply { removeAt(index) }
        val newIndex = (if (index < s.currentIndex) s.currentIndex - 1 else s.currentIndex)
            .coerceIn(0, queue.lastIndex)
        _state.update { it.copy(queue = queue, currentIndex = newIndex) }
        if (originalQueue != null) {
            originalQueue = originalQueue?.filterNot { it.id == removed.id }
        }
        sessionDirty = true
        persistSession()
    }

    /** 队列编辑：把 [from] 移到 [to]，保持当前播放的歌曲不中断。 */
    fun moveQueueItem(from: Int, to: Int) {
        val c = controller ?: return
        val s = _state.value
        if (from !in s.queue.indices || to !in s.queue.indices || from == to) return
        val queue = s.queue.toMutableList().apply {
            val moved = removeAt(from)
            add(to, moved)
        }
        c.moveMediaItem(from, to)
        val newIndex = when {
            s.currentIndex == from -> to
            from < s.currentIndex && to >= s.currentIndex -> s.currentIndex - 1
            from > s.currentIndex && to <= s.currentIndex -> s.currentIndex + 1
            else -> s.currentIndex
        }.coerceIn(0, queue.lastIndex)
        _state.update { it.copy(queue = queue, currentIndex = newIndex) }
        sessionDirty = true
        persistSession()
    }

    /** 队列编辑：把指定歌曲移到当前歌曲之后。 */
    fun playNextInQueue(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices || index == s.currentIndex) return
        val target = (s.currentIndex + 1).coerceIn(0, s.queue.lastIndex)
        moveQueueItem(index, target)
    }

    /**
     * 本地导入文件被删除后，把所有同 id 项从当前队列和会话中移除。
     *
     * - 删的不是当前曲：保持当前曲和播放进度，只把列表重建为剩余项。
     * - 删的是当前曲：跳到原顺序里的下一首并暂停，避免立即访问已经不存在的文件。
     * - 队列删空：停止播放并清掉会话，冷启动不会再恢复出失效歌曲。
     */
    fun removeSongsFromQueue(songIds: Set<String>) {
        if (songIds.isEmpty()) return
        val s = _state.value
        if (s.queue.none { it.id in songIds }) return

        val currentSong = s.currentSong
        val currentRemoved = currentSong?.id in songIds
        val remaining = s.queue.filterNot { it.id in songIds }
        originalQueue = originalQueue?.filterNot { it.id in songIds }
        pendingPlay = pendingPlay?.let { (songs, index) ->
            val filtered = songs.filterNot { it.id in songIds }
            if (filtered.isEmpty()) {
                null
            } else {
                val anchorId = songs.getOrNull(index)?.id
                filtered to filtered.indexOfFirst { it.id == anchorId }.coerceAtLeast(0)
            }
        }
        scope.launch(Dispatchers.IO) {
            persistMutex.withLock { songIds.forEach(songProgressStore::remove) }
        }

        if (remaining.isEmpty()) {
            cancelPendingFade(restoreVolume = false)
            controller?.stop()
            controller?.clearMediaItems()
            _state.update {
                it.copy(
                    queue = emptyList(),
                    currentIndex = -1,
                    isPlaying = false,
                    isBuffering = false,
                    lyrics = emptyList(),
                    error = null
                )
            }
            _progress.update { PlaybackProgress() }
            sessionStore.clear()
            sessionDirty = false
            syncDownloadedFlag()
            return
        }

        val nextId = when {
            !currentRemoved -> currentSong?.id
            else -> s.queue.drop(s.currentIndex + 1).firstOrNull { it.id !in songIds }?.id
                ?: s.queue.take(s.currentIndex).firstOrNull { it.id !in songIds }?.id
        }
        val newIndex = remaining.indexOfFirst { it.id == nextId }.coerceAtLeast(0)
        val c = controller
        if (c == null) {
            _state.update {
                it.copy(queue = remaining, currentIndex = newIndex, lyrics = emptyList(), error = null)
            }
            sessionDirty = true
            return
        }

        if (currentRemoved) {
            cancelPendingFade(restoreVolume = false)
            c.pause()
            c.setMediaItems(buildMediaItems(remaining), newIndex, 0L)
            c.prepare()
            c.volume = 1f
            _state.update {
                it.copy(
                    queue = remaining,
                    currentIndex = newIndex,
                    isPlaying = false,
                    isBuffering = false,
                    lyrics = emptyList(),
                    error = null
                )
            }
            _progress.update { PlaybackProgress() }
            loadLyrics(remaining[newIndex])
        } else {
            val position = c.currentPosition.coerceAtLeast(0L)
            val wasPlaying = c.playWhenReady || s.isPlaying
            _state.update { it.copy(queue = remaining, currentIndex = newIndex, error = null) }
            c.setMediaItems(buildMediaItems(remaining), newIndex, position)
            c.prepare()
            if (wasPlaying) c.play()
        }
        sessionDirty = true
        persistSession()
    }

    /** 切换播放模式，返回新模式 —— 调用方用它来弹提示。 */
    fun cyclePlayMode(): PlayMode {
        val next = _state.value.playMode.next
        _state.update { it.copy(playMode = next) }
        sessionDirty = true
        applyPlayMode()
        return next
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        _progress.update { it.copy(positionMs = ms) }
        sessionDirty = true
        persistSession()
    }

    fun setBitrate(br: Int) {
        val quality = MetingApi.qualityFromBitrate(br)
        val appearance = appearanceStore.load()
        if (appearance.audioQuality != quality) {
            appearanceStore.save(appearance.copy(audioQuality = quality))
        }
        if (_state.value.bitrate == br) return
        _state.update { it.copy(bitrate = br) }
        sessionDirty = true
        // 音质是拼在 URL 里的，必须重建播放列表才能生效（保持当前曲目与进度）
        rebuildQueueInPlayer()
    }

    /** 与设置页「保留上次进度」保持同步；关闭时同时清掉历史进度。 */
    fun setKeepProgressEnabled(enabled: Boolean) {
        keepProgressEnabled = enabled
        if (enabled) {
            sessionDirty = true
            persistSession()
        } else {
            songProgressStore.clear()
            sessionDirty = true
            persistSession()
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // ------------------------------------------------------------ 歌词

    /**
     * 拉取歌词。
     *
     * 歌词不在音频里，必须单独请求；切到哪首拉哪首，失败就留空不影响播放。
     * 已下载的歌同样要拉（音频是离线的，歌词不是）。
     */
    private fun loadLyrics(song: Song) {
        if (lyricsLoadingId == song.id) return
        lyricsLoadingId = song.id
        scope.launch {
            val lyrics = if (song.isLocalUpload) {
                localLyricStore.load(song.id).orEmpty()
            } else {
                repository.lyricsOnly(song)
            }
            if (_state.value.currentSong?.id == song.id) {
                _state.update { it.copy(lyrics = lyrics) }
            }
            if (lyricsLoadingId == song.id) lyricsLoadingId = null
        }
    }

    /** 为本地导入歌曲设置自定义 LRC 文件；成功后立即刷新当前播放歌词。 */
    fun importLocalLyrics(song: Song, uri: Uri, onFinished: (Result<Int>) -> Unit) {
        if (!song.isLocalUpload) {
            onFinished(Result.failure(IllegalArgumentException("仅本地导入歌曲支持自定义歌词")))
            return
        }
        scope.launch {
            val result = localLyricStore.importFrom(song.id, uri)
            result.onSuccess {
                if (_state.value.currentSong?.id == song.id) {
                    lyricsLoadingId = null
                    loadLyrics(song)
                }
            }
            onFinished(result)
        }
    }

    // ------------------------------------------------------------ 定时播放

    /**
     * 开启定时播放。
     *
     * @param minutes 倒计时时长（分钟）
     * @param finishCurrentSong 到点后是否等当前歌曲播完再暂停
     */
    fun startSleepTimer(minutes: Int, finishCurrentSong: Boolean) {
        val safeMinutes = minutes.coerceIn(1, 600)
        sleepStore.minutes = safeMinutes
        sleepStore.finishCurrentSong = finishCurrentSong
        pauseAfterCurrentSong = false

        sleepJob?.cancel()
        _state.update {
            it.copy(
                sleepTimer = SleepTimerState(
                    enabled = true,
                    remainingMs = safeMinutes * 60_000L,
                    minutes = safeMinutes,
                    finishCurrentSong = finishCurrentSong
                )
            )
        }

        sleepJob = scope.launch {
            val total = safeMinutes * 60_000L
            val deadline = android.os.SystemClock.elapsedRealtime() + total
            while (true) {
                delay(1_000)
                val remaining = (deadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                _state.update { it.copy(sleepTimer = it.sleepTimer.copy(remainingMs = remaining)) }
                if (remaining == 0L) break
            }
            // 时间到
            val finish = _state.value.sleepTimer.finishCurrentSong
            val player = controller
            if (finish && player?.playWhenReady == true && player.playbackState != Player.STATE_ENDED) {
                // 标记一下，等这首自然结束/单曲循环重播时在监听器里暂停。
                pauseAfterCurrentSong = true
            } else {
                player?.pause()
                cancelSleepTimer()
            }
            syncState()
        }
    }

    /** 当前歌曲自然播放完（含顺序末曲、单曲循环）后执行睡眠定时暂停。 */
    private fun pauseIfFinishingCurrentSong() {
        if (!pauseAfterCurrentSong) return
        pauseAfterCurrentSong = false
        pendingPauseAfterFade = false
        controller?.run {
            pause()
            volume = 1f
        }
        cancelSleepTimer()
        syncState()
    }

    /** 关闭定时播放。 */
    fun cancelSleepTimer() {
        sleepJob?.cancel()
        sleepJob = null
        pauseAfterCurrentSong = false
        _state.update {
            it.copy(sleepTimer = it.sleepTimer.copy(enabled = false, remainingMs = 0L))
        }
    }

    /** 只更新偏好（用于对话框里改设置但还没开始计时）。 */
    fun updateSleepTimerPrefs(minutes: Int, finishCurrentSong: Boolean) {
        val safe = minutes.coerceIn(1, 600)
        sleepStore.minutes = safe
        sleepStore.finishCurrentSong = finishCurrentSong
        _state.update {
            it.copy(
                sleepTimer = it.sleepTimer.copy(
                    minutes = safe,
                    finishCurrentSong = finishCurrentSong
                )
            )
        }
    }

    // ------------------------------------------------------------ 下载

    /** 下载当前播放的歌曲。 */
    /** 已下载歌曲的本地文件绝对路径；没下载过返回 null。供「分享音频文件」用。 */
    fun localAudioPath(songId: String): String? = downloadManager.localPathOf(songId)

    /**
     * 准备要分享的音频文件。
     * - 若已永久下载到本地，直接复用该文件。
     * - 否则下载到临时分享缓存（不进入「下载」列表，1 小时或下次冷启动时自动清理）。
     */
    suspend fun prepareShareAudio(song: Song): Result<File> {
        downloadManager.localPathOf(song.id)?.let { path ->
            return Result.success(File(path))
        }
        shareCache.getValidFile(song)?.let { cached ->
            return Result.success(cached)
        }
        val stream = repository.resolveAudioUrl(song, _state.value.bitrate)
            .getOrElse { return Result.failure(it) }
        return try {
            Result.success(shareCache.downloadForShare(song, stream))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun downloadCurrent(): Boolean = _state.value.currentSong?.let(::download) ?: false

    /**
     * 下载指定歌曲。
     *
     * 下载需要「真实直链」，而播放列表里存的是 302 端点，所以这里单独解析一次。
     * 失败时写进 [PlayerUiState.error] 由 UI 提示。
     *
     * [originPlaylistId] / [originPlaylistName] 标记来源歌单 ——
     * 从歌单页里点的下载要归到那个歌单分组，而不是「单曲」。
     */
    fun download(
        song: Song,
        originPlaylistId: String? = null,
        originPlaylistName: String? = null
    ): Boolean {
        if (downloadManager.isDownloaded(song.id)) {
            _state.update { it.copy(error = "「${song.name}」已经下载过了") }
            return false
        }
        if (downloadManager.library.value.taskOf(song.id) is DownloadState.Downloading) {
            _state.update { it.copy(error = "「${song.name}」正在下载中") }
            return false
        }
        if (!pendingDownloadIds.add(song.id)) {
            _state.update { it.copy(error = "「${song.name}」正在准备下载") }
            return false
        }
        val bitrate = _state.value.bitrate
        scope.launch {
            try {
                repository.resolveAudioUrl(song, bitrate)
                    .onSuccess { stream ->
                        downloadManager.download(
                            song = song,
                            streamUrl = stream,
                            bitrate = bitrate,
                            originPlaylistId = originPlaylistId,
                            originPlaylistName = originPlaylistName
                        )
                    }
                    .onFailure { e ->
                        _state.update { it.copy(error = e.message ?: "无法下载：解析失败") }
                    }
            } finally {
                pendingDownloadIds.remove(song.id)
            }
        }
        return true
    }

    /**
     * 批量下载整个歌单。
     *
     * 串行逐首解析 + 下载：并发下载会同时打开大量连接，容易被 CDN 限速或封禁，
     * 而且下载器本身也会对同一首歌去重，串行反而更稳。
     *
     * 进度写进 [batchDownload]，下载完成的歌会陆续出现在「我的下载」列表里。
     * 中途可以用 [cancelDownloadAll] 停掉。
     */
    fun downloadAll(
        songs: List<Song>,
        label: String = "",
        playlistId: String? = null,
        onProgress: (done: Int, total: Int, succeeded: Int, failed: Int) -> Unit =
            { _, _, _, _ -> }
    ) {
        if (songs.isEmpty()) return
        downloadAllJob?.cancel()
        _batchDownload.value = BatchDownloadState(running = true, label = label)

        downloadAllJob = scope.launch {
            val pending = songs.filterNot { downloadManager.isDownloaded(it.id) }
            val total = pending.size
            if (total == 0) {
                _batchDownload.value = BatchDownloadState()
                _state.update { it.copy(error = "这些歌都已经下载过了") }
                return@launch
            }
            _batchDownload.update { it.copy(done = 0, total = total) }

            var succeeded = 0
            var failed = 0
            pending.forEachIndexed { i, song ->
                // 用户中途点了取消 —— 立刻停手，不再解析后续的歌
                if (!isActive) return@launch
                val bitrate = _state.value.bitrate
                var itemSucceeded = false
                repository.resolveAudioUrl(song, bitrate).onSuccess { stream ->
                    downloadManager.download(
                        song = song,
                        streamUrl = stream,
                        bitrate = bitrate,
                        // 记下来源歌单，下载页才能按歌单分组
                        originPlaylistId = playlistId,
                        originPlaylistName = label.ifBlank { null }
                    )
                    // 等这一首真正落盘，把并发收敛成串行。
                    // 加超时是因为：万一某个下载卡住不动，不能让整批永远停在这一首上。
                    val currentTask = downloadManager.library.value.taskOf(song.id)
                    if (currentTask is DownloadState.Downloading) {
                        val finished = withTimeoutOrNull(DOWNLOAD_ITEM_TIMEOUT_MS) {
                            downloadManager.awaitFinished(song.id)
                        }
                        itemSucceeded = finished is DownloadState.Done ||
                            downloadManager.isDownloaded(song.id)
                    } else {
                        itemSucceeded = currentTask is DownloadState.Done ||
                            downloadManager.isDownloaded(song.id)
                    }
                }
                if (itemSucceeded) succeeded++ else failed++
                _batchDownload.update {
                    it.copy(done = i + 1, succeeded = succeeded, failed = failed)
                }
                onProgress(i + 1, total, succeeded, failed)
            }
            _batchDownload.value = BatchDownloadState()
            downloadAllJob = null
        }
    }

    /**
     * 取消批量下载。
     *
     * 两件事都要做：取消外层的调度协程（不再解析后续歌曲），
     * 以及取消下载器里正在传输的那一首（真正断开网络连接）。
     */
    fun cancelDownloadAll() {
        downloadAllJob?.cancel()
        downloadAllJob = null
        downloadManager.cancelAll()
        _batchDownload.value = BatchDownloadState()
    }

    /** 取消单首下载。 */
    fun cancelDownload(songId: String) = downloadManager.cancel(songId)

    /** 清掉失败/取消的任务标记。 */
    fun clearFinishedDownloads() = downloadManager.clearFinishedTasks()

    val downloads get() = downloadManager.library

    fun isDownloaded(songId: String): Boolean = downloadManager.isDownloaded(songId)

    /** 是否是用户导入的本地音频（而不是在线歌曲下载下来的副本）。 */
    fun isLocalDownload(songId: String): Boolean =
        !downloadManager.library.value.downloadedOf(songId)?.song?.localId.isNullOrBlank()

    fun deleteDownload(songId: String) = downloadManager.delete(songId)

    /** 把用户选择的本地音频复制到本地音乐库；回调参数为成功/失败首数。 */
    fun importLocalMusic(
        uris: List<Uri>,
        onFinished: (succeeded: Int, failed: Int) -> Unit
    ) {
        if (uris.isEmpty()) return
        scope.launch {
            var succeeded = 0
            var failed = 0
            uris.forEach { uri ->
                downloadManager.importLocal(uri)
                    .onSuccess { succeeded++ }
                    .onFailure { failed++ }
            }
            onFinished(succeeded, failed)
        }
    }

    /**
     * 批量删除下载。
     *
     * 只删「已经下完」的那些 —— 正在下载的交给 [cancelDownload]，
     * 否则会出现「文件删了但下载协程还在往里写」的竞态。
     */
    fun deleteDownloads(songIds: Collection<String>) {
        songIds.forEach { id ->
            val task = downloadManager.library.value.taskOf(id)
            if (task is DownloadState.Downloading) {
                downloadManager.cancel(id)
            } else {
                downloadManager.delete(id)
            }
        }
    }

    private fun syncDownloadedFlag() {
        val song = _state.value.currentSong
        val downloaded = song != null && downloadManager.isDownloaded(song.id)
        if (_state.value.isCurrentDownloaded != downloaded) {
            _state.update { it.copy(isCurrentDownloaded = downloaded) }
        }
    }

    // ------------------------------------------------------------ 内部实现

    private fun syncState() {
        val c = controller ?: return
        _state.update {
            it.copy(
                isPlaying = c.isPlaying,
                isBuffering = c.playbackState == Player.STATE_BUFFERING
            )
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (true) {
                controller?.let { c ->
                    val position = c.currentPosition.coerceAtLeast(0L)
                    val duration = c.duration.coerceAtLeast(0L)
                    _progress.update {
                        it.copy(
                            positionMs = position,
                            durationMs = duration
                        )
                    }
                    val nearEnd = duration > 0L && position >= duration - 5_000L
                    if (keepProgressEnabled && c.isPlaying && !nearEnd &&
                        abs(position - lastPersistedPositionMs) >= 1_000L
                    ) {
                        sessionDirty = true
                    }
                }
                delay(500)
            }
        }
    }

    fun release() {
        // 退场前把当前进度落盘，下次冷启动能续上
        sessionDirty = true
        persistSession(force = true)
        progressJob?.cancel()
        sessionJob?.cancel()
        sleepJob?.cancel()
        downloadAllJob?.cancel()
        _batchDownload.value = BatchDownloadState()
        controller?.removeListener(playerListener)
        controller?.release()
        controller = null
    }
}

/** 供 UI 层构建播放器实例用的工厂，保证 Context 只被持有在 Application 层。 */
@SuppressLint("StaticFieldLeak")
object PlayerHolder {
    @Volatile
    private var instance: PlayerController? = null

    fun get(context: Context): PlayerController =
        instance ?: synchronized(this) {
            instance ?: PlayerController(context.applicationContext).also { instance = it }
        }
}
