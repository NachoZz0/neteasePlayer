package com.example.metingmusic

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.metingmusic.data.local.DisclaimerStore
import com.example.metingmusic.data.local.NoticeDismissStore
import com.example.metingmusic.data.local.PlaylistDuplicatePair
import com.example.metingmusic.data.local.SavedPlaylist
import com.example.metingmusic.data.model.DownloadState
import com.example.metingmusic.data.model.Song
import com.example.metingmusic.data.remote.NoticeApi
import com.example.metingmusic.player.PlaybackProgress
import com.example.metingmusic.player.PlayerHolder
import com.example.metingmusic.player.PlayerUiState
import com.example.metingmusic.ui.common.DisclaimerDialog
import com.example.metingmusic.ui.common.NoticeDialog
import com.example.metingmusic.ui.common.ToastMessage
import com.example.metingmusic.ui.common.ToastOverlay
import com.example.metingmusic.ui.common.icon
import com.example.metingmusic.ui.download.DownloadScreen
import com.example.metingmusic.ui.player.PlayerMenuSheet
import com.example.metingmusic.ui.player.PlayerScreen
import com.example.metingmusic.ui.player.QueueBottomSheet
import com.example.metingmusic.ui.player.SleepTimerDialog
import com.example.metingmusic.ui.playlist.PlaylistImportScreen
import com.example.metingmusic.ui.playlist.SharePlaylistDialog
import com.example.metingmusic.ui.search.SearchScreen
import com.example.metingmusic.ui.search.SearchViewModel
import com.example.metingmusic.ui.theme.AdaptiveGlassMenuHost
import com.example.metingmusic.ui.theme.AppBackground
import com.example.metingmusic.ui.theme.MetingMusicTheme
import kotlinx.coroutines.flow.StateFlow
import com.example.metingmusic.ui.playlist.AddToPlaylistDialog
import com.example.metingmusic.ui.playlist.DuplicateSongsToPlaylistDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.example.metingmusic.data.local.Appearance
import com.example.metingmusic.data.local.BottomBarStyle
import com.example.metingmusic.data.local.AppearanceStore
import com.example.metingmusic.ui.settings.SettingsScreen
import com.example.metingmusic.ui.theme.BackgroundImage
import com.example.metingmusic.ui.theme.extractAccentColor
import com.example.metingmusic.ui.theme.FrostedBackdrop
import com.example.metingmusic.ui.theme.LocalFrosting
import com.example.metingmusic.ui.theme.supportsRealBlur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.draw.shadow
import com.example.metingmusic.ui.theme.clickableNoRipple
import androidx.compose.runtime.rememberCoroutineScope
import com.example.metingmusic.data.remote.ReleaseInfo
import com.example.metingmusic.data.remote.UpdateApi
import com.example.metingmusic.data.remote.findUpdate
import com.example.metingmusic.ui.settings.UpdateDialog
import com.example.metingmusic.ui.settings.UpdateUiState
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import android.content.Intent
import android.net.Uri
import com.example.metingmusic.data.remote.ApkInstaller
import com.example.metingmusic.data.remote.MetingApi
import com.example.metingmusic.ui.settings.ApkDownloadState
import java.io.File
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.example.metingmusic.ui.theme.FrostedContentBackdrop
import com.example.metingmusic.ui.theme.LiquidGlassCapsuleShape
import com.example.metingmusic.ui.theme.LiquidGlassPanel
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.luminance
import com.example.metingmusic.ui.theme.rememberGlassSupported
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.border
import androidx.core.content.FileProvider
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import com.example.metingmusic.ui.theme.ThemeReveal
import com.example.metingmusic.ui.theme.ThemeRevealOverlay
import com.example.metingmusic.ui.theme.animationsEnabled
import com.example.metingmusic.ui.theme.captureWindow
import com.example.metingmusic.data.local.ThemeMode
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

import androidx.compose.animation.core.EaseOut
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.example.metingmusic.ui.theme.LiquidDragAnimation
import com.example.metingmusic.ui.theme.LiquidGlassSelectionBackdrop
import com.example.metingmusic.ui.theme.LiquidGlassSelectionMaterial
import com.example.metingmusic.ui.theme.LiquidInteractiveHighlight
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlin.math.abs
import kotlin.math.sign

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { /* 用户拒绝也没关系，播放功能不受影响，只是没有通知栏控制卡片 */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        setContent {
            val appContext = applicationContext
            val appearanceStore = remember { AppearanceStore.get(appContext) }
            var appearance by remember { mutableStateOf(appearanceStore.load()) }

            // 背景图变了就重算一次取色（没有背景图则为 null）
            val extractedAccent = remember(appearance.backgroundPath) {
                BackgroundImage.load(appearance.backgroundPath)?.let { extractAccentColor(it) }
            }

            // 开了「从背景图取色」就自动跟随；关掉后保留当前颜色，用户可以自己改
            LaunchedEffect(appearance.accentFromBackground, extractedAccent) {
                if (appearance.accentFromBackground &&
                    extractedAccent != null &&
                    appearance.accentColor != extractedAccent
                ) {
                    appearance = appearance.copy(accentColor = extractedAccent)
                    appearanceStore.save(appearance)
                }
            }

            val pickBackground = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    val path = BackgroundImage.importFrom(appContext, uri)
                    if (path != null) {
                        appearance = appearance.copy(backgroundPath = path)
                        appearanceStore.save(appearance)
                    }
                }
            }

            val updateAppearance: (Appearance) -> Unit = { new ->
                appearance = new
                appearanceStore.save(new)
            }

            // 圆形揭示：切换主题时先截旧主题的图，切完再在图上挖洞露出新主题
            var themeReveal by remember { mutableStateOf<ThemeReveal?>(null) }
            val switchTheme: (ThemeMode, Offset) -> Unit = { mode, center ->
                if (mode == appearance.themeMode) {
                    // 点的是当前选项，什么都不用做
                } else if (!animationsEnabled(appContext)) {
                    // 系统关掉了动画，直接切
                    updateAppearance(appearance.copy(themeMode = mode))
                } else {
                    captureWindow(this@MainActivity) { bitmap ->
                        updateAppearance(appearance.copy(themeMode = mode))
                        if (bitmap != null) {
                            themeReveal = ThemeReveal(bitmap, center)
                        }
                    }
                }
            }

            val adaptiveGlassSupported = rememberGlassSupported()
            MetingMusicTheme(appearance = appearance) {
              AdaptiveGlassMenuHost(
                  enabled = appearance.adaptiveGlassMenus && adaptiveGlassSupported
              ) {
              Box(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MusicApp(
                        appearance = appearance,
                        onAppearanceChange = updateAppearance,
                        extractedAccent = extractedAccent,
                        onPickBackground = {
                            pickBackground.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onThemeSwitch = switchTheme
                    )
                }
                themeReveal?.let { r ->
                    ThemeRevealOverlay(reveal = r, onDone = { themeReveal = null })
                }
            }
              }
        }
    }
    }

    /** Android 13+ 展示媒体通知需要用户授权。 */
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

}

private data class PendingPlaylistAdd(
    val playlistId: String,
    val playlistName: String,
    val songs: List<Song>,
    val duplicates: List<PlaylistDuplicatePair>
)

private fun batchCompletionMessage(label: String, succeeded: Int, failed: Int): String {
    val target = label.ifBlank { "下载任务" }
    return when {
        failed == 0 -> "「$target」已下载 $succeeded 首"
        succeeded == 0 -> "「$target」下载失败 $failed 首"
        else -> "「$target」完成：成功 $succeeded 首，失败 $failed 首"
    }
}

/** 底部导航的三个主页面。 */
private enum class MainTab(val label: String) {
    Search("搜索"),
    Playlist("歌单"),
    Download("下载"),
    Settings("设置")
}

@Composable
private fun MusicApp(
    appearance: Appearance,
    onAppearanceChange: (Appearance) -> Unit,
    extractedAccent: Int?,
    onPickBackground: () -> Unit,
    /** 切换深浅色：带上点击位置，用于圆形揭示动画。 */
    onThemeSwitch: (ThemeMode, Offset) -> Unit
) {
    val context = LocalContext.current
    val glassSupported = rememberGlassSupported()
    val controller = remember { PlayerHolder.get(context) }
    val searchViewModel: SearchViewModel = viewModel()
    val disclaimerStore = remember { DisclaimerStore.get(context) }
    val noticeDismissStore = remember { NoticeDismissStore.get(context) }

    // 免责声明：同意过就不再弹
    var agreed by remember { mutableStateOf(disclaimerStore.hasAgreed) }

    // 启动公告：每次启动拉一次；拉不到（断网 / 内容为空）就静默不弹。
    // 用户选择「不再提示」后只隐藏相同内容，远端公告更新会自动重新弹出。
    val noticeApi = remember { NoticeApi() }
    var noticeText by remember { mutableStateOf<String?>(null) }
    var noticeDismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        noticeText = noticeApi.fetch()?.takeUnless(noticeDismissStore::isDismissed)
    }

    val state by controller.state.collectAsStateWithLifecycle()

    // 淡入淡出时长：设置一变就同步给播放器
    LaunchedEffect(appearance.fadeEnabled, appearance.fadeInMs, appearance.fadeOutMs) {
        // 总开关关掉时把时长归零，控制器那边就不用再判一次
        controller.fadeInMs = if (appearance.fadeEnabled) appearance.fadeInMs else 0
        controller.fadeOutMs = if (appearance.fadeEnabled) appearance.fadeOutMs else 0
    }
    // 「允许与其他应用同时播放音频」：切换后立即把音频焦点策略下发给播放器
    LaunchedEffect(appearance.allowConcurrentAudio) {
        controller.applyAudioFocusSetting()
    }
    val importState by searchViewModel.playlistState.collectAsStateWithLifecycle()
    val savedPlaylists by searchViewModel.savedPlaylists.collectAsStateWithLifecycle()
    val downloads by controller.downloads.collectAsStateWithLifecycle()
    val batchDownload by controller.batchDownload.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showPlayer by remember { mutableStateOf(false) }

    // 歌词 / 封面 视图：本次运行内保留（关掉播放页再打开还是上次那个），
    // 重启应用后回到设置里的默认值
    var coverMode by remember {
        mutableStateOf(appearance.defaultPlayerView == "cover")
    }
    // 封面锁定：同样放在会话级，关掉播放页再打开仍然锁着
    var coverLocked by remember { mutableStateOf(false) }

    // 打开播放页时先收掉输入法并清焦点。
    // 否则从歌单搜索框直接进播放页，键盘还占着下半屏，播放页会按「被键盘压缩」的
    // 尺寸绘制，出现布局错乱（控制区被顶上去、歌词区被截断）。
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(showPlayer) {
        if (showPlayer) {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        }
    }
    var showQueue by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    /** 正在分享的歌单；非 null 时弹出分享对话框。 */
    var sharingPlaylist by remember { mutableStateOf<SavedPlaylist?>(null) }

    /** 正在为哪首歌挑选歌单（null = 没在选择）。 */
    var songsToAdd by remember { mutableStateOf<List<Song>>(emptyList()) }
    var pendingPlaylistAdd by remember { mutableStateOf<PendingPlaylistAdd?>(null) }
    var lyricSong by remember { mutableStateOf<Song?>(null) }

    // ---- 更新检查
    val updateApi = remember { UpdateApi() }
    val updateScope = rememberCoroutineScope()
    var updateState by remember { mutableStateOf<UpdateUiState>(UpdateUiState.Idle) }
    var newRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var apkState by remember { mutableStateOf<ApkDownloadState>(ApkDownloadState.Idle) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    val httpClient = remember { MetingApi.defaultClient }

    /** 下载 Release 里的 APK。 */
    fun downloadApk(release: ReleaseInfo) {
        val asset = release.apkAsset ?: return
        apkState = ApkDownloadState.Downloading(-1f)
        updateScope.launch {
            ApkInstaller.download(
                context = context,
                asset = asset,
                client = httpClient,
                onProgress = { p -> apkState = ApkDownloadState.Downloading(p) }
            ).onSuccess { file ->
                downloadedApk = file
                apkState = ApkDownloadState.Ready
            }.onFailure { e ->
                apkState = ApkDownloadState.Failed(e.message ?: "下载失败")
            }
        }
    }

    /** 唤起系统安装器。 */
    fun installApk() {
        val file = downloadedApk ?: return
        when (val result = ApkInstaller.install(context, file)) {
            ApkInstaller.InstallResult.Started -> {
                // 安装器已拉起，收起弹窗；装完用户自己会回来
                newRelease = null
                apkState = ApkDownloadState.Idle
            }
            // 已跳到授权页，保持 Ready，用户授权回来点「立即安装」即可，不用重下
            ApkInstaller.InstallResult.NeedPermission -> {
                apkState = ApkDownloadState.NeedPermission
            }
            is ApkInstaller.InstallResult.Failed -> {
                apkState = ApkDownloadState.Failed(result.message)
            }
        }
    }
    val currentVersion = remember { UpdateApi.currentVersion(context) }

    fun checkUpdate(silent: Boolean) {
        updateState = UpdateUiState.Checking
        updateScope.launch {
            updateApi.fetchReleases()
                .onSuccess { releases ->
                    val newer = findUpdate(releases, currentVersion)
                    if (newer != null) {
                        newRelease = newer
                        updateState = UpdateUiState.Idle
                    } else {
                        updateState = UpdateUiState.UpToDate
                    }
                }
                .onFailure { e ->
                    // 自动检查失败时保持安静，只有用户手动点才提示
                    updateState = if (silent) UpdateUiState.Idle
                    else UpdateUiState.Failed(e.message ?: "检查更新失败")
                }
        }
    }

    // 启动后自动查一次（只在同意免责声明后），失败不打扰
    LaunchedEffect(agreed, appearance.autoCheckUpdate) {
        if (agreed && appearance.autoCheckUpdate && updateState == UpdateUiState.Idle) {
            checkUpdate(silent = true)
        }
    }

    val clipboard = LocalClipboardManager.current


    // 播放模式提示。
    // 原先用 SnackbarHostState.showSnackbar()，但它是挂起函数、要等上一条播完，
    // 连点几次按钮时提示会排队缓慢冒出。改成自增 id 的自替换浮层，
    // 每次切换都立刻覆盖上一条，点多少下都是即时反馈。
    var modeToast by remember { mutableStateOf<ToastMessage?>(null) }
    var toastSeq by remember { mutableLongStateOf(0L) }

    fun toast(text: String, icon: ImageVector? = null) {
        modeToast = ToastMessage(id = ++toastSeq, text = text, icon = icon)
    }

    // 从系统文件选择器导入本地音频：复制到应用私有目录后归入「本地导入」分组。
    val pickLocalAudio = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            toast("正在导入本地音乐…")
            controller.importLocalMusic(uris) { succeeded, failed ->
                toast(
                    when {
                        failed == 0 -> "已导入 $succeeded 首本地音乐"
                        succeeded == 0 -> "本地音乐导入失败 $failed 首"
                        else -> "本地音乐导入完成：成功 $succeeded 首，失败 $failed 首"
                    }
                )
            }
        }
    }

    // 为本地导入歌曲选择自定义 LRC 文件：读取并校验成功后写入应用私有目录。
    val pickLyricFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        val target = lyricSong
        lyricSong = null
        if (uri != null && target != null) {
            controller.importLocalLyrics(target, uri) { result ->
                result.onSuccess { count ->
                    toast("已导入 $count 行歌词")
                }.onFailure {
                    toast("导入歌词失败：${it.message ?: "文件格式无效"}")
                }
            }
        }
    }
    val importLyricsFor: (Song) -> Unit = { song ->
        if (!song.isLocalUpload) {
            toast("仅本地导入歌曲支持自定义歌词")
        } else {
            lyricSong = song
            pickLyricFile.launch(arrayOf("*/*"))
        }
    }

    // 导出歌单 txt：交给系统文件选择器决定存哪，不写死到某个目录
    var pendingTxtExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    val saveTxtLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val payload = pendingTxtExport
        if (uri != null && payload != null) {
            runCatching {
                val out = context.contentResolver.openOutputStream(uri)
                    ?: error("无法写入所选位置")
                out.use { it.write(payload.second.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                toast("已保存 ${payload.first}")
            }.onFailure {
                toast("保存失败：${it.message}")
            }
        }
        pendingTxtExport = null
    }

    val cyclePlayMode: () -> Unit = {
        val mode = controller.cyclePlayMode()
        toast(mode.label, mode.icon)
    }

    // 底部栏不是布局的一部分，列表底部要自己留白。
    // 不再写死 dp：实测整个悬浮区（含 navigationBarsPadding 和迷你播放器开关）后
    // 动态留出高度，既不会挡住最后一首，也不会在无播放歌曲时多空一大块。
    val hasMiniBar = state.currentSong != null
    var bottomOverlayHeightPx by remember { mutableIntStateOf(0) }
    val measuredBottomInset = with(LocalDensity.current) { bottomOverlayHeightPx.toDp() }
    val bottomInset = if (bottomOverlayHeightPx > 0) {
        measuredBottomInset + 14.dp
    } else {
        if (hasMiniBar) 220.dp else 140.dp
    }

    BackHandler(
        enabled = showPlayer || showQueue || showMenu || importState.hasResult
    ) {
        when {
            showPlayer -> showPlayer = false
            showQueue -> showQueue = false
            showMenu -> showMenu = false
            importState.hasResult -> searchViewModel.clearImportedPlaylist()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 底部悬浮栏的背景模糊层：每帧把「背景 + 页面内容」录进来。
        //
        // ⚠️ 背景图必须也录进去 —— 只录页面内容的话，图层里大片是透明的，
        // 糊完还是透出下面的背景，看起来就像「根本没糊」。
        val blurLayer = rememberGraphicsLayer()
        // 录制节流：模糊层不用每帧都重录，隔帧录一次肉眼几乎看不出差别，
        // 但「整屏重绘一遍」的开销直接砍半。
        // key 里带上模糊相关设置：任何一项变了就换一个新实例，
        // 新实例的 hasRecorded = false → 紧接着那一帧必定录制。
        // 比 LaunchedEffect 可靠 —— 后者和绘制的先后顺序不保证。
        val recordThrottle = remember(
            appearance.bottomFrosted,
            appearance.navBarStyle,
            appearance.blurRadiusDp,
            appearance.liquidGlassBlurDp,
            appearance.liquidGlassRefractionHeightDp,
            appearance.liquidGlassRefractionAmountDp,
            // 主题色 / 深浅色一变，底栏和迷你播放器里的模糊内容必须重录，
            // 否则切到深色后它们还糊着浅色的旧画面
            appearance.themeMode,
            appearance.accentColor
        ) { RecordThrottle(every = 2) }
        // 没开效果（开关关了 / 参数全为 0 / 贴底样式）就完全不用录，省掉整屏重绘。
        // 旧悬浮底栏使用 blurRadiusDp；Liquid Glass 使用自己独立的三个参数。
        val floatingStyle = appearance.navBarStyle != BottomBarStyle.CLASSIC
        // Liquid Glass 不再提供实时效果开关，始终保持开启；参数全为 0 时才跳过录制。
        val liquidGlassEffectActive = appearance.navBarStyle == BottomBarStyle.LIQUID_GLASS &&
            (
                appearance.liquidGlassBlurDp > 0f ||
                    (appearance.liquidGlassRefractionHeightDp > 0f &&
                        appearance.liquidGlassRefractionAmountDp > 0f)
                )
        val floatingBlurActive = appearance.navBarStyle == BottomBarStyle.FLOATING &&
            appearance.bottomFrosted &&
            appearance.blurRadiusDp > 0f
        val blurActive = glassSupported && (liquidGlassEffectActive || floatingBlurActive)
        // 底部悬浮区（迷你播放器 + 胶囊 + 内边距 + 手势条）留够余量
        val blurStripPx = with(LocalDensity.current) { 460.dp.toPx() }


        // 内容铺满整屏 —— 底部悬浮条必须叠在它上面，才真的「浮」起来。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    // 性能：
                    // 1) 没开模糊就完全不录 —— 省掉一整遍内容重绘
                    // 2) 开了也只隔帧录一次 —— 滚动时肉眼看不出差别，开销减半
                    // 3) 只录底部那一条 —— 模糊层最终只用在底部栏那么高的区域
                    if (blurActive && recordThrottle.allow()) {
                    blurLayer.record {
                        clipRect(
                            left = 0f,
                            top = (size.height - blurStripPx).coerceAtLeast(0f),
                            right = size.width,
                            bottom = size.height
                        ) {
                            this@drawWithContent.drawContent()
                        }
                    }
                    }
                    // 原内容直接画，不经过图层
                    drawContent()
                }
        ) {
                // ---- 全局背景：主题底色 + 插画（放进录制范围，模糊层才完整）
                AppBackground()

                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        (
                            slideInHorizontally(
                                animationSpec = tween(260)
                            ) { width -> direction * width / 4 } + fadeIn(tween(220))
                            ) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(260)
                            ) { width -> -direction * width / 4 } + fadeOut(tween(180))
                            )
                    },
                    label = "tab"
                ) { tab ->
                when (tab) {
                    0 -> SearchScreen(
                        onPlaySong = { list: List<Song>, index: Int ->
                            controller.playFromList(list, index)
                        },
                        onOpenPlayer = { showPlayer = true },
                        onDownload = { song ->
                            if (controller.download(song)) {
                                toast("开始准备下载「${song.name}」")
                            }
                        },
                        onAddToPlaylist = { songsToAdd = listOf(it) },
                        isDownloaded = { controller.isDownloaded(it) },
                        contentBottomPadding = PaddingValues(bottom = bottomInset)
                    )

                    1 -> PlaylistImportScreen(
                        state = importState,
                        savedPlaylists = savedPlaylists,
                        onInputChange = searchViewModel::onPlaylistInputChange,
                        onNameChange = searchViewModel::onPlaylistNameChange,
                        onImport = searchViewModel::importPlaylist,
                        onCreatePlaylist = { name ->
                            toast(searchViewModel.createPlaylist(name))
                        },
                        onBack = { searchViewModel.clearImportedPlaylist() },
                        onPlaySong = { index ->
                            controller.playFromList(importState.songs, index)
                            showPlayer = true
                        },
                        onOpenSaved = searchViewModel::openSavedPlaylist,
                        onPlaySaved = { playlist ->
                            // 封面直接开播：从随机一首起，同时打开播放页
                            if (playlist.songs.isEmpty()) {
                                toast("这个歌单还没有歌")
                            } else {
                                controller.playAll(
                                    playlist.songs,
                                    playlist.songs.indices.random()
                                )
                                showPlayer = true
                            }
                        },
                        onDeleteSaved = searchViewModel::deleteSavedPlaylist,
                        onDeleteSavedMany = searchViewModel::deleteSavedPlaylists,
                        onRefresh = searchViewModel::refreshPlaylist,
                        onDownloadAll = {
                            controller.downloadAll(
                                songs = importState.songs,
                                label = importState.name,
                                playlistId = importState.playlistId
                            ) { done, total, succeeded, failed ->
                                if (done == total) {
                                    toast(batchCompletionMessage(importState.name, succeeded, failed))
                                }
                            }
                        },
                        onShare = { playlistId ->
                            sharingPlaylist = savedPlaylists.firstOrNull { it.playlistId == playlistId }
                        },
                        onDeleteSong = { song ->
                            val pid = importState.playlistId
                            if (pid != null) {
                                toast(searchViewModel.removeSongFromPlaylist(pid, song.id))
                            }
                        },
                        onDeleteSongs = { songs ->
                            val pid = importState.playlistId
                            if (pid != null && songs.isNotEmpty()) {
                                toast(
                                    searchViewModel.removeSongsFromPlaylist(
                                        pid,
                                        songs.map { it.id }
                                    )
                                )
                            }
                        },
                        downloads = downloads,
                        onDownloadSong = { song ->
                            // 从歌单页点的下载要标记来源，下载页才会归到这张歌单
                            controller.download(
                                song = song,
                                originPlaylistId = importState.playlistId,
                                originPlaylistName = importState.name
                            )
                        },
                        onCancelDownload = controller::cancelDownload,
                        contentBottomPadding = PaddingValues(bottom = bottomInset)
                    )

                    2 -> DownloadScreen(
                        library = downloads,
                        batch = batchDownload,
                        savedPlaylists = savedPlaylists,
                        onPlaySong = { songs, index ->
                            controller.playFromList(songs, index)
                            showPlayer = true
                        },
                        onAddToPlaylist = { songsToAdd = it },
                        onImportLyrics = importLyricsFor,
                        onPlayAll = { songs ->
                            controller.playAll(songs, 0)
                            showPlayer = true
                        },
                        onDelete = { songId ->
                            val wasLocal = controller.isLocalDownload(songId)
                            controller.deleteDownload(songId)
                            if (wasLocal) {
                                controller.removeSongsFromQueue(setOf(songId))
                                searchViewModel.removeDeletedLocalSong(songId)
                            }
                        },
                        onDeleteMany = { songIds ->
                            val localIds = songIds.filter { controller.isLocalDownload(it) }
                            controller.deleteDownloads(songIds)
                            if (localIds.isNotEmpty()) {
                                controller.removeSongsFromQueue(localIds.toSet())
                                localIds.forEach(searchViewModel::removeDeletedLocalSong)
                            }
                        },
                        onPickLocalFiles = { pickLocalAudio.launch(arrayOf("audio/*")) },
                        onCancelDownload = controller::cancelDownload,
                        onCancelAll = controller::cancelDownloadAll,
                        onClearFinished = controller::clearFinishedDownloads,
                        contentBottomPadding = PaddingValues(bottom = bottomInset)
                    )

                    3 -> SettingsScreen(
                        appearance = appearance,
                        extractedAccent = extractedAccent,
                        playerOpen = showPlayer,
                        onThemeModeChange = onThemeSwitch,
                        onPickBackground = onPickBackground,
                        onClearBackground = {
                            BackgroundImage.clear(context)
                            onAppearanceChange(
                                appearance.copy(
                                    backgroundPath = null,
                                    accentFromBackground = false
                                )
                            )
                        },
                        onAccentChange = { argb ->
                            onAppearanceChange(
                                appearance.copy(
                                    accentColor = argb,
                                    accentFromBackground = false
                                )
                            )
                        },
                        onAccentFromBackgroundChange = { enabled ->
                            onAppearanceChange(
                                appearance.copy(accentFromBackground = enabled)
                            )
                        },
                        onGlobalBlurChange = { enabled ->
                            onAppearanceChange(appearance.copy(globalBlur = enabled))
                        },
                        onBottomFrostedChange = { enabled ->
                            onAppearanceChange(appearance.copy(bottomFrosted = enabled))
                        },
                        onBlurRadiusChange = { radius ->
                            onAppearanceChange(appearance.copy(blurRadiusDp = radius))
                        },
                        onLiquidGlassBlurChange = { radius ->
                            onAppearanceChange(appearance.copy(liquidGlassBlurDp = radius))
                        },
                        onLiquidGlassRefractionHeightChange = { height ->
                            onAppearanceChange(appearance.copy(liquidGlassRefractionHeightDp = height))
                        },
                        onLiquidGlassRefractionAmountChange = { amount ->
                            onAppearanceChange(appearance.copy(liquidGlassRefractionAmountDp = amount))
                        },
                        onNavBarStyleChange = { style ->
                            onAppearanceChange(
                                appearance.copy(
                                    navBarStyle = style,
                                    // 保留旧字段，降级或旧版本读到时行为一致
                                    floatingNavBar = style != BottomBarStyle.CLASSIC
                                )
                            )
                        },
                        onAdaptiveGlassMenusChange = { enabled ->
                            onAppearanceChange(appearance.copy(adaptiveGlassMenus = enabled))
                        },
                        onDefaultPlayerViewChange = { view ->
                            onAppearanceChange(appearance.copy(defaultPlayerView = view))
                        },
                        onLyricDepthChange = { enabled ->
                            onAppearanceChange(appearance.copy(lyricDepth = enabled))
                        },
                        onLyricFontScaleChange = { scale ->
                            onAppearanceChange(appearance.copy(lyricFontScale = scale))
                        },
                        onAutoCheckUpdateChange = { enabled ->
                            onAppearanceChange(appearance.copy(autoCheckUpdate = enabled))
                        },
                        onAudioQualityChange = { quality ->
                            onAppearanceChange(appearance.copy(audioQuality = quality))
                            controller.setBitrate(MetingApi.bitrateFromQuality(quality))
                        },
                        onKeepProgressChange = { enabled ->
                            onAppearanceChange(appearance.copy(keepProgress = enabled))
                            controller.setKeepProgressEnabled(enabled)
                        },
                        onFadeEnabledChange = { enabled ->
                            onAppearanceChange(appearance.copy(fadeEnabled = enabled))
                        },
                        onFadeInChange = { ms ->
                            onAppearanceChange(appearance.copy(fadeInMs = ms))
                        },
                        onFadeOutChange = { ms ->
                            onAppearanceChange(appearance.copy(fadeOutMs = ms))
                        },
                        onSkipOnErrorChange = { enabled ->
                            onAppearanceChange(appearance.copy(skipOnError = enabled))
                        },
                        onAllowConcurrentAudioChange = { enabled ->
                            onAppearanceChange(appearance.copy(allowConcurrentAudio = enabled))
                        },
                        onBackgroundBlurChange = { value ->
                            onAppearanceChange(appearance.copy(bgBlurDp = value))
                        },
                        onBackgroundAlphaChange = { value ->
                            onAppearanceChange(appearance.copy(bgAlpha = value))
                        },
                        updateState = updateState,
                        onCheckUpdate = { checkUpdate(silent = false) },
                        contentBottomPadding = PaddingValues(bottom = bottomInset)
                    )
                }
                }
            }

        // ---- 底部悬浮区：迷你播放器 + 胶囊导航栏
        // align(BottomCenter) 让它们叠在内容之上，列表才能从后面穿过去
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
                // 只有「经典贴底」样式才垫渐变：那种样式下栏是不透明的，需要一层过渡避免硬切。
                // 悬浮 / Liquid Glass 样式**不能**垫 —— 垫了就变成一整块底色，
                // 胶囊看起来像贴在色块上，后面的列表也看不见了。
                if (appearance.navBarStyle == BottomBarStyle.CLASSIC) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                    )
                                )
                            )
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (appearance.navBarStyle != BottomBarStyle.CLASSIC) {
                                Modifier.navigationBarsPadding()
                            } else {
                                Modifier
                            }
                        )
                        .padding(
                            horizontal = when (appearance.navBarStyle) {
                                BottomBarStyle.CLASSIC -> 0.dp
                                BottomBarStyle.FLOATING -> 16.dp
                                BottomBarStyle.LIQUID_GLASS -> 14.dp
                            },
                            vertical = when (appearance.navBarStyle) {
                                BottomBarStyle.CLASSIC -> 0.dp
                                BottomBarStyle.FLOATING -> 8.dp
                                BottomBarStyle.LIQUID_GLASS -> 9.dp
                            }
                        )
                        .onSizeChanged { bottomOverlayHeightPx = it.height },
                    verticalArrangement = Arrangement.spacedBy(
                        when (appearance.navBarStyle) {
                            BottomBarStyle.CLASSIC -> 0.dp
                            BottomBarStyle.FLOATING -> 8.dp
                            BottomBarStyle.LIQUID_GLASS -> 10.dp
                        }
                    )
                ) {
                    AnimatedVisibility(
                        visible = hasMiniBar,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut()
                    ) {
                        MiniPlayerBar(
                            style = appearance.navBarStyle,
                            blurLayer = blurLayer,
                            backdropActive = blurActive,
                            blurRadiusDp = appearance.blurRadiusDp,
                            liquidGlassBlurDp = appearance.liquidGlassBlurDp,
                            liquidGlassRefractionHeightDp = appearance.liquidGlassRefractionHeightDp,
                            liquidGlassRefractionAmountDp = appearance.liquidGlassRefractionAmountDp,
                            glassSupported = glassSupported,

                            state = state,
                            progressFlow = controller.progress,
                            onExpand = { showPlayer = true },
                            onTogglePlay = controller::togglePlayPause,
                            onNext = controller::next,
                            onOpenQueue = { showQueue = true }
                        )
                    }

                    TabBar(
                        style = appearance.navBarStyle,
                        blurLayer = blurLayer,
                        backdropActive = blurActive,
                        blurRadiusDp = appearance.blurRadiusDp,
                        liquidGlassBlurDp = appearance.liquidGlassBlurDp,
                        liquidGlassRefractionHeightDp = appearance.liquidGlassRefractionHeightDp,
                        liquidGlassRefractionAmountDp = appearance.liquidGlassRefractionAmountDp,
                        glassSupported = glassSupported,

                        selectedIndex = selectedTab,
                        onSelect = { index -> selectedTab = index }
                    )
                }
            }

        // ---- 全屏播放页：按设置里的样式二选一
        AnimatedVisibility(
            visible = showPlayer,
            enter = slideInVertically { it },
            exit = slideOutVertically { it }
        ) {
            PlayerScreen(
                state = state,
                coverMode = coverMode,
                onCoverModeChange = { coverMode = it },
                locked = coverLocked,
                onLockedChange = { coverLocked = it },
                onDownload = {
                    val song = state.currentSong
                    if (song != null && controller.downloadCurrent()) {
                        toast("开始准备下载「${song.name}」")
                    }
                },
                onShare = {
                    val song = state.currentSong
                    if (song != null) {
                        if (controller.localAudioPath(song.id) == null) {
                            toast("正在下载「${song.name}」用于分享...")
                        }
                        updateScope.launch {
                            controller.prepareShareAudio(song)
                                .onSuccess { file ->
                                    runCatching {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "audio/*"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            putExtra(Intent.EXTRA_SUBJECT, song.name)
                                            putExtra(Intent.EXTRA_TEXT, "${song.name} - ${song.artist}")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(
                                            Intent.createChooser(send, "分享「${song.name}」")
                                        )
                                    }.onFailure { toast("分享失败：${it.message}") }
                                }
                                .onFailure { toast("分享失败：${it.message ?: "下载失败"}") }
                        }
                    }
                },
                onSleepTimer = { showSleepTimer = true },
                onImportLyrics = {
                    state.currentSong?.takeIf { it.isLocalUpload }?.let(importLyricsFor)
                },
                progressFlow = controller.progress,
                onBack = { showPlayer = false },
                onTogglePlay = controller::togglePlayPause,
                onNext = controller::next,
                onPrevious = controller::previous,
                onSeek = controller::seekTo,
                onCyclePlayMode = cyclePlayMode,
                onOpenQueue = { showQueue = true },
                onOpenMenu = { showMenu = true }
            )
        }

        // ---- 播放模式提示：自替换浮层，连点也不会排队，播放页里同样可见。
        //      底部留白要盖过整块控制区（歌名+进度条+两行按钮），否则会压在进度条上。
        ToastOverlay(
            message = modeToast,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 232.dp)
        )

        // ---- 启动免责声明：必须同意才能使用
        if (!agreed) {
            DisclaimerDialog(
                onAgree = {
                    disclaimerStore.agree()
                    agreed = true
                },
                onDecline = { (context as? Activity)?.finish() }
            )
        }

        // ---- 启动公告：每次启动都拉一次远端文案
        // 只在同意免责声明之后弹，避免两个对话框叠在一起
        if (agreed && !noticeDismissed) {
            noticeText?.let { text ->
                NoticeDialog(
                    text = text,
                    onDismiss = { noticeDismissed = true },
                    onDismissForever = {
                        noticeDismissStore.dismiss(text)
                        noticeDismissed = true
                    }
                )
            }
        }
    }

    // ---- 发现新版本
    newRelease?.let { release ->
        UpdateDialog(
            release = release,
            currentVersion = currentVersion,
            downloadState = apkState,
            onDownload = { downloadApk(release) },
            onInstall = { installApk() },
            onOpenRelease = {
                runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl))
                    )
                }
                newRelease = null
                apkState = ApkDownloadState.Idle
            },
            onDismiss = {
                newRelease = null
                apkState = ApkDownloadState.Idle
            }
        )
    }

    // ---- 加入歌单选择器（支持单曲和多选批量加入）
    if (songsToAdd.isNotEmpty()) {
        AddToPlaylistDialog(
            songs = songsToAdd,
            playlists = savedPlaylists,
            onPick = { playlist ->
                val pendingSongs = songsToAdd
                val duplicates = searchViewModel.findPlaylistDuplicates(playlist.playlistId, pendingSongs)
                songsToAdd = emptyList()
                if (duplicates.isEmpty()) {
                    toast(searchViewModel.addSongsToPlaylist(playlist.playlistId, pendingSongs))
                } else {
                    pendingPlaylistAdd = PendingPlaylistAdd(
                        playlistId = playlist.playlistId,
                        playlistName = playlist.name,
                        songs = pendingSongs,
                        duplicates = duplicates
                    )
                }
            },
            onDismiss = { songsToAdd = emptyList() }
        )
    }

    // ---- 发现重复歌曲：选择替换已有歌曲或跳过重复项
    pendingPlaylistAdd?.let { pending ->
        DuplicateSongsToPlaylistDialog(
            playlistName = pending.playlistName,
            duplicates = pending.duplicates,
            onReplace = {
                toast(
                    searchViewModel.addSongsToPlaylist(
                        pending.playlistId,
                        pending.songs,
                        replaceDuplicates = true
                    )
                )
                pendingPlaylistAdd = null
            },
            onSkip = {
                toast(
                    searchViewModel.addSongsToPlaylist(
                        pending.playlistId,
                        pending.songs,
                        replaceDuplicates = false
                    )
                )
                pendingPlaylistAdd = null
            },
            onDismiss = { pendingPlaylistAdd = null }
        )
    }

    // ---- 底部队列面板（歌曲列表）
    if (showQueue) {
        QueueBottomSheet(
            queue = state.queue,
            currentIndex = state.currentIndex,
            onDismiss = { showQueue = false },
            onPlayIndex = { index -> controller.playQueueItem(index) },
            onPlayNext = controller::playNextInQueue,
            onMove = controller::moveQueueItem,
            onRemove = controller::removeQueueItem,
            actions = { song ->
                val task = downloads.taskOf(song.id)
                if (task is DownloadState.Downloading) {
                    // 下载中：显示百分比，点一下可以取消
                    IconButton(onClick = { controller.cancelDownload(song.id) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Default.Cancel,
                                contentDescription = "取消下载",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${task.progress}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    val downloaded = downloads.isDownloaded(song.id)
                    IconButton(
                        onClick = { if (!downloaded) controller.download(song) },
                        enabled = !downloaded
                    ) {
                        Icon(
                            imageVector = if (downloaded) Icons.Default.DownloadDone
                            else Icons.Default.Download,
                            contentDescription = if (downloaded) "已下载" else "下载",
                            tint = if (downloaded) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        )
    }

    // ---- 播放页二级菜单
    if (showMenu) {
        PlayerMenuSheet(
            state = state,
            onCyclePlayMode = cyclePlayMode,
            onAddToPlaylist = {
                val song = state.currentSong
                if (song != null) {
                    showMenu = false
                    songsToAdd = listOf(song)
                }
            },
            onSelectBitrate = { br ->
                controller.setBitrate(br)
                onAppearanceChange(
                    appearance.copy(audioQuality = MetingApi.qualityFromBitrate(br))
                )
            },
            onDownload = {
                val song = state.currentSong
                if (song != null && controller.downloadCurrent()) {
                    toast("开始准备下载「${song.name}」")
                }
            },
            onShareSong = {
                val song = state.currentSong
                showMenu = false
                if (song != null) {
                    if (controller.localAudioPath(song.id) == null) {
                        toast("正在下载「${song.name}」用于分享...")
                    }
                    updateScope.launch {
                        controller.prepareShareAudio(song)
                            .onSuccess { file ->
                                runCatching {
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file
                                    )
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "audio/*"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, song.name)
                                        putExtra(Intent.EXTRA_TEXT, "${song.name} - ${song.artist}")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(send, "分享「${song.name}」")
                                    )
                                }.onFailure { toast("分享失败：${it.message}") }
                            }
                            .onFailure { toast("分享失败：${it.message ?: "下载失败"}") }
                    }
                }
            },
            onOpenInNetease = {
                showMenu = false
                val song = state.currentSong
                val neteaseId = song?.id?.filter { it.isDigit() }
                if (song?.isLocalUpload == true) {
                    toast("本地导入歌曲不支持此功能")
                } else if (song == null || neteaseId.isNullOrBlank()) {
                    toast("这首歌没有网易云 ID")
                } else {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Intent.ACTION_VIEW,
                                Uri.parse("https://music.163.com/#/song?id=$neteaseId")
                            )
                        )
                    }.onFailure { toast("没有可用的浏览器") }
                }
            },
            onOpenSleepTimer = {
                showMenu = false
                showSleepTimer = true
            },
            onOpenQueue = {
                showMenu = false
                showQueue = true
            },
            onDismiss = { showMenu = false }
        )
    }

    // ---- 定时播放设置
    if (showSleepTimer) {
        SleepTimerDialog(
            state = state.sleepTimer,
            onStart = { minutes, finishCurrent ->
                controller.startSleepTimer(minutes, finishCurrent)
            },
            onCancelTimer = controller::cancelSleepTimer,
            onDismiss = { showSleepTimer = false }
        )
    }

    // ---- 歌单分享
    sharingPlaylist?.let { playlist ->
        SharePlaylistDialog(
            playlist = playlist,
            onSave = { fileName, content ->
                pendingTxtExport = fileName to content
                saveTxtLauncher.launch(fileName)
            },
            onCopy = { text ->
                clipboard.setText(AnnotatedString(text))
                sharingPlaylist = null
                toast("歌单文本已复制")
            },
            onDismiss = { sharingPlaylist = null }
        )
    }
}

/** 底部导航栏。 */
/**
 * 悬浮胶囊导航栏。
 *
 * 不再是一条贴边的横栏，而是一颗浮在内容之上的圆角胶囊 ——
 * 好处是列表可以一直滚到屏幕最底，视觉上更轻。
 *
 * 磨砂开启且系统支持（Android 12+）时用 [FrostedBackdrop] 做真模糊；
 * 不透明度取 0.8，模糊只作为底色的「质感」，不牺牲文字清晰度。
 */
@Composable
private fun TabBar(
    style: BottomBarStyle,
    blurLayer: GraphicsLayer,
    backdropActive: Boolean,
    blurRadiusDp: Float,
    liquidGlassBlurDp: Float,
    liquidGlassRefractionHeightDp: Float,
    liquidGlassRefractionAmountDp: Float,
    glassSupported: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    if (style == BottomBarStyle.LIQUID_GLASS) {
        LiquidTabBar(
            backdropLayer = blurLayer.takeIf { backdropActive },
            liquidGlassBlurDp = liquidGlassBlurDp,
            liquidGlassRefractionHeightDp = liquidGlassRefractionHeightDp,
            liquidGlassRefractionAmountDp = liquidGlassRefractionAmountDp,
            glassSupported = glassSupported,
            selectedIndex = selectedIndex,
            onSelect = onSelect
        )
        return
    }

    val floating = style == BottomBarStyle.FLOATING
    val frosting = LocalFrosting.current
    // 模糊只在「悬浮」样式下启用：贴底时整条栏是实心的，背后没有内容要透，
    // 再叠一层模糊纯属浪费。设备跑不动时也退回不透明底色。
    // 注意：这里不判断强度是否为 0 —— 强度 0 时也要走「磨砂态」，
    // 那样底色是透明的，栏就是全透明（只是不模糊），符合「0 = 全透明」的预期
    val frosted = frosting.navBar && floating && glassSupported
    // 导航栏用「模糊 + 主题色面板」和纯模糊的迷你播放器区分开；
    // 但强度为 0 时要连底色一起去掉，否则只剩一块白板（模糊层不画了）
    val tint = if (frosted && blurRadiusDp <= 0f) {
        Color.Transparent
    } else {
        bottomBarTint(frosted = frosted, floating = floating, darkPanel = true)
    }

    val shape = if (floating) RoundedCornerShape(26.dp) else RectangleShape
    // 强度 0 = 全透明：连阴影和描边都不能画，否则会留下一个「白块」轮廓
    val panelVisible = !(frosted && blurRadiusDp <= 0f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (floating && panelVisible) Modifier.shadow(elevation = 12.dp, shape = shape)
                else Modifier
            )
            .clip(shape)
            // 描边始终保留：即使强度 0 也要有轮廓，否则面板边界完全消失
            .then(
                if (frosted) Modifier.border(0.8.dp, glassBorderColor(), shape)
                else Modifier
            )
    ) {
        // 导航栏也要模糊，但在模糊之上压一层主题色（浅色白 / 深色黑，78% 不透明），
        // 这样既是毛玻璃、又比「纯模糊」的迷你播放器更实，两者一眼能分开。
        FrostedContentBackdrop(
            layer = blurLayer,
            modifier = Modifier.matchParentSize(),
            tint = tint,
            radius = if (frosted) blurRadiusDp.dp else 0.dp
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (!floating) Modifier.navigationBarsPadding() else Modifier)
                .padding(
                    horizontal = if (floating) 6.dp else 4.dp,
                    vertical = if (floating) 6.dp else 10.dp
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainTab.entries.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (selected) barSelectedPill(frosted) else Color.Transparent
                        )
                        .clickableNoRipple { onSelect(index) }
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = tabIcon(tab),
                        contentDescription = tab.label,
                        tint = barForeground(frosted, selected),
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = barForeground(frosted, selected)
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: MainTab) = when (tab) {
    MainTab.Search -> Icons.Default.Search
    MainTab.Playlist -> Icons.AutoMirrored.Filled.PlaylistAdd
    MainTab.Download -> Icons.Default.Download
    MainTab.Settings -> Icons.Default.Settings
}

/**
 * iOS 26 Liquid Glass 导航胶囊。
 *
 * 选中胶囊用 spring 在标签之间滑动，移动时轻微横向拉伸、纵向压扁，
 * 落位后再给一次高光脉冲，模拟液滴被吸附到新位置的手感。
 */
@Composable
private fun LiquidTabBar(
    backdropLayer: GraphicsLayer?,
    liquidGlassBlurDp: Float,
    liquidGlassRefractionHeightDp: Float,
    liquidGlassRefractionAmountDp: Float,
    glassSupported: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val dark = isDarkTheme()
    val accent = MaterialTheme.colorScheme.primary
    val contentColor = if (dark) Color.White else Color.Black
    val containerColor = if (dark) {
        Color(0xFF121212).copy(alpha = 0.40f)
    } else {
        Color(0xFFFAFAFA).copy(alpha = 0.40f)
    }
    val tabs = MainTab.entries
    val tabsBackdrop = rememberGraphicsLayer()
    val latestOnSelect by rememberUpdatedState(onSelect)
    var panelOrigin by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .onGloballyPositioned { panelOrigin = it.positionInRoot() },
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val paddingPx = with(density) { 4.dp.toPx() }
        val panelWidthPx = constraints.maxWidth.toFloat()
        val tabWidthPx = (panelWidthPx - paddingPx * 2f) / tabs.size

        val offsetAnimation = remember { Animatable(0f) }
        fun panelOffsetPx(): Float {
            val fraction = (offsetAnimation.value / constraints.maxWidth)
                .fastCoerceIn(-1f, 1f)
            return with(density) {
                4.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }

        val animationScope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(selectedIndex) }

        val dragAnimation = remember(animationScope, tabWidthPx, constraints.maxWidth) {
            LiquidDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabs.size - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = kotlin.math.round(targetValue)
                        .toInt()
                        .coerceIn(0, tabs.size - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (
                            targetValue +
                                dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f
                            ).fastCoerceIn(0f, (tabs.size - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        LaunchedEffect(selectedIndex) {
            currentIndex = selectedIndex
        }
        LaunchedEffect(dragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dragAnimation.animateToValue(index.toFloat())
                    latestOnSelect(index)
                }
        }

        val interactiveHighlight = remember(animationScope, tabWidthPx, tabs.size) {
            LiquidInteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        x = (dragAnimation.value + 0.5f) * tabWidthPx + panelOffsetPx(),
                        y = size.height / 2f
                    )
                }
            )
        }

        // 外层玻璃容器：真实 backdrop 上的 vibrancy + 模糊 + 24dp 边缘折射。
        LiquidGlassPanel(
            modifier = Modifier.matchParentSize(),
            backdropLayer = backdropLayer,
            blurRadiusDp = liquidGlassBlurDp,
            glassSupported = glassSupported,
            refractionHeightDp = liquidGlassRefractionHeightDp.dp,
            refractionAmountDp = liquidGlassRefractionAmountDp.dp,
            elevation = 12.dp,
            highlightOverlayModifier = interactiveHighlight.modifier
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == selectedIndex
                    val baseColor = if (selected && (!glassSupported || backdropLayer == null)) {
                        accent
                    } else {
                        contentColor
                    }
                    LiquidTabColumn(
                        tab = tab,
                        color = baseColor,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickableNoRipple { onSelect(index) }
                    )
                }
            }
        }

        // demo 的 tabsBackdrop：一份强调色的隐藏标签层，供选中胶囊作为组合 backdrop。
        Row(
            modifier = Modifier
                .clearAndSetSemantics {}
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .height(56.dp)
                .alpha(0f)
                .drawWithContent {
                    tabsBackdrop.record {
                        this@drawWithContent.drawContent()
                    }
                    drawContent()
                }
                .background(containerColor)
                .background(accent.copy(alpha = if (dark) 0.10f else 0.07f)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                LiquidTabColumn(
                    tab = tab,
                    color = accent,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .graphicsLayer {
                            val scale = lerp(
                                1f,
                                1.2f,
                                dragAnimation.pressProgress.coerceIn(0f, 1f)
                            )
                            scaleX = scale
                            scaleY = scale
                        }
                )
            }
        }

        // 选中态液态胶囊：可点击切换驱动，也可直接按住拖动跨标签。
        Box(
            modifier = Modifier
                .padding(horizontal = 4.dp)
                .graphicsLayer {
                    val position = dragAnimation.value
                    translationX = if (isLtr) {
                        position * tabWidthPx + panelOffsetPx()
                    } else {
                        size.width - (position + 1f) * tabWidthPx + panelOffsetPx()
                    }
                    scaleX = dragAnimation.scaleX
                    scaleY = dragAnimation.scaleY
                    val velocity = dragAnimation.velocity / 10f
                    scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                    scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)

                    val press = dragAnimation.pressProgress.coerceIn(0f, 1f)
                    shadowElevation = 10.dp.toPx() * press
                    shape = LiquidGlassCapsuleShape
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dragAnimation.modifier)
                .height(56.dp)
                .fillMaxWidth(1f / tabs.size)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(LiquidGlassCapsuleShape)
            ) {
                LiquidGlassSelectionBackdrop(
                    modifier = Modifier.matchParentSize(),
                    mainBackdropLayer = backdropLayer,
                    tabsBackdropLayer = tabsBackdrop,
                    glassSupported = glassSupported,
                    panelOrigin = panelOrigin,
                    indicatorPosition = { dragAnimation.value },
                    panelOffsetPx = { panelOffsetPx() },
                    tabWidthPx = tabWidthPx,
                    tabsContentWidthPx = tabWidthPx * tabs.size,
                    panelWidthPx = panelWidthPx,
                    paddingPx = paddingPx,
                    isLtr = isLtr,
                    pressProgress = { dragAnimation.pressProgress },
                    dark = dark
                )
                LiquidGlassSelectionMaterial(
                    modifier = Modifier.matchParentSize(),
                    dark = dark,
                    pressProgress = { dragAnimation.pressProgress }
                )
            }
        }
    }
}

@Composable
private fun LiquidTabColumn(
    tab: MainTab,
    color: Color,
    modifier: Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Icon(
            imageVector = tabIcon(tab),
            contentDescription = tab.label,
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = color
        )
    }
}

/** 当前是不是深色主题（玻璃色和前景色都要跟着它走）。 */
/** 每 [every] 帧才放行一次，用来给「每帧重录整屏」减负。 */
private class RecordThrottle(private val every: Int = 2) {
    private var count = 0
    private var hasRecorded = false

    fun allow(): Boolean {
        count++
        // 图层还是空的（刚打开模糊 / 刚重置）时必须录，
        // 否则这一帧被跳过，界面就停在「有面板、没内容」的状态，
        // 直到用户再点一下触发下一次绘制才刷新。
        if (!hasRecorded) {
            count = 0
            hasRecorded = true
            return true
        }
        return if (count >= every) {
            count = 0
            true
        } else {
            false
        }
    }

    /** 模糊开关 / 样式切换后调用，保证下一帧一定重录。 */
    fun reset() {
        count = 0
        hasRecorded = false
    }
}

@Composable
private fun isDarkTheme(): Boolean =
    // 不能用 background 判断：背景会被主题色染色（比如橙色），亮度可能掉到 0.5 以下，
    // 浅色模式就会被误判成深色，导致白底白字。
    // onBackground 是「背景上的文字色」，深色主题下一定是亮的，判断可靠。
    MaterialTheme.colorScheme.onBackground.luminance() > 0.5f

/**
 * 底部栏的底色。
 *
 * 磨砂态**不加任何着色**（完全透明）—— 栏里看到的就是「被糊掉的背后内容」本身，
 * 而不是「一层半透明色 + 模糊」。加了着色会显得像蒙了层纱，反而不像毛玻璃。
 *
 * 经典贴底栏使用完全不透明的主题底色；普通悬浮样式关闭磨砂时才用 94% 半透明底色。
 */
@Composable
private fun bottomBarTint(
    frosted: Boolean,
    floating: Boolean,
    darkPanel: Boolean = false
): Color {
    if (!frosted) {
        // 经典贴底栏必须是完全不透明的实心表面，不能透出后面滚动的列表。
        if (!floating) return MaterialTheme.colorScheme.surface
        return MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
    }
    // 导航栏：跟随主题取白/黑，但把不透明度拉高，做成一块「实」面板，
    // 和纯模糊（全透明）的迷你播放器区分开
    if (darkPanel) {
        val base = if (isDarkTheme()) Color(0xFF0E1013) else Color.White
        return base.copy(alpha = if (floating) 0.78f else 0.92f)
    }
    return Color.Transparent
}

/** 玻璃上的前景色（图标 / 文字）。 */
@Composable
private fun barForeground(
    frosted: Boolean,
    selected: Boolean,
    darkPanel: Boolean = false
): Color {
    val dark = isDarkTheme()
    if (!frosted) {
        return if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
    }
    // 前景跟随主题：深色主题用白，浅色主题用主题前景色
    return when {
        selected -> if (dark) Color.White else MaterialTheme.colorScheme.onSurface
        else -> if (dark) Color.White.copy(alpha = 0.72f)
        else MaterialTheme.colorScheme.onSurfaceVariant
    }
}

/**
 * 玻璃面板的描边。
 *
 * 去掉底色之后，面板和页面颜色一样、分不出边界，所以用一圈极细的描边勾出轮廓 ——
 * 真实毛玻璃边缘也有一道高光，加了反而更像。
 */
@Composable
private fun glassBorderColor(): Color =
    if (isDarkTheme()) Color.White.copy(alpha = 0.18f)
    else Color.Black.copy(alpha = 0.10f)

/** 毛玻璃面板的底色：跟主题走，压住模糊背景保证文字可读。 */
@Composable
private fun glassPanelTint(): Color =
    // 固定深色，不跟主题走：
    // - 深色能压住背后的列表文字（浅色面板要压住就得不透明，那样又看不见模糊了）
    // - 深色上模糊的明暗层次更明显，观感更接近参考图那种黑玻璃
    Color(0xFF14161A).copy(alpha = 0.72f)

/** 选中项背后的胶囊底色。 */
@Composable
private fun barSelectedPill(frosted: Boolean, darkPanel: Boolean = false): Color {
    if (!frosted) return MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
    // 选中胶囊也跟随主题：深色面板用淡白，浅色面板用主题的 primaryContainer
    return if (isDarkTheme()) Color.White.copy(alpha = 0.16f)
    else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
}

/**
 * iOS 26 Liquid Glass 迷你播放器。
 *
 * 与导航胶囊共用同一套 backdrop，但高度略低、折射更克制，
 * 让两个悬浮控件看得出层次又不互相抢视线。
 */
@Composable
private fun LiquidMiniPlayerBar(
    backdropLayer: GraphicsLayer?,
    liquidGlassBlurDp: Float,
    liquidGlassRefractionHeightDp: Float,
    liquidGlassRefractionAmountDp: Float,
    glassSupported: Boolean,
    state: PlayerUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenQueue: () -> Unit
) {
    val song = state.currentSong ?: return
    val progress by progressFlow.collectAsStateWithLifecycle()
    val dark = isDarkTheme()
    val titleColor = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (dark) {
        Color.White.copy(alpha = 0.64f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val fraction = if (progress.durationMs > 0) {
        (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shape = RoundedCornerShape(20.dp)

    // 与「悬浮胶囊」迷你播放器完全相同的布局与 20dp 圆角，
    // 仅把底材换成 Liquid Glass（实时模糊 + AGSL 边缘折射）。
    LiquidGlassPanel(
        modifier = Modifier.fillMaxWidth(),
        backdropLayer = backdropLayer,
        blurRadiusDp = liquidGlassBlurDp,
        glassSupported = glassSupported,
        refractionHeightDp = liquidGlassRefractionHeightDp.dp,
        refractionAmountDp = liquidGlassRefractionAmountDp.dp,
        elevation = 12.dp,
        shape = shape,
        cornerRadiusDp = 20.dp
    ) {
        MiniPlayerContent(
            song = song,
            state = state,
            fraction = fraction,
            titleColor = titleColor,
            subColor = subColor,
            onExpand = onExpand,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onOpenQueue = onOpenQueue
        )
    }
}

@Composable
private fun MiniPlayerContent(
    song: Song,
    state: PlayerUiState,
    fraction: Float,
    titleColor: Color,
    subColor: Color,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenQueue: () -> Unit
) {
    Column {
        // 细进度条，给出播放进度的直观反馈
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            drawStopIndicator = {}
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧整块（封面+文字）点击展开全屏歌词
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onExpand),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    if (song.pic.isNotBlank()) {
                        AsyncImage(
                            model = song.pic,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = "暂无封面",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = song.artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = subColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
            }

            CompositionLocalProvider(
                LocalContentColor provides titleColor
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = onTogglePlay) {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Default.Pause
                            else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "暂停" else "播放"
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Default.SkipNext, contentDescription = "下一首")
                    }
                    IconButton(onClick = onOpenQueue) {
                        Icon(
                            Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = "播放队列"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    style: BottomBarStyle,
    blurLayer: GraphicsLayer,
    backdropActive: Boolean,
    blurRadiusDp: Float,
    liquidGlassBlurDp: Float,
    liquidGlassRefractionHeightDp: Float,
    liquidGlassRefractionAmountDp: Float,
    glassSupported: Boolean,
    state: PlayerUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onExpand: () -> Unit,
    onTogglePlay: () -> Unit,
    onNext: () -> Unit,
    onOpenQueue: () -> Unit
) {
    if (style == BottomBarStyle.LIQUID_GLASS) {
        LiquidMiniPlayerBar(
            backdropLayer = blurLayer.takeIf { backdropActive },
            liquidGlassBlurDp = liquidGlassBlurDp,
            liquidGlassRefractionHeightDp = liquidGlassRefractionHeightDp,
            liquidGlassRefractionAmountDp = liquidGlassRefractionAmountDp,
            glassSupported = glassSupported,
            state = state,
            progressFlow = progressFlow,
            onExpand = onExpand,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onOpenQueue = onOpenQueue
        )
        return
    }

    val floating = style == BottomBarStyle.FLOATING
    val song = state.currentSong ?: return
    // 进度在这里单独订阅：只有这条迷你条会随进度重组，外层页面不受影响
    val progress by progressFlow.collectAsStateWithLifecycle()

    val frosting = LocalFrosting.current
    // 迷你播放器和导航栏是一组底部控件，共用同一个开关；
    // 同样只在悬浮样式下才模糊（贴底时是实心栏）
    // 注意：这里不判断强度是否为 0 —— 强度 0 时也要走「磨砂态」，
    // 那样底色是透明的，栏就是全透明（只是不模糊），符合「0 = 全透明」的预期
    val frosted = frosting.navBar && floating && glassSupported
    val tint = bottomBarTint(frosted = frosted, floating = floating)
    // 玻璃上的文字颜色跟着深浅色走（深色主题用白，浅色主题用主题前景色）
    val titleColor = if (frosted) Color.White else MaterialTheme.colorScheme.onSurface
    val subColor = if (frosted) Color.White.copy(alpha = 0.62f)
    else MaterialTheme.colorScheme.onSurfaceVariant
    val shape = if (floating) RoundedCornerShape(20.dp) else RectangleShape
    // 强度 0 = 全透明：阴影和描边都不画
    val panelVisible = !(frosted && blurRadiusDp <= 0f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (floating && panelVisible) Modifier.shadow(elevation = 12.dp, shape = shape)
                else Modifier
            )
            .clip(shape)
            // 描边始终保留：即使强度 0 也要有轮廓，否则面板边界完全消失
            .then(
                if (frosted) Modifier.border(0.8.dp, glassBorderColor(), shape)
                else Modifier
            )
    ) {
        // 同 TabBar：底色画在栏本体，这里只负责模糊
        FrostedContentBackdrop(
            layer = blurLayer,
            // 必须 matchParentSize：fillMaxSize 会把栏撑成整屏
            modifier = Modifier.matchParentSize(),
            tint = tint,
            radius = if (frosted) blurRadiusDp.dp else 0.dp
        )

        val fraction = if (progress.durationMs > 0) {
            (progress.positionMs.toFloat() / progress.durationMs).coerceIn(0f, 1f)
        } else 0f
        MiniPlayerContent(
            song = song,
            state = state,
            fraction = fraction,
            titleColor = titleColor,
            subColor = subColor,
            onExpand = onExpand,
            onTogglePlay = onTogglePlay,
            onNext = onNext,
            onOpenQueue = onOpenQueue
        )
    }
}
