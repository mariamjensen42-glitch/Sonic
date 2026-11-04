# 模块结构向 NowInAndroid 范式迁移（core:* 分层 + 约定插件）

`domain` / `data` / `presentation` 三个大模块已经装不下现在的功能量：`data` 里有 Room、六家在线接口、QuickJS 运行时、ONNX 推理、Media3 播放、下载器，任何一个改动都会让整个模块重编；`presentation` 里 26 个功能页面共享一个 `R` 类和一个 Hilt 图，页面之间没有可见边界。

按 NowInAndroid 的做法分成 `core:*`（共享能力）+ `feature:*:api` / `feature:*:impl`（功能自包含），并用 `build-logic` 的约定插件统一构建配置。

## 决定

1. **构建配置收进 `build-logic/convention`**：`sonic.android.library` / `.compose` / `.hilt` / `.room` / `.feature` / `sonic.jvm.library`。新模块只 apply alias，不再手抄 `compileSdk 37 + compileSdkMinor 1 + minSdk 30 + Java 17`。
2. **核心层拆两段，都做成纯 Kotlin/JVM**：
   - `core:model` — 领域模型 + 歌词模型/工具 + 在线模型（原 `domain/model`、`domain/lyrics/model`、`domain/lyrics/utils`、`domain/online/model`）
   - `core:domain` — 仓库接口、用例、歌词解析器、刮削匹配、音效系数、扫描过滤（`domain` 剩余部分）
   - 两者都实测过零 `android.*` / `androidx.*` 引用，所以不申请 `android.library`。收益是单测跑 JVM，不用 Robolectric，也不用等 AGP。
3. **包名**：`com.cycling.core.model.*`、`com.cycling.core.domain.*`。子包沿用原层级（`.lyrics`、`.lyrics.karaoke`、`.lyrics.synced`、`.lyrics.util`、`.online`）。
4. **测试替身走 `java-test-fixtures`**：`SongFixture` 在 `core:model` 的 `src/testFixtures`，`:core:domain` 的测试用 `testImplementation(testFixtures(project(":core:model")))` 拿，不复制源码。

## 与 skill 原范式的偏离

- skill 把 usecase 放 `core:data`，这里留在 `core:domain`。`core:data` 是 Android 模块，而 usecase 是纯 Kotlin；更重要的是后续 `core:player` 这类模块要依赖 repository **接口**，接口放 `core:data` 会让 `core:data ⇄ core:player` 成环。
- skill 的 `core:model` 只放数据类，这里连带放了 `lyrics/utils`（`TimeUtils`、`TrackText`）。它们是模型的方法级工具，拆开会把 `TrackText` 变成模型层的 public API 依赖，收益不抵成本。

## Consequences

- `:domain` 模块已删除，`:core:model` / `:core:domain` 接管。全仓 `import com.cycling.domain.*` 已批量重写。

### 第二批：数据层拆分（已完成）

`:data` 207 → 49 文件，按职责切成 8 个模块。拆的过程中解掉了三处跨包循环：

| 原位置 | 问题 | 处理 |
|--------|------|------|
| `api/lyrics`、`api/qqmusic` → `online/lx/QrcCodec` | api ⇄ online 成环 | `QrcCodec` 搬进 `core:network.qrc`（纯 JDK 解码器，`Deflater`/`Base64`） |
| `store/QQMusicSessionStore` → `api/qqmusic/QQMusicSession` | datastore ⇄ network 成环 | `QQMusicSession` 下沉到 `core:model`（纯 data class） |
| `player/PlayerManager` → `di/PlayerDispatcher`、`data.R` | 播放器依赖 DI 汇总包与宿主的资源 | `PlayerDispatcher` 搬进 `core:player.di`；通知渠道字符串随 `PlayerService` 搬到 `core:player/res` |

- Room 的 `schemas/` 目录跟着 `AppDatabase` 走，目录名同步改成 `com.cycling.core.database.AppDatabase`——
  Room 按全限定类名找基线，不改名等于丢掉全部历史 schema。
- 测试按归属拆到各模块的 `src/test`；`TestDispatcherRule` 在 `:data` 与 `:core:player` 各留一份（约定同
  `:presentation`）。`QrcCodecTest` 跟着 `QrcCodec` 走。
- 依赖图（实测无环）：`core:network → core:datastore → core:database → core:domain → core:model`，
  `core:online → core:network`，`core:player → core:online / datastore / database`，`data → 全部`。
- `presentation` 仍依赖 `:core:domain`（后续拆 `feature:*:impl` 时逐页迁移）。

### 待办批次

无。`:app` 已收口，`:presentation` / `:domain` 已删除，全仓 38 个模块。

### 第四批：feature 拆分与 app 收口（已完成）

`:presentation` 114 文件 → 23 个 `feature:*` 模块（单模块，不是 api/impl 双模块）。

**为什么不做 `feature:*:api`**：`Screen` 是 `sealed interface : NavKey`，`LibraryDestination` 与
`SettingsDestination` 是它的 `sealed` 子接口。Kotlin 要求 sealed 类型的实现与声明同模块 ——
把路由拆进 26 个 api 模块会让这两个子接口无法继承 `Screen`。所以路由表集中在新增的
`:core:navigation`，`AppNavGraph`（`entry<...>` 注册处）上移到 `:app`。api 模块因此失去唯一用途，
不再拆。这条偏离 skill 的原范式，但换来不用重写整套导航类型。

**结构性调整**（都不是纯粹的目录搬迁）：

| 改动 | 原因 |
|------|------|
| `lyrics` 并入 `feature:player`（子包 `.lyrics`） | 两边有 `internal` 级耦合：`PlayerSceneSpec`（player 里的 internal object）被 lyrics 用，`LyricsPage` 被 player 用。拆开就得把 internal 全提成 public，只是为了形式 |
| `collectiondetail` 整体并入 `:core:ui` | 只剩 `CollectionDetailViewModel`；它的 Screen/Contract 早已在 core:ui，三个 detail feature 都依赖它 |
| `permissions` 并入 `:core:ui` | 不是页面，是可复用的权限申请组件（songs / settings 都用） |
| 新增 `:core:navigation` | `Screen` / `Navigator` / `NavigationState` / `AppleBottomNavigationBar` |
| 新增 `:core:testing`（JVM） | `TestDispatcherRule` 一份，替代原来 data / player / presentation 三份拷贝 |

**feature 之间只剩三处单向依赖**：`settings → account / equalizer / onlinesources`、
`songs → player`。

**每批都要记得的一件事**：`apple/` 把 Compose `Style` 暴露成公开参数，按 opt-in 传播规则
**调用方也要开** `ExperimentalFoundationStyleApi`。23 个 feature 的 build 脚本各有一行 `optIn`，
删掉就编译不过。

### 第三批：UI 基座（已完成）

`:presentation` 162 → 114 文件。

- **`:core:designsystem`**（34 文件 + 全部 `res`）：`theme/`（M3 Expressive 主题、HCT 调色、封面取色、
  动态色面）、`apple/`（Apple Music 风格组件 + Liquid Glass）、`components/`（Flamingo 图标、
  `M3SymbolIcon`、`SonGlyph`、`MediaCards`）。`res/`（65 个 vector + 4 个字体族 + 896 条 strings +
  widget 资源）整体下沉，`R` 类随之从 `com.cycling.presentation.R` 变成 `com.cycling.core.designsystem.R`
  —— 全仓 68 个文件的 import 已重写。
- **`:core:ui`**（14 文件）：feature 之间的业务级共享组件（`CollectionDetailScreen`、`PlaylistPage`、
  `SongComponents`、`SortMenu`、`ExpressiveScaffold`、`ListeningCharts`…）与两份跨 feature 契约
  （`CollectionDetailUiState/Intent/Effect`、`LocalDownloadRequester` + `DownloadRequestProvider`）。
- `Styles` 的实验性 opt-in（`ExperimentalFoundationStyleApi`）跟着 `apple/` 一起挪到 `:core:designsystem`；
  `:presentation` 保留同一行（它直接消费这些组件）。
- **偏离 skill**：`core:designsystem` 吃下了全量 `strings.xml`。NowInAndroid 把文案放在各 feature 的
  `res/`，这里 896 条字符串一次性按 feature 切分风险太高（错一条就是一个空文案），先整体放在
  designsystem，feature 拆分时再把各自的文案下沉。
