# 歌单广场的数据用文件缓存，不进 Room

广场的推荐列表、榜单列表、榜单曲目、歌单曲目都写成 `filesDir/playlist_square/` 下的 JSON 文件（一个 key 一个文件，写入走 `.tmp` + rename），TTL 30 分钟；进页面先读缓存渲染，再按 TTL 决定是否静默刷新。

这些都是「可丢弃的浏览数据」：它们不参与任何本地查询、不被别的表外键引用、过期了最坏结果只是多一次网络请求。放进 Room 要新加 3~4 张表并写迁移，而 Room 的迁移是用户数据库升级里最不能出错的部分 —— 用迁移风险去换一份缓存，不划算。

## Consequences

- 广场数据不能跨表 join，也不进 `AppDatabase` 的备份/导出范围；这是期望行为。
- 缓存失效靠文件 `lastModified`，没有版本号；模型字段变了要清目录（`CacheJanitor` 的清理范围已经覆盖 `filesDir` 下的子目录）。
- 歌单曲目本身不落缓存表 —— 用户真要留下它，走 `ImportOnlinePlaylistUseCase` 导成本地歌单，那才是持久化。
