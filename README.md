# 音乐（Android 播放器）

一个基于 [Meting API](https://api.qijieya.cn/meting/) 的 Android 音乐播放器，使用 **Kotlin + Jetpack Compose + Media3 (ExoPlayer)** 构建。

支持搜索播放、导入网易云歌单、全屏歌词、后台播放等完整能力。

当前版本 1.4.3，变更记录见 [CHANGELOG.md](CHANGELOG.md)。

---

## 功能特性

| 功能 | 说明 |
| --- | --- |
| 歌曲搜索 | 输入关键词实时搜索（400ms 防抖） |
| **歌单导入** | 输入网易云歌单号或粘贴分享链接，一键拉取整个歌单 |
| 歌单收藏 | 搜索结果可「添加到歌单」，自建歌单本地持久化 |
| **本地音乐导入** | 导入前提示保存位置与支持格式；可从系统文件选择器批量导入，导入后支持单曲或批量加入歌单 |
| **自定义 LRC** | 本地歌曲可导入 `.lrc` 自定义歌词；无封面 / 无歌词时显示提示 |
| **歌单内搜索** | 顶栏放大镜展开，按歌名 / 歌手过滤，保留原始队列位置 |
| 封面直放 | 点歌单封面直接开播，随机起播 |
| 播放控制 | 播放 / 暂停、上一首 / 下一首、进度条拖拽跳转 |
| **全屏歌词** | 歌词为主视觉，当前行放大高亮、自动滚动、点击歌词行跳转 |
| 歌词景深 | 非当前行按距离渐隐失焦，手滑时自动关闭，可关 |
| 歌词字号 | 小 / 标准 / 大 / 特大四档，可在播放设置中下拉选择 |
| **Liquid Glass 底栏** | 按 AndroidLiquidGlass Catalog 的 Bottom Tabs 实现：外层与选中态双层 backdrop、实时模糊、AGSL 边缘折射与高光；选中胶囊内置轻微模糊并可按住跨标签拖动，带 spring 落位、速度形变、按压色散/内阴影反馈；液态玻璃模式下的迷你播放器复用「悬浮胶囊」布局并套用液态玻璃材质；可选完全不透明的经典底栏 / 悬浮胶囊 / 液态玻璃三种样式 |
| 播放队列 | 底部弹出式队列面板，支持下一首播放、上移 / 下移、移出队列 |
| 在线缓存 | 512 MB LRU 播放缓存，常播歌曲二次加载更快 |
| 音质选择 | 128K / 192K / 320K / FLAC 四档音质 |
| 音频焦点 | 可开启「与其他应用同时播放音频」，默认独占（跟随系统音频焦点） |
| 循环模式 | 顺序播放 → 列表循环 → 单曲循环 → 随机 |
| 淡入淡出 | 播放 / 暂停 / 切歌时音量平滑过渡，时长可调 |
| LRC 歌词 | 自动解析时间轴，剔除「作词/作曲」等制作人员行 |
| 后台播放 | 前台服务 + MediaSession，切后台 / 锁屏继续播放 |
| 通知栏控制 | Media3 自动生成系统媒体通知与锁屏控制卡片 |
| **主题切换** | 深浅色切换带圆形揭示动画，可从任意点击位置扩散 |
| 外观设置 | 背景图、自动取色、底栏样式；新安装默认开启全局磨砂质感与 10dp 背景模糊；悬浮底栏保留独立模糊强度，液态玻璃默认 2dp 模糊半径 / 35dp 折射范围 / 30dp 折射强度；兼容深浅色、自定义主题色与背景图 |
| **自适应亮度液态玻璃二级菜单** | 可开关；播放队列、播放页更多功能、定时播放、更新通知、公告使用 Adaptive Luminance Glass：局部采样 5×5 平均亮度，自动调整明暗、对比度、模糊与前景色，暗部保留透明背景与无色薄雾而不压成黑块 |
| 更新与公告 | 可关闭启动自动检查更新；公告支持「不再提示」，内容更新后会重新显示 |

> **音源说明**：QQ 音乐（`server=tencent`）经实测绝大多数歌曲解析失败，已下线，目前仅保留网易云音乐。

---

## 页面结构

```
┌────────────────────────────┐
│  内容区                     │
│  搜索 / 歌单 / 下载 / 设置   │
├────────────────────────────┤
│  迷你播放条（有歌时）         │  ← 点击左侧展开全屏歌词
├────────────────────────────┤
│  底部导航栏                 │
│  [搜索] [歌单] [下载] [设置] │
└────────────────────────────┘
```

全屏歌词页与队列面板以覆盖层形式从底部滑入。

---

## 项目结构

```
MetingMusicPlayer/
├── app/src/main/java/com/example/metingmusic/
│   ├── MainActivity.kt                 # 入口：底部导航 + 迷你播放条 + 全屏播放页 + 队列
│   ├── data/
│   │   ├── local/                      # 本地持久化（SharedPreferences + JSON）
│   │   │   ├── AppearanceStore.kt      #   外观与播放设置
│   │   │   ├── DownloadManager.kt      #   下载、本地导入与文件管理
│   │   │   ├── ImportedPlaylistStore.kt#   导入歌单
│   │   │   ├── LocalLyricStore.kt      #   本地歌曲自定义 LRC
│   │   │   ├── NoticeDismissStore.kt   #   公告「不再提示」指纹
│   │   │   ├── PlaybackSessionStore.kt #   上次播放的歌曲与进度
│   │   │   ├── ShareAudioCache.kt      #   分享音频临时缓存
│   │   │   ├── SongProgressStore.kt    #   单曲续播进度
│   │   │   ├── SleepTimerStore.kt      #   定时关闭
│   │   │   └── DisclaimerStore.kt      #   免责声明同意状态
│   │   ├── model/
│   │   │   ├── Song.kt                 #   歌曲模型，含 id 解析与音源标记
│   │   │   ├── DownloadedSong.kt       #   已下载歌曲
│   │   │   ├── LrcParser.kt            #   LRC 解析 + 时长格式化
│   │   │   ├── PlaylistIdParser.kt     #   歌单号 / 分享链接提取
│   │   │   ├── ShareLinkParser.kt      #   歌曲分享链接提取
│   │   │   └── NoticeTextParser.kt     #   公告文本解析
│   │   ├── remote/
│   │   │   ├── MetingApi.kt            #   Meting API 客户端（OkHttp）
│   │   │   ├── NoticeApi.kt            #   公告接口
│   │   │   ├── UpdateApi.kt            #   版本检查
│   │   │   └── ApkInstaller.kt         #   APK 下载与安装
│   │   └── repository/
│   │       └── MusicRepository.kt      # 编排多步请求，产出「可播放歌曲」
│   ├── player/
│   │   ├── PlaybackService.kt          # 前台播放服务 + MediaSession
│   │   └── PlayerController.kt         # 播放状态中枢（StateFlow 驱动 UI）+ 淡入淡出
│   └── ui/
│       ├── search/                     # 搜索页 + ViewModel
│       ├── playlist/
│       │   ├── PlaylistImportScreen.kt #   歌单列表 + 详情（含歌单内搜索、长按多选）
│       │   ├── AddToPlaylistDialog.kt  #   「添加到歌单」多选弹窗
│       │   ├── PlaylistMenuSheet.kt    #   歌单二级菜单
│       │   └── SharePlaylistDialog.kt  #   分享歌单
│       ├── player/
│       │   ├── PlayerScreen.kt         #   全屏播放页（歌词 + 控制区）
│       │   ├── QueueBottomSheet.kt     #   播放队列
│       │   ├── PlayerMenuSheet.kt      #   播放页二级菜单
│       │   └── SleepTimerDialog.kt     #   定时关闭
│       ├── download/                   # 下载页 + 分组逻辑
│       ├── settings/                   # 设置页（主题 / 背景 / 播放 / 关于）+ 更新弹窗
│       ├── common/                     # Toast、公告、免责声明、播放模式图标
│       └── theme/
│           ├── Theme.kt                #   Material 3 主题
│           ├── ThemeReveal.kt          #   深浅色圆形揭示切换
│           ├── AppBackground.kt        #   背景图 + 取色蒙版
│           ├── FrostedContent.kt       #   底栏毛玻璃（图层录制 + 模糊）
│           ├── FrostedGlass.kt         #   玻璃面板绘制
│           ├── GlassCapability.kt      #   模糊能力检测
│           ├── BackgroundImage.kt      #   背景图导入与存储
│           └── Modifiers.kt            #   clickableNoRipple 等共享修饰符
├── app/src/test/                       # 90 个单元测试
│   ├── LrcParserTest.kt                #   歌词解析（8）
│   ├── PlaylistIdParserTest.kt         #   歌单号提取（10）
│   ├── ShareLinkParserTest.kt          #   分享链接解析（8）
│   ├── NoticeTextParserTest.kt         #   公告解析（8）
│   ├── UpdateCheckTest.kt              #   版本比较（9）
│   ├── DownloadGroupingTest.kt         #   下载分组（9）
│   ├── RefreshMergeTest.kt             #   刷新合并（6）
│   ├── SavedPlaylistMigrationTest.kt   #   歌单迁移（4）
│   ├── DownloadFileNameTest.kt         #   下载文件名与音频头（5）
│   └── PlaybackSettingsTest.kt         #   音质映射与播放地址（2）
└── gradle/libs.versions.toml           # 依赖版本集中管理
```

---

## API 使用说明

所有接口均为 `GET`，基础地址 `https://api.qijieya.cn/meting/`。

### 公共参数

| 参数 | 必填 | 说明 |
| --- | --- | --- |
| `server` | 否 | `netease`（默认）/ `tencent`（本项目已下线） |
| `type` | 是 | `search` / `song` / `playlist` / `url` / `pic` / `lrc` / `name` / `artist` |
| `id` | 是 | 类型 ID；`type=search` 时为搜索关键词 |

### 本项目用到的接口

```bash
# 搜索（返回 Song JSON 数组）
GET /meting/?type=search&id=周杰伦&limit=30&page=1

# 单曲详情
GET /meting/?type=song&id=210049

# 歌单（id 为网易云歌单号）
GET /meting/?type=playlist&id=24381616

# 歌词（返回纯文本 LRC）
GET /meting/?type=lrc&id=210049

# 播放链接（302 跳转到真实 mp3/flac 地址）
GET /meting/?type=url&id=210049&br=320

# 封面（302 跳转到图片地址）
GET /meting/?type=pic&id=109951172453712025&cover=500
```

### 三个关键实现细节

1. **`type=url` 和 `type=pic` 返回的是 302 重定向**，不是内容本身。
   代码中通过 OkHttp 跟随重定向后读取 `Location` 头拿到最终直链：

   ```kotlin
   suspend fun resolvePlayUrl(songUrl: String, br: Int = 320): String? {
       val final = followRedirect(withBr(songUrl, br))   // 拿到 mp3/flac 真实地址
       // 过滤掉音源返回的 404 占位地址
       return if (final.contains("404") && !final.endsWith(".mp3")) null else final
   }
   ```

2. **搜索接口返回的 `url` / `pic` / `lrc` 字段本身也是接口地址**（形如 `...&type=url&id=xxx`），
   需要二次请求才能真正拿到媒体资源。`MusicRepository.resolve()` 把这三步**并发**执行，
   避免串行等待导致点击歌曲后卡顿。

3. **⚠️ 歌单接口的「HTTP 200 伪成功」陷阱**：当歌单号无效时，接口**不返回 404**，
   而是返回 `200` + `[{"error":"unknown playlist id"}]`。若直接交给 Gson 反序列化成
   `List<Song>`，会得到**一条所有字段为空字符串的幽灵歌曲**，界面上表现为
   「导入成功但歌单里多了一首空歌」。`MetingApi.playlist()` 因此显式探测 `error` 字段并抛异常：

   ```kotlin
   val json = getText(url)
   detectApiError(json)?.let { throw IOException(it) }   // 拦下伪成功
   parseSongList(json)
   ```

---

## 构建与运行

### 环境要求

- Android Studio Ladybug (2024.2) 或更高版本
- **JDK 17**（务必！见下方注意事项）
- Android SDK：compileSdk 35，minSdk 24（Android 7.0）

> ⚠️ **必须使用 JDK 17**
> 项目已在 `gradle.properties` 中写死 `org.gradle.java.home` 指向 JDK 17。
> 原因：Kotlin 2.0.21 的编译器在解析 JDK 25 的版本号 `25.0.4.1` 时会抛
> `IllegalArgumentException`，Gradle 只会打印一句 `What went wrong: 25.0.4.1`，
> 非常难以排查。如果你的 JDK 17 装在别的位置，请同步修改该配置。

### 步骤

1. 用 Android Studio 打开 `MetingMusicPlayer` 目录（`File → Open`，选择含 `settings.gradle.kts` 的文件夹）。

2. 首次打开时 IDE 会提示同步 Gradle，等待依赖下载完成即可。

3. 连接真机（开启 USB 调试）或启动模拟器，点击运行按钮。

### 命令行构建

```bash
cd MetingMusicPlayer

# 开发调试包
./gradlew assembleDebug

# 运行单元测试（90 个）
./gradlew testDebugUnitTest

# 正式发布包（已配好签名，见 RELEASE.md）
./gradlew assembleRelease
```

Windows 环境下将 `./gradlew` 换成 `gradlew.bat`。

产物位置：
- debug：`app/build/outputs/apk/debug/app-debug.apk`（约 21 MB）
- release：`app/build/outputs/apk/release/app-release.apk`（约 4.8 MB，已签名）

> release 包开启了 R8 代码压缩混淆与资源压缩，体积比 debug 小约 78%。
> 签名密钥库、口令配置与混淆踩坑记录见 **[RELEASE.md](RELEASE.md)**。

---

## 架构说明

采用单向数据流（UDF）：

```
Compose UI  ──事件──▶  PlayerController / ViewModel
     ▲                        │
     │                    修改 StateFlow
     └──── collectAsState ────┘
```

- **`PlayerController`** 是播放能力的中枢，持有 `MediaController` 与 `StateFlow<PlayerUiState>`。
  UI 只读状态、只发意图，不直接接触 ExoPlayer，因此后续加音效、下载等功能不需要改动界面层。

- **`PlaybackService`** 继承 `MediaSessionService`，把 ExoPlayer 放在前台服务里。
  这是后台播放和系统媒体通知的前提，也天然支持车机 / 蓝牙设备的媒体按键控制。

- **切歌时的直链重解析**：`onMediaItemTransition` 回调里会重新解析播放地址。
  因为音源直链带有时效性签名，缓存过久会失效，每次切歌重新拿一次更稳定。

- **并发保护**：`resolvingId` 标记防止用户连点同一首歌时重复发起解析请求；
  解析完成后还会校验当前歌曲是否已变化，避免「慢请求覆盖新歌」的竞态。

- **歌单持久化策略**：只存歌名 / 歌手 / 接口地址（几 KB），播放直链每次播放实时解析
  —— 直链带时效签名，存下来隔天就失效。因此用 SharedPreferences + JSON，
  不为此引入 Room。

- **点击穿透的处理**：全屏歌词页最外层挂 `Modifier.consumeAllTouches()`，
  在根节点消费所有触摸事件；队列面板用 `ModalBottomSheet` 自带遮罩兜第二层。

---

## 已知限制

1. **依赖第三方 API**：`api.qijieya.cn` 是个人维护的公益服务，
   官方公告称将迁移至 `musicapi.qijieya.cn`。若接口变更，
   只需修改 `MetingApi.DEFAULT_BASE_URL` 一处。

2. **QQ 音乐不可用**：`server=tencent` 实测大面积解析失败，已从界面下线。

3. **VIP 解析不稳定**：文档提到「如果 VIP 没了，就是有人在恶意调用被全局禁止」，
   存在可用性波动。非 VIP 歌曲不受影响。

4. **音质参数会静默降级**：请求 FLAC 但音源无版权时，接口可能返回较低音质的地址，
   无法通过响应判断，只能靠听觉区分。

5. **导入歌单需手动刷新**：导入的网易云歌单会持久化，但内容不会自动同步；
   歌单在网易云侧有变动时，需要在详情页点「刷新」重新拉取。

6. **随机播放只在播放模式里**：四种模式（顺序 / 列表循环 / 单曲循环 / 随机）循环切换，
   没有单独的「随机播放」按钮。

7. **未下载的歌仍走网络**：已下载的歌曲播本地文件，未下载的每次播放都会重新请求音频地址。

---

## 合规提示

本项目仅用于 **Android 开发学习与技术研究**。

Meting API 解析的是第三方音乐平台的资源，音频版权归各音乐平台及著作权人所有。
请勿将本项目用于商业用途或大规模分发获取的内容。使用者需自行承担合规责任。

---

## 致谢

Liquid Glass 的 AGSL 边缘折射着色器、GraphicsLayer backdrop 合成思路与液态胶囊交互参考了
[Kyant0 / AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)（Apache-2.0），
并按本项目的 Compose 1.7 / Kotlin 2.0 版本进行了轻量化适配。

## 技术栈

- Kotlin 2.0.21
- Jetpack Compose (BOM 2024.12.01) + Material 3
- AndroidX Media3 / ExoPlayer 1.5.1
- OkHttp 4.12.0 + Gson 2.11.0
- Coil 2.7.0（图片加载）
- Kotlin Coroutines & StateFlow
- AGP 8.7.3 / Gradle 8.9
