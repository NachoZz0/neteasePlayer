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
     * 底部栏（导航栏 + 迷你播放器）的磨砂玻璃质感。
     *
     * 字段名沿用 navBarFrosted，是为了不把用户已经选过的设置冲掉。
     */
    @SerializedName("navBarFrosted") val bottomFrosted: Boolean = false,
    /**
     * 全局磨砂质感。
     *
     * 开启后歌曲卡片、歌单行、主要按钮变成半透明的「玻璃」。
     *
     * ⚠️ 它**不再模糊背景**：背景的模糊由 [bgBlurDp] 单独控制。
     * 两者分开是因为「我想让卡片有磨砂感」和「我想让背景糊一点」是两件事，
     * 绑在一起会逼用户二选一。
     */
    @SerializedName("globalBlur") val globalBlur: Boolean = false,
    /** 背景图模糊度（dp）。0 = 不模糊。 */
    @SerializedName("bgBlurDp") val bgBlurDp: Float = 0f,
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
    /**
     * 底部导航栏是否悬浮。
     *
     * true = 浮在内容上的胶囊；false = 贴底的整条导航栏。
     */
    @SerializedName("floatingNavBar") val floatingNavBar: Boolean = true,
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
