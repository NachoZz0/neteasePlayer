package com.example.metingmusic.data.local

import android.content.Context
import androidx.compose.runtime.Immutable
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName

/** 深浅色模式。 */
enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色")
}

/** 底栏外观。 */
enum class BottomBarStyle(val label: String) {
    /** 贴底整条导航栏。 */
    CLASSIC("经典底栏"),
    /** 悬浮胶囊导航栏。 */
    FLOATING("悬浮胶囊"),
    /** iOS 26 Liquid Glass 悬浮液态玻璃底栏。 */
    LIQUID_GLASS("iOS 26 液态玻璃")
}

/**
 * 外观设置。
 *
 * 全部收在一个对象里，方便一次性读写 —— 这些项之间是有关联的
 * （比如「从背景图取色」依赖背景图存在），分开存容易出现半更新状态。
 */
@Immutable
data class Appearance(
    @SerializedName("themeMode") val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 自定义背景图的本地绝对路径；null 表示用内置插画。 */
    @SerializedName("backgroundPath") val backgroundPath: String? = null,
    /** 自定义主题色（ARGB）；null 表示用默认的淡蓝。 */
    @SerializedName("accentColor") val accentColor: Int? = null,
    /** 是否让主题色跟随背景图自动取色。 */
    @SerializedName("accentFromBackground") val accentFromBackground: Boolean = false,
    /**
     * 旧悬浮底栏（FLOATING）的高级模糊开关。
     *
     * Liquid Glass 始终开启实时模糊与折射，不再读取此字段。
     * 字段名沿用 navBarFrosted，是为了不把用户已经选过的设置冲掉。
     */
    @SerializedName("navBarFrosted") val bottomFrosted: Boolean = true,
    /**
     * 全局磨砂质感。
     *
     * 开启后歌曲卡片、歌单行、主要按钮变成半透明的「玻璃」。
     *
     * ⚠️ 它**不再模糊背景**：背景的模糊由 [bgBlurDp] 单独控制。
     * 两者分开是因为「我想让卡片有磨砂感」和「我想让背景糊一点」是两件事，
     * 绑在一起会逼用户二选一。
     */
    @SerializedName("globalBlur") val globalBlur: Boolean = true,
    /**
     * 二级菜单（播放队列、播放页更多功能、定时播放、更新通知、公告）
     * 是否改用 Adaptive Luminance Glass。
     */
    @SerializedName("adaptiveGlassMenus") val adaptiveGlassMenus: Boolean = true,
    /** 背景图模糊度（dp）。0 = 不模糊。 */
    @SerializedName("bgBlurDp") val bgBlurDp: Float = 10f,
    /** 背景图不透明度。1 = 完全不透明。 */
    @SerializedName("bgAlpha") val bgAlpha: Float = 1f,
    /** 默认音质：128 / 192 / 320 / flac。 */
    @SerializedName("audioQuality") val audioQuality: String = "320",
    /** 下次打开同一首歌时回到上次的播放位置。 */
    @SerializedName("keepProgress") val keepProgress: Boolean = true,
    /** 某首歌放不出来时自动跳下一首。 */
    @SerializedName("skipOnError") val skipOnError: Boolean = true,
    /**
     * 允许与其他应用同时播放音频。
     *
     * false（默认）= 接管系统音频焦点，其他应用播放音乐时会暂停本应用，
     * 本应用开始播放时也会按系统规则打断其他应用（标准播放器行为）。
     * true = 不抢占音频焦点，可与其他应用同时出声（可能混音）。
     */
    @SerializedName("allowConcurrentAudio") val allowConcurrentAudio: Boolean = false,
    /** 淡入淡出总开关；关掉后时长设置不生效。 */
    @SerializedName("fadeEnabled") val fadeEnabled: Boolean = true,
    /** 淡入时长（毫秒）。 */
    @SerializedName("fadeInMs") val fadeInMs: Int = 200,
    /** 淡出时长（毫秒），0 = 关闭。 */
    @SerializedName("fadeOutMs") val fadeOutMs: Int = 200,
    /** 歌词景深：非当前行按距离渐隐 + 轻微失焦。 */
    @SerializedName("lyricDepth") val lyricDepth: Boolean = true,
    /** 歌词字号倍率（0.8~1.5）。 */
    @SerializedName("lyricFontScale") val lyricFontScale: Float = 1f,
    /**
     * 底部栏背景模糊的强度（dp）。
     *
     * 范围 0~80：0 等于关掉模糊只留半透明，80 基本糊成一片色块。
     * 参考 NeriPlayer 的默认值是 18~28dp；这里默认给 60dp，因为列表是白字小图标，
     * 同样的半径下比纯色封面更容易看出轮廓，要更糊一点才像参考图。
     */
    @SerializedName("blurRadiusDp") val blurRadiusDp: Float = 60f,
    // 仅用于 FLOATING（悬浮胶囊）样式；Liquid Glass 使用独立的三个参数。
    /**
     * 底部导航栏是否悬浮。
     *
     * true = 浮在内容上的胶囊；false = 贴底的整条导航栏。
     */
    @SerializedName("floatingNavBar") val floatingNavBar: Boolean = true,
    /**
     * 底栏样式。
     *
     * 新安装默认使用 iOS 26 Liquid Glass；旧版 JSON 没有这个字段时，
     * [parseAppearanceJson] 会按旧的 floatingNavBar 迁移，避免升级后突然变样。
     */
    @SerializedName("navBarStyle") val navBarStyle: BottomBarStyle = BottomBarStyle.LIQUID_GLASS,
    /**
     * iOS 26 Liquid Glass 背景模糊半径（dp），与旧悬浮底栏的 [blurRadiusDp] 独立。
     * 默认 2dp，呈现通透、边缘折射明显的玻璃质感。
     */
    @SerializedName("liquidGlassBlurDp") val liquidGlassBlurDp: Float = 2f,
    /** Liquid Glass 胶囊边缘折射范围（dp）。0 = 关闭边缘折射。 */
    @SerializedName("liquidGlassRefractionHeightDp") val liquidGlassRefractionHeightDp: Float = 35f,
    /** Liquid Glass 胶囊边缘折射强度（dp），幅度越大边缘弯折越明显。 */
    @SerializedName("liquidGlassRefractionAmountDp") val liquidGlassRefractionAmountDp: Float = 30f,
    /**
     * 打开播放器默认显示的页面样式："lyrics"（歌词）或 "cover"（MP3 封面）。
     */
    @SerializedName("defaultPlayerView") val defaultPlayerView: String = "lyrics",
    /** 启动时是否静默检查 GitHub Release；默认开启。 */
    @SerializedName("autoCheckUpdate") val autoCheckUpdate: Boolean = true
)

/**
 * 兼容旧版设置 JSON。
 *
 * Gson 不走 Kotlin 构造器：旧 JSON 缺少新增字段时，布尔值会变 false、浮点会变 0。
 * 先用当前默认值补齐缺失键，再反序列化，升级后新增的默认值才不会被吞掉。
 */
internal fun parseAppearanceJson(gson: Gson, json: String): Appearance {
    val saved = JsonParser.parseString(json).asJsonObject
    val merged = saved.deepCopy()
    // navBarStyle 是后加的字段：旧数据没有它时，从旧的 floatingNavBar 推导，
    // 而不是直接套用新安装的 Liquid Glass 默认值。
    if (!merged.has("navBarStyle")) {
        val legacyFloating = if (saved.has("floatingNavBar")) {
            runCatching { saved.get("floatingNavBar").asBoolean }.getOrDefault(true)
        } else {
            true
        }
        merged.addProperty(
            "navBarStyle",
            if (legacyFloating) BottomBarStyle.FLOATING.name else BottomBarStyle.CLASSIC.name
        )
    }
    // 旧数据没有底栏实时效果开关时沿用旧默认值 false；
    // 全新安装则直接开启 Liquid Glass 实时效果（Appearance 默认 true）。
    if (!merged.has("navBarFrosted")) {
        merged.addProperty("navBarFrosted", false)
    }
    // 旧版数据没有全局磨砂字段时沿用旧默认值 false；
    // 全新安装默认开启全局磨砂质感。
    if (!merged.has("globalBlur")) {
        merged.addProperty("globalBlur", false)
    }
    // 旧配置没有二级菜单玻璃开关时沿用原 Material 菜单；
    // 全新安装默认开启 Adaptive Luminance Glass。
    if (!merged.has("adaptiveGlassMenus")) {
        merged.addProperty("adaptiveGlassMenus", false)
    }
    val defaults = gson.toJsonTree(Appearance()).asJsonObject
    defaults.entrySet().forEach { (key, value) ->
        if (!merged.has(key)) merged.add(key, value)
    }
    return gson.fromJson(merged, Appearance::class.java)
}

/**
 * 外观设置的持久化。
 *
 * 存在 SharedPreferences 里（一个 JSON），和项目里其他 Store 保持一致。
 */
class AppearanceStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun load(): Appearance {
        val json = prefs.getString(KEY_APPEARANCE, null) ?: return Appearance()
        return runCatching { parseAppearanceJson(gson, json) }
            .getOrNull() ?: Appearance()
    }

    fun save(appearance: Appearance) {
        prefs.edit()
            .putString(KEY_APPEARANCE, gson.toJson(appearance))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "meting_appearance"
        private const val KEY_APPEARANCE = "appearance_json"

        @Volatile
        private var instance: AppearanceStore? = null

        fun get(context: Context): AppearanceStore =
            instance ?: synchronized(this) {
                instance ?: AppearanceStore(context.applicationContext).also { instance = it }
            }
    }
}
