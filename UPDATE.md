# Deckmusic 更新记录 (UPDATE)

本文档记录 Deckmusic 项目的更新历史、架构演进与优化内容。

### 2026-09-11 22:45
- **切歌流程最小化修复：消除 Playing → Resolving 非法状态迁移与物理播放器重复调度**
  - **FSM 状态迁移断言与切歌流转修复 (`PlaybackCoordinatorImpl.kt` / `PlaybackStatus.kt`)**：
    - 在 `PlaybackTransitionValidator.isValid` 状态表中补充 `Buffering -> Switching` 合法边，支持欠载或播放中平滑切歌；
    - `transitionStatus` 重构为具名布尔返回值函数；在 `dispatchPlayPlan` 中对 `Playing` / `Buffering` 引入正规的 `Switching` 中转流转（`Playing/Buffering → Switching → Resolving → Preparing → Playing`）；
    - **FSM 拒绝硬门禁**：若 FSM 状态机转移校验失败（`ILLEGAL_TRANSITION`），立即输出 `[PLAN_REJECT]` 并直接终止当前切歌计划，**严禁继续调用 `engine.executePlan()`**，彻底切断“FSM 报错但底盘继续执行”的乱象。
  - **切歌请求幂等性与重复调度拦截 (`PlaybackCoordinatorImpl.kt` / `PlaybackEngineImpl.kt`)**：
    - **Coordinator 幂等性**：`dispatchPlayPlan` 检测到同一目标曲目正在 `Resolving` 或 `Preparing` 阶段时，立即输出 `[PLAN_DUPLICATE]` 并丢弃重复调度；
    - **Engine 物理层幂等性**：`PlaybackEngineImpl` 增加 `lastExecutedRequestId`，入口检测若同一请求已完成物理装填则输出 `[EXECUTE_PLAN_ABORT]` 并返回；仅在显式源重试恢复（`retryCurrentSource`）时重置标记；
    - **异步时序失效校验**：在异步网络解析直链前后及主线程调用 `setMediaItems` 之前执行三级时序快照校验，对过时请求输出 `[EXECUTE_PLAN_STALE]` 并安全丢弃，确保连续快速切歌时仅最新请求装填播放器。
  - **阻断 MediaItemTransition 反向反馈回路 (`PlaybackCoordinatorImpl.kt`)**：
    - 在 `TrackTransitioned` 事件中增加 `reason == 0 (AUTO)` 强过滤，屏蔽主动装填引起的 `reason == 3 (PLAYLIST_CHANGED)` 回调，彻底消除了 `dispatch → execute → transition → dispatch` 递归反馈回路。
  - **结构化诊断日志链与快照澄清 (`MusicService.kt` / 诊断日志体系)**：
    - 新增规范诊断日志：`[PLAN_ACCEPT]`、`[PLAN_REJECT]`、`[PLAN_STALE]`、`[PLAN_DUPLICATE]`、`[EXECUTE_PLAN_START]`、`[EXECUTE_PLAN_ABORT]`、`[EXECUTE_PLAN_STALE]`、`[MEDIA_TRANSITION]`；
    - 澄清并修正 `MusicService` 快照日志中由于跨进程服务未持有 UI 变量而硬编码的 `uiCurrentSong=N/A` 注释，消除架构误解。
  - **测试验证**：
    - 单元测试全量执行通过（`.\gradlew.bat testDebugUnitTest`，`BUILD SUCCESSFUL`，36 actionable tasks 全绿）。

---

### 2026-09-11 22:00
- **ExoPlayer 网络缓冲卡顿与业务层 Paused 误判彻底解耦修复（消除《渡情》等在线歌曲播放抖动）**
  - **解耦网络 Buffering 与用户 Paused (`PlaybackEngineImpl.kt`)**：
    - 废除在 `onIsPlayingChanged` 中检测 `playbackState == STATE_READY` 便直接发射 `Paused` 的割裂逻辑，消除毫秒级缓冲恢复瞬态被误报为“暂停”的缺陷；
    - 建立中心化统一状态判定函数 `syncPhysicalState`，协同 `onPlaybackStateChanged`、`onIsPlayingChanged` 与新增的 `onPlayWhenReadyChanged` 监听；
    - 严格根据 Media3 核心原则：`isPlaying=true -> Playing`，`STATE_BUFFERING 且 playWhenReady=true -> Buffering`，`STATE_READY 且 playWhenReady=true 但 isPlaying=false` 判定为音频渲染起步前过渡态并阻断 `Paused` 上报；仅在 `playWhenReady=false` 且非系统短暂压制时允许进入 `Paused`；
    - 增加全量物理操作 `[PLAYER_OP]`、调度源 `[DISPATCH_PLAN]`、切歌重入 `[MEDIA_TRANSITION_REENTER]` 以及业务流向 `[BUSINESS_STATUS]` 诊断探针。
  - **Release 标准版打包产物更新**：
    - 全量单元测试 100% 通过（`BUILD SUCCESSFUL`）；
    - 成功执行 R8 深度优化与死代码裁剪打包，更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,732,692 字节，约 3.56 MB）。

---
- **播放核心有限状态机（PlaybackFSM）代际隔离与非法状态转换拦截修复**
  - **根因分析与事件代际隔离 (`PlaybackEngineImpl.kt` / `PlaybackCoordinatorImpl.kt` / `PlaybackEvent.kt`)**：
    - 切歌或点播新歌曲调度（`executePlan`）时，增加对旧音轨的物理暂停（`controller.pause()`），切断旧音频在异步网络解析直链期间继续播到末尾触发幽灵 `STATE_ENDED` 的物理源头；
    - `PlaybackEvent.StatusChanged` 契约扩充 `generation: Long` 标识；
    - `PlaybackEngineImpl` 底层回调中比对 `currentMediaItem?.mediaId` 与 `activeRequest?.targetSongId`，坚决丢弃不属于当前请求的残留事件；
    - `PlaybackCoordinatorImpl` 串行管道建立代际门禁过滤，丢弃过时代际的 `StatusChanged` 事件；
    - 在 FSM 处于 `Resolving` / `Preparing` 阶段时保护 `TogglePlayPause` / `Play` 意图，静待加载完成，禁止提前非法跳转至 `Playing`。
  - **Release 标准版打包产物更新**：
    - 全量自动化单元测试通过；
    - 成功执行 R8 混淆优化与资源压缩构建，更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,716,308 字节，约 3.54 MB）。

---

### 2026-09-10 00:20
- **在线播放失败与音源健康状态深度重构优化（彻底区分播放失败与音源可用性）**
  - **解耦“播放失败”与“音源不可用” (`SourceStatus.kt` / `SourceHealthManager.kt`)**：
    - 扩充状态模型，引入 `TEMPORARY_ERROR` 与 `STALE_URL` 状态，`isPlayable()` 重新设计为仅在确认无源的 `UNAVAILABLE` 处于 30 分钟冷却期内时判定为不可播放；临时网络波动与旧直链过期均允许尝试播放；
    - 降权后台静默探测与预取，探测失败仅标记 `TEMPORARY_ERROR`，严禁标记 `UNAVAILABLE`，彻底避免后台探测“提前拉黑”正常歌曲。
  - **Media3 异常深度分类与 403 签名研判 (`PlaybackFailureClassifier.kt` / `RecoveryAction.kt`)**：
    - 递归解包 ExoPlayer `PlaybackException` 异常树，提取 HTTP 状态码（403, 404, 5xx）、超时及 DNS 异常；
    - 结合 URL 防盗链签名特征、缓存来源与单次会话重试记录智能研判，不将 403 简单等价为直链过期，且同一播放尝试中最多重新解析恢复 1 次，严禁无限循环重试卡死。
  - **强类型 Resolver 结果与并发请求去重 (`ResolveResult.kt` / `PlayableMediaItemResolver.kt`)**：
    - 引入 `ResolveResult`（`Success`, `NoSource`, `TemporaryFailure`, `StaleUrl`, `Failed`），彻底消除用 `null` 承担所有错误；
    - 引入 `ConcurrentHashMap` + `Deferred` 实现 In-flight 请求合并去重，防止并发解析争抢与状态踩踏。
  - **用户主动点播最高优先级突破负缓存 (`PlaybackCoordinatorImpl.kt`)**：
    - 用户主动点击歌曲（`PlaySong` / `PlayQueue` 目标首 / `RetryFromError`）时，强制调用 `forceRefreshSource` 突破负缓存并驱逐旧 Cache，保证随时获得重新解析机会；自动切歌维持智能跳过与熔断保护。
  - **Release 标准版打包产物更新**：
    - 全量 112 项单元测试 100% 通过；
    - 成功执行 R8 混淆瘦身与资源压缩，打包更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,716,308 字节，约 3.54 MB）。

---

### 2026-09-08 13:15
- **最近播放在线歌曲“三个点”更多操作精简与移除逻辑优化**
  - **更多操作菜单差异化适配 (`LibraryScreen.kt`)**：
    - 精确判定在线音源歌曲（包含 JS 音源与 QQ 音乐官方原生音源）：针对在线歌曲，点击行右侧“三个点”图标后，隐藏加入队列、查看专辑、查看艺术家、重命名、分享等本地专属功能，仅保留单一的「删除」功能项；
    - 本地歌曲依然完整保留原有 6 项功能菜单不变。
  - **删除确认弹窗精简与体验优化 (`LibraryScreen.kt`)**：
    - 在线歌曲点击删除后，弹窗提示「从当前列表移除“%1$s”？」，自动屏蔽“同时删除本地源文件”复选框以及下方的说明小字，保留「取消」与「删除」按钮；
    - 本地歌曲的删除确认弹窗维持原样，保留本地源文件删除选项与提示。
  - **底层数据清理联动 (`PlaybackHistoryDao.kt` / `MusicRepositoryImpl.kt` / `LibraryViewModel.kt`)**：
    - `PlaybackHistoryDao` 新增 `deleteBySongId` 操作，在线歌曲被移除时同步清除 Room `playback_history` 记录与 `online_songs` 缓存，自动触发响应式 Flow 刷新；
    - `LibraryViewModel` 同步从内存状态 `recentSongIds` 与 `playedOnlineSongs` 中剔除该歌曲并移出播放队列，防止重启后在最近播放中回溯残留。
  - **全量测试与 Release 标准版安装包更新**：
    - 补充 `LibraryOnlineSyncTest.kt` 对应场景的自动化单元测试，全量单元测试通过；
    - 编译构建并更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,699,868 字节，约 3.53 MB）。

---

### 2026-09-08 12:50
- **全面修复 QQ 音乐与聚合音源搜索（支持歌手名、歌名及古风等流派风格搜索）**
  - **接口现代升级与根因排查 (`QQMusicSource.kt`)**：
    - **淘汰失效 CGI 接口**：排查发现原旧版 `client_search_cp` 接口已遭腾讯官方废弃，网络请求直接抛出 `HTTP 500: Internal Server Error`，导致所有 QQ 音乐搜索请求完全静默失败；
    - **迁移至现代移动端 RPC 体系**：升级为同 FuoEvolve 一致的现代 `music.search.SearchCgiService` RPC 服务（`method: DoSearchForQQMusicMobile`），搭配 `qqSign` 防篡改签名与当前账号 Cookie/UIN 凭据，实现毫秒级高可用检索；
    - **字段解析兼容与 HTML 标签清洗**：适配移动端返回的 `mid`（旧接口为 `songmid`）及 `file` 对象试听规格；全面剔除腾讯搜索高亮注入的 `<em>` 与 `</em>` 标签，保持曲名与艺术家名纯净。
  - **修正过严权限过滤导致热门歌手与风格“搜不到”问题**：
    - 此前搜索链路直接将 VIP/付费歌曲无差别丢弃，而周杰伦、薛之谦等热门歌手的绝大部分代表作在 QQ 音乐均被标记为 VIP，导致搜索其姓名时搜索结果被 100% 过滤为空；
    - 现优化为**全量呈现搜索结果**，对于免费曲目标注 `free=1` 并赋予更高排序权重；对于 VIP 曲目完整展示并在点播时通过原生 VKey/账号凭证/备用容灾多链路自动解析，彻底解决“搜索歌手名、歌名、古风无结果”的严重缺陷；
    - 依然保留对不足 50 秒的无意义铃声与试听片段（`[片段]`, `[试听]`, `铃声`）的严格清洗。
  - **跨平台多源聚合与酷我风格搜索增强 (`OnlineMusicService.kt`)**：
    - 将 `OnlineMusicService` 中的 QQ 音乐搜索直接委托给升级后的 `providerManager.qqMusic.search`，移除内部失效的重复旧版代码；
    - 优化酷我音乐搜索逻辑，针对“古风”、“民谣”、“轻音乐”、“纯音乐”、“流行”等流派风格标签搜索放开文本匹配限制，允许流派检索结果正常进入列表。
  - **Release 标准版打包产物更新**：
    - 全量单元测试（92项）与编译构建全部通过，生成并更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,699,868 字节，约 3.53 MB）。

---

### 2026-09-08 11:45
- **修复播放熔断提示“连续5首曲目无法播放...”无限循环弹出问题**
  - **根因分析与状态同步解耦**：
    - `PlaybackCoordinator` 熔断后 `errorMessage` 与 `skippedSongsHint` 未在消费后及时重置，导致播放器底层每次广播播放状态（如每隔数百毫秒的播放位置更新、状态同步）时，`PlayerViewModel` 都会持续把残留的错误文本重新写入 `playbackErrorMessage`；
    - 顶层 `PlayerScreen` 的 `LaunchedEffect(state.playbackErrorMessage)` 每次监听到错误字符串重新置入，便反复调用 `Toast.makeText`，造成无限连续弹窗；
    - 连续切歌或播放失败后，用户进行后续播放操作（如点击下一曲、重试、播放新列表等）时，未重置 `PlaybackRecoveryPolicy` 的 `consecutiveSkips` 计数，导致后续只要有一次失败就会瞬时再次触发熔断。
  - **闭环修复与一次性事件消费机制**：
    - **新增意图 `PlaybackIntent.DismissError`**：UI 消费错误提示后，立即派发意图清理 `PlaybackCoordinator` 内部的 `errorMessage` 与 `skippedSongsHint`，彻底切断底层状态的残留反弹；
    - **增加 ViewModel 消费去重拦截**：`PlayerViewModel` 记录 `lastConsumedErrorMessage`，确保同一个熔断或跳过错误提示在当前事件周期中仅展示一次；
    - **主动导航与操作时状态清理**：在用户发起 `PlayQueue`、`PlaySong`、`Next`、`Previous`、`TogglePlayPause`、`RetryFromError` 或调度新播放计划时，自动清理旧错误状态并重置熔断计数器；
    - **状态机合法性增强**：更新 `PlaybackTransitionValidator`，允许 `Resolving` 状态在解析直接失败时直接迁移至 `Error`，防止非法状态转移被拦截导致状态不一致。
  - **Release 标准版打包产物更新**：
    - 成功执行全量单元测试与 R8 优化压缩，构建最新 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,699,868 字节，约 3.53 MB）。


---

### 2026-09-08 11:35
- **在线搜索歌曲（官方 QQ 音乐与 JS 等聚合音源）全量纳入“最近播放”与本地持久化**
  - **建立在线歌曲 Room 本地数据库实体与持久化层 (`OnlineSongEntity` / `OnlineSongDao`)**：
    - 新增 `OnlineSongEntity`，在本地数据库持久化保存已播在线歌曲的完整元数据（包括标题、艺术家、专辑、时长、URI、高清封面以及流媒体通道 `sourcePath`）；
    - 升级 Room 数据库版本至 4，在 `DeckmusicDatabase` 与 `AppModule` 中注入 `OnlineSongDao`；
    - 彻底解决由于本地扫描仅查询媒体库，导致冷启动或应用重启后最近播放中在线歌曲元数据丢失、在线歌曲全部消失的问题。
  - **全链路播放自动识别与元数据实时落盘 (`PlayerViewModel` / `MusicRepository`)**：
    - `PlayerViewModel` 在切歌或触发播放时（`musicPlayed`），将完整的 `Song` 实体传入 `MusicRepository.recordPlayback(song)`；
    - 无论是搜索结果直接点击、自动播放下一曲、“下一首播放”、添加到播放队列，还是探索页面推荐播放，只要歌曲处于播放状态，均会自动记录播放时序并将在线歌曲持久化保存。
  - **音乐库实时响应式联动 (`LibraryViewModel` / `PlaybackHistoryDao`)**：
    - `PlaybackHistoryDao` 新增响应式 Flow 观察（`observeRecentSongIds`）；
    - `MusicRepository` 聚合播放历史时序与在线歌曲数据，`LibraryViewModel` 实时监听更新，用户切歌后无需手动刷新，“最近播放”列表顶部即时呈现最新播放的在线歌曲；
    - 冷启动本地音乐扫描（`scanLocalMusic`）时自动从 Room 恢复所有持久化的在线歌曲元数据，无缝保障跨会话播放记录不丢失；
    - 严格保持本地音乐库（`LibrarySection.SONGS`）纯净性，杜绝在线歌曲对本地音乐列表的混淆污染。

---

### 2026-09-07 23:30
- **QQ 音乐歌词乱码修复、发现页 VIP 歌曲屏蔽与纯正 QQ 原生音源物理隔离**
  - **歌词乱码、脏数据与多源时间轴歌词补偿**：
    - 解决西瓜JUN《长生诀》及相关曲目 `%CIPT4` 与 `=` 乱码问题，杜绝 UTF-8 中文明文误走 Base64 解码；
    - 全链路清洗与拦截接口返回的数字 `0` 与 `null` 字符串脏数据，Room 本地缓存支持检测并自动清理脏数据；
    - 当在线歌曲仅有纯文本歌词时，自动触发聚合源匹配同步歌词并缓存回退。
  - **发现页 QQ 音乐屏蔽 VIP 歌曲，只展示可播放的免费完整曲目**：
    - 在 `QQMusicSource.kt` 与 `OnlineMusicService.kt` 建立严格的 `isFreeSong` 判定机制，核验 `payplay`、`paytrackmouth`、`fee`、`isonly` 以及 `trysize` / `trybegin` 试听字段；
    - 彻底过滤需要绿钻/付费以及试听片段的歌曲，加大 API 检索拉取量，保证搜索结果完整呈现纯免费歌曲。
  - **发现页 QQ 音乐音源物理隔离（严禁与 JS 跨平台音源混淆）**：
    - 针对 QQ 音乐音源（`online://qq/` 及平台 `tx`），全面禁用 JS 虚拟机音源脚本（`jsEngineProvider`）解析；
    - 全面关闭 QQ 音乐的跨平台回退（`crossSearchFallback`），不再向酷狗/网易云/酷我交叉混音，确保 100% 走纯正官方/原生 QQ 音频通道。
  - **Release 标准版打包产物更新**：
    - 成功执行编译验证、全量单元测试与 R8 优化，更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（3,699,868 字节）。

---

### 2026-09-07 22:30
- **播放界面扬声器面板简化、睡眠计时抽屉重构与关于页致谢更新**
  - **扬声器控制面板精简与像素级对齐 (`SpeakerSheet.kt`)**：
    - 移除了顶部冗余标题栏、关闭按钮、手机设备卡片及系统均衡器卡片，面板仅保留「媒体音量」与「硬件直通输出」两项核心功能；
    - 隐藏“硬件直通输出”主标题文字，仅保留副标题规格文字（如 `44.1 / 48kHz 原生立体声`），并配以活跃状态小绿点；
    - 媒体音量卡片与硬件规格卡片均采用统一的大圆角（`RoundedCornerShape(22.dp)`）与相同左右边距，卡片外轮廓与文字起始位置完全垂直对齐。
  - **睡眠计时控制抽屉重构与体验优化 (`SleepTimerDialog.kt`)**：
    - **全面看齐高保真底部抽屉设计**：由居中浅白对话框升级为优雅底部抽屉（BottomSheet），带有半透明深色遮罩蒙层与平滑滑入/滑出动画，顶部配以居中极简拖拽把手；
    - **大数字支持点击直接自定义输入**：点击中间大数字即可直接唤起软键盘，支持输入 1~999 任意自定义分钟数，同时支持左右 `-` / `+` 步进调节与常用预设胶囊标签联动；
    - **时间卡片下方对称双操作按钮**：
      - 左侧为【取消/关闭计时】按钮，右侧为【确认】按钮，采用 `Modifier.weight(1f)` 严格左右对称排布，宽度两端与上方时间卡片完全齐平；
      - 移除确认按钮原有的 `accentColor` 填充色，改为与取消按钮完全一致的微透暗色背景与细微边框，彻底杜绝专辑封面动态取色偏浅导致确认按钮突兀呈现刺眼白块的问题。
  - **关于页一级菜单新增致谢卡片 (`AboutPages.kt`)**：
    - 在“关于”一级菜单的“开发”栏目下方新增“致谢”独立区块；
    - 采用 Soft Minimal 风格的圆角双层卡片，去除了繁琐的长段落说教文字，直接通过 `FlowRow` 优雅展示致谢标签组，向优秀开源项目与协同 AI 致敬：
      - `开源项目 · FuoEvolve`
      - `开源项目 · NeriPlayer`
      - `Gemini 3.8 Flash`
      - `ChatGPT 网页版`
  - **Release 标准版打包产物更新**：
    - 成功执行编译验证与 R8 混淆压缩优化，同步更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.53 MB，3,699,868 字节）。

### 2026-09-07 20:15
- **音乐库默认分类优化**: 默认选中项调整为「最近播放」
  - **默认分类切换为最近播放**：
    - 将 `LibraryUiState` 中的 `selectedSection` 默认值由 `LibrarySection.SONGS`（歌曲）调整为 `LibrarySection.RECENT`（最近播放）；
    - 用户首次打开音乐库或冷启动时，直接聚焦并优先展示「最近播放」分类与历史播放时序列表，空状态对应显示“暂无最近播放歌曲”。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度优化与打包，更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.53 MB，3,699,868 字节）。

### 2026-09-07 19:58
- **播放界面操作底栏升级与扬声器控制面板**: 参考图 2 规范重构最后一排辅助按钮
  - **最后一排三联功能按键布局（左：扬声器 / 中：定时关闭 / 右：歌词）**：
    - **位置上移与紧凑归拢**：将主播放控制行（`ControlsRow`）与底栏辅助操作行（`UtilityActionsRow`）统一收纳进紧凑的控制集群中，并增加底部呼吸避让（`padding(bottom = 12.dp)`），彻底消除原先闹钟图标孤悬在屏幕最底部的空旷感。
    - **线性态与填充态双态交互**：采用纯净矢量矢量图标，未激活/默认状态呈现精细线性（Outline），激活/点击开启后呈现高亮填充（Filled）：
      - **扬声器**：默认线性音箱（`ic_speaker_outline`），点击打开设备面板后切换为填充高亮（`ic_speaker_filled`）；
      - **定时关闭**：彻底更换原老式粗框闹钟图标，采用图 2 同款现代秒表/计时器（`ic_timer_outline`），设置计时生效后切换为实心秒表（`ic_timer_filled`）；
      - **歌词按钮**：默认双层卡片线性（`ic_lyrics_outline`），点击立即切换至歌词界面并呈现填充高亮（`ic_lyrics_filled`），再次点击切回封面并恢复线性态，与上半部分封面点击逻辑双向无缝联动。
  - **全新高保真扬声器与音频控制面板 (`SpeakerSheet`)**：
    - **音频输出设备感知**：自动识别当前输出路由（手机内置扬声器、蓝牙无线设备、有线/USB 音频耳机），并提供一键打开系统蓝牙设置的快捷胶囊；
    - **实时媒体音量双向无级调节**：集成平滑 Slider 组件，支持点击静音与拉满快捷操作，注册系统音量广播监听，按下手机物理音量按键时面板百分比实时双向同步；
    - **硬件与音效直通**：提供系统内置均衡器（Equalizer / Dolby Atmos）快捷跳转入口及硬件直通采样状态提示。
  - **Release 标准版打包产物更新**：
    - 成功通过单元测试与 R8 极致瘦身优化，输出最新标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.53 MB，3,699,868 字节）。

### 2026-09-07 19:35
- **修复关于软件界面闪退问题**: 解决嵌套 `verticalScroll` 导致无限高度约束崩溃
  - **崩溃根因定位**：
    - 设置页外层 `Column` 已配置 `Modifier.verticalScroll(rememberScrollState())`，处于无限最大高度约束；
    - 点击“关于”时，进入的 `AboutSettingsPage`（及其子视图 `AboutMainView`、`AboutLicenseView`、`AboutBuildInfoView`、`AboutDebugLogsView`）内部也配置了 `Modifier.verticalScroll`，触发 Jetpack Compose `IllegalStateException: Vertically scrollable component was measured with an infinity maximum height constraints` 导致即时闪退。
  - **架构解耦与视口修复**：
    - 将 `SettingsPage.About` 提升为独立有界视口（`Box(fillMaxSize())`），与其它普通设置页的外层滚动分离；
    - 统一关于页各个子页面的顶部间距（`Spacer(18.dp)`）、返回箭头偏移（`-8.dp`）以及底部避让间距（`Spacer(112.dp)`），彻底消除闪退并保证内容不被底部播放栏遮挡。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度优化与通用签名，更新根目录 Release 标准版安装包：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.51 MB，3,679,604 字节）。

### 2026-09-07 16:30
- **音乐库分类扩展**: 新增「最近播放」分类分段并置于首位
  - **分类选项升级为五项**：
    - 音乐库顶部 M3 Button Group 分段栏在「歌曲」前新增「最近播放」分类，顺序为：最近播放、歌曲、专辑、文件夹、艺术家；
    - 联动 `LibraryUiState` 与 `LibraryViewModel` 历史播放记录队列（`recentSongIds`），按最近播放时序智能展示与排序；
    - 完善空状态提示：未有播放记录时友好展示“暂无最近播放歌曲”。
  - **水平滑动与自适应居中**：
    - 适配五项标签布局，启用水平滑动能力（`scrollable = true, fillMaxWidthEvenly = false`），按钮间距均匀、文字无截断，并在点击时自动平滑居中。
  - **统一视觉规范与动态取色**：
    - 延续统一的 M3 Button Group 视觉设计，选中背景色无缝接入迷你播放栏同款动态封面取色（`rememberMiniPlayerContainerColor`），文字保持纯黑色（`Color.Black`）与常规字重（`FontWeight.Normal`，不加粗加黑）。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度死代码剥离、资源压缩与通用签名，打包生成最新 Release 标准版：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)。

### 2026-09-07 16:00
- **UI 视觉与交互调优**: 发现页（推荐/探索）动态取色保持，底部导航栏恢复默认系统原色
  - **发现页分段选择器升级为 M3 Button Group (`ExploreSegmentedTabs`)**：
    - 将发现页原连体分段条重构为 `AppSingleChoiceTextButtonGroup`，由「推荐」「探索」两个独立圆角按钮组成，等宽平铺（`fillMaxWidthEvenly = true`）；
    - 选中背景色同步使用迷你播放栏同款动态封面取色（`rememberMiniPlayerContainerColor`），文字为纯黑色（`Color.Black`）与常规字重（`FontWeight.Normal`，不加粗加黑），未选中保持默认浅色容器；
    - 发现页顶部的音源平台筛选芯片（`PlatformSelectorRow`）同步接入动态取色背景与黑色文字，整体视觉浑然天成。
  - **底部导航栏恢复系统主题色 (`BottomNavigationBar`)**：
    - 依要求将应用底部的四项导航栏（音乐库、发现、播放中、设置）图标高亮恢复为系统默认主题色（`MaterialTheme.colorScheme.primary`），保持经典统一的导航栏规范。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度死代码剥离、资源压缩与通用签名，打包生成最新 Release 标准版：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.49 MB，3,661,248 字节）。

### 2026-09-07 15:15
- **UI 视觉与色彩严格对齐**: 修复并精确对齐分段控制栏与迷你播放栏底栏色彩算法
  - **色彩算法 100% 统一 (`rememberMiniPlayerContainerColor`)**：
    - 排查发现原分类栏使用的是未经低透明度混合的原始提取色，导致与迷你播放栏底栏柔和复合色产生饱和度偏差；
    - 抽离并复用全局 `rememberMiniPlayerContainerColor` 算法（`coverColor.copy(alpha = 0.26f).compositeOver(colorScheme.surfaceVariant)`）；
    - 音乐库分类分段栏（歌曲、专辑、文件夹、艺术家）与搜索音源过滤栏选中背景色与迷你播放栏底栏完全一致；
    - 选中字体保持纯黑（`Color.Black`）与常规字重（`FontWeight.Normal`，不加粗加黑）。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度死代码剥离、资源压缩与通用签名，打包生成最新 Release 标准版：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.49 MB，3,661,248 字节）。

### 2026-09-07 14:18
- **音乐库搜索逻辑重构与交互升级**: 搜索独立界面分离、音源过滤 button-groups 与本地搜索结果置顶
  - **搜索界面独立与分类行隐藏**：
    - 在音乐库主界面点击搜索框时，平滑进入专属搜索界面；
    - 专属搜索界面彻底隐藏“歌曲、专辑、文件夹、艺术家”分段行以及批量操作栏；
    - 搜索框左侧提供返回按钮，并支持系统物理/手势返回拦截（`BackHandler`），点击可顺畅退出搜索并清空关键词。
  - **音源过滤胶囊 Button-Groups**：
    - 新增 `ScrollableDeckSegmentedController`，延续全胶囊外轨与滑块指示器物理弹簧动画；
    - 在“酷我”音源后新增“本地歌曲”选项（全部、网易云、QQ音乐、哔哩哔哩、YouTube、酷狗、酷我、本地歌曲），各选项均动态显示结果计数。
  - **本地搜索结果置顶**：
    - 在“全部”分类下，若本地音乐库存在匹配歌曲，将本地歌曲优先排在所有在线结果最前面展示，并带“本地”徽章标识；
    - 点击“本地歌曲”分段按钮可单独筛选浏览本地匹配结果。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度死代码剥离、资源压缩与通用签名，打包生成最新 Release 标准版：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.49 MB，3,661,248 字节）。

### 2026-09-07 13:08
- **UI 视觉与交互统一**: 设置音源账号详情页 Header 规范与返回按钮样式统一
  - **消除双重堆叠 Header**：解决在“音源与账号”设置列表中点击各音源右侧“管理账号/登录”按钮时，顶部同时显示父级“音源与账号”与子级音源名称（如“QQ音乐”）两个标题栏的问题，现在仅保留对应的平台名称（如“QQ音乐”）。
  - **统一返回按钮视觉规范**：平台账号详情页移除原自带的粗体 ArrowBack 图标栏，全面统一复用全局 `SettingsBackButton`（采用标准 ChevronLeft、-8dp 边距微调与全局子页规范），QQ音乐、网易云音乐、哔哩哔哩、YouTube Music 四大音源全局一致。
  - **Release 标准版打包产物更新**：
    - 成功执行 R8 深度死代码剥离、资源压缩与通用签名，打包生成 Release 标准版：[`Deckmusic-v0.1.0.apk`](file:///e:/2025/Deskmusic-main/Deckmusic-v0.1.0.apk)（约 3.47 MB，3,644,864 字节）。

### 2026-09-07 12:40
- **UI 视觉精简与统一**: 发现页全链路“播放全部”按钮精简与歌手搜索返回操作优化
  - **精简“播放全部”按钮**：
    - **今日推荐（查看更多）**：移除“发现 -> 今日推荐 -> 查看更多”详情页头部右侧的“播放全部”按钮与调用代码。
    - **歌单与排行榜详情底栏**：移除推荐歌单、歌单广场及官方排行榜点击进入后的歌曲列表详情（`PlaylistDetailContent`）头部右侧“播放全部”按钮。
    - **歌手搜索结果页**：移除歌手广场点击歌手后的搜索结果头部“播放全部”按钮。
  - **优化“返回榜单”视觉呈现**：
    - 歌手搜索结果页顶部的“返回榜单”改为靠右对齐、纯文字展示（无任何背景胶囊与容器底色），带来纯净清爽的视觉交互体验。

### 2026-09-07 12:20
- **UI 与功能**: 全动画分段选择器重构、QQ 音乐音源动态化升级与发现页精简
  - **全动画分段选择器升级 (Fully Animated Segmented Controller)**：
    - 参考 Medium 原文 Pritesh Nikam: *Building Custom Segmented Controllers in Jetpack Compose* 第五种设计方案，彻底重构分段选择交互与视觉规范。
    - 抽离通用组件 `DeckSegmentedController`：
      - **胶囊外轨与滑块形态**：采用 `RoundedCornerShape(50.dp)` 完整胶囊外壳与滑块设计，底轨使用 `surfaceVariant`，滑块使用高对比度 `inversePrimary`，彻底解决“背景与选择融在一起、层级不明显”的问题。
      - **运行时几何坐标测量**：通过 `onGloballyPositioned` 搭配 `boundsInWindow()` 动态精确捕获容器及各个 Tab 项的尺寸与相对坐标，自适应任意文本长度与项数。
      - **物理弹性平移动画**：采用 `Animatable(0f)` 搭配 `spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow)` 物理弹簧曲线驱动滑块 `.offset`，滑动过渡有韧性、无掉帧与闪烁。
    - **全端落地**：
      - **音乐库 (`LibraryScreen`)**：将「歌曲」「专辑」「文件夹」「歌手」4 个分段栏改造为等宽分布的全动画胶囊滑块栏，点击任意分类滑块丝滑飞跃。
      - **发现页 (`ExploreScreen`)**：将「推荐」「探索」分段栏接入新组件，且与下层 `HorizontalPager` 的左右手势滑动手势实现无缝双向联动。
  - **QQ 音乐在线音源全面动态化改造**：
    - 深度排查并对齐 FuoEvolve 原版实现，彻底消除硬编码静态榜单（TopId 26, 27, 4, 60）与伪每日推荐：
      - **今日推荐歌曲动态化**：对接真实 `FeedRecommend` 模块 `get_feed_recommend`（每日 30 首个性化推荐），统一注入 Cookie 与 UIN。
      - **官方排行榜动态化**：对接动态榜单接口与分类体系，实时拉取官方全量榜单。
      - **歌单与歌手广场动态化**：实现支持标签、分类筛选与分页加载的广场接口。
      - **推荐歌单鉴权优化**：统一注入登录态 Cookie/UIN，未登录状态下智能 fallback 官方精选，彻底解决探索页刷新被拦截与长时间数据不更新问题。
  - **发现页“今日推荐”视觉精简**：
    - 移除今日推荐卡片右侧冗余的“播放全部”按钮与相关调用代码，保持卡片头部视觉轻盈平衡。

### 2026-09-06 23:25
- **功能与优化**: 歌词系统升级、发现页重构、设置开关规范与 Release 标准版打包
  - **QQ 音乐音源原生自带歌词与 QRC 毫秒级逐字解析**：
    - 参考 FuoEvolve 实现 `richLyric`（`musicu.fcg` + `GetPlayLyricInfo` RPC + `qqSign` 签名）与 `legacyLyric` 双通道，支持 3DES QRC 密文解密与双语翻译解析。
    - 升级 `LyricsParser` 解析引擎，支持识别 QRC 逐行/逐字时间戳 `[startMs,durationMs]` 并清洗提取纯正歌词文本，毫秒级同步滚动。
    - 在线音源播放时自动在后台拉取音源自带原生歌词并写入 Room 数据库缓存，二次播放秒开；本地歌曲保留原有自定义 API 链路。
  - **发现界面（QQ音乐）重构**：
    - 将原先四个 Tab 改为与歌曲列表一致的胶囊分段选择器（Segmented Capsule Picker），仅保留“推荐”与“探索”，支持左右滑动手势（`HorizontalPager`）。
    - 推荐页采用“今日推荐”与“推荐歌单”竖向卡片流，统一右上角“查看更多”布局；探索页采用“排行榜”、“歌单广场”、“歌手广场”竖向布局。
  - **设置界面滑动开关统一**：
    - 新增规范组件 `DeskSwitch`，无论处于开启还是关闭状态，圆球滑块统一保持为 16.dp 精致小圆，消除开关尺寸跳变。
  - **Release 标准版打包就绪**：
    - 成功执行 R8 深度死代码剥离、资源压缩与通用签名，构建标准版 APK：`Deckmusic-v0.1.0.apk`（约 3.44 MB）。

### 2026-09-06 22:25
- **优化**: 音源显示范围精简与音源列表视觉对齐
  - **移除“我的”显示范围**: 从四个在线音源（网易云音乐、QQ音乐、哔哩哔哩、YouTube）的显示范围配置弹窗（`ProviderScopeConfigDialog`）、数据偏好持久化及状态描述中彻底移除“我的”选项，音源显示范围精炼收敛为“搜索”、“推荐”、“探索”。
  - **移除音源左侧排序图标**: 删除了四个音源左侧多余的 `DragHandle` 拖动手柄图标，减少视觉杂讯。
  - **音源名称与标题对齐**: 规范统一了 `SettingsSection` 标题内边距（`padding(horizontal = 16.dp)`），使“网易云音乐”等四个音源名称与上方的“音源”分组标题在垂直线上完美对齐。

### 2026-09-06 22:15
- **优化**: 发现界面标题精简与本地搜索栏视觉统一
  - **移除发现页冗余标题**: 移除发现页顶部的“QQ音乐”大字标题与常驻文本行，发现界面直接以现代胶囊搜索栏和分类专区 Tab 展开，布局更精简清爽、视野更开阔。
  - **搜索栏组件样式全端统一**: 本地歌曲列表（`LibraryScreen`）的搜索栏彻底重构，弃用原粗糙的 `OutlinedTextField` 边框样式，采用与“设置”、“发现”完全一致的 Serene 现代圆角胶囊搜索条（高度 50.dp、25.dp 完美圆角、半透明浅底色、居中对齐文字、沉浸式图标与一键清空按钮），实现全应用统一的高端设计风格与交互体验。

### 2026-09-06 12:55
- **优化**: 设置一级主页精简与关于页面调试日志直接内嵌
  - **一级主页精简**: 移除设置主页第三组卡片中的“播放同步快照调试日志”入口，保持一级菜单层级清晰统一。
  - **关于页布局优化**: 移除外部分组与开关，将“调试日志”直接内嵌于关于信息卡片中（紧随“编译时间”之后），点击可直接打开调试日志弹窗进行查看、复制与导出。

### 2026-09-06 11:30
- **修复**: 歌曲重命名支持物理注入音频元数据标签（ID3v2/ID3v1）与智能识别歌手/歌名
  - **物理元数据持久化 (`AudioTagWriter`)**: 彻底解决重命名同步修改源文件后，清除应用数据重新扫描又变回“未知艺术家”的问题。在修改源文件时，将歌名（`TIT2`）、歌手（`TPE1`）及专辑（`TALB`）以标准 **ID3v2.3 (UTF-16 Unicode)** 与 **ID3v1** 格式安全物理写入 MP3 音频文件，并刷新系统媒体库 `MediaScanner`，实现永久正确的元数据保留。
  - **扫描层歌手/歌名智能识别 (`SongMetadataParser`)**: 本地扫描及手动导入音频时，若歌手处于未知状态，自动对原始标题与文件名执行多模式智能拆解（支持 `-歌手- 歌名` 包围式、`【歌手】歌名` 括号式、`歌名 - 歌手【演唱会】` 复合标签式、`歌手 - 歌名` 标准式等），杜绝将整段字符串误作歌名的问题。
  - **重命名交互与目标文件名规范化**: 打开重命名弹窗时，对未知歌手歌曲自动执行智能预拆解填充，省去手动剪切；优化源文件名计算，规范输出为标准的 `歌手 - 歌名.扩展名`，避免产生畸形连字符前缀。

### 2026-09-06 11:05
- **修复**: 彻底解决在线歌曲后台自动切歌引发系统状态栏/锁屏媒体卡片/灵动岛信息不同步与死锁问题（在线流预解析 + 滑动窗口机制）
  - **根因阻断与消除 `STATE_IDLE`**: 排查并证实原后台自动切歌时，ExoPlayer 队列中的后续在线歌曲携带未解析虚拟 URI (`online://` / `api.injahow.cn`)，导致跨曲瞬间触发 `ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED` 并跌入 `STATE_IDLE`；即便异步 fallback 救回音频流，Android SystemUI 媒体控件在经历 `STATE_IDLE` 中断后已与该 MediaItem 断连锁死在上一首。
  - **滑动窗口（Window Size = 2）传送带机制**: 改造 `PlayerViewModel` 队列调度，严禁一次性将全量携带未解析 URI 的业务歌曲推入底层 ExoPlayer。播放器内部任何时刻仅维护当前正在播放曲目与已预解析完成的下一曲；跨曲流转实现零错误无缝自然切换，并在切换发生后移出已播项、向后滑动窗口。
  - **高效直链缓存与智能管理 (`PlayableStreamCache`)**: 新增线程安全的内存 LRU 直链缓存及过期 TTL 判定，毫秒级快速命中物理可播地址，并支持按曲目或 `songId` 进行精准失效清理。
  - **异步静默预取调度 (`OnlinePrefetchManager`)**: 新增下一曲后台静默预取管理器并绑定 Generation Guard 轮次防护，在当前歌曲播放时提前就绪下一曲真实直链，保障跨曲零网络阻塞。
  - **播放容灾防线收敛**: 将 `onPlayerError` 从日常切歌通道降级为纯网络波动或直链临时 403 时的容灾重连防线，从根本上确保 ExoPlayer 与 MediaSession 在系统层面的状态始终平滑一致。

### 2026-09-05 23:05
- **优化**: 解决本地歌曲重命名/修改源文件提示“需要系统确认”的问题（支持所有文件访问权限）
  - **引入 Android 11+ 所有文件访问权限 (`MANAGE_EXTERNAL_STORAGE`)**: 彻底免除每次重命名或整理本地歌曲时弹出的系统级敏感操作确认对话框（Scoped Storage / RecoverableSecurityException），支持直接无感重命名与即时刷新系统 MediaStore 索引。
  - **新增引导对话框与平滑降级**: 当用户在未授予该权限的情况下尝试修改源文件名称时，弹出友好的权限引导弹窗，提供“前往开启”一键直达系统设置页授权，并提供“仅修改软件内显示”选项作为无缝降级备选。
  - **设置页增加权限快捷入口**: 在“扫描设置”中新增“存储与文件管理权限”配置项，直观展示“所有文件访问权限”的授权状态，并支持随时一键跳转系统设置进行管理与授权。

### 2026-09-05 21:38
- **修复**: 解决在线音源播放时应用内曲目与外部状态栏/媒体通知栏不同步的问题
  - **解耦曲库与在线已播**: `LibraryViewModel.playOnlineSong` 不再将未下载的在线歌曲插到本地音乐曲库 `state.songs` 前部，避免搜索与列表重排导致点击歌曲索引错位；同时新增 `playedOnlineSongs` 维护已播在线缓存并在“最近播放”中正确呈现。
  - **消除直链解析并发竞态**: 为 `PlayerViewModel.playFromQueue` 引入 `playJob?.cancel()` 与 `ensureActive()`，防止多曲目快速切换时网络异步解析慢任务反向覆盖已点歌曲。
  - **防止 ExoPlayer 队列被销毁**: 修复试听截取版容灾与错误重试中调用 `c.setMediaItem` 导致 ExoPlayer 队列被清空成单首的缺陷，改用 `c.replaceMediaItem` 原位更新流媒体直链，确保切歌时队列结构完整。
  - **完善队列过渡解析**: 在 `transitionTo`、`next()`、`previous()` 与 `onMediaItemTransition` 中增加在线音源直链的动态解析，并在队列大小不一致时自动重同步 MediaItem 队列。

### 2026-09-05 21:15
- **修复**: 歌曲列表中重命名支持同步修改本地源文件名称
  - 重命名对话框针对本地音频增加“同步修改源文件名称”选项（默认开启），并支持根据原文件名风格（如 `歌手 - 歌名` 或 `歌名`）联动预览与自定义源文件名。
  - 数据仓库层实现文件系统 `File.renameTo`、系统媒体索引刷新（`MediaScannerConnection.scanFile`）、`MediaStore` ContentResolver 与 SAF `DocumentsContract.renameDocument` 深度兼容重命名机制。
  - 支持非法文件名字符清洗过滤，并在重命名失败或需要系统授权时自动安全回滚且通过 Snackbar 提示用户。

### 2026-08-31 11:03
- **优化**: 超长歌词水平跑马灯滚动展示
  - 针对过长单行歌词，移除原有省略号截断（`...`），改为基于 Compose `Modifier.basicMarquee` 的平滑水平循环跑马灯滚动。
  - 正常长度歌词保持居中静止，超长歌词自适应跑马灯滚动，确保长歌词完整呈现。

### 2026-08-31 10:48
- **修复**: 解决了播放界面左滑返回会退出应用的问题。
  - 采用 Compose 标准 `BackHandler(enabled = state.isFullPlayerExpanded)` 统一拦截并收起全屏播放器。
  - 全面支持 Android 系统实体返回键、虚拟导航键以及系统全面屏屏幕边缘侧滑返回手势。
  - 保持底层 `LibraryScreen` 与 `MainActivity` 生命周期纯粹稳定，避免多余的 Activity 退出逻辑。
  - 保证全屏播放器收起/展开过程中后台 `MusicService` 音频播放连贯不间断。



## 构建与环境信息

- **开发语言**: Kotlin 2.0+
- **UI 框架**: Jetpack Compose + Material 3
- **音频引擎**: AndroidX Media3 (ExoPlayer)
- **依赖注入**: Hilt
- **本地存储**: Room + DataStore Preferences
- **图像加载**: Coil + AndroidX Palette
- **构建工具**: Gradle 8.11.1 / AGP 8.8.0 / JDK 17+
