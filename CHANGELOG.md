# Changelog

All notable changes to this project will be documented in this file.

## [Unreleased]

## [1.0.5] - 2026-11-05

### Changed
- 🎼 **AMLL 歌词匹配增强**：命中率与准确性一起提高，代价不变（本地文件仍然最多三次检索）。
  - **在线曲目按平台 id 直取**：词库里每份文档都登记了对应的网易云 / QQ 歌曲 id，
    `GET /v1/lyrics/get?ncmMusicId=` / `?qqMusicId=` 一枪命中 —— 播放时**一次请求**拿到歌词，
    连本地曲名标签写错都不影响。取不到（词库没收录、QQ 侧登记的是数字 songid 而宿主只有
    songmid）才退回原来的按名检索。
  - **平台 id 命中不再被歌手标签否决**：以前有歌手标签时只按名字复核，`Kenshi Yonezu` 对不上
    词库里的 `米津玄師` 就会把明明 id 对得上的歌词丢掉。现在 id 相同即采信 —— 词库的审核前提
    就是「一份文档列出的各平台 id 对应同一段音频」。
  - **检索翻页**：服务端是子串匹配，泛用曲名一页塞满翻唱时，真正那份可能在第二页。只在第一页
    没凑够候选时才多要一页。
  - **曲名变体补一条**：`Lemon / レモン`（一个标签两个名字）与 `《晴天》`（书名号被当成版本说明
    吃掉）这两种写法现在都能命中；斜杠两侧没空白的 `24/7` 不会被误截。
  - **时长双向核验**：除「歌词比整首歌还长」（现场版 / 加长版）之外，新增「歌词早早结束」
    （TV size / 剪辑版）的否决；两个方向都留足余量（长 20 秒、短 40% 且至少 60 秒）。
  - **同分优先新提交**：同一录音的两份提交其余信号打平时，优先提交时间新的那份 —— 词库的审核
    标准逐年收紧，旧投稿可能还是行级时间轴。
  - `LYRICS_CACHE_GENERATION` 5 → 6，清一次在线歌词缓存，以前记成「AMLL 没有」的歌会重查。
- 🎨 **歌曲详情页改版**：头部换成通栏 hero —— 色面按封面真实高度铺满（不再按估算高度提前截断，
  修掉了色面顶端被切出黑带、光晕在动作行上方就断掉的问题），顶栏三个操作改成毛玻璃圆钮，
  标题随折叠淡入。歌词区行距收紧，属性区改成设置页同款分组卡片。
- 🧹 **设计系统（`core:designsystem`）收敛**：39 个源文件合并为 16 个，删掉 28 个无人引用的
  尺寸 / 字阶令牌与 7 处零调用组件与转发属性。对外 API 与视觉效果不变。

### Removed
- 🎤 **下线本机逐字对齐（ONNX Runtime）**：使用频率太低，代价却是整个 `core:lyrics` 模块
  加 `libonnxruntime.so`（arm64 单 ABI 就有 32.6 MB，四个 ABI 合计 133 MB，占发布包 158 MB 的 84%）。
  歌词页「选择歌词」面板里的「生成逐字歌词（本机模型）」入口、`PlayerIntent.AlignLyrics`、
  `LyricsAlignmentRepository` 及其缓存一并删除。
  - 影响：只有行级时间的歌词不再能升级成逐字；已经带逐字时间的歌词（手写 / AMLL / 逐字 LRC /
    TTML）不受影响，照旧渲染。
  - 预期收益：release APK 从 158 MB 降到约 25 MB（1.0.4 的包里 `libonnxruntime.so` 四个 ABI
    合计 133.5 MB，剩下的只有 dex、资源与 QuickJS 的 `.so`）。

## [1.0.4] - 2026-11-05

### Added
- 🎼 **歌单广场（QQ 音乐：推荐歌单 + 榜单）**：入口在「我的音乐 → 在线歌单 → 歌单广场」。
  两个分类（推荐歌单 / 榜单）各自取数、各自缓存，来回切不闪空也不串数据；下拉刷新可手动拉最新，
  断网时先看上次的内容。
  - **只逛不写库**：浏览广场不碰用户资料库，想留下来得点「导入到本地歌单」（见 ADR-0001）。
  - 数据全部走 `musicu.fcg`，**不需要登录**（游客态实测可用）。协议层只此一份：
    `QQMusicMusicuClient` 收口 `module`/`method`/`param`/`g_tk`/错误解析。
  - 广场数据用**文件缓存**（`filesDir/playlist_square/`，一 key 一 JSON，`.tmp` + 原子 rename，
    TTL 30 分钟），不进 Room —— 这些是可丢弃的浏览数据，为它加表写迁移不划算（ADR-0002）。
  - 详情页复用集合详情的版式：歌单按原顺序、榜单带位次，点某一首就播（播放时才取链）。
    **没有「播放全部」**：播放队列还会过滤掉未解析的在线曲目，那个按钮现在只能播响第一首（ADR-0003）。
- 🎤 **逐字歌词对齐（本机 ONNX 推理，移植自 MeloX-AutoSync）**：
  歌词页 → 「选择歌词」面板底部新增「生成逐字歌词（本机模型）」，把只有行级时间的歌词
  升级成逐字 `KaraokeLine`。链路全在本机：MediaCodec 解码 → 63 抽头抗混叠重采样到 16 kHz →
  ONNX Runtime 推理 → CTC 强制对齐（英/日）或 CIF 后处理（中）→ 时间轴缓存。
  - 模型不入库，手动放进 `Android/data/com.cycling.sonic/files/autosync/<lang>/`（`adb push`），
    没装模型时面板直接显示该目录；细节见 `docs/lyrics-autosync.md`。
  - 失败**不允许**伪造时间：不可行的行、混排行、含拉丁的中文行、日文汉字行一律保留行级时间；
    已经是逐字的歌词（手写 / AMLL / 逐字 LRC）不会被覆盖。
  - 缓存按歌词内容哈希 + 模型文件指纹 + 歌曲 id 存 JSON，换模型或换歌词自动失效。
  - 日文只做了假名路径：汉字读音要 OpenJTalk + NAIST 词典（需要 NDK 编 `.so`），未打包，
    这类行会被明确拒绝而不是猜读音。
- 🖼️ **外观：动态壁纸染色 + Salt UI 材质**（复刻 Salt Player Pro 的两项付费功能，设置 → 外观）：
  - **壁纸染色**：`WallpaperTint` 读一次系统壁纸，用 Palette 取主色当种子，交给 `SonTonalScheme`
    重新展开整套配色。与 Android 12 的 `dynamicLightColorScheme` 不是同一条路：系统那条只能用
    它算好的几个色相，这条走的是本项目自己的 HCT 方案，所以 **minSdk 30 也有**，且 secondary /
    tertiary 的色相旋转与品牌色路径完全一致。读不到图时退回 `WallpaperManager.getWallpaperColors()`
    的主色，染色照旧成立。
  - **材质**：铺在根布局最底下的模糊层。Android 12 及以下直接读壁纸位图（缩到 128px 宽、三遍
    盒式模糊≈高斯）；**Android 13 起 `getDrawable()` 已经拿不到用户壁纸**（13 返回系统默认图、
    14 直接抛 `SecurityException`，官方注解写明），于是改用 `getWallpaperColors()` 的主 / 次 /
    第三色铺一块对角色面再模糊 —— 是「壁纸配色糊开」而不是「壁纸本身」，这是 13+ 上唯一拿得到
    的信息。两种结果都按明暗混进近似的 surface，页面底色换 `pageBackground`（82% alpha）压上去。
  - **不用 RenderEffect / 大面积 graphicsLayer 模糊**：模糊只算一次，换壁纸或切换明暗才重算，
    暂停时和原来的静态页面一样是 0 帧。
  - 读不到壁纸时材质自动失效（`LocalSonMaterialEnabled` 为 false）—— 半透明底色下面没有图的话，
    露出来的只会是窗口背景。
  - 代价与边界：壁纸会在每次 `ON_RESUME` 时对一次 `wallpaperId`（`ACTION_WALLPAPER_CHANGED` 早就
    不对第三方应用广播，`addOnColorsChangedListener` 的参数可空性在 24~34 之间改过，都不好用）。

- 🎚️ **浮点比特解码**（设置 → 播放）：打开后 `DefaultAudioSink` 用 `ENCODING_PCM_FLOAT` 建
  AudioTrack，PCM 全程留在浮点域。均衡器与律动分析本来就支持 `PCM_FLOAT`，所以 32 段 EQ 不会
  因为开了浮点而退回 16 位处理。
  - **必须重启应用**：AudioSink 只在 `buildAudioSink` 时建一次，ExoPlayer 没有运行时换 sink 的
    入口，所以设置页的副标题直说「重启应用后生效」，切换时也弹了同样的提示 —— 不假装它立刻生效。
  - 值的传递做了一层 `AudioOutputConfig`：ExoPlayer 在主线程建，读 DataStore 首值要走磁盘 IO，
    不能在提供者里 `runBlocking`；改由 `SonicApplication` 在后台线程灌入，建播放器时同步取，
    取不到（250ms 上限）按关闭处理。

### Fixed
- 🏷️ **小金标只出现在设置页的预览里**：`HiResBadgeOverlay` 早就写好了，但播放页封面从来没放过它 ——
  设置里选什么都不会出现在专辑封面上。现在贴在方形封面左下角（约 8dp 内边距），并跟着封面的
  暂停回缩一起缩放（缩放层提到封面与标的外面，投影仍只挂在封面上）。
- 🖼️ **自定义小金标图片不再原样拷贝**：原来是把用户选的图整个复制进 `files/hi_res_badge/`，
  一张 4000px 的 PNG 每次进播放页都要解一遍。现在按最长边 320px 重编码成 PNG（保留透明通道）。

### Changed
- 🧱 **按 38 个 Gradle 模块重划边界**：原来的 `data` / `presentation` 两个大模块拆成
  `core:{model,domain,database,datastore,network,online,player,lyrics}` + 23 个 `feature:*`。
  依赖方向严格单向（`app → feature → core:ui/domain → core:model`），构建约定插件统一收在
  `build-logic/convention`（`sonic.android.library` / `.compose` / `.hilt` / `.room` / `.feature` /
  `sonic.jvm.library`），新模块不再手抄一遍 `android { }`。
  - 收益：改一个 feature 只重编那一个模块；`core:model` / `core:domain` 是纯 JVM，单测秒级。
  - 代价：跨模块只能走公开 API，原来 `internal` 随手可见的东西得显式设计；`feature:player`
    的歌词子包因此留在同一模块内（`PlayerSceneSpec` / `LyricsPage` 是 internal 级耦合）。
  - 路由表集中在 `:core:navigation` 而不是拆成 `feature:*:api` —— Kotlin 要求 sealed 的实现
    与接口同模块（见 `docs/adr/0004-core-modularization.md`）。
- 🎚️ **液态玻璃开关下线**：`LiquidToggle` 与 `backdrop` 的折射采样在设置列表里开销不成比例，
  开关统一回纯色的 `AppleSwitch`；整行可点的场景由行处理点击，开关自身不再挂 `toggleable`，
  避免一次点击触发两次回调。
- 🎨 **`core/ui/apple/` 的组件几何改用 Compose Styles API**（`androidx.compose.foundation.style`，
  实验性，随 foundation 1.13）：新增 `AppleStyles.kt` 承接尺寸 / 形状 / 内边距 / 背景 / 按压态，
  组件只留内容，并统一暴露 `style: Style = Style` 给调用方覆盖。
  - 收益：按压态不再靠 `collectIsPressedAsState()` —— 旧写法按住与抬手各重组一次调用处，
    一屏几十行列表就是几十次；Styles 在绘制阶段解析 `pressed` / `selected` / `disabled`，不触发重组。
  - 色板改由 `SonicTheme` 注入 `LocalAppleColors`：`Style { }` 的 lambda 不是 `@Composable`，
    `AppleTheme.colors` 在里头取不到。`@Composable` 侧仍走 `AppleTheme.colors`，同一份色板。
  - 文本前景色仍留在组件里：`contentColor()` 要下传给子 `Text` 得打开实验性全局开关
    `isInheritedTextStyleEnabled`，那会影响全应用 Text 继承，代价大于收益。
  - `presentation` 模块整体 opt-in `ExperimentalFoundationStyleApi`：`style: Style` 是公开参数，
    opt-in 会传播到每个调用方，逐个文件标注只是噪声。
  - `Modifier.applePress` 保留给页面级一次性容器（16 处），内部换成 `styleable(...pressedFill)`，
    同样不再因按压重组。细节见 `docs/design/apple-music-port.md` §22。

## [1.0.3] - 2026-10-28

### Fixed
- 🐞 **底部导航启动即崩（`Unknown command for: R`）**：`ic_flamingo_tab_library` 的 pathData 尾部
  混进了 aapt2 dump 的 `(Raw: …)` 残段，运行到 `painterResource` 时 `PathParser` 直接抛
  `IllegalArgumentException`。
  - 根因：aapt2 的 xmltree 输出是 `"<值>" (Raw: <原始串>)`，个别资源的值自带引号，
    导出脚本的正则把 Raw 段一起捕获了。现在先砍 Raw 段再清引号。
  - 顺手加了字符集断言：pathData 只允许 `MmLlHhVvCcSsQqTtAaZz0-9 .,+-eE`，
    不合规就中止生成，不再靠肉眼。
  - 全部 65 个图标重新生成并用路径语法解析器逐个过了一遍（之前只验了 XML 是否 well-formed，
    那是验不出来的）。
- 🐞 **QQ 音乐全都搜不到（歌词、封面、在线目录一起坏）**：根因是搜索端点下线，不是没登录。
  - 老的 `c.y.qq.com/soso/fcgi-bin/client_search_cp` 实测直接回 **HTTP 500**。它曾是本项目
    里三处（QQ 歌词、QQ 封面、在线目录搜索）的唯一入口，所以三处一起失效，表现为「QQ 音乐
    一律不可用」。
  - 换成 `u.y.qq.com/cgi-bin/musicu.fcg` 的 `music.search.SearchCgiService.DoSearchForQQMusicDesktop`
    （实测可用）。逐字（`PlayLyricInfo`）与行级（`fcg_query_lyric_new.fcg`）两个取词接口本身
    一直是好的 —— 缺的只是 `songmid`，所以登录与否都救不了：登录影响的是「会员曲目给不给
    完整歌词」，不是「能不能找到这首歌」。
  - QQ 对**重复搜索同一个关键词**有风控：同一个词短时间内再搜会返回 `code = 2001` 与空列表
    （实测：新关键词立刻能搜到，重复搜同一个词就 2001）。而本项目每次播放都会重新搜一次，
    于是新增了关键词缓存（成功 6 小时 / 失败 2 分钟）、请求串行化与最小间隔，并给每个调用方
    准备了几个关键词变体 —— 风控按词算，换一种写法就是另一个词。
- 🐞 **在线歌词「匹配不正确、找不到」**：以前的匹配只看时长（±5 秒），两个方向都错。
  - 串歌：平台的关键词检索是模糊的，`"歌手 曲名"` 会返回翻唱、伴奏、同名歌、DJ 版，其中任何
    一条只要时长落在 5 秒内就会被当成答案。
  - 找不到：现场版、不同母带、被裁剪过的文件与在线时长相差十几秒时，真正的原曲被这条 5 秒的
    硬线全部丢掉。
  - 现在的顺序是**先认歌再对时长**：曲名必须对得上（完全一致，或去掉 `(Live)` / `- Remastered`
    / `feat. X` 之后一致）、歌手必须对得上，然后时长按曲名匹配的强度分级放宽容差（完全一致
    15 秒 / 同版本 12 秒 / 版本标记不同 6 秒），最后按「曲名强度 → 时长距离」排序。
  - 歌手比对不再做任意子串包含 —— 那会把 `Different Artist` 判成 `Artist`。
  - 搜索词也做了去噪（新增 `TrackText`）：本地标签里的 `(Live)`、`- Remastered 2011`、
    `01 - `、`feat. X` 在平台的曲名索引里通常不存在，带上它们只会把本来能命中的结果筛掉。
  - 曲名**不做**「一方包含另一方」的判断：`Song` 会吃掉 `Song of the Wind`，`Hello` 会吃掉
    `Hello Again`。

### Added
- 🎼 **AMLL 歌词尽量用起来**：以前只要「歌手标签缺失」「曲名带后缀」「排第一的那份文档是空的」
  三者之一成立，就拿不到 AMLL 的逐词歌词。四处都补上了（`AmllLyricsProvider` / `LyricsMatch`）：
  - 检索改**多轮曲名变体**：先去噪曲名（`Song`），没结果再拿标签原文（`Song - Remastered 2011`）
    搜一次 —— 词库索引的是提交者登记的写法，`匿名M (feat. 初音ミク & ARuFa)` 这类别名只有原文
    才命中。命中时仍然只发一次请求。
  - **多份候选依次下载**：播放最多试 3 份、面板最多下 5 份凑 3 个版本，跳过没有时间轴的
    （纯乐器 / 占位文档）和「歌词比整首歌还长」的（现场版 / 加长版）。以前只下排名第一的那份，
    它一坏这首歌在 AMLL 就等于没有。
  - **缺歌手标签不再直接放弃**：改为只采信有旁证的结果 —— 平台 id 相同、专辑同名、或词库里这个
    曲名只有一份文档；三者都没有时仍交给下一家（同名曲目随手挑一份就是串歌）。
  - 排序从「只看专辑」换成「**平台 id → 曲名强度 → 专辑**」：在线曲目的网易云 / QQ id 与文档
    登记的 `ncmMusicIds` / `qqMusicIds` 相同即同一条母带；`Song` 也终于排在 `Song (Live)` 前面。
  - `LYRICS_CACHE_GENERATION` 4 → 5：以前被记成「AMLL 没有」的歌会重查一次。
- 🎤 **歌词切换按平台分组，且随时可用**：以前播放页的歌词顶栏那颗按钮是「更多 → 播放设置」，
  于是**已经有歌词的时候反而没有换词的入口**（独立歌词路由 `Screen.Lyrics` 根本没有导航入口）。
  - 歌词页顶栏改成歌词图标，一点就开「选择歌词」；播放设置仍在封面页的三点里。
  - 面板顶部是平台胶囊（全部 / AMLL / 网易云 / QQ 音乐 / 酷狗 / LRCLIB / 音源脚本，带版本数），
    点一家只看这一家的版本 —— 六家混排时不用再靠前缀去认。
  - 结果**逐家到达**：`findLyricsCandidates` 从 `suspend List` 改成 `Flow<LyricsCandidatesBatch>`，
    各来源并发取词、谁先答完谁先画；慢的那家挂在「正在查询 X、Y」里，查询失败单独标「暂时不可用」，
    与「这家没有」分开。
  - 去重只在同一家内部做：两家给同一份文档时各留各的，否则「用网易云这份」会从网易云那栏消失，
    留下谁还取决于谁先响应。
- 🔐 **QQ 音乐账号登录（扫码，无 WebView）**：设置 → 在线音乐 → QQ 音乐账号。移植自 MeloX 的
  原生扫码授权链，重写成 Sonic 的三层结构。
  - 两条通道：手机 QQ（`ptlogin2` 二维码 → `ptqrlogin` 轮询 → `check_sig` 换 `p_skey` →
    `graph.qq.com` 授权拿 `code` → `musicu.fcg` 换票）与微信（开放平台二维码 → 长轮询
    `l/qrconnect` → 同一条换票接口）。每个会话一份独立 Cookie 罐，且不跟随重定向 ——
    `authorize` 的 `code` 就在 `Location` 头里。
  - 换票成功不等于凭据可用：先带 Cookie 取一次账号资料（`fcg_get_profile_homepage.fcg`），
    通过了才落盘，避免存下「看着登录成功、实际处处被拒」的会话。
  - 登录态存 DataStore（`QQMusicSessionStore`），页面显示昵称 / 头像 / UIN，可一键退出。
  - 二维码过期自动换一张，不打断等待；二维码可存进相册（MediaStore `IS_PENDING`，无需权限）。
  - **登录态已接入 QQ 歌词**：带 Cookie 请求 `fcg_query_lyric_new.fcg`，会员曲目才给完整歌词；
    登录态失效时该接口只回非零 `retcode`（表现为歌词凭空消失），因此空结果会自动匿名重试一次。
  - **登录是否生效一眼可见**：设置页那一行直接显示「已登录：昵称」，账号页写明登录带来的收益；
    歌词取词时打一条 `QQMusicLyricsProvider: "歌名" as uin=…`，logcat 可直接确认是否带上了账号。
  - 协议解析层（`QQMusicLoginParsing`）是纯函数，补了单测钉住 `ptuiCB` / 微信轮询的状态码、
    Cookie 拼装与 `hash33` 的已知值。
- 🧩 **Flamingo 图标全量抽取（39 → 65）**：之前只搬了播放页 / 歌词页用到的那些，这次把 APK 里
  应用自有的图标全抽出来，一次性补齐。
  - tab 栏、资料库四个分类、播放模式（随机 / 循环的细体与「关」变体）、迷你条的五种模式、
    四种占位图（文件夹 / 封面 / 歌单 / 新建歌单）、应用图标族（主图 / 单色 / 通知 / 分享 /
    状态栏歌词 / 小部件）、制作人员人像、圆角提示底。
  - 底部导航「音乐库」换成真图 `ic_flamingo_tab_library`，手画的 `ic_nav_library` 删掉。
  - 顺手修了导出脚本两个坑：按空白切 token 的 path 解析器遇到「flag 与坐标粘在一起」的弧命令
    会崩（这批里有 16 个中招），改成字符级解析；pathData 被 aapt2 连引号吐出来时会把属性写坏，
    现在统一清掉引号。
  - `raw/keep.xml` 的 wildcard 规则本来就覆盖新文件，注释同步成 65 个。
- 🎨 **迷你播放条与底部导航的图标换成 Apple 造型的 XML 矢量**：这两处原来还在用 Material
  Symbols 字体，跟全站的 Apple Music 语言对不上。
  - 迷你播放条：播放 / 暂停 / 下一首改用 `ic_flamingo_mini_play` / `_mini_pause` /
    `_mini_fast_forward` —— 这三个是 Apple Music 专门给 48dp 胶囊画的版本，笔画比大播放键
    粗一档，缩到 24dp 不用再补字重。
  - 底部导航：首页、音乐库、搜索钮换成 `ic_nav_home` / `ic_nav_library` / `ic_nav_search`
    （SF `house` / `music.note.list` / `magnifyingglass` 的轮廓）。当时这三颗在 Flamingo
    抽取里都没有，按同一套约定手写成 XML；音乐库那颗后来换成了真图 `ic_flamingo_tab_library`。
  - `BottomNavTab.selectedIcon` 删掉：两个字段一直传的是同一个值，选中态本来就只换颜色。
- 🔘 **详情页顶栏换成玻璃圆钮**：照 MeloX 歌单详情页那颗按钮重做 —— 44dp 半透明圆底 +
  22dp 图标，底色跟着图标明暗走（图标浅就垫黑 22%，图标深就垫白 64%），无涟漪，
  按下只是把底色加深一层。
  - 原来是 `IconButton` 叠一层 60% 黑 scrim：色块死、边缘硬。玻璃底在任意封面上都能留住
    对比度，又不会压出一块黑饼。
  - 动作图标改成品牌红（MeloX 用 `#FF3147`，这边走 `AppleColors.systemRed`），滚动折叠后
    仍过渡回 `onSurfaceVariant`；返回键保持自适应色。
  - 原来 scrim 的「折叠过半就退干净」那条曲线原封不动搬到玻璃底上，否则实底顶栏上会留两个玻璃点。
  - 歌单 / 专辑 / 歌手三个详情页共用这个顶栏，一起生效。
- 🎚️ **播放页进度条下面的中间位显示音质**：以前那一行只有左边已播、右边剩余，中间空着。
  现在按 Apple Music 的读法补上徽标 —— 无损曲目是 `ic_flamingo_lossless` +「无损」，
  码率超过 CD（1411 kbps）的显示「Hi-Res 无损」，有损曲目那一格留白（Apple 也是这样，
  硬塞一个「MP3 320k」只会让这一行变吵）。
  - 判定按「容器 + 码率」两级：先看 mime / 后缀是不是 flac / wav / aiff / ape / wv / tta / dsf，
    再看码率是否高过 1411。阈值与设置页统计 SQL（HR / SQ）同一套，两处不会各说各话。
    `m4a` 不在无损容器里 —— AAC 也用这个容器，算进去会把有损误判成无损。
  - 时间行从 `Row(SpaceBetween)` 换成 `Box` + 三处 `align`：左右时间长度不一样，
    `SpaceBetween` 会把中间那颗挤歪。行高 16 → 18dp 给图标留余量。
- 🎛️ **播放队列页的四档模式胶囊**：原来队列页顶部只有两颗没底色的图标（随机 / 循环）
  加一个「3 / 12」，现在按 MeloX 的队列面板做成四颗等宽胶囊：随机、循环、智能续播、淡入淡出。
  选中那档反白（白 70% 底 + 黑图标），未选中是白 12% 的半透明底，整排压在封面色面上。
  - 「智能续播」和「淡入淡出」直接写设置（`autoContinueEnabled` / `audioFadeDurationMs`）——
    它们本来就是跨会话偏好，只改内存里的播放器开关的话，退出再进来按钮会自己弹回去。
  - 图标全部走 XML 矢量资源，并且只按 Apple Music 的造型：前两档复用既有的
    `ic_flamingo_shuffle` / `ic_flamingo_repeat`，后两档新增 `ic_mode_infinity.xml`（∞）与
    `ic_mode_automix.xml`（◉ 圆环 + 中心点），对应 Apple Music 的 Autoplay 与 AutoMix。
    这两颗在 Flamingo 1.0.0 的抽取里没有，按 SF 的描边语言（只描边、2.0 圆头、包围盒 viewport）
    手写成 XML；拿到新抽取资源后同名覆盖即可，调用点不用动。
  - 「当前 / 总数」挪到胶囊下面右对齐，四颗胶囊占满整行后行尾已经塞不下它了。
- ⚙️ **设置页按 MeloX 的 iOS 骨架重做**：原来只是「Material 的分组 + Apple 的配色」，现在是真正的
  iOS grouped list。
  - 顶部加了玻璃搜索框，按标题/副标题/关键词实时过滤设置项；搜不到时给一行「没有匹配的设置项」，
    而不是留一片空白让人以为页面坏了。顶栏保持固定，只有搜索框和列表滚动。
  - 图标与箭头统一成 Apple Music 红，行分隔线两侧各缩进 16dp，行高抬到 ≥56dp，
    开关换成 51×31dp 的苹果绿 iOS 开关。
  - 分组卡底色不再写死成 `#1C1C1E` / `#F2F2F7`：页面底色是壁纸动态取色来的，固定中性灰会
    出现「卡片偏冷、页面偏紫」的脏对比。改成把页面底色抬 6%，任何壁纸下都成立。
  - 设置行改成数据驱动（`SettingsEntry` → `SettingsSectionBlock`）。原来是 42 行手工分隔线，
    过滤掉一行就会剩一条孤零零的线；抽成模型后分隔线由分区统一插，搜索框也才有东西可匹配。
  - 没做 MeloX 底部那张「重置 / 登出」危险卡 —— 本项目没有对应的重置用例，凭空造一个按钮
    就是给用户一个能删配置的坑。
- 📝 **歌词页「选择在线歌词」**：顶栏那颗歌词按钮现在**一键直达在线版本选择**，不再套一层
  「更多」面板 —— 那颗按钮的全部职责就是换歌词，中间多一次点击只是多一次麻烦。
  - 没有歌词时，歌词区中央也有一颗「获取歌词」（原来那里只有一行灰字，用户既不知道词从哪来，
    也没有任何补救手段）。
  - 面板里原来的「重新获取」「歌词界面设置」挪到了版本列表底部（`LyricsCandidatesSheet` 新增
    `footer` 槽，只有歌词页传；歌曲详情页那边有自己的编辑入口）。列表底部还会显示「当前来源：
    网易云音乐 / 旁车文件 / 手写 …」—— 分不清手里这份词是谁给的，就无从判断该不该换。
  - **有本地歌词时也能切换了**：旁车 `.lrc` 与内嵌标签不再挡住选择器，用户挑中的那一版会带一个
    `pinned` 标记写进歌词缓存（`source` 加 `*` 后缀），`resolveLyrics` 见到它就排在旁车文件与内嵌
    标签之前返回。之前「选了也不生效」是因为优先级写死成 `旁车 > 内嵌 > 缓存`，点完切歌回来又变回
    本地那份。标记没做成 `lyrics_override` 的新列 —— 那要改 schema 写迁移，迁移 SQL 与 Room 期望
    差一个字节就会在启动时崩，为一个「谁优先」的标记不值当。只有用户手写的歌词仍不给切换入口：
    它排在 `resolveLyrics` 最前面，换了也不生效。
  - 播放页里的歌词页也能弹候选面板了。状态一直在 ViewModel 里，但这个面板原先只在独立歌词路由与
    歌曲详情页渲染，播放页点那颗按钮是「状态改了但没人画」。
  - 「一个都没搜到」和「在线取词被关了」现在分开提示，后者会告诉你先去设置里打开。
- 🎵 **导入 QQ 音乐歌单**：音乐库 → 右上角「＋」→「导入歌单」，把 QQ 音乐里歌单的分享链接
  （或整段分享文本、裸歌单 id）粘进来就行。解析走 `c.y.qq.com` 的
  `fcg_ucc_getcdinfo_byids_cp.fcg`（公开歌单不要登录态，一次返回全部曲目，671 首实测不分页），
  短链 `c6.y.qq.com/base/fcgi-bin/u?__=` 会先跟一次重定向再取 id。
  曲目**只写指针不取链**：`songmid` 与搜索接口用的是同一个值，也就是洛雪 `tx` 源的 `musicId`，
  所以入库后跟「在线搜索点一首播放」走同一条取链路（`CachedPlaySourceResolver`），
  几百首不必逐个预解析。**本地优先**：按「归一化标题 → 艺术家 → 时长 ±3 秒」在本地库里对上的，
  直接指本地文件，音质更好、断网也能放，也不会在库里多占一行。同名歌单不覆盖，改成 `名字（2）`。
  本地匹配用的是导入前建的一次性标题索引 —— 逐首查 `searchSongs` 是 `LIKE '%x%'` 全表扫，
  几百首会慢到几十秒。
- 🌐 **歌词译文可开关**：歌词页顶栏多一颗翻译按钮（Flamingo 的 `Translate` / `TranslateOn`），
  关掉只收起译文行、不丢数据 —— `translation` 一直留在解析结果里，再打开立刻回来，不用重新取词。
  默认开，与改造前「有译文就显示」的表现一致；设置落 `lyrics_translation_enabled`。
  按钮**只在当前歌词真有译文时出现**（`SyncedLyrics.hasTranslation`）：一份纯外语 LRC 一行翻译都
  没有时，摆一个按了没反应的开关比没有这个入口更让人困惑。播放页的歌词页与独立歌词路由共用
  `NowPlayingBar`，两边同时生效；队列页不显示。
- 🎛 **Flamingo 播放页 / 歌词页图标**：`presentation/src/main/res/drawable/ic_flamingo_*.xml` 新增
  39 个 vector drawable，来自 Flamingo 1.0.0（2608310056）的播放页与歌词页 —— `pathData`、填充规则、
  描边宽度、`fillAlpha` 全部原样，颜色统一写 `#FF000000` 交给 `Icon` 的 tint。入口是
  `core/ui/components/FlamingoIcons.kt` 的 `FlamingoIcon(res, ...)`；与 `SonGlyph`（Apple Music
  造型）并存，同一屏别混用。
  **viewport 收到了图形的实际包围盒**，不是源文件的画布：源资源里 `Repeat` 只占 46%、`Volume` 40%，
  而 `Play` / `Favorite` 满格，直接搬过来同一 dp 下会「大的过大、小的过小」；裁掉留白后每个图标
  在自己的尺寸里铺满（描边图标按裁剪比例同步收细，`SwipeQueue` 的 12 单位粗线才没被放大）。
  播放页与歌词页顶栏已经整体切到这套：运输键换成双三角 `rewind` / `fast_forward`（不再是 Apple 的
  「竖条 + 三角」）、收藏 `favorite` / `favorite_filled`、更多 `more`、页脚 `lyrics` / `lyrics_on` 与
  `queue` / `queue_on`（选中时**换图**而不是只提亮透明度 —— 这两个图标就是靠多一道笔画表达打开）、
  队列行正在播放的标记用 `mini_play`。主播放键的图标从 48dp 收到 40dp：Flamingo 的三角贴着画布画，
  同样 48dp 会明显压过两侧。歌词页「更多」面板里的刷新 / 调节没有对应图形（歌词页返回也保留
  Material 的箭头，Flamingo 那支是 32×55dp 的整页翻页箭头，缩到 24dp 又粗又高），其余图标全部来自
  这套资源。
- 🏷 **元数据刮削**：设置 → 在线音乐 → 元数据刮削，把元数据不全的本地歌曲用在线目录补齐 ——
  标题是文件名、艺术家/专辑是 `<unknown>` 或「未知…」的都会被列出来。「全部刮削」只应用**可信匹配**
  （标题归一化后一致，或标题近似且艺术家一致；时长相差 30 秒以上直接降到自动线以下），
  其余标成「待确认」让用户自己挑，宁可少补也不批量改错名。写回分三步且互相独立：歌曲行（列表立刻正确）、
  覆盖表（年份/流派/曲号）、文件标签（分区存储下多半写不进去，行尾会如实标注「仅在本 App 生效」），
  封面存成 App 私有副本。匹配规则在 `domain/scrape/ScrapeMatch`，单测覆盖归一化、置信度与
  「文件名当标题」的判定。
- 🗂 **搜索页在线结果按平台分 tab**：在线音乐区块上方多一条平台切换条（全部平台 / 网易云音乐 /
  酷狗音乐 …），只列**本轮真有结果**的平台，按 `OnlineSource.ORDERED` 固定排序。切到单平台后
  行首的平台 overline 自动收起（已经不必重复说明来源）。新查询会把选择重置回「全部平台」。
  实现是纯 UI 派生：`SearchUiState.onlinePlatforms` / `visibleOnlineTracks` 由现有
  `onlineResults` 算出来，没有额外请求，也没有把结果拆成多份状态。
- 📦 **内置三个洛雪音源**：`assets/lx_sources/` 随包带 `星海音乐源`（wy/tx/kg/kw/mg，含取词与封面）、
  `统一音乐源`（GD 音乐台，wy/kw）、`稳定版音源`（wy/tx/kg）。首次启动由 `LxPluginManager.initialize()`
  写进脚本目录并登记成插件（`origin = builtin`，id 前缀 `builtin:`），之后和用户自己导入的插件
  走同一条启停 / 排序 / 屏蔽 / 取链链路。删掉的内置插件记进 `removed_builtins`，不会下次启动偷偷回来；
  在线音源页新增「恢复内置」按钮把它装回来。脚本来自第三方仓库，来源与授权见
  `data/src/main/assets/lx_sources/NOTICE.md`（脚本正文不改动，升级整份替换）。
- 🎼 **QQ 音乐 QRC 逐字歌词可解**：新增 `QrcCodec`，按 amll `formats/eqrc` 1:1 移植 QQ 的非标准
  3DES（社区称 buggy DES —— 字节序、S 盒、PC-2 的 `pos - 27` 全都与标准 DES 不同）与 zlib 解压。
  脚本侧的 `lx.utils.qrc.decrypt / toLrc / toYrc` 从「未实现」变成可用；顺带补了
  `crypto.aesDecrypt`、`zlib.inflateRaw / deflateRaw`，脚本要自己解也有原语。
  歌词管线不认识 QRC，`LxLyricsProvider` 拿到 QRC 先转 YRC 再交给解析器。
- 🎤 **音源脚本的 `lyric` / `pic` 两个 action 接上了**：此前只有 `musicUrl`，脚本里声明的取词、
  取封面能力一律落空。`LxScriptRunner` 增加 `lyric()` / `pic()`，`LxPluginManager` 增加
  `fetchLyric` / `fetchCover`（按当前排序问第一个答得出来的插件）。
  - 歌词走进新的 `LyricsProvider.LX`（默认排最后）：脚本按平台 id 取词，只对在线曲目有效，
    本地歌曲直接跳过、零开销；主歌词与 `tlyric` 按起始时间合拼，翻译行紧跟主行（解析器约定）。
  - 封面走 `ResolveOnlineCoverUseCase`：在线曲目 `albumArt` 为空时在**后台**补一张，
    不挡出声，补到后同时更新歌曲注册表与当前状态。
- 🩺 **插件健康度降权**：连续取链失败 2 次的插件排到队尾，成功一次立刻恢复。降权只是稳定排序的
  第二趟，不剔除 —— 否则后端恢复后永远没有翻身的机会。计数与时间戳落库，重装同一个脚本不清零；
  在线音源页会显示「连续失败 N 次」。
- 🎙 **排除录音**：设置 → 音乐库新增开关（默认开）。扫描时按路径目录名 + 标签把通话录音、
  录音笔、语音备忘这类非音乐音频踢出曲库（MIUI `/MIUI/sound_recorder`、各家 `Recordings`、
  中文「录音 / 通话 / 语音备忘」目录，以及 `Call_20261023_1830.m4a` 这类通话录音文件名）。
  判定逻辑在 `domain/scanner/RecordingFilter`，只认足够特殊的片段，不碰 `record`/`records`
  这类可能是专辑名的词。切换开关会立刻重扫一遍，已入库的录音随即被清出去。

### Changed
- 🎧 **「我喜欢」页改成歌单详情那套版式**：原来走 Apple 的满铺方形 hero（标题压在封面上、
  顶栏随滚动淡入），和歌单详情页对不上。现在两页共用同一组 `MeloXPlaylist*` 组件：
  封面模糊铺满 + 58dp 玻璃工具条 + 居中封面英雄区（圆钮 / 播放胶囊 / 圆钮）+ 整段可点的简介，
  曲目行也回到「封面 + 标题 + 歌手 + 时长 + ⋮」。
  - 元数据行、时长文案与歌单详情同一句（`N 首歌曲 · 2 小时 30 分钟`），时长格式化提到
    `components/PlaylistPage.kt` 的 `formatCollectionDuration` 供两页共用。
  - 一首收藏都没有时英雄区照样渲染（0 首歌曲、动作禁用），标题与返回不会再消失。
  - 行尾那颗实心心形收进 ⋮ 菜单（「取消收藏」）：行宽与歌单详情对齐，功能没少。
  - 顺手删掉随之失去调用方的 `CollectionHero`（视差 hero）与 `PlaylistDescription`
    （Apple 版简介），以及 `MyMusicScreen` 里早已无人调用的 `SongList`。
- 🏷 **标签读写换成 jaudiotagger，删掉自研 `:taglib`**：`net.jthink:jaudiotagger` 3.0.1 一个库覆盖
  读写 —— MP3、FLAC、OGG-Vorbis、MP4/M4A、WAV、AIFF、WMA、DSF（DFF 只读），字段统一走
  `FieldKey`，不再为每个容器各写一套 reader / writer。顺带丢掉 mp3agic（原先只处理 MP3）与
  `kotlinx-io`：`AudioMetadataHelper`、`EmbeddedLyricsHelper` 都只剩一层薄映射。
  - 内嵌歌词从「只认 MP3 的 USLT」扩到所有可读容器（ID3 `USLT` / Vorbis `LYRICS` / MP4 `©lyr`）。
  - 写标签直接在原文件上重写标签块，不再先写临时文件再整份覆盖，也不再有 80MB 的"整文件进内存"上限。
  - Opus 与裸 AAC 是唯一退步：jaudiotagger 不认识这两个容器，改由 `MediaMetadataRetriever` 拿
    码率 / 采样率 / 标题 / 艺术家 / 专辑 / 年份 / 曲号，字段比以前少，但详情页不会整片空白。
  - R8 只补一条 keep：ID3v2 帧体是按类名反射造的（`framebody.**`），不保会静默丢 APIC/USLT 帧。
- 🪂 **播放页下拉：整页 1:1 跟手收回**：收起只用**一个变换**（`PlayerMorph.shell`）—— 等比缩到
  0.62、下沉 0.67 个屏高、尾段淡出，三项全部线性跟着 `progress` 走。下沉量是**反推**出来的：
  `0.86 - (1 - 0.62) / 2`，使缩放抬起的顶边加上下沉正好等于手势行程 ⇒ 顶边和手指 1:1。
  透明度只在最后 16% 才降（之前是实心的），圆角在脱离屏幕边缘后到 28dp。
  试过的两条路都删了：矩形 morph 到迷你胶囊（进度走满、画面几乎不动）与按卡片尺寸重排内容
  （只有某一小段看得见）。手势位移按 `scaleAt` 补回缩放坐标系，不会越拖越快。
- 🖼 **封面在迷你播放条与播放页之间共享**：新增 `PlayerArtworkTransition`（CompositionLocal
  收几何）与 `PlayerArtworkFlight`（根坐标里那一张会飞的图，按屏宽见方排版一次、之后只改
  `graphicsLayer`）。两端各自把封面让开，中途只剩这一份：`dive` 之前它跟着整页的缩放 / 下沉
  走，收尾插值进迷你条的缩略图，圆角 28dp → 5dp、投影同步归零。
- 🎚 **播放页控制区上移**：新增 `PlayerSceneSpec.controlsLift`（16dp）垫在控制区下方，标题行、
  进度条、运输键、页脚整块上移，页脚不再顶着手势条；控制区收起时这段留白一起归零，
  歌词页排版不受影响。
- 🏠 **首页精简**：依次去掉「收藏歌曲」「常播歌曲」「最近播放」三个分区，首页只剩
  推荐专辑 / 推荐歌手 / 最近添加。对应数据源一并从 `HomeViewModel` 撤掉（六个 Flow → 三个），
  `HomeUiState` 也删了 `favoriteSongs`、`mostPlayed`、`recentlyPlayed` 三个字段。

### Fixed
- 🎬 **播放页改为浮层（对齐 MeloX）**：`Screen.Player` 这条导航路由删掉，播放页变成盖在
  app 之上的 `PlayerOverlay` —— 底下页面、底栏、迷你播放器都还在组合中，下拉时露出的是
  它们本身，不再需要拿色面冒充背景。展开 / 收起 / 手势中途反悔共用一条 0..1 的进度：
  行程 = 0.86 屏高，松手时**展开进度 ≤ 0.58 或下甩 ≥ 1200px/s** 才收起。
  入口两处：顶部把手整行 28dp 命中区、封面页任意位置；歌词页列表滚到顶后继续下拉也接着收起
  （`NestedScrollConnection` 交接）。系统返回先收浮层，再往下才是路由返回。
- 📜 **播放页长标题跑马灯**：封面页与歌词 / 队列页顶栏的歌名改成 `Modifier.basicMarquee()` +
  `TextOverflow.Clip`，`I Knew You Were Trouble.` 这类长标题不再被截成「…Tr…」。
- 🔤 **歌词首尾字被渐隐吃掉**：`KaraokeLineText` 行容器的 `appleEdgeFade()`（24dp 两端 alpha 渐隐）
  与 16dp 横向 padding 重叠，每行第一个字母半透明、长行右端发灰。歌词本就换行、不贴边，
  渐隐没有存在意义，已连同 `AppleEdgeFade.kt` 一起删除，顺带省掉每行一个离屏层。

## [1.0.2] - 2026-10-23

### Added
- 🍎 **Apple Music 设计层（`core/ui/apple`）**：色板、字阶、尺寸全部取自
  `com.apple.android.music` 7.0.0-beta（build 1611）的资源表，不是目测值。
  `AppleColors`（iOS 语义色）、`AppleType`（34sp largeTitle → 11sp caption2）、
  `AppleDims`（corner_radius 3/5/7/10/14/24/80dp、48dp 行高、88dp 大列表封面）、
  以及 SF Pro 可变字体（按 `wght` 轴切字重的四个 XML）。
- 🧩 **Apple 组件集**：`AppleTopBar` / `AppleCompactBar` / `AppleLargeTitle` /
  `AppleSectionHeader` / `AppleMenuRow` / `AppleLargeListRow` / `AppleSongRow` /
  `AppleCard` / `AppleCarousel` / `AppleArtworkMosaic` / `AppleSeparator` /
  `AppleChip` / `AppleActionButton` / `AppleTextAction` / `AppleSheet` / `AppleSheetRow` /
  `AppleTextField` / `AppleAlert` / `AppleGroupedSection` / `AppleSettingsRow` /
  `AppleSearchField` / `AppleMiniPlayer` / `ApplePlayingBars`。
- 🎬 **播放页三页结构**：封面 / 歌词 / 队列横向三页，封面作共享元素在满宽大图与 64dp 顶栏小图
  之间连续变形；底部控制区在歌词页 3s 无操作自动收起。
- 🔤 **字体替换**：MiSans（GB2312 全量 + Latin-1 子集）替代 Roboto Flex，补齐生僻字回退；
  播放页/歌词页的 Hi-Res 徽标走独立字形。

### Changed
- 📱 **全站页面换成 Apple 版式**：首页（Listen Now 结构）、资料库、我的音乐、专辑 / 歌手 / 歌单详情、
  搜索、全部歌曲、文件夹、排行榜、听歌统计、设置、歌曲详情、AI 解读、均衡器、在线音源。
- 🧹 **Material 组件清零**：`ListItem` → Apple 行、`AlertDialog` → `AppleAlert`（270dp、
  发丝线按钮、破坏性红字）、`ModalBottomSheet` → `AppleSheet`（14dp 上圆角）、
  `OutlinedTextField` → `AppleTextField`（填充底、无浮动标签）、
  `FilterChip` / `SegmentedButton` → `AppleChip`、`OutlinedCard` → `AppleGroupedSection`。
  设计令牌统一走一张映射表（`bodyLarge→body`、`onSurfaceVariant→secondaryLabel`、
  `primary→key`、`error→systemRed`…），`MaterialTheme.shapes` 与 `motionScheme` 保留。
- 🎨 **封面不参与配色**：封面只经 `rememberArtworkBackdrop` 产出动态色面（色相 + 4×4 均色），
  其余页面统一跟随壁纸动态取色。
- 📄 **仓库整理**：移除 `.planning/` 与 `scripts/`，设计文档收敛到 `docs/design/`
  （`apple-music-port.md`、`apple-player-spec.md`）。

### Fixed
- 📝 **歌词与歌名叠字**：歌词页顶部渐隐原来按视口高度 16% 从屏幕顶端算，顶栏（64dp）之内的歌词
  仍以半透明状态压在歌曲名 / 歌手名上。改为以 `headerInset` 为界：栏内全透明，栏下沿用 48dp
  渐亮回来，既有收口也不留硬边。
- 🎚 **播放页队列行当前曲目不可见**：深色底上用的是 Material 容器色，换成 `fill` 叠加层后
  在当前主题下可见。

## [1.0.1] - 2026-10-21

### Fixed
- 🎚 **播放设置面板里的「频谱条」开关点不动**：面板内容（倍速滑杆 + 两排倍速芯片 + 定时关闭 +
  新增的一行开关）已经比一屏高，最后一行被顶到屏幕底边，开关的点击区域落在可视区之外。
  面板改成 `verticalScroll` + `navigationBarsPadding`，副标题缩成一行，整行可点（开关只有 48dp 触点，
  贴边时很容易点空）。
- 🔇 **在线音源「只有网易云能播」**：取链成功但播放 404，根因有两层：
  - 音源脚本只负责**拼 URL**，从不访问它。长青音源（`yinyue.haitangw.net`）的 PHP 路径全部 404
    （连根路径都回一个假 200 的错误页），脚本却照样返回「成功」，排在它后面的幻音永远轮不到。
    新增 `PlayUrlProbe`：取链成功后先 `GET` + `Range: bytes=0-1` 探一次，2xx/206 才算成功，
    否则当作该插件失败、继续试下一个（`LxPluginManager.fetchPlaySource`）。
  - 幻音的 tx/kw/wy 走 `music-dl.sayqz.com`（已连不上）、mg 走 `api.xcvts.cn`（502 咪咕接口全挂）；
    星海只有 wy 可用（tx 要授权，kg/kw/mg 后端报错）。设备上换成 `1010🎵音源`（手机版，全链路 HTTPS）
    后，酷我实测可直接播放。
- 🖼 **在线搜索结果的封面缺失（网易云 / 酷我）**：
  - 网易云改用 `api/cloudsearch/pc`（`api/search/get/web` 只给 `album.picId`，拼封面要过一层加密），
    直接取 `al.picUrl` 并升到 https；
  - 酷我补读 `web_albumpic_short`，拼成 `https://img1.kuwo.cn/star/albumcover/{path}`；
  - 酷我接口本身只对约一半条目返回该字段（实测 5/10），所以再加一层**跨平台借封面**：
    同「歌名 + 首位歌手」的条目里只要有一条带封面，其余几条直接借用（`borrowMissingCovers`），
    零额外请求，匹配键含歌手所以不会串味。
- 🔇 **在线音源「搜到歌但一首也播不了」**：取链是成功的，播放却全挂 —— ExoPlayer 抛
  `CleartextNotPermittedException`（真机日志里 126 次），因为脚本返回的是 http 地址
  （`http://m704.music.126.net/…`、`http://yinyue.haitangw.net/…`），而 `targetSdk 36` 默认禁止明文。
  - 新增 `app/src/main/res/xml/network_security_config.xml`（`base-config cleartextTrafficPermitted="true"`）
    并在 `AndroidManifest` 里引用。域名随脚本而变、不可能枚举，只能整体放行；HTTPS 不受影响
    （系统不会把 https 降级成 http）。
  - 这不是「为了省事放开明文」：在线音源的播放地址本来就由用户导入的第三方脚本决定，
    宿主无法预知 CDN 域名，LX 桌面端同理。
- ⚡ **真机 release 性能实测：播放页 / 歌词页在 120 Hz 屏上常驻空转**（R8 release 包，10 s 窗口）：
  - **暂停在播放页仍有 124 fps / 0.94 个 CPU 核**，违反 ADR-0005 的「暂停即冻结」。根因是
    `LinearWavyProgressIndicator` 的波浪是常驻动画：`waveSpeed` 默认等于波长，于是它按屏幕刷新率
    无限重绘整页，与是否在播放无关（第三轮在迷你播放器里踩过同一个坑）。现在 `waveSpeed` 跟随
    `isPlaying`，暂停时传 `0.dp` —— 波浪冻结成静态波形（形状不变），播放中仍然会流动。
  - **歌词页的逐字高亮 `frameTick` 不读 `animator_duration_scale`**：系统「移除动画」时整页仍按
    120 fps 重绘（真机设 `animator_duration_scale=0` 实测 124 fps）；暂停时倒是 0 帧（没有行在读它），
    但 tick 仍在每个 vsync 空唤醒。现在只在播放中且动画缩放 > 0 时跑。
  - 其余页面巡检（同一台 release 包）：歌曲列表 / 专辑 / 歌手 / 设置 / 详情页静止都是 **0 fps**，
    滚动 P50 5–6 ms、超时帧 0–2.7 %；只剩两类一次性卡点：**进详情页转场 P90 19–38 ms**、
    **切歌换主题那一帧 P99 57 ms**（换主题 = 整个 App 重新组合 + 全量配色重算）。明细见
    `docs/benchmarking.md`「第五轮」。
  - 其余基线：冷启动 302–310 ms、温启动 50–55 ms、首页静止 0 fps、歌曲列表甩动 P50 7 ms / P99 16 ms
    （120 Hz 屏上 124 fps 却 61–95 % 帧超 deadline，说明「帧数高」不等于流畅）。数据、复现与验收
    命令见 `docs/benchmarking.md`「第五轮」，规则见 `docs/design/motion.md`。
- ⏳ **每个页面都闪一下 loading**：`SonLoadingState` 早就带 240ms 延迟（本地数据几乎瞬间到达，
  快了就什么都不画），但一半页面还在用裸 `LoadingIndicator` 整屏画转圈 —— 歌单 / 收藏 / 歌单与
  专辑曲目 / 歌曲详情 / 排除文件夹 / 音乐库统计 / 歌词页首屏，进一次闪一次，看着像卡顿。
  - 把这些「本地数据」页面全部换成 `SonLoadingState`（或行内用新的
    `rememberLoadingIndicatorVisible()` 自行搭载入 UI），快于阈值时整片区域就是空白，
    与下一帧的内容切换无感；真慢的情况（首次 MediaStore 全量查询、SAF 枚举）仍然按时出现。
  - 真正需要立刻反馈的地方保持原样：AI 生成、在线封面 / 元数据搜索、歌词候选、扫描中、
    保存中、歌词下载按钮。
  - 规则写进 `AGENTS.md` 的设计体系一节，避免以后新页面又用裸 `LoadingIndicator`。
- 🎤 **进歌词页时「很卡地滚到当前歌词」**：歌词列表原来是 `rememberLazyListState()` 从第 0 行
  开始，再靠 `animateScrollToItem` 动画滚到当前行 —— 已经放了几十行时，那段动画会边滚边把
  中间每一行都组合出来（音节测量、渐隐遮罩、模糊层），看起来就是卡着滑过去。
  - 现在列表直接用 `initialFirstVisibleItemIndex` 从**当前播放行**开始铺；
  - 首次对齐与大跨度（拖进度条、切歌，超过 2 行）改成 `scrollToItem` **瞬移**，只有逐行推进
    才保留 `SonMotionTiming.scrollSpec()` 的 300ms 动画；规则写进 `docs/design/motion.md`。
- 🎨 **动态色面 / 封面配色仍然是品牌紫，不像封面**
  - 取色器的两个门槛互相打架：`backdropOf` 自己设了「HCT 彩度 ≥ 12」，而灰封面阈值是 16、种子彩度
    最低只被抬到 12 —— 淡封面（奶油、灰蓝、莫兰迪色）于是「种子被判成灰 → 回品牌色相」且
    「backdrop 全被筛掉 → 回落配色方案 container」，整页都是品牌紫。现在改为**直接用 `androidx.palette`
    的 vibrant / muted / dominant 档位**按色相挑 2~3 个，不再自己设彩度门槛（彩度不足由
    `SonMeshGradient.palette` 统一抬高到 20~56）；灰封面阈值 16 → 8，低于取色器的 12，保证抬过彩度
    的种子一定保留封面色相。`SonTonalSchemeTest` 的阈值断言同步更新。
  - 封面位图改成走 `CoverArtworkLoader`（借专辑下的曲目 `ContentResolver.loadThumbnail` → 图片流 →
    音频内嵌封面），与通知栏 / 桌面小组件同一条已验证路径，不再用 Coil 的 `execute` 读 legacy
    albums 行（`openInputStream` 在 Android 10+ 抛 `no such column: _data`，内存缓存还可能是硬件位图，
    `Palette` 取色会抛异常）。小组件里重复的封面读取代码一并删掉。
  - 只要有封面，`backdrop` 就不会为空：Palette 一个 swatch 都给不出来时用种子色兜底；品牌 container
    只留给「真的没有封面」。`rememberArtworkTheme` 现在会打一行 INFO
    `seed=#...... backdrop=#......`，真机不对时先看它。决策与根因记录在 ADR-0005 的修订段。
- 🌊 **动态背景「没有动」**：色相对了之后，真机上的色面看起来是完全静止的。用 `adb exec-out
  screencap` 相隔 12 秒取两帧对比，色面区域像素差最大只有个位数（同期 `dumpsys gfxinfo` 帧数
  正常、进度条波形在动，说明帧循环是活的）—— 问题在数值：相位走完 37.5% 的周期，采样坐标只
  挪了约 2 个纹素，双线性放大到全屏后根本看不出来。
  - 周期 32s → 16s（`SonMotionTiming.BACKDROP_CYCLE_MS`），域扭曲振幅 0.05 → 0.22、细节层
    0.022 → 0.08，并新增整体漂移 0.05（乘边缘衰减，最外圈不动），离屏位图 48² → 56²。
  - 改值前先用离线逐像素重算校准：旧参数一秒的变化平均 0.8/765（不可见），新参数约 8/765、
    三秒 20~26/765。`SonMeshGradientTest` 新增「一秒内动得出来」用例钉住这条下限，
    以后调慢周期或调小振幅会直接变红。决策记录见 ADR-0005 的「修订 2」。
- 🔎 **在线歌词「只出网易云」**
  - AMLL 搜索改成**只按曲名请求**、在本地校验歌手。实测服务端的 `artistName` 过滤不可靠：
    `musicName=Lemon&artistName=米津玄師` 返回 0 条，而 `artistName=米津` 能返回同一条
    `artistNames = ["米津玄師"]` 的文档 —— 服务端 AND 会把它自己有的歌词挡掉。本地校验按
    `feat.` / `ft.` / `with` / `&` / `、` 等切分歌手名、忽略大小写与标点，只放行同歌手的结果；
    同名不同歌手的歌词仍然不会串（`LyricsMatchTest` 覆盖这两条）。
  - 歌词缓存会一直赢到 TTL 到期，所以新增 AMLL 之后，已经放过的歌仍然命中旧的网易云行 ——
    新来源对它们等于不存在。新增 `LyricsCacheGenerationStore`（DataStore `lyrics_cache_meta`）
    与 `LYRICS_CACHE_GENERATION`：代号落后时把 `lyrics_cache` 整表清一次，下一轮播放按当前
    来源顺序重查；用户手写歌词在 `lyrics_override`，不受影响。
  - 单测补 `LyricsRepositoryImplTest` 的「代号落后只清一次 / 代号已是最新不动缓存」。
- 🐛 **换封面后仍显示上一张封面**：自定义封面文件固定叫 `covers/<songId>.jpg`，每次更换只是覆盖同一个
  文件，而 Coil 的内存缓存以 URI 为键 —— 于是先应用网络封面、再选本地图片（或反过来）时，
  界面继续显示上一次的图，看起来像「选了本地图片，却更新成网络封面」。
  现在每次更换都写一个新文件 `covers/<songId>-<时间戳>.jpg`，数据库里的 `customAlbumArt` 指向它，
  URI 一变缓存自然失效；旧文件保留 7 天后在下次更换时清理（给仍在引用旧 URI 的通知栏留出时间），
  「恢复默认封面」仍立即删除全部文件。
  `coverFileName` / `isCoverFileForSong` 抽成纯函数，由 `CoverFilesTest` 钉住命名与旧文件兼容规则。

### Added
- 🏅 **播放页封面左下角的「小金标」（`HiResBadgeOverlay`）**：复刻 Salt Player 的自定义小金标，
  四档内置样式（Hi-Res Audio / Hi-Res 无线 / 圆形 HR 小金标 / 关闭）+ 自定义图片。标随封面尺寸走，
  空态占位图不贴。
  - 自定义图片按 Salt 的做法**拷进应用私有目录**（`files/hi_res_badge/`）再存 `file://` 路径，
    不再依赖 SAF 的临时授权 —— 存 `content://` 会在授权失效后变成一块空白；换图时旧文件一并删掉。
  - 纯装饰：不读位深/采样率 —— 标上去的是用户的选择，不是音质结论。金色/银色对（`hiResBadgeGold`
    等）进 `SonExtendedColors`，因为压在封面上的这枚标志在两种主题下必须是同一枚。
- 🎤 **歌词界面增强（字号 / 居中对齐 / 辉光 / 模糊）**：对齐 Salt Player 的效果形态。
  - 入口在**歌词页顶栏的设置按钮**（底部弹出面板），不再放设置页：这几项都是"看着这一句觉得不对"
    时才想起来调的，跳回设置页再回来会打断正在看的位置、也要重新滚动到那一行。
  - 字号改成 **12–48sp 连续滑杆**（拖动只改本地值，松手才写 DataStore；面板被划走时补一次提交）；
    行高按主题 token 的比例跟着变，只放大字号会把行挤在一起。伴奏行按两者原始字号的比值跟随，
    比例关系不变。
  - **居中对齐**：布局计算里多一种 `isLineCentered`（`(可用宽 - 行长) / 2`），缩放原点同步挪到中间，
    逐字高亮的坐标也走同一套计算，所以居中后卡拉 OK 进度仍然对得上。
  - 模糊开关**在 Android 12 以下置灰并说明原因**：`Modifier.blur` 走 RenderEffect，低版本没有这条路径。
  - 四项都只改样式与绘制，不改歌词数据：切档位不需要重新解析、重新测量整份歌词。
- 🎚 **播放页底部新增频谱条（`BeatSpectrum`）**：节拍分析（`BeatState` 的 level/pulse/beat）驱动一排
  36 根柱子，贴在屏幕底边、落在 `bottomBarClearance` 的留白里，不改动上面任何一块版式。
  - 为什么不放在封面旁边：原先封面背后的两圈同心环半径取到封面边长的 1.10–1.24×，而封面已经铺满
    可用宽度，环被屏幕两侧裁掉、内侧又被封面盖住 —— 等于看不见。频谱条独立成一条，语义清楚也不抢封面。
  - 沿用「常驻动画自己收口」的约束：`beat` 是 lambda，只在 `Canvas` 绘制阶段读快照；暂停 / 静音时
    整条不画（`BeatState.isSilent` 早退），柱形分布用 `sin(i)` 计算，绘制路径里不分配对象。
  - 播放页「播放设置」面板里加了开关（`playerSpectrumEnabled`，默认开、存 DataStore）：它是这一屏
    新增的唯一自发重绘来源，觉得费电可以当场关掉；关掉后播放页只剩进度条那处波浪在动。
- 🔎 **在线音乐终于有播放入口：搜索页直接搜、点一条就播**
  - 之前只有「在线音源」的设置管理面：脚本能导入、能测试，但全 App 没有任何地方能把在线歌曲播出来
    （`ResolveOnlinePlaySourceUseCase` / `MusicInfo.toSong` 写好了却零引用）。
  - 根因是**搜索层缺失**：LX 音源脚本协议只有 `musicUrl`（给定平台歌曲 id 换播放地址），**没有 search**，
    宿主不自己搜就没有 `songmid` / `hash` 可交给脚本。
  - 新增 `OnlineSearchRepository`（domain）+ `OnlineCatalogSearchService`（data）：并行打
    网易云 `api/search/get/web`、QQ `client_search_cp`、酷狗 `song_search_v2`、酷我 `r.s`、
    咪咕 `search_all.do`，产出带平台 id 的 `MusicInfo`（网易云 `song_id`、QQ `songmid`、
    酷狗 `FileHash`、酷我 `rid`、咪咕 `contentId`+`copyrightId`）。单平台失败只丢那一个平台。
  - 两个接口坑：酷狗带上 `tagtype=0` 会回 `status=1` 但 `lists` 恒为空；酷我标着 `rformat=json`
    却回单引号伪 JSON，要先归一化引号再解码。
  - 搜索页新增「在线音乐」区块：只搜**已启用插件声明支持**的平台（插件没声明 `kg` 就别展示酷狗结果），
    点击 → `ResolveOnlinePlaySourceUseCase` 取链（固定 320k，插件自行降级）→ `MusicInfo.toSong` →
    既有播放器，行尾有取链转圈。空态区分「没装音源」与「没搜到」。
  - 每页每平台 10 条（5 个平台 = 50 条），底部「加载更多」翻下一页并追加；翻页按 `平台:id` 去重
    （接口偶尔会在相邻页重复同一条，重复 key 会让 `LazyColumn` 直接崩）。
  - 已知边界不变：取链返回的请求头（Referer/Cookie）还没进 `QueueItem`，要带头的源仍需后续补
    `ResolvingDataSource`。
- 🎵 **在线歌词新增 QQ 音乐 / 酷狗音乐来源**
  - `LyricsProvider.QQ_MUSIC`（`data/api/lyrics/QQMusicLyricsProvider.kt`）：`client_search_cp` 搜索
    （复用封面 provider 的 DTO，补上 `songmid`）→ `fcg_query_lyric_new.fcg?songmid=` 取歌词。返回的
    是整行 LRC，且可能带一份同时间戳的翻译 LRC —— `mergeQqTranslation` 按时间戳把译文插到原文行下面，
    而不是把两份文档拼在一起（LRC 解析器只把「紧跟原文、时间戳相同」的行当译文）。
  - `LyricsProvider.KUGOU`（`data/api/lyrics/KugouLyricsProvider.kt`）：`krcs.kugou.com/search`
    按关键词直接返回候选（含 `id` + `accesskey`，不需要先查歌曲 hash）→ `lyrics.kugou.com/download`
    取 base64 LRC。两个来源都按本地时长做容差筛选，翻唱/错版本会被挡掉。
  - 两者都只提供**整行**歌词：酷狗的 KRC、QQ 的 QRC 是加密容器，为一个次优文档单独写解析器不值得；
    整行缓存 1 天后会重新检查，届时仍可被逐字来源顶掉。
  - 默认来源顺序变为 `AMLL → 网易云 → QQ 音乐 → 酷狗 → LRCLIB`，设置页可拖动；`LYRICS_CACHE_GENERATION`
    2 → 3，装上新版本后会自动清一次歌词缓存，让已放过的歌按新顺序重查。
  - 单测 `LyricsProvidersTest` 钉住真实响应形态：时长筛选、base64 解码、QQ 的 JSONP 包装 / 非明文
    LRC、非零 `code` 表示「没有」、译文插入位置。
- 🌊 **播放页 / 歌词页：封面派生的动态色面**
  - 新增主题层 `SonDynamicBackdrop`（`core/ui/theme/SonDynamicBackdrop.kt`）：4×4 控制点网格渐变，
    颜色取自**封面上真实存在的颜色**（`ArtColorExtractor` 直接用 Palette 的 vibrant / muted /
    dominant 档位，挑色相彼此相差 ≥32° 的 2~3 档，经 `LocalSonBackdropColors` 注入），只保留色相、
    明度归一到背景可用区间后混到 `surface`；16 秒一轮的域扭曲让它缓慢流动。
  - 不用配色方案里的 container 角色：`SonTonalScheme.Expressive` 会把 secondary / tertiary 的色相
    旋转 45°~120°，那两档颜色不在封面上，铺成背景会「不像封面」。没有封面或封面接近灰阶时才回退到
    container 角色。
  - 不依赖 shader / 模糊 / WebView：56×56 离屏位图 + GPU 双线性放大，minSdk 30 与更高版本行为
    一致；每帧只算约 3k 个像素，帧率上限 30fps。
  - 播放页色面在 hero 段最浓、运输控件区间收干净；歌词页整屏铺开并压暗 22%，保证正文对比度。
    其余页面仍是 ADR-0004 的静态 hero 光晕。
  - 暂停即冻结（不再请求帧）；系统关闭动画时停在第一帧；流动周期与帧间隔登记进 `SonMotionTiming`
    与 `docs/design/motion.md`。决策与被否方案见 `docs/adr/0005-dynamic-backdrop.md`，
    `SonMeshGradientTest` 钉住「不透明、循环无接缝、明暗分离、**色相来自封面颜色**」。
- 🎤 **新增 AMLL 逐词歌词库（官方 TTML HTTP API）**
  - 新来源 `LyricsProvider.AMLL`（`data/api/lyrics/AmllLyricsProvider.kt`）：先 `GET /v1/lyrics/search`
    按曲名找文档（歌手在本地校验，原因见 Fixed 里的实测），再 `GET /v1/lyrics/get?id=` 下载整份
    TTML。文档是社区逐字对齐的 Apple Music 形态 TTML，现有的 `TTMLParser` 直接能解析（含
    `x-translation` 翻译、`x-bg` 伴唱），没有新增解析器。
  - 不做时长容差匹配：AMLL 的 `duration` 是「歌词末尾时间戳」而不是音轨长度，拿它跟本地时长比对会把
    长尾奏的歌整首误杀。改成用专辑名给同一首歌的多个上架版本排序（同一张专辑优先），只排序不丢弃 ——
    单曲版与专辑版常常是同一段录音，硬过滤会白丢歌词。
  - 默认来源优先级改为 `AMLL → 网易云音乐 → LRCLIB`（AMLL 命中时质量最高，未命中只多一次索引查询）；
    已存过优先级的用户在末尾追加新来源，不覆盖用户自己排好的顺序，设置页里仍可上下移动。
  - 播放只取排在最前的一份（搜索 + 一次下载）；歌词版本选择面板最多列 3 份，按贡献者 GitHub 用户名区分。
  - `LyricsDtoTest` / `LyricsMatchTest` / `SettingsConversionsTest` 覆盖新旧响应形态、专辑排序与
    「新增来源追加」；`TTMLParserTest` 补了 AMLL 实际返回的紧凑 TTML（标签间无缩进、英文音节间空格是
    裸文本节点）作为兼容性护栏。
- 🏷️ **多格式标签编辑：不再只支持 MP3**
  - 新增 `:taglib` 模块：把本地 SaltAudioTag 工程的 `core`（LGPL-2.1，`taglib/LICENSE`）整包搬入，
    读写 FLAC（VorbisComment）、OGG-Vorbis、MP4/M4A（ilst），Opus 只读。`:data` 的
    `AudioMetadataHelper` 通过它补齐原先空缺的容器；MP3 仍走 mp3agic（ID3v2 + USLT 歌词 + ReplayGain）。
  - 写标签前先读出现有整份元数据，只替换用户改动的键，其余（ReplayGain、歌词、封面注释、未知标签）
    原样写回，图片单独传递保留；结果先写缓存临时文件再覆盖原文件，避免写一半损坏音频。
  - 顺手修了 `:taglib` 里两处会影响互操作的细节：Vorbis 的 `TRACKTOTAL` / `DISCTOTAL` 不再被折进
    `TRACKNUMBER`（否则 `3/12` 读不回来），MP4 的 `trkn` / `disk` 改成 iTunes 的二进制原子
    （上游写成 UTF-8 文本，只有它自己的 reader 能读）。
  - OGG 的封面在 VorbisComment 里是 `METADATA_BLOCK_PICTURE` 注释，`:taglib` 的读取映射表里补上
    `METADATA_BLOCK_PICTURE` / `COVERART` 透传，否则改一次标签就会把封面抹掉。
  - 编辑页的提示与保存提示改为按容器判断（`AudioMetadataRepository.isTagWriteSupported`）：
    可写格式写文件、失败或不可写格式落 `song_metadata` 覆盖表；`.m4b` 映射成 `m4a` 交给标签库。
  - `kotlinx-io 0.7.0`（`:taglib` 的字节流/临时文件抽象）；`AudioMetadataMappingTest` 钉住键名映射、
    「只改编辑字段」的合并规则与年份/音轨号归一化。
- 🔎 **歌曲详情页：从在线目录补全元数据**
  - 编辑模式新增「获取在线信息」：复用封面的在线搜索（网易云 → QQ → 酷狗 → iTunes，命中即止），
    把命中的 标题 / 艺术家 / 专辑 / 专辑艺术家 / 年份 / 流派 / 音轨号 / 碟号 填进编辑器；
    只填来源确实给出的字段，不覆盖用户已经填好的内容，且仍需点页面「保存」才落库
    （与歌词版本选择、LRC 元数据写回同一条规则）。
  - `CoverCandidate` 扩展为「在线目录命中」：除封面 URL 外增加 `durationMs` / `year` / `genre` /
    `trackNumber` / `discNumber` / `albumArtist`；四个来源按各自返回补齐可用字段 ——
    NetEase 用 `/api/song/detail` 的 `publishTime` / `no` / `disc` / `album.artist`，
    QQ 用 `pubtime`，iTunes 用 `releaseDate` / `primaryGenreName` / `trackNumber` / `discNumber`，
    酷狗搜索接口没有这些字段就留空。
  - 封面面板与元数据面板共用同一批搜索结果与加载状态（`onlineCandidates` / `isLoadingOnlineCandidates`），
    一次搜索两处可用；元数据列表展示来源、年份、音轨、流派，便于判断该不该套用。
- 🏷️ **歌曲详情页：全字段元数据编辑 + 封面管理（阶段一）**
  - 编辑模式新增 专辑艺术家 / 音轨号（`3/12`）/ 碟号（`1/2`）/ 作曲 / 出版商 / 版权 / 备注
    输入框，连同原有的标题、艺术家、专辑、年份、流派，详情页基本覆盖 ID3 的主要标签字段。
  - 编辑结果写两处：先落 `song_metadata` 覆盖表（DB v7，`MIGRATION_6_7`，随 `songs` 级联删除），
    再对 MP3 尽力写回 ID3v2 标签。原因是应用对媒体库只有读授权、写标签可能失败，而且重扫会把
    `songs` 里扫描来的列改回去 —— 只写文件或只写数据库都会让用户的修改在某条路径上丢失。
  - 非 MP3（FLAC/OGG/M4A）只写数据库并在保存后提示「文件标签未写入」，不再像以前那样
    静默假装成功；`AudioMetadata`/`TagUpdate` 扩展到 12 个字段，`AudioMetadataHelper`
    读写 `TPE2`/`TRCK`/`TPOS`/`TCOM`/`TPUB`/`TCOP`/`COMM`，未知流派名跳过 genre 写入
    而不是让整次保存失败。
  - 删除 `:data` 里与 `:domain` 重复的 `TagUpdate`/`AudioMetadataResult`，仓库直接复用领域模型。
  - **封面管理**：编辑模式点「更换封面」打开面板，可 ①从相册选图（系统照片选择器）
    ②在线搜索封面 ③恢复默认封面。在线来源依次尝试 网易云音乐 → QQ 音乐 → 酷狗音乐 → iTunes，
    命中即止；候选列表显示来源、专辑、艺人与「最佳匹配」。
  - 选中的封面被下载到应用私有目录 `files/covers/<songId>.jpg`（解码校验 + 压缩到 640px JPEG），
    `songs.customAlbumArt` 指向它，播放页/通知/列表统一经 `albumArt` 合并值取到，重扫不会丢失；
    「恢复默认封面」删掉私有文件并把列置空，回落到 MediaStore 的封面。
  - 新增 `CoverRepository` / `CoverArtProvider`（domain）与四个 provider 实现，
    纯解析函数有单测（`CoverProvidersTest`、`CoverMatchTest`）。
- 🎛️ **歌曲详情页：获取歌词 / 选择版本 / 歌词信息**
  - 编辑模式的歌词输入框上方新增「获取歌词」：拉取在线来源的版本列表（与播放页版本选择器同源），
    点选一个版本填入编辑器，保存后才落库 —— 编辑页上的东西在点保存之前都不该生效。
  - 同一行新增「歌词信息」：查看来源（手写 / 内嵌标签 / 旁车文件 / 在线下载）、在线提供方、
    时间轴（逐字 / 行级 / 无）、行数、格式与有无译文；查看模式的歌词标题右侧也有同一入口。
  - 信息面板在编辑模式下可修改 LRC 头部元数据（`[ti:]` / `[ar:]` / `[al:]` / `[offset:]` / `[by:]`），
    「写回歌词」把它们写进编辑器里的歌词文本（`[length:]`、`[tool:]` 与其他未知标签原样保留）；
    另有「填入歌曲标签」把 `[ti:]` / `[ar:]` / `[al:]` 一键填进标题 / 歌手 / 专辑表单，空值不覆盖已填内容。
  - `LrcMetadataHelper` 新增 `parse(content)` 与幂等的 `applyAttributes(content, attributes)`；
    `Attributes` 增加 `by`；`Lyrics` 增加 `provider`，仓库在缓存命中与在线下载时填充，
    使「在线下载」能说清是网易云还是 LRCLIB。
  - 在线歌词关闭时「获取歌词」直接提示去设置里开启，而不是弹一个空列表。
- 🎵 **歌曲详情页歌词展示与手写编辑**
  - 详情页在头图之后、文件信息之前新增「歌词」区块：逐字（卡拉OK）与行级歌词都能显示，
    译文作为次级文字排在原词下方；超过 12 行折叠，超出部分用「展开全部 / 收起」按钮控制。
  - 加载中显示加载指示器；没有歌词时给出「暂无歌词」与「添加歌词」入口，空态不再只有一行灰字。
  - 编辑模式在流派之后新增多行歌词输入框：存的是原始文本（含 LRC 时间戳），往返一次不会
    把可跟随的歌词变成不可跟随的纯文本。留空并保存＝清除自定义歌词、恢复自动获取。
  - 歌词保存走数据库而非写文件：应用对媒体库只有读授权，在受分区存储约束的设备上写文件会
    静默失败，所以手写歌词落在自己的表里。
  - 新增 `LyricsSource.USER`（优先级高于一切自动来源：内嵌标签、旁车 `.lrc`、在线下载），
    `LyricsRepository.saveLyrics` / `clearLyrics`，`SaveLyricsUseCase`，`lyrics_override` 表
    （DB v4，`MIGRATION_3_4`，随 `songs` 级联删除，不会残留成另一首歌的歌词）。
  - 播放页歌词：用户手写的歌词不再显示「选择歌词」与「重新获取」按钮——两者都会被手写版覆盖，
    点了没反应比没有按钮更糟；要改就在写它的地方改。
- 🧪 新增 `SaveLyricsUseCaseTest`（存入/清除两条路径）、`LyricsRepositoryImplTest` 四组用例
  （手写歌词优先级、无时间戳也照常返回、按 songId 而非指纹落库、清除交还自动来源）。
- 🔊 **播放增强：把三个已持久化但从未生效的开关真正接上**
  - **音量均衡（ReplayGain）**：`AudioMetadataHelper.extractReplayGainDb` 扫文件头部
    128KB 找 `replaygain_track_gain`（兼容 ID3v2 的 UTF-16 TXXX、Vorbis comment 的单字节明文），
    `PlayerManager` 按 `10^(dB/20)` 换算成 `ExoPlayer.volume`。正增益受播放器 1.0 上限截断，
    安静的歌不处理、响的歌压下来 —— 正是均衡要的效果。读标签走 IO，起播不等它。
  - **淡入淡出**：`PlayerManager` 按 `audioFadeDurationMs` 分 10 步推音量。换曲 / 恢复播放淡入，
    暂停与睡眠定时器到点先淡出再暂停。基础音量（ReplayGain）与渐变系数分开相乘，
    淡出不会把均衡结果一起抹掉。
  - **记住播放位置**：关掉后既不写入进度，恢复时也从 0 开始（此前是无条件保存与恢复）。
  - 设置页「播放」分区新增三个开关 / 选择器；淡入淡出时长 0–2000ms，每 100ms 一档。
- 🎛️ **播放页快捷控制面板**：顶栏新增「播放设置」入口，底部面板里直接调倍速（滑杆 + 5 档快捷
  芯片）与定时关闭（5 档时长 + 剩余倒计时 + 取消）。此前这两项只能退回设置页改。
- ☑️ **音乐库多选批量操作**
  - 歌曲列表：顶栏「多选」进入，全选 / 取消全选，底部操作栏批量「加入歌单 / 收藏 / 取消收藏」。
  - 歌单详情：顶栏「多选」进入，批量「移出歌单 / 收藏 / 取消收藏」。
  - 多选态下单击为勾选、行内更多菜单收起，退出多选会清空已选。
  - 新增 `SongRepository.setFavoriteBatch`（一次 `UPDATE ... WHERE id IN`）、
    `PlaylistRepository.removeSongsFromPlaylist`；提示语带数量，用户能确认勾的几首都进去了。
- 🧪 新增 `AudioMetadataHelperTest` 钉住三种真实标签字节布局（Vorbis / ID3v2 UTF-16 / 无标签）。

### Changed
- ➖ **播放页进度条去掉波浪，改成静态直线**：原来用 `LinearWavyProgressIndicator`，播放中波浪按
  屏幕刷新率无限重绘整页。现在与迷你播放器一致，换回静态 `LinearProgressIndicator`，
  只在 `progress` 变化时重绘；拖拽 / 点按 seek 的手势逻辑不变。规则同步写进 `AGENTS.md` 与
  `docs/design/motion.md`（常驻进度一律静态，波浪只留给扫描这类短生命周期界面）。
- 🔍 **歌词当前行放大更明显**：聚焦 / 非聚焦的缩放从 `1.0 : 0.98` 调到 `1.04 : 0.92`，
  体量差从 2% 拉到 13%，正在唱的那一句一眼就能挑出来；缩放原点仍随对齐方向，居中与靠右不跑位。
- 🌊 **歌词去掉逐字上浮的「波浪」动效**：普通行原本从下方 4px 浮到基线（700ms），逐字行按
  `DipAndRise` 曲线让每个字先下沉再升起，两者叠起来就是一句话里的字形上下起伏。现在字形固定在
  排版位置，只保留卡拉 OK 刷色推进与逐字放大 / 辉光，滚动与高亮对齐不变。
  `NewtonPolynomialInterpolationEasing` 里因此失去使用者的 `DipAndRise` 一并删除。
- 🎨 **应用主题改为跟随系统壁纸，不再按封面换肤**：`SonicTheme` 的 `dynamicColor` 默认打开
  （Android 12+ 走 `dynamicLight/DarkColorScheme`，低版本回落品牌种子色 `SonicSeed`），
  主界面、专辑/歌单详情、音乐库首页都跟着壁纸走。
  - 封面只保留一个职责：给播放页与歌词页的**动态色面**提供颜色。`rememberArtworkTheme`
    相应瘦身成 `rememberArtworkBackdrop`，只产出 swatch、不再生成整套配色方案 ——
    也就省掉了每次切歌一遍上千次的 CAM16 迭代。
  - 移除两处"整页按封面重建主题"的嵌套 `SonicTheme`（`CollectionDetailScreen` / `MyMusicScreen`）：
    详情页换一张封面就换一整套配色，既没意义，也和壁纸主题打架。
- 📝 **播放页标题单行 + 跑马灯，整屏改为不滚动**：标题原来允许 2 行并省略号，长标题会把版式
  撑高、把运输控件顶出屏幕。现在标题固定一行（`maxLines = 1` + `softWrap = false`），
  放不下时用 `Modifier.basicMarquee()` 横向跑马灯；页面去掉 `verticalScroll`，封面改成
  `weight(1f) + aspectRatio(1f)` 吃掉剩余高度 —— 屏幕矮时封面自己缩小，控件永远在屏幕内。
- 🎛 **播放页运输控件去掉浮动胶囊**：原来是官方 `HorizontalFloatingToolbar` 的胶囊容器，
  在封面派生的动态色面上等于又盖一张不透明面板，色面被切成上下两段；现在只留一排图标
  （shuffle → prev → play → next → repeat，`SpaceEvenly` 拉开），色面一路铺到屏幕底部。
  96dp `LargeFloatingActionButton` 保留 —— 按压形变（28dp 圆角 → 圆）是这一屏唯一的实心形状，
  也是它唯一的 expressive moment；真机截图见用户反馈（2026-10-20）。
- `EngineState` 新增 `playWhenReady`。淡出需要区分「缓冲中」与「未开始播放」—— `isPlaying`
  在缓冲时也是 false，用它判断会让缓冲期间按下的暂停键变成重新播放。
- 🧹 **移除自定义组件包装层**，页面直接使用 `androidx.compose.material3` 原生组件
  - 删掉 8 个与 Material API 一比一对应、纯转发参数的文件：`M3Button`、`M3Card`、`M3Chip`、
    `M3Indicator`、`M3Interaction`、`M3ListItem`、`M3Navigation`、`M3TextField`；
    并删除 `SonComponentShapes`（官方形状标尺已覆盖全部组件形状，不需要第二份清单）。
  - `core/ui/components/` 从 8 个文件收敛为 1 个 `MediaCards.kt`，只保留 Material 未提供的
    3 个组合：`M3Artwork`（封面加载）、`M3MediaCard`、`M3ArtistCard`。
  - 21 个页面／业务组件改为直接用 `Button` / `Card` / `ListItem` / `TopAppBar` /
    `LoadingIndicator` / `OutlinedTextField` / `Chip` 等原生组件，尺寸、形状、内容边距与
    排版全部交给官方默认值。
- 🔧 **修正依赖版本不匹配（重要）**：此前 UI 代码按 `material3 1.5.0-alpha29` 编写，但项目实际
  解析的是 BOM 钉定的 **1.4.0**——1.4.0 缺少 `LoadingIndicator`、`Linear/CircularWavyProgressIndicator`、
  `ListItem(onClick)`、`ButtonShapes` 等 9 个 API，其中 3 个被 30 处调用使用，代码无法编译。
  现按决策显式钉 `material3 = 1.5.0-alpha29`（覆盖 BOM 约束），并把 `composeBom` 升到
  `2026.09.00` 以保持 Compose 其余构件同一世代。
- ⬆️ **`compileSdk` 36 → 37（`compileSdkMinor = 1`）**：上述依赖的 AAR 元数据要求
  `minCompileSdk = 37`，四个模块统一上调；`targetSdk` 保持 36（不改运行时行为），
  `gradle.properties` 的 `android.suppressUnsupportedCompileSdk` 同步为 37。

- 🎨 **全量 UI 重构为 Material 3 Expressive**，彻底移除原 Spotify 风格，无旧样式残留
  - **配色**：改为品牌种子色 / 系统动态取色 / 封面种子色三条来源，全部经自研 HCT 色彩空间
    （`Hct.kt`）生成 5 条色调板并按官方 Lightness 映射表装配 `ColorScheme`（`TonalPalette.kt`）。
    Expressive 色料方案（高彩度 + 大色相偏移）为默认；播放时整套配色随当前封面实时切换。
  - **排版**：完整 Expressive 字阶，标准 15 档 + 强调（Emphasized）15 档，含字体族、字号、
    字重与行高的官方 token 值。
  - **形状**：八档圆角标尺（4/8/12/16/20/28/32/48）；按钮按压采用官方
    **形状变形**（胶囊 → 收窄圆角）而非缩放，由 Material 组件内部实现。
  - **动效**：接入 `MotionScheme.expressive()`，并暴露官方弹簧 token、时长与缓动曲线
    （`SonMotion`），页面不再出现裸 `tween`/`spring` 参数。
  - **组件**：重建按钮族（5 种尺寸 × 5 种变体 + 图标按钮 + FAB + 分段）、卡片、列表项、
    应用栏、指示器（形变加载指示器 / 波浪进度）、文本输入、芯片。
  - **导航**：底部导航使用 Material 标准的 `NavigationBar` + `NavigationBarItem`（三个目标等宽、
    图标与文字常显，指示器胶囊与涟漪均为官方默认）；图标体系整体迁移到 Material Symbols，
    删除全部 16 个自绘 vector drawable。
- 📝 同步 `AGENTS.md` / `CLAUDE.md`，新增「设计体系」强制规则，防止旧风格回归。

### Removed
- `BeatReactiveArtwork`（封面背后的两圈同心环）：半径取到封面边长的 1.10–1.24×，而封面铺满可用宽度，
  环的左右被屏幕裁掉、内侧被封面盖住，实际一帧都看不见。播放页封面改回直接使用 `M3Artwork`，
  律动统一由底部 `BeatSpectrum` 表达。
- `SpotifyTheme` / `SpotifyColors` / `DesignTokens.kt` / `SpotifyBottomNavBar` 及其全部引用
- `:presentation` 下 16 个自绘图标 drawable 与 `:app` 下 3 个 `ic_spotify_*` 图标
- 全局 `indication = null`（已恢复 Material 默认状态层与涟漪反馈）
- 播放器/详情页的「三个原始颜色」临时取色方案，由统一色调映射取代

## [1.0.0] - 2025-02-21

### Added
- 🎵 音乐播放器核心功能
  - 支持本地音乐扫描和播放
  - 支持歌词显示（LRC、TTML 格式）
  - 支持播放队列管理
  - 支持后台播放和媒体通知控制
- 📁 音乐库管理
  - 按歌曲、专辑、艺术家分类浏览
  - 播放列表创建和管理
  - 收藏功能
  - 最近播放和最多播放记录
- 🔍 搜索功能
  - 全局搜索歌曲、专辑、艺术家
  - 搜索历史记录
- 🎨 UI/UX
  - iOS 风格界面设计
  - 深色/浅色主题支持
  - 卡拉OK式歌词显示
- 🤖 AI 功能
  - DeepSeek AI 集成
  - 歌曲信息智能展示
- 📊 统计功能
  - 音乐库统计
  - 播放次数统计

### Technical
- Clean Architecture + MVI 模式
- Jetpack Compose UI
- Hilt 依赖注入
- Room 数据库
- Media3 ExoPlayer
