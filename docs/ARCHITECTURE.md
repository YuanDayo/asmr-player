# 架构说明

Kiite Player = 本地 ASMR 音频库播放器 + asmr.one / DLsite 在线抓取与下载。
单 module（`:app`），Kotlin + Jetpack Compose，**没有 DI 框架**，所有依赖在 `MainViewModel` 与各 Controller 里手工组装。

## 1. 分层

```
app/src/main/java/com/kiite/player/
├── AsmrApplication.kt      Application：Coil ImageLoader、全局初始化
├── MainActivity.kt         单 Activity + Compose
├── AppInfo.kt             版本号/作者信息的唯一读取口（BuildConfig）
├── core/     48 files     纯逻辑与模型：扫描、台本解析、标签读写、DLsite 页面解析、SemVer、格式化、展示文案、路径重定位、新功能教程数据与触发
├── data/     24 files     持久化与网络：DataStore、JSON 存储、原子写、备份/恢复、asmr.one / DLsite 客户端、更新检查
├── domain/   14 files     Controller：把 data 层能力包成 StateFlow + 挂起函数，供 UI 调用
├── ui/       26 files     Compose 界面 + MainViewModel（唯一 ViewModel），页面层只做组装；显示格式化/文案走 core/TimeFormat、core/ProjectTexts
├── playback/  9 files     Media3 ExoPlayer、MediaSessionService、A-B 循环、音效、睡眠定时
├── download/  1 file      前台下载服务（asmr.one 与 DLsite 共用一条通知）
├── pdf/       1 file      PDFBox 抽取台本文字
└── util/      3 files     SAF 路径还原、权限、相册保存
```

调用方向是单向的：`ui → domain → data / core`。`core` 不依赖 Android 之外的东西（少数地方用 `Context`），
也不引用 `domain`，所以可以直接写 JVM 单测。

## 2. 状态与并发

- 每个 Controller 内部持 `MutableStateFlow`，对外暴露 `StateFlow`；UI 用 `collectAsStateWithLifecycle()`。
- 磁盘与网络操作一律在 `Dispatchers.IO`，UI 只在主线程读状态。
- 长任务（下载）跑在应用级 `CoroutineScope`（`SupervisorJob`），不随界面销毁而中断。
- 结果反馈统一走 `vm.say("...")`（底部提示），失败必须说清原因，不许静默。

## 3. 持久化

| 内容 | 位置 | 实现 |
|---|---|---|
| 设置（曲库路径、下载目录、皮肤、开关） | DataStore Preferences | `data/SettingsStore.kt` |
| 播放进度、历史、评分、书签、台本校准、手动关联 | `filesDir` 下的 JSON | `*Store.kt` |
| 自选头图 | `filesDir/custom-covers/` | `data/CoverOverrideStore.kt` |
| 媒体文件与台本 | 用户选的曲库目录 | 直接读写文件 |

**没有数据库**。JSON 存储都走 `kotlinx.serialization`，写文件用临时文件 + rename，避免写坏。

## 4. 关键链路

### 曲库扫描
`LibraryScanner` 遍历目录 → `ProjectGrouper` 把音频归成作品 → `ScriptMatcher` 配台本（扩展名/序号/模糊匹配）
→ `LibraryRepository` 产出 `Project` 列表 → `LibraryController` 暴露给 UI。
扫描是幂等的：文件没变就复用上次解析结果（缓存见 `LibraryRepository`）。

### 播放
`PlaybackController` 持 `PlayerState`（当前曲目、队列、进度）→ `PlaybackService`（`MediaSessionService`）真正持有
ExoPlayer，通知栏与锁屏由 Media3 负责；`AbLoop` / `AudioFxEngine` / `SleepTimer` 在服务侧生效，与界面解耦。

**远端播放（阶段 1）**：`PlaybackService` 的 ExoPlayer 通过 `ResolvingDataSource` 把占位 URI
`kiite-remote://track/{stableKey}` 交给 `RemoteStreamResolver`，按 key 重新拉 asmr.one 文件树或
DLsite Play 签名后返回真实流地址；`ControlledHttpDataSource` 负责媒体请求（拒绝 Cookie、白名单头、
跨域重定向去凭证）。`RemoteTrackRegistry` 只存元数据，`MediaItem` / 队列快照不保存 JWT、签名或临时 URL。
混合队列（本地 + 远端）写 `cloud-play-queue.json`（`CloudQueueStore`），纯本地队列继续走旧的换行格式。
`MainViewModel.localProjectForCloudWork` 按编号匹配本地项目，`playCloudOrLocal` / `quickPlayCloudWork`
命中本地时直接播放本地曲目；`playCloudTracks` 把当前音质开关写入 `RemotePlaybackRuntime.lowQualityPreferred`
供 `RemoteStreamResolver` 选择 `streamUrl` / 同轨低码率流（目标节点没有低码率流时按 `variantGroup` 查找同轨其他格式节点）；
`CloudTrackSelector` 选轨不受省流开关影响。远端播放页「查看作品详情」通过
`LibraryIntent(cloudSource, cloudId)` 交给曲库打开的云端详情页。
云端探索融合进曲库搜索页：搜索页不再区分「本地/云端」，先显示本地曲目/作品结果，云端结果折叠在
下方可展开卡片里（展开后消费 `vm.cloudExplore`，支持 DLsite/asmr.one 来源切换、排序/分类、空查询浏览、分页）；
独立 `CloudExploreScreen` 已删除，首页云端发现入口改为带 `LibraryIntent.source` 打开曲库搜索页并自动展开云端。
`BookmarksPanel` 的 Dialog 窗口手动配置透明系统栏与 edge-to-edge 布局，避免状态栏黑条；
`HomeCloudDiscover` 来源切换复用 `AsmrFilterChip`；设置页提供 `openGithubBugReport` 预填 GitHub Issue 模板。
播放历史与书签对云端曲目使用 `RemoteTrackDescriptor.toDisplayTrackEntry()` 合成记录，`HistoryController` /
`BookmarkController` 通过远端播放回调按 stableKey 重建描述继续播放；`MediaSourceTag` 区分本地 / asmr.one / DLsite。
`FloatingNavBar` 的选中块按像素位置连续跟手，可跨多格拖动并在松手时吸附到最近格子。
`AsmrOneApi` 管理镜像池与同源 Bearer；`DlsitePlayClient` 管理 Play 会话 CookieJar、v4 已购、签名缓存与
ziptree；`AsmrOneAccountStore` / `DlsiteStore` 的凭据用 Android Keystore AES-GCM 加密。
Debug 构建在设置主页有「云端播放调试」入口（仅 debug）。

**云端详情与收藏（阶段 2）**：`LibraryScreen` 的 asmr.one 搜索结果点击行进入 `CloudWorkDetailScreen`
（`CloudCatalogController` 拉取 `/api/work/{id}` 与文件树，经 `CloudTrackSelector` 选轨并匹配字幕；
`LocalFavoriteStore` 存 `cloud-local-favorites.json` 本机收藏）；DLsite 搜索结果行进入同一详情的
基础信息视图。云端详情版式与本地 `ProjectDetail` 统一：全宽头图 + 标题元信息胶囊、主操作区、
可折叠简介（`CloudWork.synopsis`，DLsite 取自 `DlsiteWork.synopsis`）与 `AsmrCard` 作品信息卡、
统一 `TrackListItem` 曲目行；头图封面可点开 `ImageViewer` 查看大图；DLsite Play 面板也走卡片容器；页面进入时通过 `miniBarOverlay`
让 AppRoot 在底部继续展示迷你播放条（只出迷你条，不出导航胶囊）；本地 `ProjectDetail` 对应
`miniBarOnly`，两种详情页底部统一只保留迷你条。`AppRoot` 的 `FloatingNavBar` 支持在胶囊上
左右拖动切换首页 / 曲库 / 设置，且底部悬浮栏在 `navigationBars` inset 为 0 的机型上也保底
`Spacing.xl + Spacing.sm` 的底部间距。曲库页在本地作品前有「在线收藏」区：
合并 asmr.one 喜欢歌单（`CloudFavoritesUiState.asmrFavoriteWorks`，缓存 `asmrLikedWorks`）、
本机收藏（云端来源）与 `missingPurchases()` 的 DLsite 已购未下载，和本地作品同级显示，已下载/本地已有
同编号作品自动隐藏；卡片直接调用 `downloadAsmrOne` / `downloadDlsiteOwned` 复用既有下载与入库链路
（DLsite zip 完成后自动解压入库一次）。本地作品按编号命中 `LibraryOrigin`（`DLsite 已购` / `asmr.one 收藏`）
显示来源标签，并参与 `LibraryFilterSpec.origin` 筛选（`LibraryFilterItem.origins`）。封面显示统一走 `ui/CoverModels.kt` 的 `coverModel()`，
本地路径走 `File`、远端 URL 直接交给 Coil；`PlayerArtwork` 始终有不透明渐变兜底。`AppLog` 记录业务事件、
未捕获异常堆栈与前台主线程卡顿（2.5s 阈值），并可通过 FileProvider 导出带设备/版本头的日志文件分享给作者。播放页在 `currentRemote != null` 时通过
`RemoteTrackDescriptor.toDisplayTrackEntry()` 复用原始 `PlayerScreen`（封面 / 进度 / 倍速 / 睡眠定时 /
音效 / 在线字幕），本地专属入口按远端状态隐藏：选择台本、写入标签、校准、资源诊断、书签（走带按钮与
逐句书签）、换封面、返回本地作品详情与本地收藏；「作品详细」改为展示远端曲目信息，字幕加载失败可在
台本空态点「重新加载字幕」（`CloudSubtitleController.retry()`）。`RemoteSubtitleLoader` 负责
字幕下载（≤5MB、同源才带 Bearer），`CloudSubtitleController` 异步加载且失败不影响音频播放。

**DLsite Play 在线播放（阶段 3）**：`CloudCatalogController.fetchDlsiteDetail` 在检测到 `__DLsite_SID`
后调用 `DlsitePlayClient.authorize()` → `ownedWorks()`（sales + v4 works，过滤 ignore）判断
已购与 `isNativeAudioPlayable`（仅 SOU / MUS），已购可播才拉签名 ziptree 并选轨；未购 / 非音声
不请求签名地址，详情页只给「[试听] 打开官方页面」/ 官方页兜底。缺少会话或 401 时详情显示登录入口，
CF challenge 显示去验证入口；点击后打开 `DlsiteLoginScreen(startUrl=…)`，返回后刷新登录态并重载详情，
保留的待播放意图会在曲目可用时自动续播。DLsite 字幕通过 `RemoteSubtitleRef.dlsiteCode + optimizedName`
在加载时换取签名地址（零 Cookie）；`PlaybackController` 对 DLSITE_SIGNED_URL 播放中的 401/403
调用 `resolveAfterForbidden` 重签并保留当前位置重试一次。已购未下载列表、DLsite 搜索结果与本地作品
DLsite 菜单的「在线播放」统一路由到云端详情页。

### 在线下载（asmr.one 与 DLsite）
两条链路共用一套体验：`DownloadService` 前台服务 + 通知栏进度 + 取消。
- asmr.one：`AsmrOneClient` 拿直链 → `AsmrOneDownloads` 写 `.kiite-part` → 校验后改名。
- DLsite（已购）：`DlsiteClient.resolveDownload` 请求入口页但**不跟随 302**，把 `Location`（CDN
  直链）与 `Set-Cookie`（临时令牌）一起收下；分卷作品按 `/number/N/` 逐个解析。`DlsiteDownloads`
  按文件顺序下载，每个文件带自己的令牌与 `Referer`。WebView 只用于登录和「手动下载」兜底。
两个下载的状态在 `DownloadService` 里 `combine`，一条通知里给两个取消动作。

### 封面/头图
`DlsiteController` 抓封面时要求页面里出现该作品编号，URL 也必须指向该编号（防止把站内 banner 当封面）；
自选头图记在 `CoverOverrideStore`，优先于抓取结果。

### 应用内更新
`data/UpdateChecker` 按 jsDelivr → raw.githubusercontent → GitHub API → Releases 网页 302 的顺序回退。
版本比较走 `core/SemVer`（`scripts/semver.py` 的 Kotlin 版），并且：
正式版用户不接收 beta/alpha/rc；能拿到 `versionCode` 时以它为准。
信道元数据来自 `version.json`（正式通道）与 GitHub `/releases/latest`（自动排除预发布）。

## 5. UI

`ui/AppRoot.kt` 是导航骨架（Navigation Compose），其余 Screen 都是无状态 Composable + 回调。
`MainViewModel` 是唯一的 ViewModel，聚合各 Controller，暴露 `StateFlow` 与 `fun`；它不写业务逻辑，
只做转发和提示。界面样式集中在 `AppRoot` 的主题与 `asmrShape` 等小工具里，改动前先看现有页面保持一致。

## 6. 测试

- `app/src/test/` 下是纯 JVM 单测（82 个测试类 / 718 个用例），覆盖版本比较、扫描/匹配、标签读写、通用时间与文案格式化、台本解析、备份恢复、下载状态机、睡眠定时、引导与教程触发等。
- 文件/网络边界用 `TemporaryFolder` 与自写的 `ServerSocket` 迷你 HTTP/TCP 服务（`TinyServer`）在 JVM 上跑，不依赖 MockWebServer。
- 静态门禁：`scripts/check_ui_tokens.py`、`scripts/check_a11y.py`、`scripts/check_version.py`、`scripts/sync_changelog.py --check`。
- 跑：`./gradlew :app:testDebugUnitTest`。测试分层、性能基线与设备验收脚本见 `docs/TESTING.md`、`docs/performance-report.md`、`docs/regression-checklist.md`。
- **没有** instrumentation 测试；UI 行为靠 `scripts/ui_verify.sh`（含 `acceptance` 主链路模式）在真机/模拟器验证。
- `MainViewModel`（约 3300 行）仍是唯一 ViewModel；批次 8 评估后只抽出了页面内的纯格式化/展示函数（`core/TimeFormat`、`core/ProjectTexts`），未做风险高的大拆分，后续功能建议继续把纯规则下沉到 `core/` 并用单测钉住。

**云端发现与统一收藏（阶段 4）**：首页新增「云端发现」楼层（`CloudDiscoverSection`，asmr.one 热门 +
DLsite 排行，断网只影响本楼层并保留缓存提示），「更多」进入全屏 `CloudExploreScreen`（双来源、搜索、排序、
分页、hideR18 过滤与补拉）；「收藏」进入 `CloudFavoritesScreen`（全部 / 本机收藏 / asmr.one / DLsite 只读）。
`CloudFavoritesController` 管理 asmr.one 正式账号（`AsmrOneAccountStore` 加密 token；喜欢 / 歌单 / 标记 /
评分单字段 PUT，歌单加入传 RJ 字符串数组、移除传数字数组，乐观更新失败回滚；退出登录清空本账号视图）与
DLsite 收藏夹只读缓存（`DlsiteWishlistClient`，解析失败保留旧缓存；`cloud-favorites-cache.json` 不进备份）。
`DlsiteStoreClient` 负责新作 / 排行 / 折扣页解析与 `product/info/ajax` 每批 ≤50 的元数据补全。
备份白名单仅新增 `cloud-local-favorites.json`；远端字幕缓存写 `cacheDir/remote-subtitles/`，由设置页「清理缓存」随整个 `cacheDir` 统一统计与清空。
