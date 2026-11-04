# Sonic — AGENTS.md

> **⛔ 最高优先级规则（覆盖本文件其余全部规则）：严禁执行 `./gradlew` / `.\gradlew.bat`、`gradle`，以及任何 assemble / build / compile / test / lint / install 等构建任务。构建太耗时，一律由用户自己执行；Agent 只能用 read / grep / glob 做静态检查，不得为了“验证”启动 Gradle，也不得后台起构建。**

现代化 Android 音乐播放器，Kotlin + Jetpack Compose，Clean Architecture + MVI，AI 驱动的音乐洞察。

> **⚠️ 每轮对话开始时，必须先完整阅读本文件（AGENTS.md），再开始任何工作。** 本文件定义了项目的技术栈、代码风格、项目结构与强制规则，是所有开发决策的依据。

## Project

- **语言**：Kotlin 2.4.10（强制，禁止 Java/其他 JVM 语言）
- **UI**：Jetpack Compose（BOM `2026.09.00`）+ Material 3 Expressive（`material3` 显式钉 `1.5.0-alpha29`，BOM 里的 1.4.0 缺 Expressive 组件集）
- **架构**：Clean Architecture（core:domain / data / feature 三层）+ MVI（Intent/State/Effect 单向数据流），38 个 Gradle 模块
- **DI**：Hilt 2.60.1 + KSP 2.3.13
- **本地存储**：Room 2.7.1、DataStore Preferences
- **播放**：Media3 ExoPlayer 1.9.0 + MediaSessionService（前台服务后台播放）
- **图片**：Coil 3.1.0
- **导航**：Navigation 3（`androidx.navigation3`）+ `@Serializable` 类型安全路由
- **其他**：kotlinx-coroutines/serialization、OkHttp、Timber（日志）、jaudiotagger（多格式标签读写）、
  palette-ktx（取色）、Kyant `backdrop-android` 2.0.1（Liquid Glass 效果，仅 `:core:designsystem` 的 `apple/` 用）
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
./gradlew :core:domain:test      # 单模块单测（core:model / core:domain 是纯 JVM，最快）
./gradlew :core:model:test
./gradlew :data:test
./gradlew :feature:home:test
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

38 个 Gradle 模块（`settings.gradle.kts`），依赖方向严格单向：

```
app ─┬→ feature:*（23 个）─┬→ core:ui ─→ core:designsystem
     │                     ├→ core:navigation ─→ core:designsystem
     │                     └→ core:domain ─→ core:model
     └→ data ─┬→ core:database / core:datastore / core:network / core:online / core:player / core:lyrics
              └→ core:domain → core:model

core:network → core:datastore → core:database → core:domain → core:model
core:online  → core:network
core:player  → core:online / core:datastore / core:database
benchmark ⇢ app（com.android.test，targetProjectPath，不在产品依赖链上）
```

**feature 之间只允许这三处单向依赖**（其余一律经过 core）：
`feature:settings → account / equalizer / onlinesources`（设置页聚合）、`feature:songs → player`（列表要触发播放）。

构建约定插件在 `build-logic/convention`（included build），新模块一律 apply 下面的 alias，
不要再手抄一遍 `android { }` 里那套 compileSdk / compileSdkMinor / compileOptions：

| alias | 作用 |
|-------|------|
| `sonic.android.library` | `com.android.library` + compileSdk 37/1 + minSdk 30 + Java 17 + core-ktx/coroutines/junit |
| `sonic.android.compose` | Compose 插件 + buildFeatures.compose + compose BOM/UI/M3/lifecycle |
| `sonic.android.hilt` | KSP + Hilt 运行时与编译器 |
| `sonic.android.room` | KSP + Room + `room.schemaLocation = $projectDir/schemas` |
| `sonic.android.feature` | 上面三个的组合 + core:{model,data,ui,designsystem,navigation} + Navigation 3 + core:testing/mockk |
| `sonic.jvm.library` | 纯 Kotlin/JVM（无 Android），带 javax.inject 与 coroutines |

### 模块清单

| 模块 | 职责 |
|------|------|
| **core:model** (JVM) | 领域模型：`Song`/`Album`/`Artist`/`Lyrics`/`PlayerState`/`QQMusicSession` + 歌词模型（`.lyrics`/`.lyrics.karaoke`/`.lyrics.synced`）+ 在线模型（`.online`） |
| **core:domain** (JVM) | `repository/` 接口、`usecase/`、`lyrics/parser`+`provider`、`scrape/` 匹配规则、`online/` 接口、`audio/`+`scanner/` 规则 |
| **core:database** | Room：`AppDatabase`+`Migrations`+`schemas/`、`dao/`、`entity/`、`mapper/`、`mediastore/`、`scanner/`、`autoeq/`、jaudiotagger 标签读写、`di/DatabaseModule` |
| **core:datastore** | DataStore：`ApiKeyStore`、`AiInfoCacheStore`、`QQMusicSessionStore`、`PlaybackStateStore`、`AudioEffectsDataStore` |
| **core:network** | 全部远程接口：DeepSeek、在线歌词（6 家）、封面、目录搜索、QQ 音乐账号与广场、`qrc/QrcCodec`、共享 `OkHttpClient` |
| **core:online** | LX 音源脚本：QuickJS 运行时、脚本生命周期、宿主桥、插件管理、`PlayUrlProbe`、`OnlineStore`、在线搜索 |
| **core:player** | 播放引擎：`PlayerManager`、`PlayerService`（MediaSessionService）、`engine/`、`audio/`（均衡器、BeatAnalyzer）、`di/PlayerModule` |
| **core:lyrics** | 逐字歌词本机对齐：MediaCodec 解 PCM + ONNX Runtime（wav2vec2-CTC / fa-zh-CIF），音频不出设备 |
| **core:designsystem** | 主题（M3 Expressive / HCT / 取色 / 动态色面）、`apple/`（Apple 风格 + Liquid Glass）、基础图标与媒体卡、**全部 `res/`**（`R` = `com.cycling.core.designsystem.R`） |
| **core:ui** | 跨 feature 业务组件（`CollectionDetailScreen`、`PlaylistPage`、`SongComponents`、`SortMenu`…）+ 跨 feature 契约（`CollectionDetailUiState/Intent/Effect`、`LocalDownloadRequester`、`MediaLibraryPermission`） |
| **core:navigation** | `Screen`/`LibraryDestination`/`SettingsDestination`（`sealed interface : NavKey`）、`Navigator`、`NavigationState`、`AppleBottomNavigationBar` |
| **core:testing** (JVM) | `TestDispatcherRule`（各模块 `testImplementation(project(":core:testing"))` 取） |
| **data** | 29 个 `XxxRepositoryImpl` + `download/`（断点续传 + `DownloadService`）+ `cache/` + `local/saf/` + `di/RepositoryModule` |
| **feature:*** | 23 个功能模块，每个 = `XxxContract` + `XxxViewModel` + `XxxScreen` + 该页专属组件 |
| **app** | `MainActivity`、`SonicApplication`、`MainViewModel`、`AppNavGraph`（装配全部 feature 的 entryProvider）。仅装配，不含业务逻辑 |
| **benchmark** | macrobenchmark（`com.android.test`，`targetProjectPath = ":app"`，self-instrumenting） |

### 导航

`Screen` 是一个 `sealed interface : NavKey`，`LibraryDestination` / `SettingsDestination` 是它的
`sealed` 子接口 —— Kotlin 要求 sealed 的实现与接口同模块，**所以路由表集中在 `:core:navigation`，
不按 feature 拆成 `feature:*:api`**（见 `docs/adr/0004-core-modularization.md`）。
各 feature 只构造 `Screen.Xxx(...)` 并交给 `Navigator`；`AppNavGraph` 在 `:app` 里用 `entry<...>` 注册。

### feature:player 内含 lyrics

播放页与歌词页共用一个模块：`feature/player/lyrics/` 是子包（`com.cycling.feature.player.lyrics`）。
原因是两边有 `internal` 级耦合（`PlayerSceneSpec`、`LyricsPage`），拆成两个模块会把 internal 全部提成 public。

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
- **包名**：根包 `com.cycling`；核心层 `com.cycling.core.{model,domain,database,datastore,network,online,player,lyrics}`；UI 基座 `com.cycling.core.{designsystem,ui,navigation}`；数据层 `com.cycling.data`；页面 `com.cycling.feature.<name>`；app 为 `com.cycling.sonic`。
- **DI**：所有 ViewModel 用 `@HiltViewModel` + `@Inject constructor`；Repository 接口在 `core:domain`，实现在 `data` 并通过 Hilt `@Binds` 绑定；UseCase 用 `@Singleton class XxxUseCase @Inject constructor`。
- **依赖方向**：`feature → core:* → core:domain → core:model`、`data → core:*`，绝不反向。`core:model` / `core:domain` / `core:testing` 是纯 JVM，不允许出现 `android.*` / `androidx.*`。
- **异步**：用 Kotlin Coroutines + Flow；Repository 查询返回 `Flow<T>`，写操作用 `suspend`；ViewModel 中用 `viewModelScope.launch`。
- **导航**：Navigation 3 + `@Serializable` 的 `sealed interface : NavKey` 路由（见 `Screen.kt`）。

### 设计体系（Material 3 Expressive，强制）
全应用只使用 Material 3 Expressive，**不存在任何旧风格残留**。设计系统的唯一入口是
`core:designsystem` 的 `theme/`，页面不得自带样式常量：

> **唯一例外：`core:designsystem` 的 `apple/`**。首页、资料库、迷你播放器与底部 Tab 条按 Apple Music 7.0.0-beta
> 的像素级复刻实现，使用 iOS 语义色板、SF Pro 变体字体与独立几何（见
> `docs/design/apple-music-port.md`）。例外被收束在这一个包内：它不修改 `core:designsystem` 的 `theme/`
> 的语义，只有 `HomeScreen`、`MyMusicScreen`、`MiniPlayer`、`AppleBottomNavigationBar`
> 引用它；其它页面仍须遵守下面的全部条款。要回滚，把这几处的 `Apple*` 组件引用换回
> Material 组件即可。
>
> **Liquid Glass（2026-11-04）**：底栏胶囊 / 搜索圆钮 / 迷你播放器胶囊都走 `core:designsystem 的 apple/AppleGlass.kt`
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
> `AppleBottomNavigationBar` / `MiniPlayer`（`:core:designsystem` 用 `api(libs.backdrop)` 让 `:app` 拿得到库类型）。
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
  `feature/player/lyrics/LyricsPalette` 从「这一页的前景色」派生，经 `LocalLyricsPalette` 下发。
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
  - 播放页 / 歌词页 / 队列页用 **`SonGlyph` + `SonGlyphIcon`**（`core:designsystem 的 components/SonGlyphs.kt`，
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
  `core:designsystem` 的 `components/` 里**只允许**放 Material 未提供的组合，目前 4 个：
  `M3Artwork`（封面加载：Coil + 占位）、`M3MediaCard`、`M3ArtistCard`、`M3SymbolIcon`（图标字体渲染）；
  另有 `navigation/M3BottomNavigationBar`（标准 `NavigationBar` + 迷你播放器插槽；决策见 `docs/design/navigation-shell.md`）。
  **禁止**再新增对 Material 组件的转发壳（历史上那层 `M3Button` / `M3Card` / `M3ListItem` /
  `M3Indicator` / `M3TextField` / `M3Chip` / `M3Navigation` / `M3Interaction` 已全部删除）。
- **底部留白**：底部导航与迷你播放器是浮层，可滚动内容必须预留
  `SonLayout.bottomBarClearance`（迷你播放器可见时再加 `SonLayout.miniPlayerClearance`）。
- **载入态**：本地数据（Room `Flow`、DataStore、MediaStore 查询）几乎瞬间就到，**禁止**用裸
  `LoadingIndicator` 做整屏载入 —— 每进一次页面闪一帧转圈，用户看到的是卡顿。整屏载入用
  `SonLoadingState`（`:core:ui` 的 `components/ExpressiveScaffold.kt`，延迟 240ms 才现身，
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
- ViewModel 测试用 `TestDispatcherRule`（`:core:testing`）替换 `Dispatchers.Main`，`runTest { advanceUntilIdle() }`。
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
