# 交接文档（Kiite Player）

> 本文记录**当前进度、环境限制、踩过的坑、下一步计划**。  
> 静态规则拆到了 `docs/` 下，先读 `docs/AI-ONBOARDING.md`。  
> **版本号以仓库实时内容为准**：`app/build.gradle.kts`、`version.json`、CHANGELOG、Tag。

## 2026-12-30 前端整改复核（业务 fbe5b01，首轮设备验收 0afad64）

- D1｜通过｜`domain/DlsiteDownloads.kt:updateState`｜Actions 52761170815 的 `DlsiteDownloadFlowTest.kt:150` 暂停后立即继续断言失败，发布步骤跳过。将任务归属检查和写入放入同一把锁，暂停和取消由命令统一写入，去掉旧协程重复更新；执行 `:app:testReleaseUnitTest --tests '*DlsiteDownloadFlowTest'`｜本地 HTTP 专项通过｜递增预发布版本，重新核验云端打包。

`main` 基线 4f7cbbf；仅临时 API 35 模拟器，1080×2400；界面证据留本机 `.verify/plan-beta2/`。表中「待实测」包含已过的子项，见实际结果和下一步。源码路径从 `app/src/main/java/com/kiite/player/` 起。

编号｜状态｜实际文件:函数｜执行命令或操作｜实际结果｜下一步

- S0｜通过｜`ui/MainViewModel.kt:inspectScript`｜核对 main、构建号、模拟器、旧实现，准备临时曲库｜103 部 112 轨，当前播放按媒体键，详情按所选轨 path 和输入版本｜跨云端样本见 W1。
- S1｜待实测｜`ui/MainViewModel.kt:inspectScript`、`domain/ai/AiSubtitleTaskRunner.kt`｜`AiSubtitleTaskRunnerTest`，冷启加载历史稿并对 B6 手动匹配｜续译、旧语言、手改保护和 TXT 单测通过；B 覆盖从 4/6 到 5/6，已译仍为 1/6｜联机切歌及冲突编辑。
- D1｜待实测｜`ui/MainViewModel.kt:startDownloadScheduler/runResource`、`domain/DownloadTasks.kt`｜扫描传输调用，`DownloadTaskBoardTest`｜asmr.one、DLsite、模型、更新串行；在线字幕、持久封面、换机接收独立登记。已知绕行 0；并发 12 次同模型同 ID、取消迟到回调和截断重启测试通过｜逐源真下载、校验、弱网和恢复。
- D2/D2.1｜待实测｜`ui/SettingsScreen.kt:DownloadsPage`、`ui/AppRoot.kt:AppRoot`｜首页和曲库抽屉、设置首屏点下载管理再返回｜均一次进入同一空态并回原页；见 betaDrawer、betaSettings、betaDownloads 和对应 Return 截图｜限速重下 Silero VAD，从 AI 设置「查看下载」暂停，曲库抽屉和设置均显示 0% 已暂停；设置继续后唯一 ID `model-1798638049220-2` 从 PAUSED 到 COMPLETED、643854 字节。1.3 倍字体、横竖切换、双击后一次返回已测。待补其他来源。
- W1｜待实测｜`ui/LibraryDetail.kt:ProjectDetail`、`ui/WorkScriptActions.kt:workActions`｜播放 A，查看 B 并选轨；冷启看 B4/B5；手动关联 B6｜无稿识别、LRC/TXT 翻译、查看双语稿、续译 1/2 均正确，B6 阅读器显示所选 LRC｜云端有无音频、跨来源同名、真实产出。
- W2｜待实测｜`ui/WorkScriptActions.kt:workActions`、`ui/MainViewModel.kt:processScript`｜逐轨打开依赖弹层、取消、前往配置｜B1 提示 ASR 和 VAD，安装 VAD 后再点只提示 ASR；B2/B3/B5 只提示本地翻译模型；取消和跳转未提交｜单缺 VAD、完整模型、云配置、下载后仅触发一次。
- W2｜待实测｜`app/src/main/res/xml/network_security_config.xml:domain-config`｜仅回环的测试翻译响应，经应用真实 HTTP 请求，不付费；B2 重试、B3 纯文本、B5 续译｜修复前 Android 拦截 `127.0.0.1` 明文，B2 两句均失败；修复后 B2 补 2 句，B2 覆盖合计 2/6→4/6；请求依次为 B2 两句、B3 两句（无时间轴请求）、B5 只含 `␟2␟明日`，手改「你好」保留为 userEdited=true；签名 beta4（code 121）冷启后 B6 手动 LRC 一键翻译成功，汇总 5/6，回环请求两句。`beta3` 的 Actions 52763155699 成功且预发布含 APK 和校验文件；`beta2` Actions 52761170815 失败于旧协程覆盖续传，已由 4e7972c 修复｜公网付费模型/ASR，真实本地模型下载与处理；B1/B6 尚未执行真实识别或本地模型翻译。
- P1｜待实测｜`ui/PlayerScreen.kt:PlayerScreen`、`ui/PlayerV2.kt`｜空卡片→配置→返回，更多→图片，匹配后打开全文｜原轨可返回；旧版网格依据 `8d34332^`，三列及切图到 4/120、返回和现有全文均有截图｜重建时导航及其他布局。
- Q1｜待实测｜`domain/PlaybackController.kt:queueMoveTo/queueReset`｜`QueueEntriesTest`、六轨列表点 B6｜混合、占位、备用、重复项移动和仅撤销新增项单测通过，点播到 B6｜纯云端实播、重置定位和跨队列撤销。
- Q2｜待实测｜`domain/PlaybackController.kt:maybeSaveProgress`｜顺序播放末轨 B6，0:11 起等待 28 秒后重播，暂停续播｜0:16 结束，再次播放 0:02，0:04 暂停后恢复 0:06｜联机恢复中切换音轨。
- R1｜待实测｜`domain/LibraryController.kt:deleteProject/deleteProjects`｜`LibraryDeleteTest`｜删除专项通过；详情确认删除临时 ZZsample1 后，作品 103→102，音频 112→111；多选 ZZsample10 和 ZZsample100，筛到有台本后显示「已选 2 · 隐藏 2」，确认框两项正确，删除后剩 100 部 109 轨，目录核实相邻 ZZsample11 保留｜恢复与部分失败回归。
- R2｜待实测｜`domain/PlaybackController.kt:imagesFor`、`domain/LibraryController.kt:publishScan`｜`dumpsys gfxinfo com.kiite.player framestats`｜详见下方帧记录，图片采集已在 IO 上执行｜补多轮主线程跟踪，优先排查展开长帧。
- U1｜待实测｜`ui/HomeScreen.kt:HomeScreen`、`ui/LibraryScreen.kt:LibraryScreen`｜首页、曲库、设置、`check_ui_tokens.py`、`check_a11y.py`｜继续收听、台本筛选与报告可见，门禁通过｜完整主题、窄屏、读屏与跨来源搜索。
- V1｜待实测｜`app/build.gradle.kts:appVersionName`｜`testDebugUnitTest assembleDebug testReleaseUnitTest assembleRelease -PrequireReleaseSigning=true`、`apk_cert.py`、版本和日志门禁｜两变体各 1007 通过，零失败/错误/跳过，证书匹配；临时副本先用 Debug，再安装 9139a04 的签名 Release（code 120），`apksigner`、`aapt2` 复核通过。Release 冷启三个入口均能看到 VAD 100% 并返回，重新选轨 5/6、1/6 及六项操作正确（releasePicker.png），B2 本地只提示翻译模型，选择缺 Key 的云配置只提示前往配置；最后安装签名 beta4（code 121）冷启，B6 经临时回环测试响应翻译成 2 句，汇总 5/6。网络配置最初缺 lint 属性导致 Release 首建失败，已补齐 `includeSubdomains="false"`，Release 构建、lint 与签名复验通过。`beta3` 的 Actions 52763155699 成功，预发布 APK 与校验文件可见（本机 `.verify/plan-beta2/`）｜真实大模型、付费服务及安装更新需先取得许可。

同模拟器 103 部、112 轨、120 图；前测已有分组索引，后测多两份历史文档。每项一次，格式为帧数／从 IntendedVsync 至 SyncQueued 最大毫秒／至 FrameCompleted 最大毫秒：筛选 20/192.6/240.6 → 17/184.6/252.1；报告 25/115.1/167.2 → 18/81.8/136.9；展开 13/99.1/178.3 → 6/262.8/674.6；连切 28/133.2/203.4 → 21/54.6/164.7。单帧峰值不能换算为操作耗时，展开样本有明显长帧。

## 0. 一句话现状

本地曲库播放器 + asmr.one / DLsite 在线抓取与下载，Kotlin + Compose 单 module。  
发版已自动化：推 `v*` Tag → CI 校验 → 单测 → 固定密钥签 release 包 → 校验指纹 → 自动建 Release。  
签名事故（每个 CI 包一个新证书）已修复，见 `docs/SECURITY.md` 第 5 节。

## 1. 项目位置与分支

- 仓库：`YuanDayo/asmr-player`（public），默认分支 `main`。
- 本地一般开在 `asmr-player/` 子目录；`main` 与历史分支 `asmr` 并存。
- 工作区里仓库外还有 `testdata/`（测试曲库）、`promo/`（宣传图）、`tools/`（图标/海报/发版脚本），都不进仓库。

## 2. 构建 / 测试 / 模拟器

```bash
export JAVA_HOME=<jdk17>
export ANDROID_HOME=<sdk>
export GRADLE_USER_HOME=<gradle 缓存>

./gradlew :app:testDebugUnitTest :app:assembleDebug --offline --console=plain   # 本地自测
./gradlew :app:assembleRelease -PrequireReleaseSigning=true --console=plain     # 出发布包
```

- 发布包产物在 `app/build/outputs/apk/release/com.kiite.player-<版本>.apk`。
- `assembleRelease` 会跑 `lintVitalRelease`；离线且本地没缓存 lint 依赖时会失败，联网跑一次即可。
- 模拟器：`emulator.exe -avd asmr ...`（启动不要接管道），adb 命令注意路径转换。  
  **模拟器连不上 `api.asmr.one` / DLsite**（IPv6 路由问题），在线链路只能真机验。
- 本机模拟器是 **纯软件渲染**：启动命令行带 `-gpu swiftshader_indirect`，AVD
  `config.ini` 里 `hw.gpu.enabled = no`（`dumpsys SurfaceFlinger` 能看到 SwiftShader）。
  这就是「模拟器频繁无响应」的根因——SystemUI 自己也会 ANR，不只是 App。  
  之前 WorkBuddy 顺滑，大概率是 GPU 加速启动；本机要根治得用 host/auto GPU 重启模拟器。
- App 侧已做减负：`MainActivity.isEmulator()`（ranchu/goldfish 指纹）下强制关实时毛玻璃
  （`liveBlur = settings.liveBlur && !isEmulator()`），真机不受影响。修后 App 启动完 CPU
  从 ~98% 回落到 0%，不再自己拖垮整机。SystemUI 残留的 ANR 弹窗用
  `adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS` 关掉。
  这类 ANR 先看 `top`：App 长期 0% CPU = 系统卡不是死锁；整机 SystemUI 一起 ANR 就重启模拟器。

## 3. 发版流程

**先定通道：默认预发布。** 用户没明确说「正式版」，就走 `x.y.z-betaN` + Pre-release + 不动  
`version.json`；「改完就推送」「发一版」都算默认通道，不算正式版授权（详见 `docs/RELEASE-SPEC.md` 2.4）。

版本号**只有一处**要改：`app/build.gradle.kts` 的 `appVersionName` / `appVersionCode`。  
其他位置一律读 `AppInfo.VERSION_NAME` / `AppInfo.VERSION_CODE`，硬编码会被 `check_version.py` 拦下。

然后按顺序：

1. 改 `app/build.gradle.kts` 的版本号；
2. 写 `CHANGELOG.md` 段落（预发布首行带 `**[测试版]**：`，正式版不带）；
3. **正式版**：把 `version.json` 的 `version` / `versionCode` 改成新版本（预发布**不许**动它）；
4. 同步 `app/src/main/assets/CHANGELOG.md`（应用内「更新日志」页读的是 assets 里那份）；
5. 本地校验：

```bash
python scripts/check_version.py v<tag> --release
python scripts/extract_changelog.py v<tag> --check
```

1. 提交、打 Tag（`v` + versionName，去掉 v 后必须完全相等）、推送；
2. CI 自动建 Release（预发布自动不带 Latest；已存在同名 Release 会跳过，不覆盖）。

> 版本号、CHANGELOG、README、CI 变更**分开提交**，别塞进一个巨大 commit。

### ⚠️ 正式版发布后必须 purge jsDelivr

应用内更新的第一数据源是 jsDelivr，它会缓存 `@main`。不刷新会返回旧 `version.json`，  
导致更新检查误判「已是最新」：

```bash
curl 'https://purge.jsdelivr.net/gh/YuanDayo/asmr-player@main/version.json'
curl 'https://cdn.jsdelivr.net/gh/YuanDayo/asmr-player@main/version.json'   # 应看到新版本号
```

## 4. 代码结构

见 `docs/ARCHITECTURE.md`。要点：`core`（纯逻辑）→ `data`（存储/网络）→ `domain`（Controller + StateFlow）  
→ `ui`（Compose + 唯一 ViewModel）；`playback` 与 `download` 是两个前台服务；没有 DI 框架，手工组装。

**首页是入口页，不是展示页**（2026-11-22 起）：首页每一个可点元素都必须落到真实页面或一次真实播放，
不允许出现「按下去什么都不发生」的卡片。现状映射：

| 首页入口 | 落点 |
| --- | --- |
| 最近播放 / 「最近在听」的「全部」 | 首页内二级页 `HomeSubPage.HISTORY`（复用 `BookmarksPanel` 的 `HistoryList`） |
| 最近在听（整块） | `continueFromHistory`，文件失效时置灰并标「文件已失效」 |
| 累计收听 / 收听时长 / 今日目标「统计」 | 二级页 `HomeSubPage.STATS`（今日 / 7 天 / 30 天 / 近 14 天柱状图 / 连续天数 / 最常听） |
| 最近添加 / 最常播放 | 曲库 + `LibraryIntent(sortMode = recent/plays, asc = false)` |
| 随机播放 / 随机混播 | 真播（`playRandom`），只出迷你条，不弹半屏 |
| 建议封面 | 曲库作品详情（`LibraryIntent(projectPath = …)`） |
| 社团 / 声优 chip | 曲库 + `LibraryIntent(circle / voiceActor)`，落地后筛选行出现「社团 · X」可撤标签 |
| 昵称 / 头像 | 设置 · 个人资料（`SettingsScreen(requestProfile = true)` 深链） |
| 已购作品 | 二级页 `HomeSubPage.PURCHASES` |

跨页条件走一条通道：`MainViewModel.requestLibrary(LibraryIntent)` → 曲库消费一次即清空。
`LibraryContent` 只负责「打开某部作品」（并调 `clearLibraryProjectIntent()` 摘掉该项），
排序与筛选由 `ProjectList` 消费 —— 不这么拆，从详情返回列表会被残留的 `projectPath` 再弹回详情。


## 5. 设计规范（用户明确要求）

| 维度        | 值                                      |
| --------- | -------------------------------------- |
| 风格        | **iOS 风格**：白底**无描边**卡片，靠「白底 / 浅灰底」对比分层 |
| 圆角        | 12dp（大卡片 20dp，控件 10dp）                 |
| 浅色底 / 卡片  | `#F2F2F6` / 白                          |
| 深色底 / 卡片  | `#000000` / `#1C1C1E`                  |
| 主字色 / 次字色 | `#1C1C1E`（深色 `#FFFFFF`）/ `#8E8E93`     |
| 强调色       | `#5FC2CE`（深色 `#6FC8D4`）                |
| 阴影        | **全部禁用**（用户多次强调「不要叠底感」）                |

界面文案与注释一律中文；标题用无衬线重字重，编号/标签用等宽。

## 6. 已知问题与待办

> 下一批开发计划见 [docs/PLAN-next.md](docs/PLAN-next.md)：§1 顶栏浮层化（含大标题进滚动容器）、
> §2 播放页放大、§3 播放页毛玻璃已完成，接着做 §4 R 角规范、§5 搜索历史、§6 WebView 手势 / 403。

### 明确的待办

- **批量校准跨集应用**：偏移可复用，单句微调不能直接套。
- **更新体验**：`UpdateInfo` 已带 APK 直链与 SHA-256 字段，后续可在设置页做「下载并校验」。

### 第二批修复（2.6.1-beta1，2026-11-23）

计划书 `docs/FIX-PLAN-BATCH2-2026-11-23.md` 里的六件事已落地，实现要点：

- **查看图片漏子目录**：`imagesOfCurrent()` 原来 `listFiles()` 单层枚举。现在走
  `core/collectProjectImages()` 手写递归（同层先文件后子目录、两层都按文件名排序），
  深度 ≤ 4、总数 ≤ 200、跳过 `.` 开头的隐藏目录。顺序稳定所以观感不变。
- **首启引导直接跳条款**：`seen=true && version=0`（旧版本装过、没读过条款）以前判成
  「只补条款」。判断收到 `core/onboardingTrigger()`，这一档改走完整流程；
  只有 `0 < version < 当前版本` 才 `LEGAL_ONLY`。抽成纯函数是为了能单测（6 条）。
- **同意状态看不到**：条款页顶部加「同意状态 · 已同意 / 未同意」，判据全项目只有一个
  `onboardingVersion >= ONBOARDING_GUIDE_VERSION`；`markOnboardingDone()` 改成先改内存态
  再落盘，消掉「刚同意完进设置还是未同意」的那一帧。
- **DLsite 每次要重新验证**：登录态原来只活在 WebView 的 CookieManager 里（session cookie
  会被系统清掉），启动时也没人验证。现在验证通过时把 Cookie 快照存 `filesDir/dlsite-cookies.json`，
  启动 `restoreSession()` 先补回再联网验证；`logout()` 连快照一起删，否则「退出登录」会被
  下次启动写回来。**真机才能验**（模拟器连不上 DLsite）。
- **收听统计**：
  - `history.json` 新增 `hourlyListenedMs`（key = `0`..`23`，只在小时上聚合，不记日期）——
    这张图看的是「习惯几点听」，按日期×小时分会变成几千个键，而 history.json 是高频重写文件。
  - 统计页改成 日 / 周 / 月 / 总 四档（**没有「年」**：按天数据只留 90 天，一年的柱子大半是 0，
    看着像「没听过」而不是「没数据」），柱状图颗粒度跟着档位变（14 天 / 8 周 / 3 月 / 12 周）。
  - 数据卡补齐收听天数、日均、连续、听过作品、听完章节、累计与今日目标。

自测：`testDebugUnitTest` 新增 13 条（图片收集 7 + 引导判断 6，另有 PlayHistory 5 条时段/区间），
模拟器跑了 `onboarding`（清数据后确认先出功能页）、`legal`（条款页显示已同意）、`home`（统计页渲染正常）。
截图在 `.verify/b2-onboarding`、`.verify/b2-legal`、`.verify/b2-stats`（不进仓库）。

### 桌面歌词浮窗（2.6.1-beta2，2026-11-23）

计划书 `docs/FIX-PLAN-LYRIC-OVERLAY-2026-11-23.md`。P0/P1/P2 三档都做了，实现要点：

- **位置持久化**：`AppSettings` 加 `lyricPosX/lyricPosY`（dp，`-1` = 没存过）。拖动**松手**才写盘
  （拖动过程中每帧写 DataStore 会把它写成瓶颈）；启动时 `setPosition()` 在 `show()` **之前**灌进去，
  避免先闪一下默认位置。窗口在 `show()` 里设了 `title=KiiteLyricOverlay` 并打 `KiiteLyric` 日志——
  浮窗的位置没有任何界面能查到，出问题只能靠这两样。
- **坐标系坑（重要）**：`LayoutParams.y` 不是屏幕坐标。`TYPE_APPLICATION_OVERLAY` 默认按 systemBars
  内缩，实测窗口 frame 比 `y` 多出一个状态栏高度（+128px）。所以可用区域要从
  `currentWindowMetrics.bounds - systemBars insets` 算（`refreshArea()`，缓存起来，拖动时每帧都要用），
  不能用 `displayMetrics` 的整屏高度——否则拖到底会把窗口压到导航栏外面。
- **贴合逻辑**：`core/OverlayGeometry`（clamp / snapToEdge / lineProgress / remainingSec）是纯函数，
  单测 10 条。拖动中每帧 clamp，松手先 snapToEdge 再 clamp（顺序不能反）。横竖屏切换用 400ms 的
  `update()` tick 顺带发现（`checkScreenChanged()`），不额外注册回调。
- **外观**：深色仍是原来的深灰底白字（`0xD91C1C1E` 原样保留），浅色改浅底深字。
  视图是复用的，所以 `applyAppearance()` 靠几个 tint 列表反刷颜色，不重建视图。
- **内容**：顶部小标用曲名（`ParsedScript` 没有章节结构，这是最接近「上下文」的东西），
  右侧「还剩 N 秒」（向上取整，没有终点就不显示），底部 2dp 进度条（<1% 变化不重排）。
  空台本不再是空白：曲名 + 「本曲暂无时间轴台本」。
- **交互**：单击/双击都交给 `GestureDetector`（自己按时间差判会和拖动打架），代价是单击展开控制条
  延后到双击窗口过去（约 300ms）。控制条加「回 App」，与双击共用 `onRequestOpenApp`（宿主用
  `singleTop + REORDER_TO_FRONT` 拉起 MainActivity，不新开页、不丢播放状态）。

自测：`testDebugUnitTest` 新增 10 条（`OverlayGeometryTest`）；`scripts/ui_verify.sh lyric` 在模拟器上
验了位置落盘/恢复（settle `px=0,1842 dp=0,702` → 重启后 `show px=0,1842`，frame 完全一致）、
贴左吸附、浅/深色两套配色、控制条、以及「App 退到桌面浮窗仍在」。**没验到的**：双击回 App ——
这套镜像会把后台应用浮窗窗口的触摸丢掉（前景正常），注入不进双击；真机需要点一次确认。
排查过程留下的 `scripts/ui_verify.sh ldiag` 模式可以直接打窗口 frame、触摸日志与 prefs 键。

### 横屏播放页（2.6.1-beta3，2026-12-04）

计划书 `docs/FIX-PLAN-LANDSCAPE-PLAYER-2026-11-29.md`。P0 六条 + P1 三条都在 wide 分支里，
竖屏分支只做了一处「把 chrome 收口提到公共位置」，行为不变。

- **不是错位，是没底**：播放页在 `AppRoot` 是 `if (playerOpen)` 的叠层，下层曲库仍在组合、仍在绘制。
  竖屏靠整页封面 + 纸面卡片盖住，横屏分支此前一件都没有 → 左栏中间那条空带里透出来的作品卡、
  「已匹配台本」胶囊全是下层曲库。wide 最外层补 `Box(fillMaxSize)`：
  `graphicsLayer(淡入)` **→** `background(colorScheme.background)` → `windowInsetsPadding(displayCutout.horizontal)`。
  `graphicsLayer` 必须写在 `background` 之前：反过来底色不在图层里，会先「啪」地出现再淡内容。
- **空白区不吃触摸**：`Box(fillMaxSize).pointerInput { detectTapGestures { } }`，**先组合**（在内容之下）。
  Compose 命中测试不看 alpha，这一层是唯一能挡住下层曲库的东西；它只要在命中路径上，
  下层 LazyColumn 就收不到事件。实测点空白前后帧差 **0.000%**（`png_diff.py`）。
- **顶栏收口**：`LaunchedEffect(open, reading, wide)` 提到 `if (wide)` 之前，wide 恒
  `setChromeHidden(true)`；离开页面 `DisposableEffect` 复位。顶栏收起后 `topBarReserve` 仍取
  `LocalTopBarMetrics.total`——它等于左上那颗 ⌄ 的下沿（safeTop 24 + 8 + 40），不是白留的空白。
- **底部让位**：`WindowInsets.navigationBars.getBottom + Spacing.md`。不能再读 `LocalBottomBarInset`，
  播放页打开时 `showFloatingBar=false`，那个值恒为 0（它算的是曲库悬浮栏）。
- **四格入口挪到右栏底部**（本次最不像「照着计划抄」的一处）：横屏手机可用高度只有 ~300dp，
  曲目卡（紧凑档 + 台本校准条）~152dp + 四格 ~54dp + 走带 ~122dp = 328dp，放不下。
  挤在同一列的后果就是改之前那样「走带被切」或「四格被挤到滚动区外」。摆右栏还更贴语义：
  播放列表 / 查看台本切换的正是右边那张卡的内容。左栏上块仍留 `verticalScroll` 兜极矮屏（走带不滚）。
- **UI 验证**：`scripts/ui_verify.sh wide`（曲库 → 作品 → 起播 → 返回 → 迷你条 → 播放页 → 转横屏）
  与 `pad`（`wm size 800x1280` + `wm density 160` 把手机装成平板竖屏）。截图在 `.verify/widefix/`。

踩坑两条：

1. **这台 AVD 有挖孔**：`mDisplayCutout=insets=Rect(128,0-0,0)`（portrait 是顶部中置的圆孔，
   横屏落到左侧）。所以横屏截图里左外边距比右边宽 ~49dp 是**正确行为**，别当成「又贴边了」
   去调 padding。要看实际值：`dumpsys window displays | grep mDisplayCutout`。
2. **装包会被完整性校验拖挂**：`INSTALL_FAILED_VERIFICATION_FAILURE: Integrity verification timed out`
   （38MB APK + 软件渲染镜像）。`ui_verify.sh` 启动后先关
   `verifier_verify_adb_installs` / `package_verifier_enable` 再装。

### 跨页 UI 一致性收口 + 定时自由调时（2.6.1-beta4，2026-12-05）

计划书 `docs/FIX-PLAN-UI-CONSISTENCY-2026-12-05.md`。两件事分开提交。

**一、控件尺寸按角色收敛（`ControlSize`）**

- 岗位表：`action 48`（页面级操作 / 列表尾部 / 详情按钮）、`transport 44`（走带两侧）、
  `bar 40`（紧凑顶栏 / 迷你条）、`inline 34`（卡片角标 / 走带内嵌小钮）。
- 删掉的重复定义：`RootDim.height40`、`RootDim.iconBtn40`、`PlayerDim.box34`、
  `PlayerDim.iconBtn34/40/44`、`PlayerDim.height32`（睡眠 / 书签文字钮 32 → 34）。
- **没有**把 34/40/44 一律抬到 48：它们各有让位理由（顶栏行高 40、卡片头部同一行还有标题）。
  统一的是「同一个角色只有一个数」，观感不变；这条结论写进了 UI-SPEC §1.3。

**二、操作按钮三件套（`components/ActionButton.kt`）**

- `PrimaryAction` / `SecondaryAction` / `TextAction`，高度统一 `ControlSize.action`（48）。
- 替换：`PlayerScreen` 空态 2 处 `Button`、`AppRoot` 权限页 2 处、`LibraryScreen` 空态 3 处、
  `OnboardingScreen` 2 处全宽钮（保留 `heightIn(min = TouchTarget.row)`，只是换成同一套胶囊）、
  对话框的 `TextButton`、`LibraryScreen` 私有 `DetailAction`（7 处调用删掉，直接用公共组件）。
- 对话框 20 / 弹层 24 **不是漏网**：悬浮整面 vs 贴边长出来，写进 UI-SPEC §1.2，不统一。

**三、定时停止可自由调时**

- `SleepMath.formatRemaining` 满 1 小时改 `h:mm:ss`（原来 90 分钟显示 `90:00`，24 小时会是 `720:00`）；
  `SleepMath.customMinutes(h, m)` 是纯函数，越界 / 空返回 null，UI 只据此禁用确认键、不弹错误。
- 菜单：`MINUTE_OPTIONS` 保留成 `FlowRow` + `FilterChip`（选中态按 `totalMs` 反查），
  末位加「自定义…」chip（当前正好是自定义档时把剩余时长直接写在 chip 上），
  点开是 `AppDialog` + 两个数字框；「10 秒后停止（测试用）」已删。
- 底层没动：`SleepState` / `SleepMath.step` / `PlaybackService.armDuration` 原样，UI 只把分钟换成秒。

踩坑两条：

1. **批量按前缀替换会误伤**：`PlayerDim.box34` 的 replace 把 `PlayerDim.box340` 改成
   `ControlSize.inline0`。这类替换要么带 `\b`，要么先列出现次数再换。
2. **chip 放进 `DropdownMenu` 会让菜单宽度失控**：M3 的菜单内容是 `width(IntrinsicSize.Max)`，
   FlowRow 的固有宽度是「所有 chip 排一行」，宽屏上会变成横贯屏幕的条。
   现在菜单显式给 `Containers.menuMinWidth/menuMaxWidth`（300 / 340）。

### 2.6.1 正式版（2026-12-05）

2.6.1 线在 beta2 / beta3 / beta4 上累计了四批改动（桌面歌词、收听统计、横屏补齐、
UI 收口与定时自由调时），用户明确要求发正式版，于是 `2.6.1` 收口：

- `appVersionName = 2.6.1` / `appVersionCode = 94`（beta4 是 93，正式版按惯例 +1）；
- CHANGELOG 只写这一版能感知的最终变化（10 条 + 「注意」1 条），不转载 beta 段落；
- `version.json` 分两次提交：先 `version/versionCode/notes/url`，Release 资产出来后再补
  `apkUrl` + `sha256`（取 GitHub 资产的 digest `35e4b409…04bc`）；
- 本地 `testReleaseUnitTest` 423 条全过，release 包证书仍是 `0261c2ee…5500`；
- 推 main 等 Validate 绿了再打 `v2.6.1`，Release 自动建为 Latest，已 purge jsDelivr。

### 液态玻璃（2.6.2-beta3，2026-12-13）

计划书 `docs/PLAN-liquid-glass-2026-12-13.md`。0–5 全部阶段落地，视觉目标对齐仓库根的
`liquid-glass-player/index.html` 原型。

- **材质原语**：`ui/theme/GlassSpec.kt` 定义 `Specular / Refraction / EdgeLight / Tint / Grain / Bezel`
  六层与三个档位；`ui/AsmrCard.kt` 出 `LiquidGlassPanel`、`asmrLiquidGlass(shape)`、
  `asmrLiquidGlassPath(path)`（给播放页那张每帧改圆角的卡片）。全部画在 `drawBehind` 里，
  文字不会被白纱糊住。
- **封面取色**：`ui/theme/CoverPalette.kt`，`inSampleSize` 降到 ~32px 采样，按「饱和度² × 接近中亮度」
  加权，跳过近黑近白与低饱和；LruCache 键是「路径 + 修改时间」，换封面自然失效。
  灰阶封面返回 null，调用点退回 primary。
- **播放页**：封面加 `setToSaturation(1.30f)`、顶部柔光、主色环境光；走带滑块走玻璃档
  （内凹轨道 + 主色渐变 + 白点）；播放键改成「高光 + 下沿内阴影 + 主色辉光 + 按压 0.93」的玻璃球。
  卡片压在 `cardPath` 上画同一份玻璃（`asmrLiquidGlassPath`），边缘与裁切线严格重合。
- **设置**：外观页新增「液态玻璃：关闭 / 轻量 / 重效果」与「减少透明」。减少透明同时关 Haze。
- **面板**：`panelMorph(forward)` 替掉播放页台本/播放列表/图片的 Crossfade（同框按方向翻页）。

踩坑两条：

1. **整页玻璃的模糊源必须不透明**：封面原来在展开态 `alpha = 1 - p*0.30`，模糊源里混进了
   下层曲库页面 —— 卡片透出来的是「被糊开的 Music 两个字」。现在封面恒定 `alpha = 1`，
   层次感交给「卡片半透明 + 压暗层退场」。这是 #22（整页玻璃要三处一起改）的反面：
   该透明的是卡片，不是模糊源。
2. **白底上的白高光等于没有高光**：玻璃皮肤的卡片底色原本 0.62/0.70 白，液态玻璃再叠一层
   白色 specular 之后几乎看不出层。改成 0.60，并把「是否液态玻璃」单独判一次
   （`glassyAlpha`），非液态档保持原值 —— 观感变化只发生在该变的档位上。

验到的 / 没验到的：

- 验到：模拟器（临时把 `isEmulator()` 的毛玻璃兜底关掉）上折叠 / 展开 / 播放列表三态截图，
  环境光、边缘光、取色、玻璃球播放键都在；设置页三个档位可切；`testDebugUnitTest` 全过。
- 没验到：真机帧率（模拟器是 SwiftShader，`jank_probe` 绝对值无意义）、「重效果」档的色散
  在真实 GPU 上的观感、大字体下的极端布局。

### 字体层级收口（2.6.2-beta3 同一批）

用户看完设置页截图提的「字体粗细、大小、颜色深浅、按钮大小、间隙要和谐」。根因不是数值，是**角色**：

- 设置页分区标题原来是 `titleSmall` + **主色**，而曲库的 `SectionHeader` 是灰色小字 ——
  同一级信息两套调子，蓝色还会让人以为那一行能点。现在统一成「14sp / SemiBold / 灰，
  可加 3dp 主色竖条」，`SectionHeader` 与 `SectionCard` 共用这套语言。
- 首页同一屏两个小标题原来一个 14 号黑粗（「建议」）、一个 12 号灰（「最近在听」）。
  现在都走 `labelLarge` + SemiBold + `onSurfaceVariant`。
- 设置页的字段标签（背景预设 / 液态玻璃 / 台本字体…）从 `labelMedium`（12）提到
  `bodyMedium` + Medium，说明文字统一 `bodySmall` 灰 —— 三种字的灰度顺序变成
  「正文（近黑）> 字段标签（近黑，稍重）> 说明（灰）」。
- 卡片内节奏写死在 `SectionCard` 里：标题→内容 12、标签→控件 4～8、块间 16、卡片内边距 16。
- 规则进 `docs/UI-SPEC.md` §1.8（字体层级表 + 间距节奏表 + 「强调色只表示可点/选中」）。

### 去描边（2.6.2-beta3 同一批）

用户看着首页截图提的「不要出现明显的描边」。四处收口：

- `AsmrCard` 不再画 1dp 边（深色原来是 `outlineVariant` 55%，浅色是渐变 hairline），
  深色卡面从 lerp 7% 抬到 10%，靠**色差**分层；`asmrBorder()` 直接改 no-op
  （20 处调用一处收口），`asmrMenuBorder()` 在玻璃皮肤下返回 null。
- `FilterChip` 收成 `AsmrFilterChip`：`border = null` + `surfaceVariant` 实底，
  未选中不再是「一排小方框」。47 处调用统一替换。
- `glassEdge` 压到浅 0.28 / 深 0.10；液态玻璃边缘光 0.82→0.52、bezel 0.22→0.10 ——
  超过这个值就不是「光」而是「线」。
- 唯二保留：输入框（`OutlinedTextField` 的线表示可编辑）、经典皮肤底栏
  （没有玻璃时否则是一坨看不出边界的白块）。

**踩坑**：批量给 6 个文件插入 import 时写了 `-replace '(?m)^import ', ...`，没有次数限制，
一行命令写出 687 条重复 import。靠「按行重建 import」修回来。批量改源码前先
`Measure-Object` 数一遍命中数，替换后再数一遍 —— 这次是替换后才发现的。

## 7. 环境限制
- 某些机器/网络会劫持 `dlsite.com`、`github.com`，导致 DLsite 抓取与 GitHub API 无法自测；  
  `api.github.com`、`cdn.jsdelivr.net` 通常可用。
- `curl` 在本机对 `api.github.com` 常返回 000，改用 Python urllib / PowerShell。
- 推送 `.github/workflows/*` 需要带 `workflow` scope 的凭据，默认凭据只有 `repo` 会被拒。
- 文件是 CRLF，做批量字符串替换前先统一换行。

## 8. 踩过的坑（避免重犯）

1. **签名**：CI 曾用 `assembleDebug`，debug keystore 每个 runner 随机生成 → 每个包一个新证书，  
   互相覆盖安装全部失败。现在固定密钥库 + 三道门禁（见 `docs/SECURITY.md`）。
2. **图标四角发黑**：源 PNG 是 RGB 无 alpha，四角烤死纯黑；要先探测真实数据再动手。
3. **自适应图标裁掉角色**：前景满铺 108dp，系统只显示中间约 66dp。
4. **「检查更新」没反应**：逻辑和状态都写了，弹窗 UI 从没接上。功能完成 = 界面真的接上了。
5. **全屏退出按钮点不到**：`PlayerView` 的 `SurfaceView` 在独立图层，会盖住 Compose 控件，按钮要放视频外。
6. **`LocalTabReselect` 是全局计数，不是事件**：页面首次组合时它可能已经是 1/2/3（用户上一轮在别处
   重复点过同一标签）。旧写法 `if (tabReselect == 0) return` 会把「这次进入」当成「再点一次当前标签」——
   首页深链打开「个人资料」当场被清成设置主页、首页打开的作品详情被 `selectProject(null)` 关掉。
   现在三页（首页 / 曲库 / 设置）都改成 `remember { mutableIntStateOf(tabReselect) }` 记住初值、只对变化反应。
6. **`runCatching{}.getOrNull()` 把失败压成空值**，网络故障被显示成「已是最新」——必须区分"无更新"与"请求失败"。
7. **jsDelivr 缓存 `@main`**：改了 `version.json` 不 purge，更新检查会误判。
8. **版本号散落多处**是历史包袱，现在单点定义 + CI 抓硬编码，别再退回去。
9. **`ui_verify.sh` 传 POSIX 路径给 adb.exe**：`adb.exe` 只认 `C:/...`，而脚本里设了  
   `MSYS_NO_PATHCONV=1` 关掉自动转换 → `install` / `pull` 全部静默失败，整轮验证其实跑的是  
   设备上的**旧包**（2026-11-17 踩过，差点拿旧截图当验收）。现在脚本会把 `/c/...` 换成  
   `C:/...`，装包不成功直接 exit 1，截图/界面树拉回失败会打警告。
10. **把「发布」当成「发正式版」**：用户说「改完直接推送」时，AI 曾直接发了正式版并写了  
    `version.json`，等于替用户决定了推送给所有老用户。现在默认预发布，正式版要用户明确点名。
11. **WebView 会把整屏盖掉**：Chromium 默认渲染会让 WebView 单开一层盖住窗口，应用自己的  
    顶栏/进度条全被吞（用户看到的「点下载后黑屏」就是这个）。`DlsiteDownloadScreen` 的兜底  
    网页已改 `LAYER_TYPE_SOFTWARE`；以后任何「WebView + 自己的顶栏」都先想这一条。
12. **DLsite 直链认临时令牌，不认登录会话**：入口页 302 时 `Set-Cookie` 下发的令牌才是直链的  
    凭证，带登录 Cookie 去重放会 403。解析入口时**不要跟 302**，把 `Location` 与 `Set-Cookie`  
    一起收下（`DlsiteClient.resolveDownload`）。
13. **`tap_text` 是子串匹配**：说明文字里含「下载」时会先命中说明文字，点了等于没点。按钮用  
    `tap_text_exact`；自动点击前先确认没有被后台任务遮罩挡住（`wait_text`）。
14. **「已下载」只记编号＝永久假记录**：文件被删了编号还在，作品就再也不会回到「已购未下载」  
    列表里（2.5.5-beta3 用户反馈）。凡是「本机有没有」的判断都要落回到**磁盘**：  
    `DownloadedLedger` 记编号 + 落盘路径，查询时按文件是否存在判；老台账（只有编号）按编号去  
    下载目录回捞一次，捞不到就算未下载。装载时**不要**顺手删条目 —— 启动那一刻存储权限可能  
    还没就绪，`exists()` 全 false 会把整份台账清空。
15. **全页 `AnimatedContent` 的放大转场，原点别写中心**：曲库点作品的「放大」用的是  
    `scaleIn(transformOrigin = 卡片中心/内容区)`，原点来自卡片自己的 `LayoutCoordinates`。  
    卡片位置**只在点击那一帧取**（`ZoomOrigin.capture()`），不要在 `onGloballyPositioned` 里  
    往 snapshot state 写 Rect —— 列表滚动时那个回调每帧都跑，写 state 就是每帧重组一个列表项  
    （见 2.5.5-beta2 掉帧事故）。宽屏左右分栏不做缩放，只用淡入淡出。
16. **Tag 构建永远读不到别的 Tag 的缓存**：GitHub 缓存按 ref 隔离，`v2.5.5-beta4` 读不到  
    `beta3` 存的缓存；Tag 唯一能读到的是**默认分支**的。而 `setup-java` 的 `cache: gradle`  
    key 里含 `app/build.gradle.kts` 的哈希 —— 那个文件每次都带版本号，于是每个 Tag 都必然  
    miss（日志里那句 `gradle cache is not found` 就是它），等于每次发版重下一遍依赖、重解压  
    一遍 AAR。现改成显式 `actions/cache`：key 只跟依赖清单走，配 `restore-keys` 兜底，  
    在 main 上手动触发一次即可给后续所有 Tag 预热。
17. **`~/.gradle/caches` 里包含 `build-cache-1`**（`org.gradle.caching=true` 已开），所以把  
    这个目录整个缓存下来，同一个 commit 第二次构建会 27 个任务 FROM-CACHE、29 秒跑完  
    （整轮 55 秒）。想让 Tag 构建也这么快，得让它在推送前就已被 main 构建过并落盘 ——  
    目前 `git push origin main vX` 是同时推的，两个 workflow 同时起跑，Tag 那边抢不到。  
    所以发版习惯可以改成「先推 main，绿了再打 Tag」，Tag 一跑就是缓存命中。
18. **beta 线没发正式版就把基线抬了**：2.5.5-beta9 之后直接发成 2.6.0-beta1，用户装的还是 2.5.4，等于跳过一个从没出现过的正式版。现在 `check_version.py` 规则 7 会在打 Tag 时拦下这种抬基线（历史从 CHANGELOG 读），确需换基线要用户明确要求并加 `--allow-base-bump`。规则见 `docs/RELEASE-SPEC.md` 2.5。
19. **DLsite 直链末段是通用名**：落盘若照抄 URL 最后一段，几部作品会写成同一个 zip、解压互相覆盖，目录名也没有编号 → 曲库认不出作品。现在下载一律按 `RJ编号 + 标题.zip` 命名（`DlsiteDownloader.displayName`），分卷加「第N部分」，解压时去掉分卷后缀合并到一个文件夹；老台账里没编号的 zip 在装载时按「编号 + 标题」改名（只在归属唯一、目标不存在时动）。
20. **没有 RJ 编号的本地作品也能识别**：作品详情页新增「按标题识别」，用文件夹名搜 DLsite 后让用户选结果；确认的「归一化标题 → 编号」映射存在 `dlsite-title-links.json`，重扫/重启后自动生效。模拟器连不上 DLsite，这条只能在真机验网络部分。
19. **浮层顶栏 + 固定大标题 = 两头不讨好**：顶栏不占布局位时，页面只能自己让出「栏高」那一截，
   固定头部下面就会多出约 48dp 空档（IO 截图里最明显）。正解是把大标题当列表第一项塞进
   滚动容器（iOS large title），列表就不用再让 `contentPadding(top = bar)` —— 那截留白本身
   就是空档。别在「固定头部 + 列表让多少」之间反复调数值。
20. **宽屏双栏别让顶栏进磨砂**：宽屏左栏标题固定、不会滚走，「小标题接手」那套不成立；磨砂条
   一淡入就正好盖在那颗固定的大标题上（第一版实测被糊掉一半）。`header == null` 的宽屏分支
   要用 `TopBarClear()` 把进度钉在 0，窄屏才走 `TrackTopBar`。
21. **`hazeEffect` 不能挂在 `hazeSource` 的同一层里**：AppRoot 把整个页面内容注册成了磨砂源，
   在页面内部的卡片上直接 `asmrFrost()` 采到的源里就有这张卡本身 —— 糊的是自己，等于没糊。
   要玻璃就**自己带一份 HazeState**：只把身后那一层（封面 / 背景图）`hazeSource`，卡片再取用。
   另外别用带 tint 的 `asmrFrost()` 给卡片上底色，卡片应当「模糊层 + 自己的半透明底色」两层叠
   （见 `asmrBackdropBlur` + 播放页卡片的三层结构）。
22. **整页玻璃要三处一起改**：只把卡片的底色弄半透明没用，播放页还有两道保险在挡 ——
   `PlayerArtwork` 的 `alpha = 1f - p`（展开就把封面淡没了）、底部那层 `0.92f` 压暗渐变、
   以及不透明的 `expandedColor`。三处（封面残留透明度 / 压暗层按进度退、`graphicsLayer` 别每帧
   重组 / 展开底色半透明）都放才透得出来。加太猛正文会飘，实测「封面 0.70 + 底色 0.70」是个平衡点。
   还有：测试曲库封面是纯渐变，模糊看不出来容易误判成「没生效」，验玻璃一定塞张有纹理的真封面。
23. **R 角别开第二套形状家族**：`asmrShape()` 是唯一入口，它在玻璃皮肤下返回
   `SmoothRoundedCornerShape`（≥10dp）。页面里再出现 `SmoothRoundedCornerShape(...)` 或直接
   `RoundedCornerShape(Radius.md)`，就会出现「这一行是连续曲率、那一行是正圆角」的折角差 ——
   肉眼看不出是哪写的，只知道「R 角不统一」。`Theme.kt` 的 `Shapes` 也必须由 `RadiusScale()`
   派生，别另写 14/18 那种没在令牌上的数字。底部弹层用 `asmrTopShape`，别自己拼 topStart/topEnd。
24. **搜索历史只在「提交」时记**：`onValueChange` 里记会把用户打字的每个前缀都存成一条
   （`R`、`RJ`、`RJ10`…）。要接 `ImeAction.Search` + `KeyboardActions`，敲回车或点键盘搜索键
   才 `recordSearch()`；另外「从搜索结果点进作品」也要补记一条，那才是真实意图。
25. **二级页要自己上报状态才能禁用外层手势**：`swipeBetweenTabs` 在最外层，二级页开关却藏在
   `LibraryScreen` 内部（`downloadCode/buyCode/asmrBrowse/asmrPick`）。别去 WebView 里拦手势 ——
   用回调把布尔值上报给 `AppRoot`，以后新增二级页只接同一个 `onOverlayChange`。
26. **DLsite 汉化版的购买记录挂在原作编号上**：拿汉化编号打 `/download/` 入口，服务端只会判定
   「没买」并 403，不是 cookie 或 `adultchecked` 的问题。`resolveDownload` 要按
   `[请求编号] + originalCode + translationCode` 逐个重试，且**只在 403 / LOGIN_REQUIRED 上换编号**
   （网络错误换编号会把真问题藏起来）。
27. **深色下的卡片层次别靠渐变描边**：`asmrBorder` 的渐变在近黑底上几乎不可见，两张卡就糊成一块。
   深色分支改成「卡面 `lerp(surface, White, 0.07)` 抬一档 + `outlineVariant` 55% 的 1dp 实边」，
   浅色仍走原渐变，两边互不影响。
28. **封面单击别再配双击**：`pointerInput { detectTapGestures(onTap = 切档, onDoubleTap = 看大图) }`
   的 onTap 会被压到 300ms 双击窗口后才触发，用户点一下像没反应——这就是「大小封面切换卡顿」。
   封面上只留 `clickable { 切档 }`（立即响应）；「全屏看封面」仍在「更多 → 全屏看封面」。
29. **模拟器这次的坑是渲染跟不上导致 ANR**：半分辨率 + 全套毛玻璃时主线程频繁卡在
   `ViewRootImpl.performTraversals`（Surface.isValid），系统每几秒弹一次「Kiite Player isn't
   responding」，会把点击吃掉。对策：`wm size 540x1200`（验完记得 `wm size reset`）、先
   `input tap <Wait坐标>` 再操作、必要时空跑 `settings put global *_animation_scale 0`。
   另外上一轮留下的桌面歌词悬浮窗会抢点击，可临时 `appops set com.kiite.player
   SYSTEM_ALERT_WINDOW deny`，验完记得 allow。
30. **倍速这类数值参数别平铺成砖**：7~9 块倍率砖既占两行，又看不出「现在几倍」。收成
   「减 / 当前值 / 加」一行，按 `SPEED_STEPS` 逐档走，到头直接禁用按钮（`enabled` 判首尾），
   不要越界后静默无反应。抽屉里它可以作为整行块插在某个分组之后（`MoreIconGrid.inlineBlocks`），
   下拉菜单宽度放不下两个按钮，就只显示当前值 + 把人送去抽屉。
31. **EQ 只有一份实现**：设置页那段音效（预设 / 五段 / 低音 / 环绕 / 响度）已抽成
   `ui/components/AudioFxControls.kt`，播放页弹层与设置页都调它，不要各写一套滑块。
32. **作品详细要能降级**：DLsite 信息依赖联网与登录，取不到时 `vm.dlsiteOf()` 返回 null，
   弹层必须退化成「只有本地文件」，仍要显示编号（来自目录名）、格式、体积、台本数与路径。
   地址字段用 `project.path` 查，不要用 `track.path`（那是单条音频）。
33. **别在滚动时摘掉模糊**：`theme/ScrollActivity.kt` 的 `scrolling` 只配用来**收半径**，
   不要 `return this.background(asmrBarColor())` —— 手指一按下拖动，磨砂就变成一块实色，
   用户读到的就是「毛玻璃一按就坏」。收 20dp → 10dp 已经能省掉大半每帧成本。
34. **深色列表行不要自己套卡**：外层已经是 `MiuixSettingsGroup` 的深色大卡，行再贴一张
   `asmrRowColor()` 就成「大卡包小卡」。深色分支走透明行 + 分隔线，浅色保留行卡。
35. **详情页操作按钮别直接用 Miuix Pill**：淡灰底 + 6dp 间距在浅色页面上既看不清边界又显挤。
   统一走 `DetailAction`（`heightIn(min = TouchTarget.min)` 即 48dp、pill、主操实心 /
   副操作 surfaceVariant + 发丝边、间距 8dp）。写 `40.dp` 会被 `check_ui_tokens.py` 记为新增裸 dp。
   注意 `asmrBorder` 是**无接收者的** `@Composable fun asmrBorder(shape): Modifier`，
   写成 `Modifier.asmrBorder(...)` 会编译不过。
36. **播放页卡片上沿别把 pad 减两次**：`PlayerScreen` 的 `drawWithContent` 里
   `cardH = fixed + avail * p + pad` 又配 `top = size.height - pad - cardH`，展开态
   上沿 = `topReservePx - pad`，整张卡（尤其大封面顶部）被顶到悬浮顶栏后面，就是
   「大封面顶部被遮挡」。`pad` 是底部让位，只能减一次：`cardH = fixed + avail * p`。
   修完后 `top = topReservePx`，封面顶部正好贴着顶栏下沿。
37. **大小封面切换卡顿（已修）**：定位为 `detectTapGestures(onTap, onDoubleTap)` 的单击
   300ms 等待——点一下要等双击窗口过期才切档，观感就是「异常卡顿」。已把封面改成
   `clickable` 立即切档，双击全屏移到「更多 → 全屏看封面」（见 28）。72↔132dp 仍用
   `animateDpAsState` 逐帧重排，但真机上主要痛点是那 300ms；若再报掉帧，再考虑把
   尺寸动画换成 graphicsLayer scale / 固定 Coil 请求尺寸，别让整卡逐帧重排。
38. **悬浮顶栏 / 底栏别用 `if` 硬切**：折叠播放页或切沉浸时 `chromeHidden` 一翻，
   顶栏和导航胶囊原来 `if` 一摘就「啪」地消失，和卡片慢慢收起的节奏脱节。改成
   `AnimatedVisibility`：顶栏 `fadeIn(SHORT)+slideIn(-it)` / `fadeOut(FLASH)+slideOut(-it)`，
   底栏 `fadeIn(SHORT)+slideIn(it/4)` / `fadeOut(FLASH)+slideOut(it/4)`。注意底栏外层
   是 AnimatedVisibility，内层迷你条仍保留自己的 AnimatedVisibility（共享元素配对靠它）；
   折叠时 `miniBarShown` 已经 false，外层只负责导航胶囊，不会双动画。
39. **设置页主页 ↔ 子页别 `if/else` 硬切**：`SettingsScreen` 原来直接换组合，进子页
   「跳一下」。用 `Crossfade(targetState=open, Motion.standard(SHORT))` 淡切 150ms；
   设置页是整页滚动内容，用淡变而不是整屏平移（平移每帧整页重绘）。

40. **搜索改成独立搜索页**：顶栏放大镜原来是把搜索框插进曲库列表第一项（`ProjectList`
   内部状态），翻两页就看不清。现在 `LibraryScreen` 里加 `searchPageOpen`，点放大镜开一层
   全屏 `AnimatedVisibility(pagePushIn/pagePushOut)` 的搜索页：自带「← 搜索」顶栏 +
   `ProjectList(searchOnly = true, header = null)`。`searchOnly` 只保留「大搜索框 + 历史 +
   命中标签 + 结果」：不铺 root/filter 头（传 `header = null`）、空查询不把整个曲库当结果铺、
   不显示「已购未下载」。**坑**：`ProjectList` 里有一句 `if (header == null) filterBlock()`
   是给宽屏左栏固定筛选头用的，`header = null` 的搜索页会因此多出一整条「搜索框 + 排序 +
   筛选」——必须写成 `if (header == null && !searchOnly)`。另外搜索页要 `vm` 层把
   `libraryOverlay` 置真（`onOverlayChange`）并把 `FloatingTopBar` 的可见性加上
   `!libraryOverlay`，否则曲库那颗「曲库」小标题会浮在搜索页上面、并且吃掉顶部 40dp 的点击
   （返回键就在那一段）。搜索框用 `LibrarySearchField(autoFocus = true)` 一进页面弹键盘。

41. **搜索页标签做成两级（本地 / 云端）**：一级是「本地 | 云端」分段控件（一个圆角容器两半，
   选中一半填 primary），二级才是具体栏目：本地 = 曲目 / 作品，云端 = DLsite / asmr.one。
   底下仍是同一份 `searchTab: Int(0..3)`，只按它落在哪一段来呈现，所以「哪些结果上屏」的
   判断一行都不用改。切来源时要**挑真有命中的那一栏**（本地：`trackHits` 空就落「作品」，
   否则会把人送到一屏空白）；云端固定先落 DLsite，由 `LaunchedEffect` 触发在线搜索
   （原来 `if (searchTab == 2)` 没判空查询，空串也会发一次，已补 `query.isNotBlank()`）。

42. **封面尺寸补间必须固定 Coil 的解码尺寸**：`AsyncImage` 不传尺寸时，Coil 按当前布局
   约束算请求尺寸——卡片封面在 72↔132dp 之间补间时，每一帧都是一个新尺寸、新 request key，
   一路 cache miss + 重新裁切解码，一秒钟能产生十几个请求。这就是「点封面切档卡顿」的真凶
   （第 37 条末尾预判的那条）。现在 `CoverBox` 多了 `requestSize` 参数，`TrackCard` 传
   `PlayerDim.box132`：只按最大档解码一次，之后纯 GPU 缩放，布局补间照旧。
   顺带一条：**动画相位不要读在组合阶段**——`EqStrip` 原来是 `phase by animateFloat` 再在
   组合里算 14 个 Bar 的高度，播放中每帧重组 + 重排整条 Row；改成读 `State<Float>` 的
   `Canvas`（draw 阶段读），每帧只重绘。

43. **顶栏「呼吸」那 8dp 没有栏面**：`TopBarMetrics.bar = 内容行 40dp + Spacing.sm`，
   页面留白用 `total`，但 `FloatingTopBar` 的栏面只有 `matchParentSize` 的 40dp（insets 之外）。
   普通页面那 8dp 是页面底色看不出，播放页背后是整屏封面，就成了「顶栏与卡片之间夹一条封面」
   （真机截图里很显眼）。修法别指望给顶栏外层加 padding 撑高：`matchParentSize` 对齐的是
   Box 的内容尺寸，padding 不进去；稳妥做法是播放页自己把这段补上——卡片 `drawWithContent`
   里在 clip 之前 `drawRect(0..top)`，颜色取 `collapsedColor→expandedColor` 插值、alpha 跟
   `p` 走（折叠态 p=0 不画，沉浸感不变），和卡片同色，看不出接缝。

44. **播放页入口从底栏挪到迷你条**：底栏只剩「曲库 / 设置」（`FloatingNavBar` 两格，
   页面下标仍是 0/1/2，用 `slotOf` / `pageOf` 映射），点「播放」Tab 不再进播放页 ——
   `MiniPlayerCard(onOpen)` 是唯一入口，进之前强制 `setPlayerExpanded(false)`，所以永远
   落在半屏；上滑才是全屏（沿用原来的 `progress` 卡片长大）。
   **坑一**：`showFloatingBar` 原来只挡 `immersive && tab == 1`，于是全屏播放页里导航胶囊
   还浮在走带上，真机图里播放键被压掉一条边（「部分被遮挡」）。现在直接 `tab != 1` 不给出场，
   播放页不再有底栏 —— 出口只剩返回键。
   **坑二**：`padOf` 展开态原来额外让 78dp 给胶囊（`sheetBarReserve`），胶囊撤掉后这 78dp
   就成了底部空条 + 走带被顶高；改成「手势条 + 20dp 呼吸」（`sheetBottomBreath`），
   折叠/展开同一个值。
   **坑三**：全屏的返回键别画在播放页自己那层 —— 展开态卡片从 `topReservePx` 起铺满整页，
   画在 Box 里的按钮会被卡片盖住（实测看不见）。放到 `FloatingTopBar` 的 `onBack` 参数里，
   在标题左边，栏里唯一常亮的可点元素。
   顺带：播放页没有底栏了，Snackbar 的底边距要按 `RootDim.playerControlsReserve`（132dp）
   抬到走带之上，否则提示条正好盖住播放键。

45. **播放页改成「盖在主页上的一层」**：`playerTransition` 原来是「曲库淡 90ms + 播放页
   升 1/40 屏淡入」的交叉淡变。播放页背后是整屏封面、卡片底又是半透明玻璃，两层同时半透明
   就会叠成一块灰 —— 用户直接说「很割裂」。现在进播放页时曲库**一点不动**
   （`ExitTransition.None`），播放页整页 `slideInVertically { it }` 从屏幕下沿推上来；
   退出反过来（播放页整页滑下去，曲库 `EnterTransition.None` 原地露出来）。
   教训：只有一层该动的时候，别用交叉淡变去「掩饰」另一层。

46. **一个手势轴串起「全屏 → 半屏 → 主页」**：`progress`（0 折叠 / 1 展开）之外多了
   `dismissed`（0 原位 / 1 整页推出屏幕）。`dragState` 里按 delta 分派——折叠到底还往下拖，
   就推进 `dismissed`（整页跟着手指走，`.graphicsLayer { translationY = dismissed * size.height }`），
   松手过 0.22 屏才 `onExit()`，没过就回弹。这样「半屏下滑回主页」不是按一下跳转，而是跟手。
   拖拽只挂在抓手与曲目卡头上（台本卡里有可滚列表，整页 draggable 会把滚动抢走）。

47. **档位切换要用共享元素，不要 Crossfade**：`Crossfade(isBig)` 是两套完整布局同时半透明，
   抓帧就是「台本、四格、走带各画两遍」的鬼影。现在换成 `AnimatedContent` + **每一档各给一个
   自己的 `AnimatedVisibilityScope`**（`CompositionLocalProvider(LocalSharedElementScope provides this)`），
   大图档与卡片档的封面用同一个 key、注册在不同 scope 里 —— 配对成立，封面走 `boundsTransform`
   位置与尺寸一起插值（72 ⇄ 132 ⇄ 整页大图），不再跳变；其它元素只做一次 90ms 淡入淡出。
   注意：**同一个 key 注册在同一个 scope 里两次会让配对失效**（这是 43/44 轮留下的结论），
   分 scope 才是跨档配对的关键。诊断看 `adb logcat -s KiiteCover`：`match=true` 出现在两档
   交接的那几帧就说明配对成立。

48. **更新日志弹窗要轻量渲染，别把 Markdown 原样铺出来**：`ChangelogDialog` 原来把整份
   文件塞进一个 `Text`，`##`、`**`、`[文字](链接)` 全部原样露出。现在 `ChangelogScreen.kt`
   里有一个按行解析的 `MarkdownLite`（标题 / 版本段 / 小标题 / 列表 / 行内粗体与代码），
   并且**从第一条版本记录开始渲染**——文件开头那段是写给人看的排版规则，不该出现在弹窗里。
   不引第三方库：语法面很窄（就这几种），引一个 1~2MB 的库不划算。

49. **四项体验改造：设置合并 / 台本留白 / 解压进度 / 曲库删除**。
   - 设置页不再单列「账号 / DLsite」：个人资料行 summary 带 DLsite 登录态，
     `ProfilePage` 内直接嵌 `DlsitePage`；设置主页仍能从下载管理进解压。
   - 台本放大后顶部大片留白不是顶栏造成的：阅读模式已经隐藏 chrome、`topReservePx=0`，
     但 `sheetHeight(reservePx = sheetControlsMin)` 仍给走带留 132dp，卡片 `avail` 又减了固定块，
     `morph` 进场插值也把卡片顶边压低。阅读模式统一走 `reservePx=0` / `avail=pageH-pad` /
     `cardH0=avail*p` / `m=1f`，卡片才真正贴着状态栏下方。
     `ReadModeBar` 自己有退出箭头，外层 AppRoot 的 `⌄` 必须靠 `vm.readerMode` 一起隐藏，
     否则两颗箭头叠在一起；退出播放页时记得清状态。
   - 解压入库新增独立 `ExtractState`：空文件提示、运行中 `x/y` + 当前文件名 + 进度条、
     完成/失败文案与「知道了」；按钮运行中禁用。别复用下载态，两条链路会互相覆盖。
   - 曲库删除分两档：默认只写 `hidden-projects.json`（重扫不复活），勾选才 `deleteRecursively`。
     `withManualLinks()` 里统一过滤隐藏作品，删除时同步清播放队列/必要时停止播放。
     安全边界是 canonical path：拒绝根目录本身与根目录外路径，设置页「曲库与扫描」可恢复。

## 2.6.2-beta5：六项体验补丁

- 弹层玻璃：AppBottomSheet 容器改透明 + SheetGlass（LiquidGlassPanel，base 0.72），玻璃关闭时退回实色。
- 播放页顶栏：TopBarClear 替换磨砂带，封面顶部加 0.34→0 暗角。
- 回作品详情：TrackCard 增 onOpenDetail，用 LibraryMusic 图标跳作品详情。
- 书签与历史：改全屏 Dialog 页（decorFitsSystemWindows=false + 双安全区 padding），标题/返回头与下载管理一致；空态用 EmptyState；两个分隔线去掉。
- 统计柱状图：整列 clickable，选中柱加宽并显示「标签 · 时长」，再点取消；顶部提示改为 caption。
- 桌面歌词：控制条回 App / 缩球 / 关闭 改 ImageView 图标（VectorDrawable ic_lyric_*），圆角 14→16，控制区 56→66dp。
- 下载管理：状态圆点条、EmptyState 空态、保存目录可用空间（沿路径上溯找存在目录）、解压并入库升为 PrimaryAction。


## 2.6.2-beta6：主题跟随封面 + 歌词窗口

- 主题色：MainViewModel.coverAccent（currentCover 采样，IO 线程），MainActivity 透传 AsmrTheme(coverAccent)；Theme.toneForCover 夹明度/饱和度 + onPrimary 黑或白；明快皮肤走 secondaryContainer。
- 设置项 themeFromCover（默认 true），外观页「主题色跟随封面」。
- 桌面歌词：三段式（prev/current+accent 竖条/next），顶行曲名 + pos/dur + ×，底色掺 accent 渐变、20dp 圆角，手柄换矢量图标。
- 播放页：卡上沿 24dp 顶角 + 112dp 竖向渐变（PlayerDim.seamFade）替代恒定透明度矩形。
- 弹层：contentWindowInsets=0 + 内容 navigationBarsPadding；标题 top/bottom 12dp、左右 24dp、SemiBold。
- 教训：PowerShell -replace 写文件会把整份 Kotlin 合成一行（-NoNewline + 数组），改代码只用 Edit 工具。


## 2.6.2-beta7（2026-12-13）—— 歌词「只显示歌词」+ 遮挡修复

- 桌面歌词新增纯歌词模式：`lyricsOnly` 落盘在 `SettingsStore.lyricLyricsOnly`，经
  `LyricOverlayController.setAppearance(..., lyricsOnly)` 下发；`applyChrome()` 统一收放
  底板/曲名行/控制条/进度条/缩放手柄，并给文字加阴影（不加底板，否则又成一块卡片）。
- 入口两个：控制条 `ic_lyric_text` 图标 + 长按歌词；单击退出。
  **踩坑**：图标用带 `a` 弧线的 pathData 时真机上不渲染（占位但不显示），换直角矩形才好。
- 遮挡根因：`applyTextMetrics()` 扣高度时没算控制条 44dp，字号放大/窗口拉小后内容溢出被卡片下沿裁掉。
  现按「先藏上一句、再藏下一句」让位，切回完整模式时把 `lastShownLine` 置 -2 重放 `update()` 恢复。
- 播放页接缝二次修复：过渡带末端 alpha 曾乘 `p * m`（≈0.3），与卡片 0.72 不等 → 台阶；
  改为与卡片同色同 alpha，并按卡片顶角圆角路径裁剪，避免方角色块。
- 教训：PowerShell `Set-Content -NoNewline` 传数组会把整份文件压成一行（Theme.kt 曾这样坏过，
  靠 `git checkout` 救回）；批量改源码一律走 Edit 或 `[System.IO.File]::WriteAllText`。

## 2.6.2 正式版（2026-12-13）—— 从 beta7 收口

- 桌面歌词默认态改为「只显示歌词」：`lyricLyricsOnly` 默认 true；单击在纯歌词 ⇄ 完整卡片之间两态循环。
- 删掉桌面歌词底部进度横线（`progressTrack` 不再建、不再上屏，`setProgress()` 因引用为 null 直接返回）。
- 正式版 CHANGELOG 按 RELEASE-SPEC 2.4 只写最终变化，不引用 beta 段落；version.json 升到 2.6.2 / 102 并回填 CI 包 sha256。

## 2026-12-18 一键换机 + 播放页顶角 / 伴睡修复 + 本地云端边界

### 一键换机（旧手机 → 新手机，随 2.6.3-beta2 发布）

- 新增 `app/src/main/java/com/kiite/player/transfer/`：`TransferProtocol`（帧协议 / 发现报文 / 路径校验）、
  `TransferEngine`（收集曲库文件与内部数据白名单、网卡地址、UDP 发现、TCP serve / receive）、`TransferUiState`。
- 链路：发送端 `ServerSocket(47821)` 等接入，同时每 1.2s 向 `255.255.255.255:47822` 与各网卡广播地址
  发 `Beacon`（JSON：设备名 / 端口 / 版本）；接收端 `DatagramSocket(47822)` 监听 4.5s 列出设备。
  **有线 / 无线只是网卡不同**：同一 Wi-Fi / 热点（无线）与 USB 网络共享 usb/rndis/ncm、以太网 eth（有线）
  都走同一份 TCP 协议；发送端按网卡名把地址标成「有线 · USB 网络共享 / 无线 · 同一 Wi-Fi / 无线 · 本机热点」。
  有线 = 两台手机插数据线后在旧机开「USB 网络共享」（或 USB-C 网卡），新机选标着「有线」的地址或手动填。
- 协议：4 字节大端长度 + UTF-8 JSON 帧。`Hello(code, deviceName)` → `Reply(ok, manifest)` →
  接收端发 `GO` → 发送端按 `manifest.files + manifest.appData` 顺序流式写原始字节 → `Done(ok)`。
  Manifest 带 `backupJson`（复用 `buildBackupFile()`，导出备份与换机同一口径：设置 + 头像 + DLsite cookies +
  已购 + 作品清单）。发送端配对码错只回 `ok=false` 然后继续等下一台；`serve` 只服务一台，成功后回 `Sent`。
- 接收端：`safeRelative` 拒 `..` / 绝对路径 / 盘符 / NUL，`isInside` canonical 校验防越界；已存在同名同大小
  文件跳过（仍消耗流），其它文件写 `<name>.kiite-tmp` 后 rename。曲库文件落到 `transferTarget`（未选时用
  `settings.rootPath`），应用数据白名单（书签 / 历史 / 进度 / 评级 / 标签 / 作品元数据 / 校准 / 搜索历史 /
  集合 / 手动链接 / 隐藏作品 / 忽略台本 / custom-covers / dlsite 缓存与登录 / 头像 / 自定义背景 / imported-scripts，
  排除 DataStore、日志、library-cache、tag-backup、dlsite-covers）。接收成功后恢复 BackupFile（rootPath 换成
  新机所选目录、头像写入 filesDir），`_restoredWorks` 填好；其它内存 store 仍旧值 → 界面提示并用
  `restartApp()`（AlarmManager 排启动 Intent + killProcess）重启生效。
- VM：`transfer` / `transferTarget` StateFlow、`startTransferSend(includeFiles)` / `startTransferDiscovery()` /
  `startTransferReceive(host, port, code, peerName)` / `cancelTransfer()` / `setTransferTarget(path)` / `restartApp()`。
  传输任务在 `viewModelScope`，离开换机页不中断；`ui/TransferScreen.kt` 的 `TransferPage` 挂在
  设置 → 数据 → 「一键换机」（`SettingsPage.TRANSFER`，在「备份与恢复」下方）。
- 模拟器验收：`.verify/transfer-2026-12-18/`——`p1_folded / p2_expanded`（展开态顶角过渡带，小角已与上方同色）、
  `p3_sleep`（左上只有「伴睡模式」，无全局 ⌄）、`t1_transfer`（发送面板：曲库文件数/体量、开关、两种连法）、
  `t2_waiting`（配对码 618491、地址 10.0.2.15:47821「有线 · USB 网络共享」、停止等待）、`r2_receive`（新手机·接收：
  目标目录 / 更改保存目录 / 查找按钮 / 手动地址 + 配对码）、`r4_scanned`（查找结束空态 + 再找一次 / 取消）。
- 模拟器坑：之前验证遗留了「桌面歌词」悬浮窗（`lyricOverlay`=true，重启自动恢复播放后又显示）。它是系统
  overlay、不在 uiautomator 树里，却会吞掉 y≈560–1150 的点击（chips 怎么点都不切换）。复现/验收前先关掉：
  单击浮窗（切到完整卡片）→ 点卡片右上角 ×（约 627,613，1080×2400）。截图里的歌词浮层不是换机页元素。

### 播放页顶角「小角」与伴睡模式左上角重叠

- 顶角：`PlayerScreen` 的 `drawWithContent` 里补色带从「上方矩形 ∪ 卡片顶部圆角」改为**整幅矩形
  `[top - fadeH, top + r]`**，渐变 `endY = top` 之后保持终值（与卡片 `expandedColor` 同色同 alpha）。
  之前圆角外侧的两个小三角不被染色，露出的封面比周围亮 → 就是用户说的「两个小角」；现在它们被同一层
  同色同透明盖住，与上方过渡带、卡片连成一片（cost：展开态卡片顶角在带子范围内变成直的，这是用户要的
  「小角透明度和上面一致」）。折叠态 p=0 不画补色带，不受影响。
- 伴睡模式：`vm.setChromeHidden(true)` 只隐藏了 AppRoot 的顶栏与底栏，`if (playerOpen)` 那颗全局出口 ⌄
  没读 `chromeHidden`，于是和 `SleepModeView` 左上角的「伴睡模式」标签叠在一起。现 `visible = exitReady &&
  !readerMode && !chromeHidden`。同时把 `LaunchedEffect(sleepMode)` 的 else 分支删掉（不要退出时硬设
  `chromeHidden=false`）：退出伴睡后页面外壳重新组合，由 `LaunchedEffect(open, reading, wide)` 按当前档位
  （半屏卡片/阅读模式/宽屏）重新判定。
- 验收：`.verify/transfer-2026-12-18/p3_sleep.png`（左上只有「伴睡模式」，UI 树无 ⌄）、`p2_expanded.png`。

### 本地 / 云端文件边界与每次更新上传

- `.gitignore` 增加 `.workbuddy/`、`.tmp/`（`.verify/`、build、密钥原本已在）。本地专属：`.workbuddy/`
  工作日志、`.verify/` 截图、`.tmp/`、build 产物、keystore、APK。云端：源码 / 测试 / 脚本 / `docs/` /
  `HANDOVER.md` / `CHANGELOG.md` / `version.json` / CI。
- 新增 `docs/CLOUD-LOCAL.md`（边界表 + 上传流程 + 换机自检）与 `scripts/sync_cloud.sh`
  （`scripts/sync_cloud.sh "<commit msg>" [--dry-run]`：确认 main → add -A → 本地文件守卫（.workbuddy / .verify /
  .tmp / keystore.properties / local.properties / *.apk|aab|jks|keystore 若进暂存区立即撤回并中止）→ commit →
  `pull --rebase --autostash origin main` → push）；`AGENTS.md` 顶部加了「云端与本地（硬规则）」，
  `docs/MACHINE-SETUP.md` 第 1 节指向新文档。
- 以后每次更新（修 bug / 新功能 / 文档）都跑一次 `sync_cloud.sh`，别的设备 `git pull --rebase` 即接力；
  `git status` 里不再出现 `.workbuddy/`、`.tmp/` 等未跟踪提示。

## 云端接入阶段 0–5 交接（2026-12-26）

- **阶段 0**：实测结论与脱敏 fixture 见 `docs/CLOUD-STAGE0-2026-12-26.md` / `app/src/test/resources/fixtures/stage0/`。
- **阶段 1**：`CloudModels` / `CloudTrackSelector`、`AsmrOneApi`（镜像池 + 同源 Bearer）、`AsmrOneAccountStore`（Keystore AES-GCM）、`DlsitePlayClient`（v4 已购 / 签名缓存 / ziptree / 零 Cookie 媒体）、`DlsiteStore` Cookie 加密迁移、`RemoteStreamResolver`、`ControlledHttpDataSource`、`PlaybackService` ResolvingDataSource、混合队列 `CloudQueueStore`；debug 入口在设置主页。
- **阶段 2**：`CloudCatalogController`（asmr.one 详情 + 选轨 + 字幕引用）、`RemoteSubtitleLoader` / `CloudSubtitleController`、`LocalFavoriteStore`（`cloud-local-favorites.json`）、`CloudWorkDetailScreen`、`RemotePlayerContent`（标题/封面/进度/切歌/字幕）、迷你条支持远端曲目。
- **阶段 3**：DLsite Play 已购/可播判断（`ownedWorks`，仅 SOU/MUS）、登录 WebView 后自动续播、CF challenge 入口、未购「[试听] 打开官方页面」、优化音质与本地优先提示、401/403 重签并保留位置重试一次；已购列表/搜索/本地作品 DLsite 菜单的在线播放统一路由到云端详情。
- **阶段 4**：首页「云端发现」楼层 + `CloudExploreScreen`、`DlsiteStoreClient`（新作/排行/折扣 + info/ajax 批量补全）、`DlsiteWishlistClient` 只读收藏、`CloudFavoritesController` + `CloudFavoritesScreen`（本机 / DLsite / asmr.one 正式账号喜欢/歌单/标记/评分，乐观回滚与账号隔离）、`cloud-local-favorites.json` 加入备份白名单。
- **阶段 5**：远端字幕写入 `cacheDir/remote-subtitles`（纳入设置页「清理缓存」统一统计/删除）；备份白名单仅含本机云端收藏，加密凭据与平台收藏缓存/远端队列不进备份；全量单测、UI 令牌/无障碍门禁通过。
- **仍需真机/账号侧确认**：asmr.one 正式账号写操作未在真实账号执行（请求格式与回滚由 TinyServer 单测覆盖）；DLsite 收藏夹多页 / 多文件夹与字幕作品的真实响应仍待有对应账号数据时复核。

## 最新交接（2026-12-26，接新对话前先看这里）

### 当前仓库状态
- 分支 `main`，最新提交 `7bed81c`（本地来源标签筛选、详情封面与本地优先播放、播放页详情入口与日志文件分享）；此前：`7733c0e`（详情页底部仅留迷你条、导航胶囊拖动切页与底部安全留白）、`dd2fc7e`（在线详情迷你条/远端封面兜底/曲库在线收藏下载）、`fac3661`（统一云端详情页视觉并适配远端播放页本地菜单）、`903739a`（更新交接说明）、`ebfd187`（修复启动闪退）、`954c1a3`（在线作品已购/免费优先、曲库在线视图、复用原始播放页）、`7e25525`（阶段 5 字幕磁盘缓存/文档）、`90bc14a`（阶段 4 云端发现与统一收藏）、`c99e86a`（阶段 3 DLsite Play 在线播放）、`b2892c4`（阶段 2 asmr.one 详情/字幕/本机收藏）、阶段 0/1 更早。
- 版本仍是 `2.6.3 / 113`，未改 `version.json`、CHANGELOG 未发版。
- 全量 JVM 单测、`check_ui_tokens.py`、`check_a11y.py`、`assembleDebug` 通过。

### 已完成能力
- asmr.one：搜索/详情、选轨（跨目录格式与 SE 去重）、guest 在线播放、字幕、本机收藏、云端探索（热门/最新/高分/发售/随机/有字幕）、正式账号登录与收藏中心（喜欢/歌单/标记/评分，写入接口均有单测）。
- DLsite：已购 Play 在线播放（仅 SOU/MUS）、登录 WebView 后自动续播、CF 验证入口、优化音质与本地优先提示、未购仅 `[试听] 打开官方页面`、签名 401/403 重签且保留位置重试一次、收藏夹只读同步（文件夹/折扣筛选）、探索页排序 chips 为 **已购（默认）/免费/新作/排行/折扣**，首页 DLsite 楼层已购优先、否则免费。
- 曲库页头部新增「在线作品」入口（`CloudOnlineLibraryScreen`）：只看在线作品、DLsite/asmr.one 切换、卡片播放键直接播放、点击进详情。
- 播放页统一：`RemotePlayerContent.kt` 已删除；远端曲目通过 `RemoteTrackDescriptor.toDisplayTrackEntry()` 走原始 `PlayerScreen`（封面/进度/倍速/睡眠定时/音效/台本面板显示远端字幕）。`AppRoot` 迷你条支持远端。
- 远端字幕写 `cacheDir/remote-subtitles/`，纳入设置页「清理缓存」；备份白名单仅加 `cloud-local-favorites.json`，加密凭据/平台收藏缓存不入备份。
- 启动闪退（`_currentCover` 初始化前被订阅写入）已在 `ebfd187` 修复。

### 2026-12-26 下午补充：详情页统一 + 远端播放页菜单适配
- **云端详情视觉统一**：`CloudWorkDetailScreen` 重做为与本地 `ProjectDetail` 同款版式 —— 全宽头图（封面/首字占位 + 底部渐变 + 标题 + `MetaPill`：曲目数/总时长/分级）、返回/刷新圆钮、`PrimaryAction` 播放全部 + 下载 + 圆形收藏、三段折叠简介、`AsmrCard` 可折叠「作品信息」卡（`InfoRow`）、竖条分区标题、`TrackListItem` 曲目行（主曲目/特典/DLsite Play 分卡）。`CloudWork` 新增 `synopsis` 字段，`fetchDlsiteDetail` 从 `DlsiteWork.synopsis` 填充；`MetaPill`/`DetailRoundButton`/`InfoRow` 改为 `internal` 复用。`onDownloadAsmr` 改可空，未传回调的来源不再显示无落点的下载按钮。
- **远端播放页菜单适配**：`PlayerScreen` 在 `isRemote` 下隐藏本地专属入口 —— 选择台本、写入标签、校准、资源诊断、换封面、返回本地作品详情、收藏、走带书签按钮与逐句书签、长按校准（`ScriptPanel/TimedScript` 增 `allowLineActions`）；台本空态改为「本曲没有在线字幕」，加载失败可「重新加载字幕」（`CloudSubtitleController.retry()` / `vm.retryRemoteSubtitle()`）；曲目卡底部改为只读 `RemoteSubtitleStrip`；「作品详细」弹层新增远端分支展示在线曲目信息；`ImageViewer` 支持 http(s) 封面 URL（远端「全屏看封面」可用）。
- 验证：`compileDebugKotlin`、`testReleaseUnitTest`（99 suites / 805 tests / 0 fail；新增 DLsite synopsis 映射断言）、`assembleDebug`、`check_ui_tokens.py`、`check_a11y.py` 均通过。真机 HBX4C19B28008294 已装新 debug 包，但当时手机锁屏无法解锁，界面回归未做。

### 2026-12-26 傍晚：在线详情迷你条 / 远端封面兜底 / 曲库在线收藏与下载
- **在线详情迷你条**：`MainViewModel` 新增 `miniBarOverlay`；`CloudWorkDetailScreen` 进入时（非 DLsite 登录页）打开，退出时关闭。`AppRoot` 在 `chromeHidden` / `libraryOverlay` 仍为真时单独展示迷你播放条（只出迷你条，不出导航胶囊），并把 `bottomBarInset` 下发给详情页底部留白；`PlayerScreen` 退出时恢复进入前的 chrome 状态，不再把云端详情页的顶栏重新露出来。
- **远端封面透底修复**：新增 `ui/CoverModels.kt` 的 `coverModel()`，本地路径走 `File`、`http(s)`/`//` URL 交给 Coil；`PlayerArtwork`（全屏底图）改为始终铺不透明渐变兜底（封面加载中/失败也没有封面时都不再透出下层详情页），同时修复 `CoverBox`、飞行封面 `FlyingCover`、迷你条封面。实测真机远端播放页封面正常显示、玻璃卡片可读。
- **曲库在线收藏区**：`CloudFavoritesController` 新增 `asmrFavoriteWorks`（asmr.one「喜欢」歌单）与缓存 `asmrLikedWorks`（离线/冷启动可显示）；`LibraryScreen` 在本地作品列表前新增「在线收藏」区，混排 asmr.one 喜欢 / 本机收藏（云端）与 `missingPurchases()` 的 DLsite 已购未下载，卡片与本地列表同款（列表/两列/大图布局都适配），已下载 / 本地已有同编号作品自动隐藏，点卡片进云端详情、点下载直接复用既有下载链路：asmr.one 走 `downloadAsmrOne(work, files=null)`（自动选推荐音频），DLsite 走 `downloadDlsiteOwned(code)` 并在 zip 下载完成后自动解压入库（只导入一次）。进入曲库 / 下拉刷新 / 重新扫描时静默刷新云端收藏。
- 真机 WLZ-AN00（HBX4C19B28008294，Android 12）验证：安装 debug 包后曲库页出现「在线收藏 2 部」（2 部 asmr.one 收藏，封面 URL 正常加载）；点开在线详情页底部显示迷你条且顶部 chrome 隐藏；点播放全部开始远端播放，点迷你条进入统一播放页封面正常显示不透底、底部状态为「本曲无在线字幕」；返回云端详情后迷你条恢复、顶栏不重新出现；远端「更多」抽屉隐藏本地专属项。截图在 `.verify/cloud-shelf/`（本地忽略）。未在真机实际点下载（避免写入用户曲库）；DLsite 已购区真机当前无待下载项（已购 2 部音声均已在本地，另 2 部非音声被设置过滤），该分支由编译 + 既有下载链路单测覆盖。

### 2026-12-26 晚：详情页底部统一 / 导航胶囊拖动切页 / 无手势条底部留白
- **详情页底部统一只留迷你条**：`MainViewModel` 新增 `miniBarOnly`；`LibraryContent` 在 `selectedProject != null`（本地详情，窄屏/宽屏一致）时置真，退出详情复位；`AppRoot` 的 `showNavCapsule` 同时排除 `miniBarOnly` / `miniBarOverlay`，本地与云端详情都只显示迷你播放条；本地详情无在播曲目时整条悬浮栏隐藏，但 `bottomBarInset` 仍给系统导航条 + 呼吸留白。
- **底部导航胶囊支持左右拖动切页**：`FloatingNavBar` 在胶囊上增加横向拖动（`NavSwipeThreshold = 40.dp`），拖动时选中块跟手平移，松手超过阈值切到相邻页（首页 ⇄ 曲库 ⇄ 设置），边界不越界；原有单击切换与重复点回顶部保留。
- **无手势横条机型的底部留白**：底部悬浮栏在 `navigationBars` 底部 inset 小于 `Spacing.xl` 时自动补足到 `Spacing.xl` 再叠 `Spacing.sm`（有手势条机型观感不变，inset=0 时迷你条距屏幕底边约 32dp）。
- 真机 WLZ-AN00（HBX4C19B28008294，Android 12）验证：本地详情页无 `kiite_nav_capsule`、迷你条保留（`.verify/cloud-shelf/05_local_detail_minibar_only.png`）；返回曲库后胶囊恢复；在胶囊上左滑 首页→曲库、曲库→设置均生效；云端详情页迷你条行为保持不变。

### 2026-12-26 夜：本地来源标签与筛选 / 详情封面与本地优先播放 / 播放页详情入口 / 日志文件分享
- **本地作品来源标签**：`LibraryScreen` 用项目编号（`project.code` / `vm.dlsiteCodeFor`）匹配 `vm.purchases` 与 asmr.one 喜欢+本机收藏编号，生成 `LibraryOrigin.DLSITE_OWNED` / `ASMR_FAVORITE`；本地 `ProjectListRow` / `ProjectCard` 增加 `DLsite 已购` / `asmr.one 收藏` 标签（与「已匹配台本」同款胶囊），下载到本地后仍保留。`LibraryFilterSpec` / `LibraryFilterItem` 增 `origin` / `origins`，筛选行新增「DLsite 已购」「asmr.one 收藏」chip（仅来源筛选时在线收藏区仍显示并按来源过滤），横屏 CompactFilterMenu 增「云端来源」分组；`LibraryFilterTest` 补来源筛选用例。
- **云端详情封面大图**：`CloudWorkDetailHero` 封面可点开 `ImageViewer` 查看大图（支持远端 URL），点击封面有「查看封面大图」可访问性标签。
- **云端播放页进入详情**：远端曲目 `TrackCard` 的「查看作品详情」按钮通过 `LibraryIntent(cloudSource, cloudId)` 跨页打开云端详情；AppRoot 在退出播放页后自动切到曲库并由 `LibraryScreen` 消费意图（本地作品的「返回作品详情」也走同一套切页逻辑）。`remoteCloudTarget` 从 `RemoteTrackDescriptor.workKey` / `workCode` 解析目标。
- **本地已有作品优先播放**：`MainViewModel.localProjectForCloudWork` 按编号匹配本地项目；`playCloudOrLocal` / `quickPlayCloudWork` 命中本地时直接 `playTrack` 本地曲目，否则才走远端流；云端详情页显示「本地曲库已有该作品，播放将使用本地文件」，信息卡补「本地曲库」一行。
- **省流优先修复**：之前 `RemotePlaybackRuntime.lowQualityPreferred` 从未随详情页开关更新，导致选了省流仍按原流解析；现 `reloadAsmrDetail` / `retryCloudDetail` / `openCloudDetail` / `playCloudTracks` / `playCloudOrLocal` 同步该标志，界面文案改为「音质：原始音质（原流）⇄ 省流优先（有低码率流时自动使用）」。
- **日志升级**：`AppLog` 内存上限 2000 行、文件上限 1MB；新增未捕获异常（崩溃）堆栈记录、前台主线程卡顿监控（2.5s 阈值记录堆栈 / 恢复后记录耗时，后台不报）、`exportToFile()` 导出含版本/设备/系统/ABI/语言的日志文件；`AsmrApplication` 启动时初始化并安装处理器；设置 → 调试日志页改为「分享日志文件 / 复制全部 / 清空」，通过 FileProvider（`file_paths.xml` 增 `cache-path`）调起系统分享面板。
- 真机 WLZ-AN00 验证：本地作品显示 `DLsite 已购` / `asmr.one 收藏` 标签，筛选 chip 过滤正确；云端详情点封面打开大图查看器；云端播放页出现「查看作品详情」按钮并成功跳回云端详情；本地已有作品（RJ243448）从云端详情打开显示本地优先提示，点播放全部后日志记录「云端作品本地已有，改播本地」并播放本地 `Tr1`；省流切换 UI 正常且播放日志记录「音质=省流优先」；调试日志页点「分享日志文件」生成带设备头的文本文件并成功调起华为分享面板。截图在 `.verify/cloud-shelf/`。

### 2026-12-26 深夜：导航连续拖动 / 搜索融合云端探索 / 云端书签与来源标识 / 省流修正
- **导航胶囊拖动重做**：不再用「单次拖动只切相邻格」的位移阈值；改用 `pillPx` 真实像素位置跟手，可一次跨多格移动，松手按最近格子 `roundToInt()` 吸附并触发 `onSelect`（首页→设置一格滑动即可直达）；点击切页/重复点回顶部保留。
- **云端探索融合进曲库搜索**：`ProjectList` 的云端 tab 改用 `vm.cloudExplore` 状态（`openCloudExplore` / `loadMoreCloudExplore`），删除独立 `CloudExploreScreen.kt` 并从首页「云端发现 · 更多 / 排序文案」路由到曲库搜索页；搜索页来源选择（本地 / 云端）在空查询时也显示，本地搜索默认页（曲目 / 作品）不变。云端 tab 支持排序与分类：asmr.one = 热门/最新/高分/发售/评价多/随机 + 有字幕筛选；DLsite = 已购/免费/新作/排行/折扣；空查询直接按排序浏览，输入关键词 250ms 去抖搜索，结果行支持跳详情、打开作品页/下载（asmr.one）或下载/购买页（DLsite）。
- **省流/原流修正**：`CloudTrackSelector` 不再因为候选有 `lowStreamUrl` 就把音轨换成更大的 WAV（选轨始终按格式优先级，详情页切换省流不再重载、音轨保持 MP3）；`RemoteStreamResolver` 在目标节点没有低码率流时，按 `variantGroup` 找同轨其他格式节点的 `lowStreamUrl`，只换播放流地址不换选中文件；`CloudWorkDetailScreen` 切换改调 `vm.setAsmrLowQuality`（只更新 `RemotePlaybackRuntime.lowQualityPreferred` 与日志）。
- **来源筛选并入筛选面板**：移除了筛选行的两个独立来源 chip，改为 `OverflowFilterMenu` 底部面板新增「来源」分区（全部 / DLsite 已购 / asmr.one 收藏，激活时 chip 带 ● 并计入「筛选 N」）；宽屏 `CompactFilterMenu` 的「云端来源」保持不变。
- **播放历史 / 书签云端支持与标识**：`PlaybackController` 为远端曲目补 `historyStart` / `historySync` / `historyFinished`（`toDisplayTrackEntry()` 合成记录）；`HistoryController` 与 `BookmarkController` 增加云端继续播放回调（按 stableKey 重建 `RemoteTrackDescriptor` 并 `playRemote(..., startAtMs=...)`）；`MainViewModel.bookmarkCurrentTrack` 支持当前远端曲目，逐句书签回调在远端时读 `cloudSubtitles.state.parsed.timedLines`；`MediaSourceTag` 区分 `本地` / `asmr.one` / `DLsite`，历史行与书签分组头显示来源标签；`PlayerScreen` 云端曲目恢复走带书签入口、逐句书签与书签面板；云端历史不再被 `unavailablePaths` 判为「文件已失效」。
- 真机 WLZ-AN00 验证：胶囊一格滑动首页→设置可直达、设置→曲库可切换；曲库→云端搜索显示 DLsite 已购 4 首与排序 chip、切 asmr.one 显示 20 首与热门/最新/高分等 chip；云端详情点省流后音轨仍为 MP3；云端曲目播放可正常添加书签（书签头显示 asmr.one 标签），历史页云端记录显示 asmr.one、本地记录显示本地标签；筛选面板出现「来源」分区与「DLsite 已购 / asmr.one 收藏」选项。单测 99 suites / 810 tests / 0 fail，UI 令牌与无障碍门禁通过。

### 2026-12-27 凌晨：统一搜索（本地优先 + 云端折叠）/ 书签历史顶栏修复 / 首页来源胶囊 / GitHub 反馈
- **搜索去分区**：`LibraryScreen` 搜索页移除「本地 / 云端」大分段 `SearchSourceSegment` 及其组件；默认只展示本地曲目/作品结果，本地结果渲染在云端区之前；下方新增可折叠「云端搜索 / 云端探索」卡片（`cloudExpanded`，搜索页空白时也可展开做 DLsite/asmr.one 浏览）。展开后才加载 `vm.cloudExplore`，内部保留 DLsite / asmr.one 来源 chip 与排序/分类 chip（asmr.one 热门/最新/高分/发售/评价多/随机 + 有字幕；DLsite 已购/免费/新作/排行/折扣）。从首页云端入口进入搜索页时 `initialSourceTab` 自动展开对应来源。
- **书签与历史顶部黑条修复**：`BookmarksPanel` 的 Dialog 窗口在 `DisposableEffect` 里设全屏 layout、`FLAG_LAYOUT_NO_LIMITS`、`FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS`、透明 statusBarColor/navigationBarColor、透明窗口背景、关闭 dim、`WindowCompat.setDecorFitsSystemWindows(false)`，并随主题设置状态栏图标明暗；标题栏去掉英文副标，改为与其他二级页一致的「← + 中文标题」。
- **首页来源切换统一**：`HomeCloudDiscover` 的 asmr.one / DLsite 音声切换从 M3 `FilterChip` 改为全项目统一的 `AsmrFilterChip`（无描边胶囊、surfaceVariant 底）。
- **GitHub Bug 反馈渠道**：`SettingsScreen` 新增 `openGithubBugReport`，生成预填标题 `[Bug]` 与正文模板（问题描述 / 复现步骤 / 环境：版本+构建类型+设备+Android+语言 / 日志导出提示）的 GitHub new issue URL（`AppInfo.REPO_URL/issues/new`；已确认仓库 `has_issues=true`），在「设置 → 其他 → 反馈 Bug（GitHub）」、调试日志页「在 GitHub 提交 Issue」与关于页「反馈 Bug（GitHub Issues）」三个入口打开。
- 真机 WLZ-AN00 验证：搜索页空白只显示提示与折叠的「云端探索」，输入关键词后先显示本地曲目/作品提示与结果，下方折叠「云端搜索」点击展开后出现 DLsite/asmr.one 与排序 chip；书签与历史面板截图状态栏区域为页面背景色无黑条；首页 asmr.one / DLsite 音声为统一胶囊样式。单测 99 suites / 810 tests / 0 fail，UI 令牌/无障碍门禁通过。

### 2026-12-27 凌晨：kikoeru 云端探索分类/排序/登录 / 品牌统一 / 首页书签区
- **kikoeru 分类探索**：`AsmrOneApi` 新增公开接口 `tags() / circles() / vas()`（`/api/tags/`、`/api/circles/`、`/api/vas/`）与 `facetWorks(kind, id, ...)`（`/api/{kind}/{id}/works`，支持 order/sort/page/pageSize/subtitle/keyword）；`AsmrOne.kt` 新增 `AsmrOneTagItem / AsmrOneCircleItem / AsmrOneVaItem`。`CloudCatalogController` 新增 `CloudExploreFacetsState` 与 `loadExploreFacets()`（一次拉三类并缓存），`CloudExploreState` 增加 `ascending / tagId / circleId / vaId` 及显示名，`openExplore` / `loadMoreExplore` 透传排序方向与分类；排序新增「价格」(`price`)，kikoeru 所有排序都按 `asc/desc` 请求，`random` 仍使用 `desc`。
- **云端探索 UI**：`LibraryScreen.ProjectList` 的云端折叠区 kikoeru 来源下新增「升序 ↑ / 降序 ↓」chip、社团 / 声优 / 标签分类 chip 与 `KikoeruFacetPicker` 弹窗（按作品数降序、可按名称搜索、支持不限分类与重试），以及 kikoeru 账号登录行（未登录显示「登录」打开复用的 `AsmrLoginDialog`，已登录显示账号名、收藏同步数与「刷新」）；`MainViewModel` 暴露 `cloudExploreFacets` / `loadCloudExploreFacets` 并扩展 `openCloudExplore`。
- **品牌统一**：`asmr.one` 的用户可见文案统一改为 `kikoeru`（来源 chip、首页/详情/收藏/播放页/下载通知/设置/引导、错误与提示、`LibraryOrigin` / `MediaSourceTag` 标签、隐私条款文案）；保留 API 域名 `api.asmr.one` / `www.asmr.one`、内部 key `remote:asmr:`、`CloudSource.ASMR_ONE`、`asmrone` 路由键与备份 source `"asmr.one"` 不变，保持旧数据兼容。
- **首页书签区**：`HomeScreen` 在「继续收听」卡下方新增书签区，展示按创建时间倒序的最近 3 条书签（时间点徽标、作品/曲目名、标签与备注/台本句摘要），点击调用 `vm.openBookmark(bm)` 继续播放；「查看全部」打开 `BookmarksPanel`；无书签时显示引导卡；`BookmarksPanel.clockOf` 改为 `internal` 复用。
- 验证：`testReleaseUnitTest` 814 tests / 0 fail（新增分类接口解析、facet 路径编码、控制器按分类+升序请求、关键词+价格升序请求用例）；`assembleDebug` 通过；`check_ui_tokens.py` 与 `check_a11y.py` 通过。真机本轮被 PIN 锁屏拦住，未做 UI 点击验证。

### 2026-12-27 凌晨：云端探索筛选收口 / 清理重复页面
- **云端筛选集成**：`LibraryScreen` 云端探索控制区不再平铺排序 chip、有字幕、升降序、社团/声优/标签三行分类；改为「来源（DLsite / kikoeru）+ 排序 ▾（当前排序+方向）+ 筛选 N」一行，对齐曲库筛选交互。排序点开 `AppBottomSheet`（排序方式 FlowRow + kikoeru 升序/降序）；筛选点开 `CloudExploreFilterSheet` 底部弹层，顶部横向分区 chip（条件 / 社团 / 声优 / 标签，激活项带 ●），分区内为可搜索、按作品数降序的下拉列表（含重试与清除筛选）。生效筛选在控制行以独立 chip 展示，点一下只撤一条，另有「清除筛选」。kikoeru 账号行压缩为单行（已登录显示账号+收藏数+刷新）。
- **移除重复的独立「在线作品」页**：删除 `CloudOnlineLibraryScreen.kt`（与融合进曲库搜索的云端探索重复，且用 M3 `FilterChip`、排序项少、无分类/登录）；曲库顶栏云图标改为打开曲库搜索页并展开 kikoeru 云端探索（`seedSourceTab = 3`），与首页「更多」同一落点。
- **收藏页统一**：`CloudFavoritesScreen` 标题由「云端收藏」改为「收藏」（与首页入口一致），页内 Tab、歌单、文件夹、只看折扣 chip 从 M3 `FilterChip` 统一为 `AsmrFilterChip`。
- **首页云端发现去重**：「热门 / 新作·高分·有字幕」两个都只做跳转的 TextAction 合并为一个状态说明 + 单个「浏览全部 · 筛选分类 / 排序筛选」入口。
- 验证：`testReleaseUnitTest` 814 tests / 0 fail；`assembleDebug` 通过；UI 令牌与无障碍门禁通过（a11y 扫描 190 文件）。按用户要求本轮不推送。

### 2026-12-27 凌晨：DLsite 已购云端列表已下载提示 / 防重复下载
- **已下载判定统一**：`DlsiteController.isDownloaded(code)` 统一判定「本机已有」——本地曲库项目命中编号（含 `codeByTitle` 按标题识别映射）或下载台账里文件仍在磁盘（压缩包已下未解压也算）；`missingPurchases()` 的本地区配同步纳入按标题识别项目。
- **云端探索 DLsite 结果行**：`LibraryScreen.ProjectList` 预先算好本地编号→项目路径映射与 `downloadedDlsiteCodes`；已下载作品显示「已下载」标签，操作位变为「打开本地」（直接打开本地作品详情），台账已下但未解压显示禁用态「已下载」，不再出现可点的「下载」；仅已购未下才显示「下载」。
- **下载入口兜底**：`MainViewModel.downloadDlsiteOwned` 在本机已有该作品时直接提示「本地已有该作品（编号），无需重复下载」并返回，避免其它入口重复下载。
- 验证：`testReleaseUnitTest` 814 tests / 0 fail；`assembleDebug` 通过；UI 令牌与无障碍门禁通过。按用户要求暂不推送。

### 尚未完成 / 下一步优先
1. 在线收藏区真机下载完成链路（asmr.one 直接下载 → 自动消失并变成本地作品；DLsite zip 自动解压 → 本地作品）尚未在真机点过，需在方便时用一部小体量作品复核。
2. asmr.one 正式账号写操作未在真实账号执行（请求体/回滚/退出隔离由单测覆盖）；DLsite 收藏多页/多文件夹与带真实字幕作品待账号数据复核（当前有 fixture/开源 fixture 覆盖）。
3. 发布 beta 时按 AGENTS.md：走预发布通道、不动 `version.json`、先 `extract_changelog --check` / `sync_changelog --check`。

### 本机设备 / 环境备忘
- 手机 `HBX4C19B28008294`（Android 12）当前装的是最新 debug 包（`com.kiite.player` 2.6.3/113，与发布同签名，保留原数据），应用内 DLsite 已登录。
- 曾经的 USB 反向代理（PC 侧 FlClash `127.0.0.1:7890`；`adb reverse tcp:17890 tcp:7890`；设备 `settings put global http_proxy 127.0.0.1:17890`）已于 2026-12-29 撤销：手机恢复直连 Wi-Fi。若手机再出现「连上 Wi-Fi 但没网」，先查 `adb shell settings get global http_proxy` 是否为 `127.0.0.1:17890` 残留（`adb reverse` 隧道丢失后代理还在就会 ERR_PROXY_CONNECTION_FAILED），清理：`adb shell settings delete global http_proxy; adb shell settings delete global global_http_proxy_host; adb shell settings delete global global_http_proxy_port; adb reverse --remove-all`。
- 构建环境：`JAVA_HOME=D:/android-dev/jdk/jdk-17.0.20.1+1`、`ANDROID_HOME=D:/android-dev/sdk`、`GRADLE_USER_HOME=D:/android-dev/gradle-home`、git 在 `D:/android-dev/git/ucrt64/bin`（PATH 需手动加）。本地探针脚本在仓库 `.tmp/cloud_probe.py`、`.tmp/cdp.py`（已 gitignore）。

## AI 字幕 P2 增强批次（2026-12-30，已装真机）

- **术语表与文风**：新增 `ai/translate/Glossary.kt`（`Glossary.parse/formatLines/toJson/fromJson/toCsv/fromCsv/parseImported/hash` 与 `MtStyles`）；`AppSettings` 新增 `aiAsrHotwords` / `aiMtStyle` / `aiGlossary` 三键（DataStore + `overwriteAll` 备份恢复映射）；`AiTaskController` 构建 `MtOptions(glossary, style)` 并在本地 Hy-MT3 与云端翻译都注入，翻译元数据写入 `glossaryHash`；设置页新增「术语表与文风」卡片（文风 chips、多行 `原文=译法` 编辑、保存、SAF 导入 JSON/CSV、导出 JSON/CSV，JSON/CSV 均支持双引号转义）。
- **Qwen3-ASR-0.6B 可选高精度包**：`ai_models_catalog.json` 新增 `qwen3-asr-0.6b-int8-20260325`（6 文件、987,015,347 B、HF `csukuangfj2/…` @ `68818b23…`，Apache-2.0，新许可资产 `licenses/Qwen3-ASR-0.6B-Apache-2.0.txt`，`recommended=false`，依赖 `silero-vad`）；`AsrConfig` 新增 `engine`（`sensevoice`/`qwen3`）与 `hotwords`；`SherpaAsrEngine` 支持 `OfflineQwen3AsrModelConfig`（tokenizer 目录、`hotwords` 逗号分隔，无词时间戳时按 VAD 段边界定时）；模型管理自动按 6 文件下载/导入，`AiModelManager.importFile` 修复嵌套路径（`tokenizer/…`）父目录创建；设置页「本地识别」新增默认识别模型 chips 与识别热词输入（留空自动使用术语表原文）。
- **逐句编辑译文**：新增 `data/ai/AiTranslationEditor.kt`（非空译文 → `done + userEdited=true`；清空 → 未翻译；重翻默认保护）；`AiTaskController.saveEditedDoc`、`MainViewModel.aiEditTranslation`；新增 `ui/AiTranslationEditorDialog.kt`，播放页台本详情 AI 区新增「编辑译文…」。
- **设为人工台本 / 删除 AI 字幕**：`MainViewModel.aiSetAsHumanScript()` 把当前 AI 稿导出为 `<曲名>.ai.srt` 到曲目所在目录（重名自动加序号，不覆盖原文件）并通过 `assignScript` 显式写 ManualLinks（清除该曲 `KEY_AI` 锁定）；`aiDeleteCurrentDoc()` 删文档/派生 SRT/断点与来源偏好，正在显示 AI 稿时回到原台本；AI 区新增「设为人工台本…」「删除 AI 字幕…」二次确认。
- **云端 API 预设与测试连接**：设置页新增 DeepSeek / 通义千问 / 硅基流动 / OpenRouter / OpenAI / 本机 Ollama 预设 chips；新增「测试连接」按钮（用表单 Base URL/模型/Key 发 1 句固定日译中，走与真实翻译相同的 `CloudHttpGate` 网络模式与 2 MB 上限，显示延迟/示例译文或错误原因，`AiTaskController.testCloudConnection` + `AiCloudTestResult`）。
- **单测**：新增 `GlossaryTest`（7）、`AiTranslationEditorTest`（3）、`AiModelCatalogTest.bundledCatalogIncludesOptionalQwen3Asr`；全量 `:app:testDebugUnitTest :app:testReleaseUnitTest` 通过（1003+ tests）。
- **文档**：`docs/USER-GUIDE.md` 同步 Qwen3 可选包、模型选择/热词、术语表与文风、编辑译文、设为人工台本、删除 AI 字幕、云端预设与测试连接；`docs/P0-ai-subtitle-baseline.md` 回填 Qwen3 六文件哈希已采集。
- **真机**：本轮连接设备为 `38475b8d`（型号 `2510DRK44C`，Android 17 / API 37，SoC `sun`，arm64-v8a，已装 release 签名包）；`assembleRelease -PrequireReleaseSigning=true` 生成 `com.kiite.player-2.6.5.apk`（62,337,849 B，证书 SHA-256 `0261c2ee…5500` 核对一致），`adb install -r` 成功并启动无崩溃（首页数据保留）。未改版本号与 `version.json`。
- **仍未做**：左右耳分声道识别（P2-WP4）、备份/换机后按曲目重新匹配 AI 稿（P2-WP5 联调）、ASMR 专项测试集（缺授权音频素材）、Qwen3-ASR 真机推理验收（模型未安装到真机，需用户下载/导入后验证）、Android 15+ dataSync 6 小时窗口实测（本轮设备 API 37 可补验）。

## 2026-12-30 深夜：跨页跳转弹动 / 设置子页主题与留白修复（2.6.6-beta5）

- **一级页 Pager 的 bringIntoView 边界**：`AppRoot` 给每个一级页内容包 `PageBringIntoViewBoundary`（`BringIntoViewResponder`，向父级返回 `Rect.Zero` 且自身不滚动），页面内滚动容器仍先按自身方向处理；修掉「云端点 DLsite 已购 → 切曲库并自动打开搜索页 → 输入框自动聚焦的 bringIntoView 把正在横滑的 Pager 拽向邻页再弹回」（真机轨迹：`animateScrollToPage` 被 `MutationInterruptedException` 打断后偏移 `-0.44 ↔ +0.44` 往返）。`LaunchedEffect(tab)` 另加兜底：动画被非取消异常打断时 `scrollToPage(target)` 直接落位（不吞 `CancellationException`）。
- **设置覆盖层主题与留白**：`AppRoot` 中 `settingsAiRequest || downloadFocus` 覆盖层补 `AsmrMiuixTheme`、背景 `colorScheme.background`，并覆盖 `LocalBottomBarInset = navBarsInset + Spacing.sm`、`LocalTopBarMetrics.bar = Spacing.sm`；修掉深色下从作品页/云端打开的设置子页「白卡片 + 浅色字」，以及下载管理为被盖住的主界面导航栏预留高度导致「解压并入库」下方大片空白。
- **高级设置就地展开**：`AiSubtitleSettingsPage` 把「识别热词 / 术语表与文风 / 网络连接模式」三张卡移到「高级设置」开关卡片正下方，由 `if (advanced)` 统一控制，不再散落在「本地识别 / 云端 API」之后两三屏的位置。
- 真机 `38475b8d`（Android 17 / API 37）验证：云端页点「DLsite 已购作品」正确落到搜索页且键盘按预期弹出、连续截帧无往返；点「云端发现」稳定进入；从云端下载图标进入下载管理覆盖层为深色卡片、主按钮贴近手势条、无大片留白；设置 → 通用 → 字幕与 AI 点开「高级设置」后当前屏立即出现「高级设置 · 识别热词 / 术语表与文风」。UI 令牌、无障碍、`check_version.py`、`extract_changelog.py`/`sync_changelog.py --check` 通过。
- 术语表说明（答复用户）：翻译时只把本批命中的「原文=译法」作为强制译法注入本地 Hy-MT3 与云端提示词（`Glossary.kt` / `TranslationPrompts.kt`），同时作为 Qwen3-ASR 识别热词的留空默认值；改术语表或文风后需重新翻译才生效，手动编辑过的译文默认受保护；可 JSON/CSV 导入导出。

## 2026-12-31：2.6.6-beta6（作品页 AI 翻译多选 / 新图标与冰青主题 / 仓库介绍与 Windows 预告）

- **作品页 AI 多选**：`WorkScriptActions.kt` 的「选择音轨处理」弹层改为多选（`WorkScriptBatch.kt` 纯逻辑：仅未完成、无报错、非忙碌的音轨可勾选；支持全选可处理 / 清空），确认后按翻译 / 识别 / 混合给出文案并调用 `MainViewModel.processScripts` 逐首入串行队列；缺模型或未配置云端时先进入依赖确认并一次下载 / 处理所选。新增 `WorkScriptBatchTest`。
- **图标与主题**：以新看板娘头像重生成 mdpi–xxxhdpi 的 `ic_launcher` / `ic_launcher_round` / `ic_launcher_foreground`、应用内 `kiite_logo.png` 与 `docs/promo/icon-2.6.6.png`；`colors.xml` 图标底色改白。`Theme.kt` 默认 EDITORIAL 皮肤改冰青配色（浅色 primary `#3A7A92`、深色 `#8AD6E8`，浅色背景 `#F0F5F8`、深色 `#070E14`），看板娘强调色同步，背景渐变换冷色。
- **仓库介绍 / 海报**：README 首屏重写并新增「为什么选 Kiite Player」「Windows 版即将上线」（明确 V1 边界与暂未开放下载）；海报 `docs/promo/banner-2.6.6.png`（html 源同目录）；GitHub 仓库 description / topics 已同步（新增 windows / desktop / compose-desktop / ai-translation / subtitles）。
- **发布验收**：`check_version.py v2.6.6-beta6 --release`、`extract_changelog.py --check`、`sync_changelog.py --check`、UI 令牌、无障碍检查通过；`:app:testReleaseUnitTest :app:assembleRelease -PrequireReleaseSigning=true` 通过，产物 `com.kiite.player-2.6.6-beta6.apk`（证书 `0261c2ee…5500`）。`version.json` 未动（beta 通道）。
- **合并**：将本地未合并的 Windows 分支（feat/windows-v1，M0–M4）与工作区既有 UI 调整一并合入 main 后推送测试版标签。
