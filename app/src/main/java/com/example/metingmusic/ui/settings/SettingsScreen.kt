package com.example.metingmusic.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.metingmusic.data.local.Appearance
import com.example.metingmusic.data.local.BottomBarStyle
import com.example.metingmusic.data.local.ThemeMode
import com.example.metingmusic.ui.theme.clickableNoRipple
import com.example.metingmusic.ui.theme.LiquidGlassSlider
import com.example.metingmusic.ui.theme.glassCard
import com.example.metingmusic.ui.theme.rememberGlassSupported
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.ui.text.style.TextAlign

/** 检查更新的界面状态。 */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data object UpToDate : UpdateUiState
    data class Failed(val message: String) : UpdateUiState
}

/** 预设主题色。第一项是默认的淡蓝。 */
private val PRESET_COLORS = listOf(
    0xFF5B9BD5.toInt(),
    0xFF7E57C2.toInt(),
    0xFF2E9E7E.toInt(),
    0xFFE08A3C.toInt(),
    0xFFD4576E.toInt(),
    0xFF4C6EF5.toInt(),
    0xFF8C6D4F.toInt(),
    0xFF3E4C59.toInt()
)

/** 开源仓库地址。 */
private const val REPO_URL = "https://github.com/NachoZz0/neteasePlayer"
private const val API_DOC_URL = "https://api.qijieya.cn/meting/"

/**
 * 设置页的三个层级。
 *
 * 用枚举而不是几个布尔量：层级是互斥的，用布尔量会出现「同时打开两个子页」的非法状态。
 */
private enum class SettingsPage { Main, Theme, LiquidGlass, Background, Player, About }

/**
 * 设置页。
 *
 * 一级只放入口（主题设置 / 背景设置 / 关于），具体选项都收进二级 ——
 * 之前一屏二十多项，找「背景模糊度」要滚半天。
 *
 * 所有改动即时生效并持久化，没有「保存」按钮：这类外观设置用户想立刻看到效果，
 * 多一步确认反而碍事。
 */
@Composable
fun SettingsScreen(
    appearance: Appearance,
    /** 当前背景图算出来的主色；没有背景图时为 null。 */
    extractedAccent: Int?,
    /** 第二个参数是点击位置（根坐标），用于圆形揭示动画的圆心。 */
    onThemeModeChange: (ThemeMode, Offset) -> Unit,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onAccentChange: (Int?) -> Unit,
    onAccentFromBackgroundChange: (Boolean) -> Unit,
    onGlobalBlurChange: (Boolean) -> Unit,
    onBottomFrostedChange: (Boolean) -> Unit,
    onBlurRadiusChange: (Float) -> Unit,
    onLiquidGlassBlurChange: (Float) -> Unit,
    onLiquidGlassRefractionHeightChange: (Float) -> Unit,
    onLiquidGlassRefractionAmountChange: (Float) -> Unit,
    onNavBarStyleChange: (BottomBarStyle) -> Unit,
    onAdaptiveGlassMenusChange: (Boolean) -> Unit,
    onLyricDepthChange: (Boolean) -> Unit,
    onAudioQualityChange: (String) -> Unit,
    onKeepProgressChange: (Boolean) -> Unit,
    onFadeEnabledChange: (Boolean) -> Unit,
    onFadeInChange: (Int) -> Unit,
    onFadeOutChange: (Int) -> Unit,
    onSkipOnErrorChange: (Boolean) -> Unit,
    onAllowConcurrentAudioChange: (Boolean) -> Unit,
    onDefaultPlayerViewChange: (String) -> Unit,
    onLyricFontScaleChange: (Float) -> Unit,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    /** 播放页盖在上面时为 true：此时返回键应该归播放页，不能先退二级页。 */
    playerOpen: Boolean = false,
    onBackgroundBlurChange: (Float) -> Unit,
    onBackgroundAlphaChange: (Float) -> Unit,
    updateState: UpdateUiState,
    onCheckUpdate: () -> Unit,
    contentBottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val glassSupported = rememberGlassSupported()
    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "-"
    }

    var page by remember { mutableStateOf(SettingsPage.Main) }

    // 手势返回：在二级页时先退回一级，而不是直接退出应用。
    // 播放页开着时让出返回键 —— 否则按返回会先关掉设置二级页，播放页纹丝不动。
    BackHandler(enabled = page != SettingsPage.Main && !playerOpen) {
        page = if (page == SettingsPage.LiquidGlass) SettingsPage.Theme else SettingsPage.Main
    }

    AnimatedContent(
        targetState = page,
        transitionSpec = {
            // 子页从右边推进来，回退时反向 —— 和系统设置的手感一致
            val forward = targetState.ordinal > initialState.ordinal
            val dir = if (forward) 1 else -1
            (
                slideInHorizontally(tween(260)) { width -> dir * width / 6 } +
                    fadeIn(tween(220))
                ) togetherWith (
                slideOutHorizontally(tween(260)) { width -> -dir * width / 6 } +
                    fadeOut(tween(160))
                )
        },
        label = "settings-page"
    ) { current ->
        when (current) {
            SettingsPage.Main -> MainPage(
                onOpenTheme = { page = SettingsPage.Theme },
                onOpenBackground = { page = SettingsPage.Background },
                onOpenPlayer = { page = SettingsPage.Player },
                onOpenAbout = { page = SettingsPage.About },
                contentBottomPadding = contentBottomPadding
            )

            SettingsPage.Theme -> ThemePage(
                appearance = appearance,
                glassSupported = glassSupported,
                onThemeModeChange = onThemeModeChange,
                onGlobalBlurChange = onGlobalBlurChange,
                onBottomFrostedChange = onBottomFrostedChange,
                onBlurRadiusChange = onBlurRadiusChange,
                onNavBarStyleChange = onNavBarStyleChange,
                onAdaptiveGlassMenusChange = onAdaptiveGlassMenusChange,
                onOpenLiquidGlassSettings = { page = SettingsPage.LiquidGlass },
                onBack = { page = SettingsPage.Main },
                contentBottomPadding = contentBottomPadding
            )

            SettingsPage.LiquidGlass -> LiquidGlassSettingsPage(
                appearance = appearance,
                glassSupported = glassSupported,
                onLiquidGlassBlurChange = onLiquidGlassBlurChange,
                onLiquidGlassRefractionHeightChange = onLiquidGlassRefractionHeightChange,
                onLiquidGlassRefractionAmountChange = onLiquidGlassRefractionAmountChange,
                onBack = { page = SettingsPage.Theme },
                contentBottomPadding = contentBottomPadding
            )

            SettingsPage.Player -> PlayerSettingsPage(
                appearance = appearance,
                onLyricDepthChange = onLyricDepthChange,
                onAudioQualityChange = onAudioQualityChange,
                onKeepProgressChange = onKeepProgressChange,
                onFadeEnabledChange = onFadeEnabledChange,
                onFadeInChange = onFadeInChange,
                onFadeOutChange = onFadeOutChange,
                onSkipOnErrorChange = onSkipOnErrorChange,
                onAllowConcurrentAudioChange = onAllowConcurrentAudioChange,
                onDefaultPlayerViewChange = onDefaultPlayerViewChange,
                onLyricFontScaleChange = onLyricFontScaleChange,
                onBack = { page = SettingsPage.Main },
                contentBottomPadding = contentBottomPadding
            )

            SettingsPage.Background -> BackgroundPage(
                appearance = appearance,
                extractedAccent = extractedAccent,
                onPickBackground = onPickBackground,
                onClearBackground = onClearBackground,
                onAccentChange = onAccentChange,
                onAccentFromBackgroundChange = onAccentFromBackgroundChange,
                onBackgroundBlurChange = onBackgroundBlurChange,
                onBackgroundAlphaChange = onBackgroundAlphaChange,
                onBack = { page = SettingsPage.Main },
                contentBottomPadding = contentBottomPadding
            )

            SettingsPage.About -> AboutPage(
                appearance = appearance,
                versionName = versionName,
                updateState = updateState,
                onAutoCheckUpdateChange = onAutoCheckUpdateChange,
                onCheckUpdate = onCheckUpdate,
                onBack = { page = SettingsPage.Main },
                contentBottomPadding = contentBottomPadding
            )
        }
    }
}

// ---------------------------------------------------------------- 一级

@Composable
private fun MainPage(
    onOpenTheme: () -> Unit,
    onOpenBackground: () -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenAbout: () -> Unit,
    contentBottomPadding: PaddingValues
) {
    LazyColumn(
        contentPadding = contentBottomPadding,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        item { PageTitle("设置") }

        item {
            EntryRow(
                icon = Icons.Default.DarkMode,
                title = "主题设置",
                subtitle = "深浅色 · 磨砂质感 · 底栏模糊",
                onClick = onOpenTheme
            )
            EntryRow(
                icon = Icons.Default.Wallpaper,
                title = "背景设置",
                subtitle = "背景图 · 模糊度 · 透明度 · 主题色",
                onClick = onOpenBackground
            )
            EntryRow(
                icon = Icons.Default.PlayArrow,
                title = "播放设置",
                subtitle = "播放页视觉与交互",
                onClick = onOpenPlayer
            )
            EntryRow(
                icon = Icons.Default.Info,
                title = "关于",
                subtitle = "版本 · 音源 · 开源地址 · 检查更新",
                onClick = onOpenAbout
            )
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun AboutPage(
    appearance: Appearance,
    versionName: String,
    updateState: UpdateUiState,
    onAutoCheckUpdateChange: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onBack: () -> Unit,
    contentBottomPadding: PaddingValues
) {
    val uriHandler = LocalUriHandler.current
    LazyColumn(
        contentPadding = contentPaddingSafe(contentBottomPadding),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        item { SubPageTitle(title = "关于", onBack = onBack) }

        item {
            SectionHeader(icon = Icons.Default.Info, title = "应用信息")
            InfoRow(label = "版本", value = versionName)
            SettingRow(
                title = "音源",
                subtitle = "感谢 祈杰の Meting-API · 点击查看接口文档"
            ) {
                TextButton(onClick = {
                    runCatching { uriHandler.openUri(API_DOC_URL) }
                }) { Text("接口文档") }
            }
            SettingRow(
                title = "开源地址",
                subtitle = "github.com/NachoZz0/neteasePlayer"
            ) {
                TextButton(onClick = {
                    runCatching { uriHandler.openUri(REPO_URL) }
                }) { Text("打开") }
            }
            Spacer(Modifier.height(22.dp))
        }

        item {
            SectionHeader(icon = Icons.Default.Refresh, title = "更新")
            SettingRow(
                title = "自动检查更新",
                subtitle = "启动后静默检查更新"
            ) {
                Switch(
                    checked = appearance.autoCheckUpdate,
                    onCheckedChange = onAutoCheckUpdateChange
                )
            }
            SettingRow(
                title = "检查更新",
                subtitle = when (updateState) {
                    UpdateUiState.Idle -> "获取最新版本"
                    UpdateUiState.Checking -> "正在检查…"
                    UpdateUiState.UpToDate -> "已经是最新版本"
                    is UpdateUiState.Failed -> updateState.message
                }
            ) {
                if (updateState is UpdateUiState.Checking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    TextButton(onClick = onCheckUpdate) { Text("立即检查") }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

// ---------------------------------------------------------------- 主题设置

@Composable
private fun ThemePage(
    appearance: Appearance,
    glassSupported: Boolean,
    onThemeModeChange: (ThemeMode, Offset) -> Unit,
    onGlobalBlurChange: (Boolean) -> Unit,
    onBottomFrostedChange: (Boolean) -> Unit,
    onBlurRadiusChange: (Float) -> Unit,
    onNavBarStyleChange: (BottomBarStyle) -> Unit,
    onAdaptiveGlassMenusChange: (Boolean) -> Unit,
    onOpenLiquidGlassSettings: () -> Unit,
    onBack: () -> Unit,
    contentBottomPadding: PaddingValues
) {
    LazyColumn(
        contentPadding = contentBottomPadding,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        item {
            SubPageTitle(title = "主题设置", onBack = onBack)
        }

        // ---- 深浅色
        item {
            SectionHeader(icon = Icons.Default.DarkMode, title = "深浅色")
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = appearance.themeMode == mode
                    // 记下这个按钮在根布局里的中心，圆形揭示就从这里扩散
                    var chipCenter by remember { mutableStateOf(Offset.Zero) }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                            .onGloballyPositioned { chipCenter = it.boundsInRoot().center }
                            .clickableNoRipple { onThemeModeChange(mode, chipCenter) }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
        }

        // ---- 磨砂与底栏
        item {
            SectionHeader(icon = Icons.Default.BlurOn, title = "磨砂与底栏")
            SettingRow(
                title = "全局磨砂质感(Android 13+)",
                subtitle = if (glassSupported) {
                    "为每个卡片添加半透明背景"
                } else {
                    "当前设备不支持（Android 13+）"
                }
            ) {
                Switch(
                    checked = appearance.globalBlur,
                    onCheckedChange = onGlobalBlurChange,
                    enabled = glassSupported
                )
            }
            // 底栏样式紧跟全局磨砂质感，之后再显示各样式自己的附加项。
            DropdownSettingRow(
                title = "底栏样式",
                subtitle = when (appearance.navBarStyle) {
                    BottomBarStyle.CLASSIC ->
                        "贴底整条导航栏"
                    BottomBarStyle.FLOATING ->
                        "悬浮胶囊导航栏"
                    BottomBarStyle.LIQUID_GLASS ->
                        "液态玻璃悬浮导航栏"
                },
                options = BottomBarStyle.entries.map { style -> style.name to style.label },
                selected = appearance.navBarStyle.name,
                onSelect = { value ->
                    BottomBarStyle.entries
                        .firstOrNull { style -> style.name == value }
                        ?.let(onNavBarStyleChange)
                }
            )
            when (appearance.navBarStyle) {
                BottomBarStyle.FLOATING -> {
                    SettingRow(
                        title = "悬浮底栏高级模糊(Android 13+)",
                        subtitle = if (glassSupported) {
                            "仅悬浮底栏生效"
                        } else {
                            "当前设备不支持（Android 13+）"
                        }
                    ) {
                        Switch(
                            checked = appearance.bottomFrosted,
                            onCheckedChange = onBottomFrostedChange
                        )
                    }
                    if (appearance.bottomFrosted) {
                        SliderRow(
                            title = "悬浮底栏模糊强度",
                            valueLabel = "${appearance.blurRadiusDp.roundToInt()} dp",
                            description = when {
                                appearance.blurRadiusDp <= 0f -> "关闭模糊"
                                appearance.blurRadiusDp < 12f -> "几乎看不出模糊"
                                appearance.blurRadiusDp < 30f -> "轻微模糊"
                                appearance.blurRadiusDp < 55f -> "标准模糊"
                                else -> "重度模糊"
                            },
                            value = appearance.blurRadiusDp,
                            range = 0f..80f,
                            steps = 15,
                            enabled = glassSupported,
                            onValueChange = onBlurRadiusChange
                        )
                    }
                }

                BottomBarStyle.LIQUID_GLASS -> {
                    SettingRow(
                        title = "液态玻璃参数",
                        subtitle = "模糊 ${appearance.liquidGlassBlurDp.roundToInt()} dp · " +
                            "折射 ${appearance.liquidGlassRefractionHeightDp.roundToInt()} / " +
                            "${appearance.liquidGlassRefractionAmountDp.roundToInt()} dp"
                    ) {
                        TextButton(onClick = onOpenLiquidGlassSettings) {
                            Text("调整")
                        }
                    }
                }

                BottomBarStyle.CLASSIC -> Unit
            }
            SettingRow(
                title = "液态玻璃二级菜单",
                subtitle = when {
                    !glassSupported ->
                        "当前设备不支持实时模糊，二级菜单保持原 Material 材质"
                    appearance.adaptiveGlassMenus ->
                        "播放队列、更多功能、定时播放、更新通知与公告使用 Adaptive Luminance Glass"
                    else -> "播放队列、定时播放、更新通知与公告保持原 Material 材质"
                }
            ) {
                Switch(
                    checked = appearance.adaptiveGlassMenus,
                    onCheckedChange = onAdaptiveGlassMenusChange,
                    enabled = glassSupported
                )
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

@Composable
private fun LiquidGlassSettingsPage(
    appearance: Appearance,
    glassSupported: Boolean,
    onLiquidGlassBlurChange: (Float) -> Unit,
    onLiquidGlassRefractionHeightChange: (Float) -> Unit,
    onLiquidGlassRefractionAmountChange: (Float) -> Unit,
    onBack: () -> Unit,
    contentBottomPadding: PaddingValues
) {
    LazyColumn(
        contentPadding = contentPaddingSafe(contentBottomPadding),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        item { SubPageTitle(title = "液态玻璃参数", onBack = onBack) }

        item {
            SectionHeader(icon = Icons.Default.BlurOn, title = "液态玻璃底栏")
            if (!glassSupported) {
                Text(
                    text = "当前设备不支持实时模糊，仍可使用半透明玻璃与高光效果。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
            }
            LiquidSliderRow(
                title = "液态玻璃模糊半径",
                valueLabel = "${appearance.liquidGlassBlurDp.roundToInt()} dp",
                description = when {
                    appearance.liquidGlassBlurDp <= 0f -> "关闭背景模糊，仅保留边缘折射与高光"
                    appearance.liquidGlassBlurDp <= 2f -> "通透，能看出背景色块流动"
                    appearance.liquidGlassBlurDp <= 10f -> "轻微磨砂，轮廓仍清晰"
                    appearance.liquidGlassBlurDp <= 20f -> "柔和磨砂"
                    else -> "重度模糊"
                },
                value = appearance.liquidGlassBlurDp,
                range = 0f..32f,
                enabled = glassSupported,
                onValueChange = onLiquidGlassBlurChange
            )
            LiquidSliderRow(
                title = "液态玻璃折射范围",
                valueLabel = "${appearance.liquidGlassRefractionHeightDp.roundToInt()} dp",
                description = when {
                    appearance.liquidGlassRefractionHeightDp <= 0f -> "关闭边缘折射"
                    appearance.liquidGlassRefractionHeightDp < 12f -> "轻微边缘弯折"
                    appearance.liquidGlassRefractionHeightDp <= 35f -> "胶囊边缘放大折射"
                    else -> "折射带较宽，背景在边缘明显弯折"
                },
                value = appearance.liquidGlassRefractionHeightDp,
                range = 0f..40f,
                enabled = glassSupported,
                onValueChange = onLiquidGlassRefractionHeightChange
            )
            LiquidSliderRow(
                title = "液态玻璃折射强度",
                valueLabel = "${appearance.liquidGlassRefractionAmountDp.roundToInt()} dp",
                description = when {
                    appearance.liquidGlassRefractionAmountDp <= 0f -> "关闭边缘折射"
                    appearance.liquidGlassRefractionAmountDp < 12f -> "轻微折射位移"
                    appearance.liquidGlassRefractionAmountDp <= 30f -> "通透且有明显玻璃厚度"
                    else -> "强折射，边缘内容位移较大"
                },
                value = appearance.liquidGlassRefractionAmountDp,
                range = 0f..40f,
                enabled = glassSupported,
                onValueChange = onLiquidGlassRefractionAmountChange
            )

            Spacer(Modifier.height(22.dp))
        }
    }
}

// ---------------------------------------------------------------- 播放设置

@Composable
private fun PlayerSettingsPage(
    appearance: Appearance,
    onLyricDepthChange: (Boolean) -> Unit,
    onLyricFontScaleChange: (Float) -> Unit,
    onAudioQualityChange: (String) -> Unit,
    onKeepProgressChange: (Boolean) -> Unit,
    onFadeEnabledChange: (Boolean) -> Unit,
    onFadeInChange: (Int) -> Unit,
    onFadeOutChange: (Int) -> Unit,
    onSkipOnErrorChange: (Boolean) -> Unit,
    onAllowConcurrentAudioChange: (Boolean) -> Unit,
    onDefaultPlayerViewChange: (String) -> Unit,
    onBack: () -> Unit,
    contentBottomPadding: PaddingValues
) {
    LazyColumn(
        contentPadding = contentBottomPadding,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        item { SubPageTitle(title = "播放设置", onBack = onBack) }

        item {
            SectionHeader(icon = Icons.Default.HighQuality, title = "音质")
            DropdownSettingRow(
                title = "默认音质",
                subtitle = "下载与在线播放优先使用这一档",
                options = listOf(
                    "128" to "128K",
                    "192" to "192K",
                    "320" to "320K",
                    "flac" to "FLAC"
                ),
                selected = appearance.audioQuality,
                onSelect = onAudioQualityChange
            )
            Spacer(Modifier.height(22.dp))
        }

        item {
            SectionHeader(icon = Icons.Default.Restore, title = "播放行为")
            SettingRow(
                title = "保留上次进度",
                subtitle = "再打开同一首歌时接着上次的位置播"
            ) {
                Switch(
                    checked = appearance.keepProgress,
                    onCheckedChange = onKeepProgressChange
                )
            }
            SettingRow(
                title = "淡入淡出",
                subtitle = if (appearance.fadeEnabled) {
                    "音量平滑过渡"
                } else {
                    "无"
                }
            ) {
                Switch(
                    checked = appearance.fadeEnabled,
                    onCheckedChange = onFadeEnabledChange
                )
            }
            Text(
                text = "淡入时长",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp)
            )
            ChoiceRow(
                options = listOf("200" to "0.2s", "500" to "0.5s", "1000" to "1s"),
                selected = appearance.fadeInMs.toString(),
                onSelect = { onFadeInChange(it.toIntOrNull() ?: 300) }
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "淡出时长",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp)
            )
            ChoiceRow(
                options = listOf("200" to "0.2s", "500" to "0.5s", "1000" to "1s"),
                selected = appearance.fadeOutMs.toString(),
                onSelect = { onFadeOutChange(it.toIntOrNull() ?: 300) }
            )
            Spacer(Modifier.height(14.dp))
            SettingRow(
                title = "失败自动下一首",
                subtitle = "音源获取失败时跳过"
            ) {
                Switch(
                    checked = appearance.skipOnError,
                    onCheckedChange = onSkipOnErrorChange
                )
            }
            SettingRow(
                title = "允许与其他应用同时播放音频",
                subtitle = if (appearance.allowConcurrentAudio) {
                    "可与其他应用同时播放音频"
                } else {
                    "其他应用播放音频时暂停"
                }
            ) {
                Switch(
                    checked = appearance.allowConcurrentAudio,
                    onCheckedChange = onAllowConcurrentAudioChange
                )
            }
            Spacer(Modifier.height(22.dp))
        }

        item {
            SectionHeader(icon = Icons.Default.MusicNote, title = "播放页面")
            DropdownSettingRow(
                title = "打开播放器默认显示",
                subtitle = "点开播放页时默认显示歌词还是封面",
                options = listOf(
                    "lyrics" to "歌词",
                    "cover" to "封面"
                ),
                selected = if (appearance.defaultPlayerView == "cover") "cover" else "lyrics",
                onSelect = onDefaultPlayerViewChange
            )
            Spacer(Modifier.height(22.dp))
        }

        item {
            SectionHeader(icon = Icons.Default.BlurOn, title = "歌词")
            val fontScaleKey = when {
                appearance.lyricFontScale < 0.93f -> "0.85"
                appearance.lyricFontScale > 1.3f -> "1.4"
                appearance.lyricFontScale > 1.1f -> "1.2"
                else -> "1.0"
            }
            DropdownSettingRow(
                title = "歌词字号",
                subtitle = "调整播放页歌词的显示大小",
                options = listOf(
                    "0.85" to "小",
                    "1.0" to "标准",
                    "1.2" to "大",
                    "1.4" to "特大"
                ),
                selected = fontScaleKey,
                onSelect = { onLyricFontScaleChange(it.toFloatOrNull() ?: 1f) }
            )
            Spacer(Modifier.height(14.dp))
            SettingRow(
                title = "景深效果",
                subtitle = "为未播放歌词添加景深效果"
            ) {
                Switch(
                    checked = appearance.lyricDepth,
                    onCheckedChange = onLyricDepthChange
                )
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

// ---------------------------------------------------------------- 播放设置

/** 左边设置名、右边下拉选项，和开关行保持同一套版式。 */
@Composable
private fun DropdownSettingRow(
    title: String,
    subtitle: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.first == selected }?.second ?: selected

    SettingRow(title = title, subtitle = subtitle) {
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(text = label, style = MaterialTheme.typography.labelLarge)
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { (value, text) ->
                    DropdownMenuItem(
                        text = { Text(text) },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

/** 下拉选择：用于音质、默认播放页面这类选项较多的设置。 */
@Composable
private fun DropdownRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.first == selected }?.second ?: selected
    Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Start,
                style = MaterialTheme.typography.bodyMedium
            )
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** 一排胶囊选项，用于「播放页样式」「默认音质」这类单选。 */
@Composable
private fun ChoiceRow(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                    )
                    .clickableNoRipple { onSelect(value) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 背景设置

@Composable
private fun BackgroundPage(
    appearance: Appearance,
    extractedAccent: Int?,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onAccentChange: (Int?) -> Unit,
    onAccentFromBackgroundChange: (Boolean) -> Unit,
    onBackgroundBlurChange: (Float) -> Unit,
    onBackgroundAlphaChange: (Float) -> Unit,
    onBack: () -> Unit,
    contentBottomPadding: PaddingValues
) {
    LazyColumn(
        contentPadding = contentPaddingSafe(contentBottomPadding),
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        item { SubPageTitle(title = "背景设置", onBack = onBack) }

        // ---- 背景图
        item {
            SectionHeader(icon = Icons.Default.Wallpaper, title = "背景图")
            SettingRow(
                title = if (appearance.backgroundPath == null) "使用内置插画" else "已设置自定义背景",
                subtitle = if (appearance.backgroundPath == null) {
                    "从相册选一张图"
                } else {
                    "图片已保存"
                }
            ) {
                TextButton(onClick = onPickBackground) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (appearance.backgroundPath == null) "选择" else "更换")
                }
            }
            if (appearance.backgroundPath != null) {
                SettingRow(title = "恢复默认背景", subtitle = "删除已保存的背景图") {
                    TextButton(onClick = onClearBackground) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("恢复")
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // ---- 模糊度 / 透明度
        item {
            SectionHeader(icon = Icons.Default.BlurOn, title = "背景效果")
            SliderRow(
                title = "模糊度",
                valueLabel = "${appearance.bgBlurDp.roundToInt()} dp",
                description = when {
                    appearance.bgBlurDp <= 0f -> "不模糊"
                    appearance.bgBlurDp <= 10f -> "轻微虚化"
                    appearance.bgBlurDp < 24f -> "明显虚化"
                    else -> "重度虚化"
                },
                value = appearance.bgBlurDp,
                range = 0f..40f,
                steps = 19,
                onValueChange = onBackgroundBlurChange
            )
            SliderRow(
                title = "透明度",
                valueLabel = "${(appearance.bgAlpha * 100).roundToInt()}%",
                description = when {
                    appearance.bgAlpha >= 0.99f -> "完全不透明"
                    appearance.bgAlpha >= 0.6f -> "稍微透出一点底色"
                    else -> "很淡，几乎只剩底色（最低 10%）"
                },
                value = appearance.bgAlpha,
                range = 0.1f..1f,
                steps = 16,
                onValueChange = onBackgroundAlphaChange
            )
            Spacer(Modifier.height(22.dp))
        }

        // ---- 主题色
        item {
            SectionHeader(icon = Icons.Default.Palette, title = "主题色")
            SettingRow(
                title = "从背景图取色",
                subtitle = if (appearance.backgroundPath == null) {
                    "先设置一张背景图才能取色"
                } else {
                    "自动选择背景里的颜色当主题色"
                }
            ) {
                Switch(
                    checked = appearance.accentFromBackground,
                    onCheckedChange = onAccentFromBackgroundChange,
                    enabled = appearance.backgroundPath != null
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val swatches = buildList {
                    add(null)
                    if (extractedAccent != null) add(extractedAccent)
                    addAll(PRESET_COLORS)
                }
                swatches.forEach { argb ->
                    ColorSwatch(
                        argb = argb,
                        selected = appearance.accentColor == argb,
                        onClick = { onAccentChange(argb) }
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
        }
    }
}

// ---------------------------------------------------------------- 公共组件

/** 二级页底部多留一点，避免最后一项贴着底栏。 */
private fun contentPaddingSafe(base: PaddingValues): PaddingValues = base

@Composable
private fun PageTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 18.dp)
    )
}

/** 二级页标题栏：返回箭头 + 标题。 */
@Composable
private fun SubPageTitle(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 20.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String) {
    Row(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}

/** 一级页里的「进入二级」入口。 */
@Composable
private fun EntryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .glassCard(corner = 16.dp)
            .clickableNoRipple(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** 一行「标题 + 说明 + 右侧控件」。 */
@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .glassCard(corner = 14.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

/** 一行只读信息。 */
@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium)
    }
}

/** 带标题、数值、说明的滑杆。 */
@Composable
private fun SliderRow(
    title: String,
    valueLabel: String,
    description: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .glassCard(corner = 14.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            enabled = enabled
        )
    }
}

/** 液态玻璃参数页专用：Demo 同款胶囊滑块卡片。 */
@Composable
private fun LiquidSliderRow(
    title: String,
    valueLabel: String,
    description: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .glassCard(corner = 14.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.weight(1f))
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = description,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LiquidGlassSlider(
            value = { value },
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

/**
 * 一个色块。
 *
 * [argb] 为 null 表示「默认色」—— 用一个带斜线的圆表示，而不是硬塞一个蓝色，
 * 免得用户以为「默认」就是某个具体颜色。
 */
@Composable
private fun ColorSwatch(
    argb: Int?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val size = 30.dp
    val ringColor = if (selected) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(argb?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant)
            .border(width = if (selected) 2.dp else 1.dp, color = ringColor, shape = CircleShape)
            .clickableNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        when {
            argb == null -> Text(
                text = "默认",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            selected -> Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
