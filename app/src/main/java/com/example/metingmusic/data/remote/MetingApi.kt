package com.example.metingmusic.data.remote

import com.example.metingmusic.data.model.Song
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Meting API 客户端。
 *
 * 接口文档：https://api.qijieya.cn/meting/
 *
 * 所有接口都是 GET，公共参数：
 *  - server: netease(默认) / tencent
 *  - type  : name | artist | url | pic | lrc | song | search | playlist
 *  - id    : 对应类型的 ID（search 时是关键词）
 *
 * 关键点：type=url 与 type=pic 返回的是 302 跳转，需要用 OkHttp 跟随重定向拿到最终直链。
 */
class MetingApi(
    private val client: OkHttpClient = defaultClient,
    private val baseUrl: String = DEFAULT_BASE_URL
) {

    private val gson = Gson()

    /** 搜索结果 / 单曲 / 歌单，统一是 Song 数组。 */
    suspend fun search(
        keyword: String,
        server: String = SERVER_NETEASE,
        page: Int = 1,
        limit: Int = 30,
        searchType: Int = 1
    ): List<Song> = withContext(Dispatchers.IO) {
        // 网易云搜索直接走官方公开搜索接口，元数据稳定且支持中文；
        // 音频/封面/歌词仍使用 Meting 端点，后续播放链路保持不变。
        if (server == SERVER_NETEASE && searchType == 1) {
            val direct = try {
                searchNeteaseDirect(keyword, page, limit)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (!direct.isNullOrEmpty()) return@withContext direct
        }

        val url = buildUrl {
            addQueryParameter("server", server)
            addQueryParameter("type", "search")
            addQueryParameter("id", keyword)
            addQueryParameter("page", page.toString())
            addQueryParameter("limit", limit.toString())
            // 当前上游接口显式携带默认值 search_type=1 时会直接返回 []，
            // 只有非默认搜索类型才传该参数。
            if (searchType != 1) {
                addQueryParameter("search_type", searchType.toString())
            }
        }
        var lastError: Exception? = null
        for (attempt in 1..SEARCH_MAX_ATTEMPTS) {
            try {
                val json = getText(url)
                detectApiError(json)?.let { throw IOException(it) }
                val trimmed = json.trim()
                if (!trimmed.startsWith("[")) {
                    throw IOException("搜索响应格式异常")
                }
                val list = parseSongList(trimmed)
                if (list.isNotEmpty() || attempt == SEARCH_MAX_ATTEMPTS) {
                    return@withContext list
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt == SEARCH_MAX_ATTEMPTS) break
            }
            delay(SEARCH_RETRY_DELAY_MS * attempt)
        }
        throw lastError ?: IOException("搜索失败，请稍后重试")
    }

    suspend fun song(
        id: String,
        server: String = SERVER_NETEASE
    ): Song? = withContext(Dispatchers.IO) {
        val url = buildUrl {
            addQueryParameter("server", server)
            addQueryParameter("type", "song")
            addQueryParameter("id", id)
        }
        parseSongList(getText(url)).firstOrNull()
    }

    /**
     * 拉取歌单。
     *
     * ⚠️ 接口的坑：歌单号无效时它**不返回 404**，而是 HTTP 200 + `[{"error":"unknown playlist id"}]`。
     * 如果直接交给 Gson 反序列化成 List<Song>，会得到一条所有字段为空字符串的「幽灵歌曲」，
     * 界面上表现为「导入成功但歌单里有一首空歌」。所以这里必须显式探测 error 字段。
     */
    suspend fun playlist(
        id: String,
        server: String = SERVER_NETEASE
    ): List<Song> = withContext(Dispatchers.IO) {
        val url = buildUrl {
            addQueryParameter("server", server)
            addQueryParameter("type", "playlist")
            addQueryParameter("id", id)
        }
        val json = getText(url)
        detectApiError(json)?.let { throw IOException(it) }
        parseSongList(json)
    }

    /**
     * 解析歌曲的真实播放直链。
     * 传入的 [songUrl] 必须是 API 给出的 ...&type=url&id=xxx 接口地址，
     * 这里会跟随 302 拿到 mp3/flac 的最终地址。
     */
    suspend fun resolvePlayUrl(
        songUrl: String,
        br: Int = BR_320
    ): String? = withContext(Dispatchers.IO) {
        val final = followRedirect(withBr(songUrl, br)) ?: return@withContext null
        // 有些音源会返回一个 404 的占位地址，过滤掉
        if (final.contains("404") && !final.endsWith(".mp3")) null else final
    }

    /** 解析封面图真实直链，可指定分辨率。 */
    suspend fun resolvePicUrl(picUrl: String, size: Int = 500): String? =
        withContext(Dispatchers.IO) {
            var url = picUrl
            url = url.replace(Regex("[?&]cover=\\d+"), "")
            url = url.replace(Regex("[?&]size=\\d+"), "")
            val sep = if (url.contains("?")) "&" else "?"
            url = "$url${sep}cover=$size"
            followRedirect(url)
        }

    /** 获取 LRC 歌词文本。 */
    suspend fun lyrics(lrcUrl: String): String = withContext(Dispatchers.IO) {
        getText(lrcUrl)
    }

    // ---------------------------------------------------------------- 内部工具

    private suspend fun getText(url: String): String = withContext(Dispatchers.IO) {
        awaitResponse(url).use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} for $url")
            resp.body?.string().orEmpty()
        }
    }

    /** 跟随重定向，拿到 Location 最终指向的地址（不下载 body）。 */
    private suspend fun followRedirect(url: String): String? = withContext(Dispatchers.IO) {
        awaitResponse(url).use { resp ->
            when {
                resp.isRedirect -> resp.header("Location")
                resp.isSuccessful -> resp.request.url.toString()
                else -> null
            }
        }
    }

    /**
     * 挂起等待 OkHttp 响应；协程取消时同步取消底层 Call。
     *
     * 不用阻塞式 `execute()` + `withContext(IO)`：那样协程取消不会关闭连接，
     * 用户快速改搜索词或取消下载后，旧请求仍会占用网络直到超时。
     */
    private suspend fun awaitResponse(url: String): Response = suspendCancellableCoroutine { cont ->
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        val call = client.newCall(request)
        cont.invokeOnCancellation { call.cancelQuietly() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (cont.isActive) cont.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response) { _, _, _ -> response.close() }
                } else {
                    response.close()
                }
            }
        })
    }

    private fun withBr(songUrl: String, br: Int): String = streamUrl(songUrl, br)

    private fun buildUrl(block: HttpUrl.Builder.() -> Unit): String {
        val base = baseUrl.toHttpUrlOrNull() ?: throw IllegalStateException("非法 baseUrl")
        return base.newBuilder().apply(block).build().toString()
    }

    private fun parseSongList(json: String): List<Song> {
        if (json.isBlank()) return emptyList()
        val type = object : TypeToken<List<Song>>() {}.type
        return runCatching { gson.fromJson<List<Song>>(json, type) }.getOrNull().orEmpty()
    }

    private suspend fun searchNeteaseDirect(
        keyword: String,
        page: Int,
        limit: Int
    ): List<Song> {
        val safePage = page.coerceAtLeast(1)
        val safeLimit = limit.coerceIn(1, 100)
        val base = NETEASE_SEARCH_URL.toHttpUrlOrNull()
            ?: throw IOException("网易云搜索地址无效")
        val url = base.newBuilder()
            .addQueryParameter("s", keyword)
            .addQueryParameter("type", "1")
            .addQueryParameter("offset", ((safePage - 1) * safeLimit).toString())
            .addQueryParameter("total", "true")
            .addQueryParameter("limit", safeLimit.toString())
            .build()
            .toString()
        val json = awaitResponse(url).use { response ->
            if (!response.isSuccessful) throw IOException("搜索失败（HTTP ${response.code}）")
            response.body?.string().orEmpty()
        }
        val data = gson.fromJson(json, NeteaseSearchResponse::class.java)
            ?: throw IOException("搜索响应为空")
        if (data.code != 200) throw IOException("搜索服务返回错误（${data.code}）")

        return data.result?.songs.orEmpty().mapNotNull { item ->
            val id = item.id
            if (id <= 0L) return@mapNotNull null
            val idText = id.toString()
            val picId = item.album?.picId ?: 0L
            val urlEndpoint = buildUrl {
                addQueryParameter("server", SERVER_NETEASE)
                addQueryParameter("type", "url")
                addQueryParameter("id", idText)
            }
            val picEndpoint = if (picId > 0L) {
                buildUrl {
                    addQueryParameter("server", SERVER_NETEASE)
                    addQueryParameter("type", "pic")
                    addQueryParameter("id", picId.toString())
                }
            } else {
                ""
            }
            val lrcEndpoint = buildUrl {
                addQueryParameter("server", SERVER_NETEASE)
                addQueryParameter("type", "lrc")
                addQueryParameter("id", idText)
            }
            val artist = item.artists.orEmpty()
                .mapNotNull { it.name?.takeIf(String::isNotBlank) }
                .joinToString("/")
                .ifBlank { "未知歌手" }
            Song(
                name = item.name?.trim().orEmpty().ifEmpty { "未知歌曲" },
                artist = artist,
                url = urlEndpoint,
                pic = picEndpoint,
                lrc = lrcEndpoint,
                server = SERVER_NETEASE
            )
        }
    }

    /**
     * 探测 Meting 的「HTTP 200 但是错误」响应。
     *
     * 形如 `[{"error":"unknown playlist id"}]`，状态码是 200，body 也是个合法 JSON 数组。
     * 直接反序列化会得到一条空歌曲，所以要先把这个 error 字段捞出来。
     */
    private fun detectApiError(json: String): String? {
        if (json.isBlank()) return null
        val trimmed = json.trim()
        if (!trimmed.startsWith("[") && !trimmed.startsWith("{")) return null
        return runCatching {
            val obj = gson.fromJson(trimmed, com.google.gson.JsonElement::class.java)
            val errorMember = when {
                obj.isJsonArray -> obj.asJsonArray.firstOrNull()?.takeIf { it.isJsonObject }
                    ?.asJsonObject?.get("error")
                obj.isJsonObject -> obj.asJsonObject.get("error")
                else -> null
            }
            errorMember?.takeIf { it.isJsonPrimitive }?.asString
        }.getOrNull()?.let { friendlyError(it) }
    }

    /** 把接口的英文错误翻成用户能看懂的话。 */
    private fun friendlyError(raw: String): String = when {
        raw.contains("unknown playlist", ignoreCase = true) ->
            "歌单不存在或未公开，请检查歌单号"
        raw.contains("unknown", ignoreCase = true) ->
            "没有找到该内容，请检查 ID 是否正确"
        else -> raw
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://api.qijieya.cn/meting/"
        private const val NETEASE_SEARCH_URL = "https://music.163.com/api/search/get/web"
        private const val SEARCH_MAX_ATTEMPTS = 3
        private const val SEARCH_RETRY_DELAY_MS = 350L

        const val SERVER_NETEASE = "netease"
        /** 保留常量仅为兼容 Meting 协议；QQ 音乐（tencent）经实测绝大多数歌曲解析失败，已下线。 */
        const val SERVER_TENCENT = "tencent"

        const val BR_FLAC = 2000
        const val BR_320 = 320
        const val BR_192 = 192
        const val BR_128 = 128

        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

        /**
         * 网易云 CDN 会校验 UA，播放器拉流时必须带上同一个 UA，
         * 否则会拿到 403。所以这里把它暴露出去给 ExoPlayer 用。
         */
        const val MEDIA_USER_AGENT = USER_AGENT

        /**
         * 给 `type=url` 接口地址补上 br 参数，得到「可以直接交给播放器」的地址。
         *
         * 这个地址本身仍然是个 302 跳转端点 —— 但 ExoPlayer 自己会跟随重定向，
         * 所以不必先解析出真实直链再播放。这样整个播放队列都能一次性塞进播放器，
         * 通知栏的上一首/下一首才有东西可切。
         */
        fun streamUrl(songUrl: String, br: Int): String {
            // 用 HttpUrl 重建，避免 `?br=...` 位于首个参数时拼出无问号的非法地址。
            val parsed = songUrl.toHttpUrlOrNull()
            if (parsed != null) {
                return parsed.newBuilder()
                    .removeAllQueryParameters("br")
                    .addQueryParameter("br", br.toString())
                    .build()
                    .toString()
            }
            val cleaned = songUrl.replace(Regex("[?&]br=\\d+"), "")
            val sep = if (cleaned.contains("?")) "&" else "?"
            return "$cleaned${sep}br=$br"
        }

        /** 设置页音质选项与 ExoPlayer 码率参数之间的唯一映射。 */
        fun bitrateFromQuality(quality: String): Int = when (quality.trim().lowercase()) {
            "128" -> BR_128
            "192" -> BR_192
            "flac" -> BR_FLAC
            else -> BR_320
        }

        fun qualityFromBitrate(br: Int): String = when (br) {
            BR_128 -> "128"
            BR_192 -> "192"
            BR_FLAC -> "flac"
            else -> "320"
        }

        val defaultClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}

private data class NeteaseSearchResponse(
    val code: Int = 0,
    val result: NeteaseSearchResult? = null
)

private data class NeteaseSearchResult(
    val songs: List<NeteaseSearchSong>? = null
)

private data class NeteaseSearchSong(
    val id: Long = 0L,
    val name: String? = null,
    val artists: List<NeteaseSearchArtist>? = null,
    val album: NeteaseSearchAlbum? = null
)

private data class NeteaseSearchArtist(
    val name: String? = null
)

private data class NeteaseSearchAlbum(
    val picId: Long = 0L
)

/** 复用 OkHttp 的 Call 取消能力。 */
internal fun Call.cancelQuietly() = runCatching { cancel() }
