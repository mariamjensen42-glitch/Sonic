# Sonic — AGENTS.md

> **⛔ 最高优先级规则（覆盖本文件其余全部规则）：严禁执行 `./gradlew` / `.\gradlew.bat`、`gradle`，以及任何 assemble / build / compile / test / lint / install 等构建任务。构建太耗时，一律由用户自己执行；Agent 只能用 read / grep / glob 做静态检查，不得为了“验证”启动 Gradle，也不得后台起构建。**

现代化 Android 音乐播放器，Kotlin + Jetpack Compose，Clean Architecture + MVI，AI 驱动的音乐洞察。

> **⚠️ 每轮对话开始时，必须先完整阅读本文件（AGENTS.md），再开始任何工作。** 本文件定义了项目的技术栈、代码风格、项目结构与强制规则，是所有开发决策的依据。

## Project

- **语言**：Kotlin 2.4.10（强制，禁止 Java/其他 JVM 语言）
- **UI**：Jetpack Compose（BOM `2026.09.00`）+ Material 3 Expressive（`material3` 显式钉 `1.5.0-alpha29`，BOM 里的 1.4.0 缺 Expressive 组件集）
- **架构**：Clean Architecture（domain/data/presentation 三层）+ MVI（Intent/State/Effect 单向数据流）
- **DI**：Hilt 2.60.1 + KSP 2.3.13
- **本地存储**：Room 2.7.1、DataStore Preferences
- **播放**：Media3 ExoPlayer 1.9.0 + MediaSessionService（前台服务后台播放）
- **图片**：Coil 3.1.0
- **导航**：Navigation 3（`androidx.navigation3`）+ `@Serializable` 类型安全路由
- **其他**：kotlinx-coroutines/serialization、OkHttp、Timber（日志）、jaudiotagger（多格式标签读写）、
  palette-ktx（取色）、Kyant `backdrop-android` 2.0.1（Liquid Glass 效果，仅 `core/ui/apple/` 用）
- **JDK**：17（`jvmToolchain(17)`）；**compileSdk**：37（+ `compileSdkMinor = 1`，因 material3 1.5.0-alpha29
  与 Compose 1.13.0-alpha01 的 AAR 要求 `minCompileSdk = 37`）；**targetSdk**：36；**minSdk**：30
- **AGP**：9.3.0
- **applicationId / namespace**：`com.cycling.sonic`（app 模块）
- **入口**：`app/src/main/java/com/cycling/sonic/MainActivity.kt`（单 Activity）、`SonicApplication.kt`（`@HiltAndroidApp`）
- **签名**：`key.properties`（不入库）+ `sonic-release.keystore`；DeepSeek API Key 通过 `local.properties` 的 `DEEPSEEK_API_KEY` 注入

## Commands

> **下面的命令只写给用户执行；Agent 禁止运行其中任何构建/编译/测试任务（见文件顶部最高优先级规则）。**

```bash
# 构建（Windows 用 gradlew.bat，类 Unix 用 ./gradlew）
./gradlew build                  # 全量构建
./gradlew :app:assembleDebug     # 仅 Debug APK
./gradlew installDebug           # 构建并安装到设备/模拟器

# 测试
./gradlew test                   # 所有模块 JVM 单测
./gradlew :domain:test           # 单模块单测
./gradlew :data:test
./gradlew :presentation:test
./gradlew connectedAndroidTest   # 仪器测试（需连接设备）
./gradlew :benchmark:connectedBenchmarkAndroidTest   # 性能基准（macrobenchmark，需连接设备）

# 代码规范检查
./gradlew lint                   # Android Lint
```

### 文档站点（Zensical + uv）

文档站源文件在 `site/`，配置 `zensical.toml`，依赖由 `uv` 管理（`pyproject.toml` / `uv.lock`）。
构建产物写到 `site/build/`（已 gitignore）。发布到 GitHub Pages：
<https://mariamjensen42-glitch.github.io/Sonic/>

```bash
uv sync                          # 装依赖（zensical 在 dev 组）
uv run zensical serve            # 本地预览 → http://localhost:8000
uv run zensical build --clean    # 构建到 site/build/
uv update --dev                  # 升级 zensical
```

- `pyproject.toml` 里 `link-mode = "copy"` **不可改回 symlink** —— Zensical 的主题资源打包在
  wheel 里，symlink 模式会破坏它（官方说明暂不支持）。
- 改完文档要同步 `zensical.toml` 的 `nav`，否则页面进不了导航。
- `CHANGELOG.md` / `CONTRIBUTING.md` 用 `{% include-markdown %}` 直接嵌仓库根的原件，
  不要在 `site/` 下再抄一份。
- 仓库已转 **public**，签名密钥**不再入库**：CI 用 Actions secret
  （`SONIC_KEYSTORE_BASE64` / `SONIC_STORE_PASSWORD` / `SONIC_KEY_ALIAS` / `SONIC_KEY_PASSWORD`）
  还原，`key.properties` 与 `*.keystore` 必须留在 `.gitignore` 里。

## Architecture

五个 Gradle 模块（`settings.gradle.kts` 中 `:app :domain :data :presentation :benchmark`），依赖方向严格单向：

```
app → presentation → domain ← data
app → domain, app → data
benchmark ⇢ app（com.android.test，targetProjectPath，不在产品依赖链上）
```

- **app** (`com.cycling.sonic`)：`MainActivity`、`SonicApplication`、`MainViewModel`（主题）。仅装配，不含业务逻辑。
- **domain** (`com.cycling.domain`)：纯 Kotlin，无 Android 依赖（除 core-ktx）。
  - `model/` — 领域模型（`Song`、`Album`、`Artist`、`Lyrics`、`PlayerState` 等，`data class`）
  - `repository/` — 仓库**接口**（`interface XxxRepository`，返回 `Flow<T>` 或 `suspend`）
  - `usecase/` — 用例（`class XxxUseCase @Inject constructor`，`operator fun invoke`）
  - `lyrics/` — 歌词子系统：`parser/`（`ILyricsParser` 接口 + LRC/TTML/Syllable 等实现）、`model/`、`exporter/`、`utils/`
  - `scrape/` — 元数据刮削的**匹配规则**（`ScrapeMatch`：归一化标题、置信度打分、缺失字段判定）。
    纯函数，批量自动刮削靠它决定「这条结果能不能不问用户就写」
- **data** (`com.cycling.data`)：依赖 `:domain`，实现所有 repository。
  - `local/` — `database/`(`AppDatabase`)、`dao/`、`entity/`、`mediastore/`、`scanner/`、`lyrics/`、`metadata/`
    （`metadata/AudioMetadataHelper.kt` 是标签读写入口，统一走 jaudiotagger：MP3/FLAC/OGG/MP4/WAV/AIFF/WMA/DSF
    读写、DFF 只读；Opus 与裸 AAC 退到 `MediaMetadataRetriever` 拿基础字段）
  - `api/` — 远程 API：DeepSeek（`DeepSeekApiService` 类 + `dto/`）、在线歌词（`api/lyrics/`，`OnlineLyricsProvider` 的 AMLL / 网易云 / QQ 音乐 / 酷狗 / LRCLIB / 音源脚本（`LxLyricsProvider`）实现 + `dto/`）、在线封面与元数据（`api/cover/`）、在线目录搜索（`api/search/`，网易云 / QQ / 酷狗 / 酷我 / 咪咕 → 带平台 id 的 `MusicInfo`）、
    QQ 音乐账号（`api/qqmusic/`：`QQMusicQrLoginClient` 原生扫码登录，QQ / 微信双通道，无 WebView；`QQMusicAccountApi` 取账号资料并校验凭据；`QQMusicLoginParsing` 是纯解析层；`QQMusicSessionProvider` 给 QQ 接口提供当前登录态，读不到按游客处理 —— 登录是增强项，缺了它接口照常匿名可用）
  - `api/qqmusic/` 的广场三件套：`QQMusicMusicuClient`（`musicu.fcg` 协议层：`module`/`method`/`param`/`g_tk`/错误解析只此一份）、
    `QQMusicSquareApi`（推荐歌单 / 榜单列表 / 榜单曲目三支接口）、    `QQMusicSquareParsing`（纯解析层，
    单测直接喂线上真实响应）；广场的公开歌单详情复用 `api/playlist/QqPlaylistApi.fetchByDisstid`
  - `online/` — LX 音源脚本（洛雪协议）：`lx/` 是 QuickJS 运行时（`LxJsRuntime`）、脚本生命周期（`LxScriptRunner`）、宿主桥（`LxHttpBridge`、`LxJsUtils`）、插件管理（`LxPluginManager`：导入/排序/屏蔽/取链/取词/取封面）、QRC 解码器（`QrcCodec`）；`PlayUrlProbe` 负责取链后的可播性探测；`store/OnlineStore` 持久化插件清单与脚本正文
  - `player/` — `PlayerManager`、`PlayerService`（Media3 MediaSessionService）
  - `download/` — 离线下载：`DownloadTransfer`（OkHttp 流式 + Range 断点续传）、`DownloadService`
    （`dataSync` 类型前台服务，只负责保活与进度通知，不持有状态）；任务状态机在
    `repository/DownloadRepositoryImpl`。落盘顺序是**先补后缀再写标签**：
    `task-N.part` → 改成真实容器后缀（标签 writer 按扩展名挑，`.part` 会被判成"不支持"）→
    `updateAudioTags` + `writeCoverArtwork`（封面必须内嵌，MediaStore 的专辑封面是扫描时从文件里
    生成的）→ `local/mediastore/MediaStoreWriter`（`IS_PENDING` 流程 → 扫描入库）。
    取链统一走 `online/CachedPlaySourceResolver`（先查 `play_url_cache` 再跑脚本）
  - `repository/` — `XxxRepositoryImpl`（`@Singleton`，`@Inject constructor`）
  - `mapper/` — Entity ↔ Domain Model 映射（`Mappers.kt`）
  - `store/` — DataStore 封装（`ApiKeyStore`、`AiInfoCacheStore`、`QQMusicSessionStore`）
  - `cache/` — 缓存上限的检查与淘汰（`CacheJanitor`：超上限按占用从大到小**整目录**清空，由 `SonicApplication` 启动时跑一次、之后每小时一次）；
    广场的文件缓存 `PlaylistSquareCache`（`filesDir/playlist_square/` 一 key 一 JSON，`.tmp` + 原子 rename，
    TTL 30 分钟，坏文件按未命中处理 —— 见 `docs/adr/0002-playlist-square-file-cache.md`）
  - `di/` — Hilt 模块（`RepositoryModule` 用 `@Binds`，`DatabaseModule`/`PlayerModule`/`AiModule` 用 `@Provides`）
- **presentation** (`com.cycling.presentation` + `com.cycling.core.ui`)：依赖 `:domain`，含 Compose UI。
  - `presentation/<feature>/` — 每个功能一个包，内含 `XxxContract.kt`（UiState/Intent/Effect）、`XxxViewModel.kt`、`XxxScreen.kt`
  - `presentation/scrape/` — 元数据刮削页（`ScrapeScreen`）：列出元数据不全的本地歌，
    「全部刮削」只应用可信匹配，点某行展开候选手动挑
  - `presentation/account/` — QQ 音乐账号页（设置 → 在线音乐 → QQ 音乐账号）：扫码登录（QQ / 微信）、
    登录态展示与退出。轮询在 ViewModel 里跑，Composable 只消费状态
  - `presentation/download/` — 下载管理页（`DownloadScreen`）+ 全局下载入口 `DownloadRequestProvider`
    （`LocalDownloadRequester`，歌曲菜单读它；音质弹层挂在导航壳根部，不随页面销毁）
  - `presentation/navigation/` — `Screen`/`LibraryDestination`/`SettingsDestination`（`sealed interface : NavKey`）、`AppNavGraph`、`Navigator`
  - `presentation/square/` — 歌单广场（QQ 音乐推荐歌单 + 榜单）：广场页（分类切换、网格、下拉刷新）
    与详情页（复用 `components/CollectionDetailScreen`，只支持单曲点播，没有「播放全部」——
    队列还撑不住未解析的在线曲目，见 `docs/adr/0003-*.md`）。入口在「我的音乐 → 在线歌单」
  - `presentation/lyrics/` — 卡拉OK 歌词 UI（`components/`、`utils/`）
  - `core/ui/theme/` — Material 3 Expressive 主题系统：`Theme.kt`（`SonicTheme`）、`Color.kt`、`Hct.kt`、`TonalPalette.kt`、`Typography.kt`、`Shape.kt`、`MotionTiming.kt`、`Spacing.kt`、`ArtColorExtractor.kt`（`androidx.palette` 取封面颜色）、`CoverArtworkLoader.kt`（封面位图读取：MediaStore 缩略图 → 图片流 → 内嵌封面）、`SonColorField.kt`（静态色面）、`SonDynamicBackdrop.kt`（播放页 / 歌词页的动态色面）
  - `core/ui/components/` — 仅放 Material 未提供的组合组件（当前只有 `MediaCards.kt`：`M3Artwork`、`M3MediaCard`、`M3ArtistCard`）。Material 已提供的组件一律直接用 `androidx.compose.material3`，不要再包一层
- **benchmark** (`com.cycling.benchmark`)：`com.android.test` 宏基准模块，`targetProjectPath = ":app"`，
  `experimentalProperties["android.experimental.self-instrumenting"] = true`；只含 Macrobenchmark
  测试（冷启动、设置页滚动），不含产品代码。被测变体是 `:app` 的 `benchmark` 构建类型（release
  形态 + debug 签名），该变体额外带 `app/src/benchmark/AndroidManifest.xml` 的 `profileable`。
  跑法与指标含义见 `docs/benchmarking.md`。

### MVI 数据流
```
用户操作 → XxxIntent → ViewModel.handleIntent() → UseCase/Repository → 数据源
                                ↓
                  _uiState.update{} → uiState(StateFlow) → Compose 渲染
                  _uiEffect.emit{} → uiEffect(SharedFlow) → 一次性事件（导航/Toast）
```

## Conventions

### 强制规则
- **语言**：仅 Kotlin。新增 Java 文件禁止。
- **UI**：全部 Jetpack Compose，禁止 XML View（`AndroidManifest`/资源文件除外）。
- **包名**：根包 `com.cycling`；模块按 `com.cycling.<module>`（app 为 `com.cycling.sonic`）。presentation 的主题/组件用 `com.cycling.core.ui.*`。
- **DI**：所有 ViewModel 用 `@HiltViewModel` + `@Inject constructor`；Repository 接口在 domain，实现在 data 并通过 Hilt `@Binds` 绑定；UseCase 用 `@Singleton class XxxUseCase @Inject constructor`。
- **依赖方向**：data/presentation 只依赖 domain，绝不反向。domain 不依赖 data/presentation/Android 框架（仅 core-ktx + coroutines）。
- **异步**：用 Kotlin Coroutines + Flow；Repository 查询返回 `Flow<T>`，写操作用 `suspend`；ViewModel 中用 `viewModelScope.launch`。
- **导航**：Navigation 3 + `@Serializable` 的 `sealed interface : NavKey` 路由（见 `Screen.kt`）。

### 设计体系（Material 3 Expressive，强制）
全应用只使用 Material 3 Expressive，**不存在任何旧风格残留**。设计系统的唯一入口是
`core/ui/theme/`，页面不得自带样式常量：

> **唯一例外：`core/ui/apple/`**。首页、资料库、迷你播放器与底部 Tab 条按 Apple Music 7.0.0-beta
> 的像素级复刻实现，使用 iOS 语义色板、SF Pro 变体字体与独立几何（见
> `docs/design/apple-music-port.md`）。例外被收束在这一个包内：它不修改 `core/ui/theme/`
> 的语义，只有 `HomeScreen`、`MyMusicScreen`、`MiniPlayer`、`AppleBottomNavigationBar`
> 引用它；其它页面仍须遵守下面的全部条款。要回滚，把这几处的 `Apple*` 组件引用换回
> Material 组件即可。
>
> **Liquid Glass（2026-11-04）**：底栏胶囊 / 搜索圆钮 / 迷你播放器胶囊都走 `core/ui/apple/AppleGlass.kt`
> 的 `Modifier.appleGlass(backdrop, shape, pressProgress?)`。**参数照官方 `LiquidBottomTabs`**
> （Kyant0/AndroidLiquidGlass 源码，比文档教程更准）：
> ```
> val backdrop = rememberLayerBackdrop { drawRect(pageBackground); drawContent() }
> Modifier.layerBackdrop(backdrop)          // 只挂在页面内容层
> drawBackdrop(backdrop, shape) {
>     vibrancy(); blur(8.dp.toPx()); lens(24.dp.toPx(), 24.dp.toPx())
> } with onDrawSurface = { drawRect(containerColor) }   // #FAFAFA / #121212 @ 0.4
> ```
> **`highlight` / `shadow` 不传** —— 库默认就是 `Highlight.Default` / `Shadow.Default`，
> 显式传 `null` 会把边缘光关掉，玻璃立刻退化成一块毛玻璃卡片（这是最初「不像液态玻璃」的根因）。
> `lens(refractionHeight, refractionAmount)`：第一参数是向内取样深度、第二是折射量。
> 官方各组件参数不同：底栏面板 `blur 8dp / lens(24, 24)`、按钮 `blur 2dp / lens(12, 24)`；
> 这边统一用底栏面板那组。
> **按压反馈**：`applePress` 的 interaction 交给 `rememberGlassPressProgress()`（0→1，
> `spring(0.5f, 300f, 0.001f)`），作为 `pressProgress` 传进 `appleGlass`，在 `layerBlock` 里
> `scale = 1 + 16dp / width`。缩放**必须**写在 `layerBlock`（只影响玻璃这层），写到外层
> `graphicsLayer` 会把 backdrop 一起拉大 —— 那是整块贴图在缩放，不是玻璃被按下去。
> 边缘不画 `border` —— 高光 + 投影已经是轮廓，再描一条就是双线。
> `Modifier.layerBackdrop` **只挂在页面内容层** —— 底栏与播放页浮层必须在记录范围外，否则玻璃
> 会把自己拍进 backdrop 形成递归。同一个 backdrop 只能有**一个**录制点（`LayerBackdropNode` 的
> 坐标是无条件覆盖的，挂两处即竞态）；录制节点**不能 detach** —— 一旦卸载，`drawBackdrop`
> 会直接 return 什么都不画，玻璃只剩半透明底。backdrop 以参数传给
> `AppleBottomNavigationBar` / `MiniPlayer`（`presentation` 用 `api(libs.backdrop)` 让 `:app` 拿得到库类型）。
> 效果只在 API 31+ 生效（`lens` 要 API 33+），更低的设备由库内部降级。


- **主题**：只能通过 `SonicTheme` 装配。配色来源优先级：壁纸染色（`rememberWallpaperTheme`，设置项
  「动态壁纸染色」，默认开）→ 系统壁纸动态取色（Android 12+）→ 品牌种子色 `SonicSeed`；
  显式 `colorScheme` 只作为特例覆盖，正常页面不要传。所有路径都收敛到 `SonTonalScheme` 的 HCT
  色调映射，不要绕开它直接拼颜色。
  「Salt UI 材质」（`wallpaperMaterial`）是另一条线：`WallpaperTint` 模糊壁纸、按明暗预混成一张
  小图，经 `SonWallpaperBackdrop` 铺在根布局最底下，Apple 色板的 **`pageBackground`** 此时变成
  半透明。整页容器用 `pageBackground`，弹窗 / 面板 / 列表行仍用 `background` —— 否则壁纸会从
  对话框里透出来。读不到壁纸时 `LocalSonMaterialEnabled` 为 false，材质自动失效。
  **封面不参与配色**：封面只经 `rememberArtworkBackdrop` 产出两样东西 —— `colors`（封面上真实
  存在的 1~3 个色相）与 `cells`（封面 4×4 平均色，行优先），都只供播放页 / 歌词页的
  `SonDynamicBackdrop` 使用（前者定色相、后者带上封面的明暗与构图）；其余页面一律跟随壁纸。
  这条边界的意思是**不按封面重建整套配色方案**，不是「封面上不能有图像」。
- **颜色**：只能取自 `MaterialTheme.colorScheme.*`；M3 角色无法表达时才用
  `LocalSonExtendedColors.current`（封面占位、封面之上内容、歌词高亮、波形）。
  **歌词页是个例外，只有一处取色点**：整页文字色（正文 / 非当前行 / 伴奏 / 译文 / 占位）由
  `presentation/lyrics/LyricsPalette` 从「这一页的前景色」派生，经 `LocalLyricsPalette` 下发。
  页内组件不得各自去取 `lyricsActive` / `lyricsInactive` —— 那对 token 跟随系统主题，而歌词页
  压在动态色面上（播放页那页恒为深底），浅色主题下会压出黑字。
  **禁止**在页面里写 `Color(0x...)`/`Color.White`/`Color.Gray`（`Color.Transparent` 仅用于表达真透明）。
- **排版**：只能用 `MaterialTheme.typography.*`（含 `*Emphasized` 强调变体）。
  **禁止**在 `Text` 上写 `fontSize`/`fontWeight`。字体族见 `SonFontFamily`（**MiSans** 的
  regular / medium / bold 静态子集，GB2312 全量 + Latin-1，生僻字由系统 CJK 回退），
  **禁止**再出现 `FontFamily.Default`。
- **形状**：只能用 `MaterialTheme.shapes.*` 或 `CircleShape`。**禁止**裸写 `RoundedCornerShape(n.dp)`，
  也**禁止**给 Material 组件传 `shape` 去复刻它本就有的默认形状（卡片、列表项、文本框、芯片、
  对话框、抽屉都不需要传）。
- **间距与尺寸**：只能用 `SonSpacing` / `SonSizes` / `SonLayout`。
- **动效**：弹簧只从 `MaterialTheme.motionScheme` 取（`defaultSpatialSpec` / `fastSpatialSpec` /
  `slowSpatialSpec` 与对应 effects 三档），场景与档位的对应见 `docs/design/motion.md`。
  **禁止** `tween(300)`、`spring(dampingRatio = 0.8f, ...)` 这类裸参数；唯一例外是歌词的自动滚动、
  伴奏行进出，以及播放页 / 歌词页的动态色面（`SonMotionTiming` 的时序 token，见 `docs/design/motion.md`
  与 ADR-0005）。
  `MotionScheme.expressive()` 已由主题注入。
  **常驻动画必须自己收口**：`LinearWavyProgressIndicator` 的波浪（会长时间停在屏幕上的进度条
  直接用静态 `LinearProgressIndicator`）、歌词逐字 tick、动态色面都会按屏幕
  刷新率无限重绘整页 —— 暂停（界面静止）时 `dumpsys gfxinfo <pkg>` 必须是 0 帧，系统动画缩放为 0 时
  必须停在第一帧（判定与写法见 `docs/design/motion.md`）。
- **交互反馈**：**禁止** `indication = null`；直接 `Modifier.clickable(onClick = ...)` 即由 Material
  提供 ripple 与 state layer。Expressive 的按压反馈是**形状变形**，Material 组件（`Button`、
  `IconButton`、`ListItem`、`SegmentedButton`）内部已经实现，页面不要再手写形变或缩放。
- **图标**：分两套，按页面语义选。
  - 播放页 / 歌词页 / 队列页用 **`SonGlyph` + `SonGlyphIcon`**（`core/ui/components/SonGlyphs.kt`，
    二十个 Apple Music 造型的 `ImageVector` 手绘图标：运输键、心形、三点、歌词气泡、队列、随机 /
    循环 / 单曲循环、拖拽把手、垃圾桶、实心双音符、AirPlay、音量、下载、分享；描边统一 2.0，
    几何参考 Lucide ISC 与 Material Symbols Apache-2.0）。
  - 其余页面用 Material Symbols Rounded + `M3SymbolIcon`（`filled = true` 强调/选中，
    `filled = false` 弱化/未选中；码位集中在 `SymbolIconName`，字体见 `SonSymbolFontFamily`）。
  **禁止**再用 `material-icons-extended` 的 `Icons.*`，也不要新增自绘 vector drawable 当图标；
  唯一保留的 drawable 是启动图标。**禁止**把 SF Pro / SF Symbols 字体打进包 —— 那是 Apple 授权，
  只允许 Apple 平台使用（参考项目的 `SF-Pro-NOTICE.md` 也写明了这一点）。新增 Material 码位时
  需要重新生成 `material_symbols_rounded*.ttf` 子集（`scripts/` 已从仓库移除，脚本需重建）。
- **组件**：**直接使用 `androidx.compose.material3` 的原生组件**（`Button` / `Card` / `ListItem` /
  `TopAppBar` / `LoadingIndicator` / `OutlinedTextField` / `Chip` 等），让它们的官方默认值决定
  尺寸、形状、内容边距与排版。
  `core/ui/components/` 里**只允许**放 Material 未提供的组合，目前 4 个：
  `M3Artwork`（封面加载：Coil + 占位）、`M3MediaCard`、`M3ArtistCard`、`M3SymbolIcon`（图标字体渲染）；
  另有 `navigation/M3BottomNavigationBar`（标准 `NavigationBar` + 迷你播放器插槽；决策见 `docs/design/navigation-shell.md`）。
  **禁止**再新增对 Material 组件的转发壳（历史上那层 `M3Button` / `M3Card` / `M3ListItem` /
  `M3Indicator` / `M3TextField` / `M3Chip` / `M3Navigation` / `M3Interaction` 已全部删除）。
- **底部留白**：底部导航与迷你播放器是浮层，可滚动内容必须预留
  `SonLayout.bottomBarClearance`（迷你播放器可见时再加 `SonLayout.miniPlayerClearance`）。
- **载入态**：本地数据（Room `Flow`、DataStore、MediaStore 查询）几乎瞬间就到，**禁止**用裸
  `LoadingIndicator` 做整屏载入 —— 每进一次页面闪一帧转圈，用户看到的是卡顿。整屏载入用
  `SonLoadingState`（`presentation/components/ExpressiveScaffold.kt`，延迟 240ms 才现身，
  快于阈值时什么都不画）；需要自己搭载入 UI 的行内场景用 `rememberLoadingIndicatorVisible()`
  取「该不该现身」。只有真等网络 / AI / 扫描的地方才直接显示 `LoadingIndicator`。
- **`ListItem` 两个重载的主内容槽名不同**（易踩）：非交互重载用 `headlineContent`；
  带 `onClick` / `selected` / `checked` 的可交互重载主内容槽叫 **`content`**
  （同时它还有 `shapes` / `elevation` / `contentPadding`）。写可点击列表行时用
  `ListItem(onClick = ..., content = { ... }, supportingContent = ...)`，不要写成 `headlineContent`。
- **Expressive 方向**：以官方 M3 Expressive 规范与示例为准，每屏 1–2 个 expressive moment + 安静阅读面；
  取舍、试点顺序与六条验收标记见 `docs/adr/0001-expressive-ui-direction.md` 与
  `docs/design/expressive-audit.md`。词义见根目录 `CONTEXT.md`。

### MVI 三件套（每个 feature 必备）
文件命名 `XxxContract.kt`，内含：
- `data class XxxUiState(...)` — 默认参数构造，`val` 属性，不可变
- `sealed interface XxxIntent` — `data object` / `data class` 表达用户意图
- `sealed interface XxxEffect` — 一次性副作用（导航、Toast）
- `XxxViewModel`：`_uiState: MutableStateFlow`（对外 `val uiState: StateFlow`）、`_uiEffect: MutableSharedFlow`（对外 `val uiEffect: SharedFlow`）、`fun handleIntent(intent: XxxIntent)` 用 `when` 分发。

### 命名
- 类/接口：PascalCase；方法/变量：camelCase；包名：全小写。
- Repository 接口 `XxxRepository`，实现 `XxxRepositoryImpl`。
- UseCase `XxxUseCase`，入口方法 `operator fun invoke(...)`。
- Compose 组件文件与 Composable 同名 PascalCase；可复用 M3 组件前缀 `M3`。
- Hilt Module：`RepositoryModule`（`@Binds`）、`XxxModule`（`@Provides`）。

### 代码风格
- `kotlin.code.style=official`（见 `gradle.properties`）。
- 4 空格缩进；无分号；字符串优先双引号。
- 日志统一用 `Timber.d/w/e`（Debug 构建自动种 `Timber.DebugTree`，见 `SonicApplication`）。
- Entity ↔ Domain Model 转换放 `data/mapper/Mappers.kt`，用扩展函数 `fun XxxEntity.toDomain(): Xxx`。
- Room：`@Entity` 在 `data/local/entity/`，`@Dao` 在 `data/local/dao/`，`@Database` 在 `AppDatabase.kt`，DAO 返回 `Flow<List<...>>`。
- 不可变数据：`data class` 全 `val`，集合默认 `emptyList()`/`emptyMap()`。
- `nonTransitiveRClass=true` —— 资源 R 类不跨模块传递。

### 测试
- 框架：JUnit 4 + MockK + `kotlinx-coroutines-test` + Turbine（Flow 断言）。
- ViewModel 测试用 `TestDispatcherRule`（`presentation/util/`）替换 `Dispatchers.Main`，`runTest { advanceUntilIdle() }`。
- 测试方法名用反引号 `` `init loads search history`() `` 风格。
- 测试目录镜像 main 包结构。
- 性能基准（Macrobenchmark）只在 `:benchmark` 里，需要设备、不进 `test` 任务；跑法与指标读法见
  `docs/benchmarking.md`。

## Notes

<!-- 临时补充区，快速记录后续发现 -->
- `spotify-clone-jetpack-compose-main/` 为参考项目目录，不参与构建。
- Release 签名按优先级解析：环境变量 `SONIC_STORE_FILE` / `SONIC_STORE_PASSWORD` / `SONIC_KEY_ALIAS` /
  `SONIC_KEY_PASSWORD`（CI）→ 仓库根 `key.properties`（本地；`storeFile` 相对 `:app`，现值为
  `../sonic-release.keystore`）→ debug 签名兜底（本地能出包，会打 warning，产物不可发布）。

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `mariamjensen42-glitch/Sonic`, managed with the `gh` CLI. See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-role triage vocabulary — `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Layout: single-context — one `CONTEXT.md` at the repo root (design-language glossary), architecture decisions in `docs/adr/` (not created yet). See `docs/agents/domain.md`.
