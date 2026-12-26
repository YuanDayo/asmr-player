# Kiite 问题修复与 AI 能力接入计划书

> 日期：2026-12-26
> 当前基线：`2.6.3-beta8`（`appVersionCode = 110`）
> 范围：
> 1. 桌面歌词在无底板模式下文字看不清（现在是黑字 + 外围变暗）
> 2. 作品文件夹无封面时，详情页查看封面手势失效并把操作按钮弄消失
> 3. R18 隐藏默认改为关闭；下载到 R18 作品后没有「已屏蔽 R18 作品」提示
> 4. 视频全屏底部「退出全屏」按钮过大占画面；侧滑返回失效
> 5. GitHub 开源 AI 翻译 / AI 字幕项目能否接入 Kiite
>
> 本文只给方案与验收口径，不改代码；实施时按 `AGENTS.md` 的默认预发布通道推进。

---

## 0. 优先级总览

| 编号 | 事项 | 结论 | 优先级 |
|---|---|---|---|
| 1 | 桌面歌词白字描边 + 字号自适应 | 仅歌词模式固定「白字 + 深色描边 + 轻阴影」，不再跟随浅色主题变黑；字号自动收缩避免截断 | P0 |
| 2 | 详情页无封面手势 | 根因是 `revealConnection` 未判断封面是否存在，空封面时仍消费下拉并让 `heroOverlayAlpha` 降到 0 | P0 |
| 3 | R18 默认与提示 | 默认值由 `true` 改 `false`；下载完成且确实被隐藏时补一条可操作提示 | P0 |
| 4 | 视频全屏退出与侧滑 | 去掉占整行的底部按钮，改紧凑图标并随控制条自动隐藏；侧滑事件在容器层拦截 | P1 |
| 5 | AI 翻译 / AI 字幕 | 可行：离线优先评估 `sherpa-onnx`（ASR + VAD + 新 Android MT demo）；在线翻译用 OpenAI 兼容接口；分三期落地 | P1 研究 / P2 实施 |

建议先交付 1–4 的修复批次（用户可立即感知、改动集中），AI 能力单独立项、单独排期。

---

## 1. 桌面歌词：白字外围调暗 + 字号自适应

### 1.1 现状与根因

文件：`app/src/main/java/com/kiite/player/playback/LyricOverlay.kt`

- `lyricsOnly`（「只显示歌词」）默认就是开启的：`SettingsStore.kt:72` `lyricLyricsOnly = true`。
- `applyChrome()`（约 293–310 行）在 `lyricsOnly` 时把底板 `frameView.background` 设为 `null`，只给文字加阴影：
  - 阴影半径 `dp(6)`，阴影色在浅色主题下是 `0x66000000`（40% 黑）。
- 文字颜色由 `textPrimaryColor()` / `textSecondaryColor()` / `textFaintColor()`（527–531 行）按 `darkTheme` 决定：
  - 浅色主题：主句 `0xFF1B1C1E`（近黑），次句 `0x991B1C1E`，上一句 `0x661B1C1E`。
- 结果：**浅色主题 + 只显示歌词 = 黑字 + 外围黑影、没有底板**。放到深色桌面/壁纸上，字和影都暗，几乎看不清。这正是用户描述的「字是黑的，外围也变暗处理了」。
- 字号方面：`sizeScale()` 只按窗口宽度缩放，`applyTextScale()` / `applyTextMetrics()` 只做限行与省略号截断，不按当前句子长度自动收缩，长句会直接被截断。

### 1.2 方案

#### A. 配色：仅歌词模式固定高对比「白字 + 深色描边」

- `lyricsOnly == true` 时不再跟随 App 深浅主题取黑色系文字，改为：
  - 主句：纯白 `#FFFFFFFF`；
  - 下一句：白色约 85% 不透明度；
  - 上一句：白色约 55% 不透明度；
  - 三行统一加**深色描边**（`#E6000000` 左右）+ 轻阴影，保证在浅色、深色、花哨壁纸上都能读出轮廓。
- 实现方式：新增一个私有 `OutlinedTextView`（继承 `android.widget.TextView`，放在 `LyricOverlay.kt` 内），重写 `onDraw`：
  1. 先用 `Paint.Style.STROKE` + 深色描边宽度（按字号动态取 `max(1.5dp, textSize * 0.08f)`，约 2–3dp）画一遍轮廓；
  2. 再用正常 `FILL` 画白色文字；
  3. 保留较轻的 `setShadowLayer`（半径 3–4dp、黑色）增强边缘，避免描边在低分辨率屏幕上发虚。
- 卡片模式（`lyricsOnly == false`，有渐变底板）继续使用现有的主题文字色与底板，不动其观感。
- 可选（P2，不在首期）：`MediaProjection` 截屏取色后自动切换白/黑字。该方案需要录屏权限、前台服务与隐私提示，耗电且打扰，首期不做。

#### B. 字号：长句自动收缩，短句恢复

- 在 `applyTextScale()` / `applyTextMetrics()` 之外新增 `fitCurrentLine()`：
  - 以 `effectiveScale()` 计算出的字号为上限；
  - 用 `Paint.measureText()` 或 `TextView` 实际排版结果估算当前句在可用宽高内是否放得下（考虑 `maxLines` 与行高）；
  - 放不下时按 5% 步长向下收缩，下限约 `0.72 × effectiveScale`；仍放不下才交给现有省略号截断；
  - 换句、改窗口尺寸、改手动字号时重算；短句恢复到正常字号。
- 不自动放大（避免短句忽大忽小造成跳动）。字号变化只影响当前句与相邻行，不重建视图。
- `applyChrome()` / `applyAppearance()` 在切换主题或「只显示歌词」时同步刷新文字色、描边与行高。

### 1.3 改动文件

| 文件 | 改动 |
|---|---|
| `app/src/main/java/com/kiite/player/playback/LyricOverlay.kt` | 新增 `OutlinedTextView`；`applyChrome` / `applyAppearance` / 颜色函数区分「仅歌词」与「卡片」；新增 `fitCurrentLine()` 与字号收缩逻辑 |
| `app/src/main/java/com/kiite/player/playback/LyricOverlay.kt`（`buildExpanded`） | `textCurrent` / `textNext` / `textPrev` 改用 `OutlinedTextView`；描边和阴影参数在 `applyChrome` 统一设置 |

### 1.4 验收

1. 浅色主题 + 只显示歌词：白字 + 深色描边，在浅色壁纸、深色壁纸、彩色壁纸上均清晰可读；不再是黑字。
2. 深色主题 + 只显示歌词：保持白字描边，观感一致。
3. 关闭「只显示歌词」：恢复主题卡片样式，文字与底板对比正常。
4. 超长当前句：字号自动缩小到能完整显示（或达到下限才省略）；换回短句后字号恢复。
5. 调整窗口大小 / A− / A+ / 切换主题 / 收起再展开：不崩、不重叠、不切半行。
6. `python scripts/check_ui_tokens.py` 无新增违规（此文件是传统 View，不涉及 Compose 页面令牌，但仍保持常量命名）。

---

## 2. 详情页无封面时手势误伤操作按钮

### 2.1 现状与根因

文件：`app/src/main/java/com/kiite/player/ui/LibraryScreen.kt`

- 详情页顶部「下拉看头图」通过 `revealConnection`（约 3148–3167 行）挂在 `LazyColumn` 上（3489–3492 行）。
- 该连接**没有判断当前作品有没有封面**：只要列表在顶部且向下拖，就把位移累加进 `coverPull`，并消费事件。
- 头图覆盖层透明度：`heroOverlayAlpha = (1f - coverPull * 1.6f).coerceIn(0f, 1f)`（3570 行）。它同时作用于头图渐变、标题、元信息胶囊，以及左上返回 / 右上「更多」按钮（3571–3684 行）。
- 但全屏覆盖层 `CoverReveal` 的渲染条件是：
  `revealCoverPath != null && (coverPull > 0f || coverOpen)`（4063 行）。
- 因此无封面（`heroCoverPath == null`，同时也没有 DLsite 封面 / 自选封面）时：
  1. 下拉仍被连接消费，`coverPull` 变大；
  2. `heroOverlayAlpha` 降到 0，标题、返回、更多等操作按钮淡出消失；
  3. 因为 `revealCoverPath == null`，`CoverReveal` 不出现，什么也看不到；
  4. `onPreFling` 还会 `settleCover` 并可能把 `coverOpen` 置为 `true`，进一步通知外层隐藏底栏/迷你条。
- 同时无封面头图区只画占位首字，`clickable(enabled = heroCover != null)` 也被禁用，用户没有「补封面」的直接入口。

### 2.2 方案

1. **把「有没有封面」作为整套手势的总开关**：
   - 计算 `hasRevealCover = heroCoverPath != null`；
   - `revealConnection` 的 `onPreScroll` 在 `!hasRevealCover` 时直接返回 `Offset.Zero`，不消费、不更新 `coverPull`；
   - `onPreFling` 在 `!hasRevealCover || coverPull <= 0f` 时返回 `Velocity.Zero`；
   - `heroOverlayAlpha = if (hasRevealCover) (1f - coverPull * 1.6f).coerceIn(0f, 1f) else 1f`；
   - `CoverReveal` 的显示条件改为基于 `hasRevealCover`（而不只是 `revealCoverPath != null` 的局部变量）。
2. **状态复位**：`project.path` 变化、封面从有到无（如清除自选封面/更换头图）时，把 `coverPull = 0f`、`coverOpen = false` 复位，并调用 `onOverlayChange(false)`，避免外层底栏继续被隐藏。
3. **无封面时保留操作入口**：
   - 无封面占位区可点击 → 打开现有 `coverMenu`（「从相册选一张 / 重新抓取 DLsite 封面」），并显示轻量提示（如「添加封面」小字或图标）；
   - 返回/更多按钮不再因下拉淡出；它们位于头图内，正常上滑列表时随页面滚动即可，不再出现「无端消失」。
4. **有封面行为不变**：顶部下拉继续连续放大到全屏、松手吸合；全屏状态下滑/上滑收起；覆盖层打开时隐藏底栏/迷你条的逻辑保持。
5. 说明：当前实现里「查看封面」是顶部**下拉**手势（用户描述为「上滑」）。本次按现有交互方向修复；若要把触发方向正式改为上滑，需要单独调整手势语义并更新 `docs/UI-SPEC.md`，不在本次混改。

### 2.3 改动文件

| 文件 | 改动 |
|---|---|
| `app/src/main/java/com/kiite/player/ui/LibraryScreen.kt` | `revealConnection` / `settleCover` / `heroOverlayAlpha` / `CoverReveal` 条件以 `heroCoverPath != null` 为门控；封面变化时复位 `coverPull`/`coverOpen`；无封面占位区点击打开 `coverMenu` |

### 2.4 验收

1. 有封面作品：顶部下拉连续放大到全屏，操作按钮按原设计渐隐；松手吸合/回弹正常；全屏可收起。
2. 无封面作品（文件夹无图、无 DLsite 封面、无自选图）：顶部下拉不消费手势、不淡出返回/更多/标题，不隐藏底栏；列表正常回弹/滚动。
3. 无封面作品点击占位区：能打开换头图菜单并成功选图/抓取封面；补上封面后下拉查看头图立即可用。
4. 有 DLsite 封面但文件夹内无封面图：仍按下拉查看头图正常（因为 `heroCoverPath` 非空）。
5. 切换作品、清除自选封面、重抓封面失败等边界：`coverPull` 与 `coverOpen` 复位，无残留遮罩/隐藏底栏。

---

## 3. R18 隐藏默认关闭 + 下载被屏蔽提示

### 3.1 现状与根因

- `app/src/main/java/com/kiite/player/data/SettingsStore.kt:74`：
  `val hideR18: Boolean = true`；
  `fromMap`（275 行）：`hideR18 = p[Keys.HIDE_R18] ?: true`。
- DataStore 只在调用 `setHideR18` 时写单个键（387 行），读取不到时走默认值。
- 下载链路：
  - asmr.one：下载状态在 `MainViewModel.kt:3270–3315` 收集，结束时 `library.rescan()`；
  - DLsite：`MainViewModel.kt:3317–3345` 收集完成状态并 `library.rescan()`；
  - 两条链路都没有在「下载完成后作品因 R18 隐藏被过滤」时发提示。现有 R18 提示只在 `DlsiteController.fetchOne` 识别到 R18 且隐藏开启时发（约 387–400 行），且针对「识别」而非「下载完成」。
- 当前首次安装后默认隐藏 R18：用户下载一个 R18 作品 → 扫描入库 → 列表看不到 → 只有静默消失，没有「已屏蔽 R18 作品」提示。

### 3.2 方案

#### A. 默认值改为关闭

- `SettingsStore.kt`：
  - `AppSettings.hideR18` 默认 `false`；
  - `fromMap` 中 `p[Keys.HIDE_R18] ?: false`。
- 影响：
  - 新安装、从未手动改过该开关的用户：默认显示 R18 作品（不再隐藏）；
  - 已显式保存 `hide_r18 = true` 的老用户：保持其选择，不强行翻回；
  - 恢复备份时仍按备份里的 `hideR18` 值写入（`overwriteAll` 已处理），老备份缺省值通过反序列化默认 `false`。
- 同步检查 `docs/CHANGELOG.md` 历史文案不回头改旧版本，只在新版本「调整」中写用户可见变化。

#### B. 下载完成后补「已屏蔽 R18 作品」提示

触发条件：**下载完成（DLsite / asmr.one）→ 扫描入库 → 新作品分级为 R18 → 当前 `hideR18 == true` → 该作品被过滤**。

1. 在 `MainViewModel` 的下载完成收集分支中，记录下载前曲库项目路径集合（或直接使用下载结果里的 `savedDir` / `savedPaths` 父目录）；
2. `library.rescan()` 完成后（需要给 `rescan` 增加完成回调，或在扫描完成流上重新比对），找出本次新增/命中的作品；
3. 对每个新作品用现有唯一判定 `vm.shouldHideR18(project)`（内部走 `ratingOf` + `hidesR18`）判断；为真时发一条可操作提示，复用 `UndoRequest` / Snackbar 通道（`AppRoot.emitUndo` 已支持自定义动作文案）：
   - 文案示例：`已屏蔽 R18 作品「<标题>」`；
   - 动作：`暂时显示`（调用现有 `revealHiddenR18(project)`，仅本次运行有效，不落盘）；
   - 可选：点击提示或设置入口跳转「设置 → 曲库与扫描 → 内容显示 → 隐藏 R18」。
4. **异步元数据**：DLsite 下载通常自带编号，扫描后可能先拿不到 `ratingOf` 的 R18 结果（要等 DLsite 元数据补抓）。需要同时挂：
   - 扫描完成时先判定一次（已有手动分级 / 本地元数据）；
   - DLsite 元数据合并/识别完成后再次判定；用「本次下载会话 + 作品键」去重，避免重复弹；
   - 与现有 `DlsiteController.fetchOne` 的「已识别为成人作品」提示共用幂等键，短时间不重复提示。
5. **asmr.one 来源**：`AsmrOneWork.ageCategoryString` 已有成人分类字段，但当前下载落盘没有把它写进 `ProjectEntry/WorkMeta` 的分级链路。方案：
   - 在下载任务/完成回调中把来源侧的 R18 标记带入库，或在扫描完成后按编号/目录反查 asmr.one 任务记录；
   - 至少保证「下载完成弹提示」的判定能识别该标记；是否把它持久化为手动分级，单独评估（避免改变用户已有的识别口径）。
6. **不弹的情况**：
   - `hideR18 == false`：不弹任何「已屏蔽」提示；
   - 作品不是 R18，或未被隐藏：不弹；
   - 用户已点过「暂时显示」：不再重复提示。
7. **「初次使用」处理**：新装后首次下载且确实被屏蔽时，按上述逻辑必然提示一次；不额外做启动引导弹窗，避免和首启引导/更新弹窗叠加。若默认关闭已生效，普通新用户不会看到这条提示；只有主动开启隐藏或沿用旧设置的用户才会看到。

### 3.3 改动文件

| 文件 | 改动 |
|---|---|
| `app/src/main/java/com/kiite/player/data/SettingsStore.kt` | `hideR18` 默认值与 `fromMap` 缺省值改为 `false` |
| `app/src/main/java/com/kiite/player/ui/MainViewModel.kt` | 下载完成后的「新作品扫描结果 → 被隐藏判定 → Snackbar」逻辑；去重状态 |
| `app/src/main/java/com/kiite/player/domain/AsmrOneController.kt` / `AsmrOneDownloads.kt` | 下载完成事件携带作品 R18 标记（或保存映射供扫描后判定） |
| `app/src/main/java/com/kiite/player/domain/LibraryController.kt` | 如现有 `rescan()` 无完成回调，补充扫描完成通知/回调 |
| `app/src/main/java/com/kiite/player/domain/DlsiteController.kt` | 元数据补抓完成后的通知去重配合（已有 `fetchOne` R18 提示通道） |

### 3.4 验收

1. 全新安装（清数据）→ 设置中「隐藏 R18」为关闭；曲库默认能看到 R18 作品。
2. 全新安装 → 开启「隐藏 R18」→ 从 asmr.one 或 DLsite 下载 R18 作品 → 下载完成、扫描结束后出现 `已屏蔽 R18 作品「…」` 提示，带「暂时显示」；点击后作品在本进程中可见，重启后仍隐藏。
3. 保持「隐藏 R18」关闭 → 下载 R18 作品 → 正常显示，不出现任何「已屏蔽」提示。
4. 老用户已有 `hide_r18 = true`：升级后保持开启并仍按原逻辑隐藏。
5. 下载非 R18 作品、下载失败/取消：无多余提示；同一作品不重复弹两次。

---

## 4. 视频全屏：收起底部大按钮 + 恢复侧滑返回

### 4.1 现状与根因

文件：`app/src/main/java/com/kiite/player/ui/PlayerScreen.kt`

- 全屏分支在 693–764 行：
  - 外层 `Column`，`Box(weight = 1f)` 放 `PlayerView`，下面单独一行（753–761 行）放 `TextButton("退出全屏")`；
  - 这一行永远存在，占用视频高度，且文字按钮视觉上很醒目 → 用户觉得「按钮太大影响观看」。
- 侧滑返回在 `installVideoGestures()`（3871–3966 行）里：
  - 通过 `PlayerView.setOnTouchListener` + `GestureDetector.onScroll` 判定「从左右 8% 边缘起手、横向位移 ≥ 宽度的 15%、横向明显大于纵向」；
  - 但全屏里 `PlayerView` 设置了 `useController = true; showController()`，`PlayerControlView` 是 `PlayerView` 的子视图，触摸事件会先被子视图消费，导致 `PlayerView` 的 `OnTouchListener` 经常收不到完整的 onScroll → 侧滑失效；
  - 15% 屏宽在 6.7 寸横屏手机上约 300–400px，触发距离偏长；且没有区分「从左边缘向右滑」与「从右边缘向左滑」，边缘判定偏宽；
  - 全屏 `BackHandler` 已存在（696 行），系统返回键/系统手势返回本应可用，但在沉浸式隐藏系统栏 + 控制器拦截/部分机型手势导航下，用户实际只能点底部按钮。
- `VideoOsdState` 已用于在视频画面之上显示手势反馈，说明同窗口叠层在目标设备上可行；但现有代码注释提到 SurfaceView 与 Compose 叠层的层级问题，实施时需真机确认。

### 4.2 方案

#### A. 退出入口改为紧凑图标，自动隐藏

1. 删除底部固定 `Row`（`TextButton("退出全屏")`），让视频 `Box` 占满全屏高度。
2. 在视频画面左上角（或右上角，避开播放器控制条）叠加一个小型圆形图标按钮：
   - 图标用「退出全屏 / 返回」图标（`Icons.Default.FullscreenExit` 或 `ArrowBack`）；
   - 视觉尺寸约 36–40dp，触控热区保持 ≥ 48dp；
   - 半透明深色圆底 + 白色图标，和播放器控制条风格一致；
   - 随 `PlayerView` 控制条一起显示/隐藏（点击画面唤出，约 3 秒后自动淡出；`PlayerControlView` 可设较短超时），不再常驻遮挡。
3. 若真机发现 SurfaceView 遮挡该 Compose 叠层：
   - 方案 1：把退出图标放进 Media3 `PlayerControlView` 的自定义 controller 布局（`setControllerLayoutId`）；
   - 方案 2：把 `PlayerView` 的视频输出改为 `TextureView`（自定义布局设置 `surface_type="texture_view"`），再叠加 Compose 控件。
   优先方案 1，改动小且不动解码/渲染路径。

#### B. 侧滑返回可靠触发

1. **事件拦截上移**：不再依赖 `PlayerView` 自己的 `OnTouchListener`，改为在包住 `PlayerView` 的容器层（自定义 `FrameLayout` 子类，或 `AndroidView` 外层 Box 的 `pointerInput`）监听 `ACTION_DOWN` → `ACTION_MOVE` → `ACTION_UP`：
   - 容器在 `dispatchTouchEvent` 里先判断是否边缘起手的横向拖动；
   - 一旦判定为侧滑返回，消费后续事件并触发 `onEdgeBack()`，不再传给 `PlayerControlView` 造成误触/进度拖动；
   - 非边缘 / 非横向滑动原样放行给 `PlayerView` 的控制条、单击显示/隐藏、音量/亮度手势。
2. **方向与阈值**：
   - 左边缘（x ≤ max(24dp, 8% 宽)）只认向右滑；右边缘只认向左滑；
   - 横向位移门槛降到约 8% 屏宽或 64dp（取较大者），且 `|dx| > |dy| * 1.5`；
   - 水平速度达到 fling 阈值时立即触发，不必等滑到很长；
   - 触发后与现有 `BackHandler` 统一调用 `vm.setVideoFullscreen(false)`，恢复竖屏与系统栏。
3. **系统返回保持**：`BackHandler(enabled = true)`（696 行）保留，系统三键/手势返回都能退出全屏；同时避免进入全屏时系统栏隐藏导致首次边缘滑动被系统吞掉（`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` 保留）。
4. 给 `PlayerControlView` 设置 `controllerShowTimeoutMs`（约 3000ms），退出图标跟随控制器可见性；播放时控制条自动消失，不挡画面。

### 4.3 改动文件

| 文件 | 改动 |
|---|---|
| `app/src/main/java/com/kiite/player/ui/PlayerScreen.kt` | 全屏布局去掉底部 Row；新增紧凑退出图标与自动隐藏；`installVideoGestures` 的侧滑判定迁移/接入容器层拦截；参数与阈值调整 |

### 4.4 验收

1. 进入视频全屏：画面铺满，底部不再有「退出全屏」大按钮；左上/右上小图标随控制条自动隐藏。
2. 点击画面唤出控制条时退出图标可见；等待约 3 秒后一并隐藏；再次点击画面恢复。
3. 点击退出图标正常退出全屏并恢复竖屏与系统栏。
4. 从屏幕左边缘向右滑、右边缘向左滑均可退出全屏；从屏幕中间横向滑不误退（仍是进度/控制器行为）。
5. 系统返回键与系统手势返回都能退出全屏。
6. 音量/亮度手势、双击快进快退、长按 2× 倍速、拖进度条在全屏内仍正常，且不误触发退出。
7. 全屏播放中旋转/退出/重进无状态残留，视频不中断。

---

## 5. GitHub 开源项目：AI 翻译与 AI 字幕可行性

### 5.1 结论先说

**可以接入，而且不需要从零造轮子。** 推荐路线：

- **AI 字幕（语音转字幕）**：用 `sherpa-onnx`（Apache-2.0）做端侧 ASR + VAD 切句，支持日语/中文/英文；模型按需下载，不塞进 APK。`whisper.cpp`（MIT）作为备选。
- **AI 翻译**：
  - 首选 **OpenAI 兼容接口**（用户自备 API Key 与端点，可接 DeepSeek / OpenAI / Gemini 兼容端点 / 本地 Ollama），质量最好、无模型包体、实现最轻；
  - 离线翻译评估 `sherpa-onnx` 新加入的机器翻译 Android demo（VoxNexus MT 0.6B ONNX INT4），但必须处理其**非 Apache 模型许可证**；
  - `llama.cpp` + 小参数本地 LLM（如 Qwen2.5-1.5B、Sakura 日译中小模型）作为进阶可选，不作为首期。
- **不需要接入音频上传云端**：默认全部在设备本地转写；只有用户主动启用在线翻译并配置端点时，才把**台本文字**发给该端点（需首次确认）。

### 5.2 候选项目核对（2026-12-26 以 GitHub 页面为准）

#### AI 字幕（ASR / 语音识别）

| 项目 | 许可证 | Android 接入方式 | 日语能力 | 备注 |
|---|---|---|---|---|
| [k2-fsa/sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) | Apache-2.0（框架）；模型各自许可 | 官方 Android AAR / JNI + Kotlin API，仓库有 `android/` 多个 demo | 支持 Whisper 多语种、SenseVoice（zh/en/ja/ko/yue）等 | **首选**。同时提供 VAD，可把长音频切成句；同一框架还能做离线 MT |
| [ggml-org/whisper.cpp](https://github.com/ggml-org/whisper.cpp) | MIT | 有 Android 示例，需要自行编 JNI / 适配 NDK | 支持日语；small/medium 更准但更慢 | 备选；集成成本高于 sherpa AAR，模型可按需下载 |
| [alphacep/vosk-api](https://github.com/alphacep/vosk-api) | Apache-2.0 | 官方 Android AAR | 有日语模型，精确度一般 | 模型小，适合低端机快速草稿；ASMR 对话质量需实测 |
| [niedev/RTranslator](https://github.com/niedev/RTranslator) | Apache-2.0 | Android 本地实时翻译 App，使用 ONNX Runtime、Whisper、NLLB | 有本地 ASR + 翻译完整管线 | 作为架构/交互参考；其 NLLB 模型为 CC-BY-NC-4.0，**不能直接商用打包** |

注意：sherpa-onnx 的模型不是全部跟框架同许可证，下载页要逐个核对并保留 LICENSE；SenseVoice / Whisper 等模型体积以 release 实际文件为准（百 MB 级），必须按需下载、校验哈希、检查剩余空间。

#### AI 翻译（MT / LLM）

| 方案 | 许可证 / 使用条件 | 运行方式 | 日→中质量 | 集成难度 | 建议 |
|---|---|---|---|---|---|
| OpenAI 兼容 Chat Completions（DeepSeek / OpenAI / Gemini 兼容端点 / Ollama 等） | 客户端代码自研；服务条款由提供方决定；用户自备 Key | 联网，仅发送文字 | 高（可带上下文、语气、术语表） | 低（现有 `HttpURLConnection` + kotlinx.serialization 即可，无需新依赖） | **翻译首选**；默认不内置 Key |
| sherpa-onnx Machine Translation Android demo（[`android/SherpaOnnxMachineTranslation`](https://github.com/k2-fsa/sherpa-onnx/tree/master/android/SherpaOnnxMachineTranslation)） | 框架 Apache-2.0；模型 **VoxNexus MT Community License 1.0 + Google Gemma Terms**（非 Apache；个人/学术/研究免费；商业有门槛与署名要求；商业产品需显示 “Powered by VoxNexus”；再分发需附许可证/NOTICE） | 离线、ONNX Runtime；模型 FP32/INT8/INT4 | 官方称支持 33 种语言/文字标签，需用日→中样本实测 | 中（官方已有 Android demo，可参考 `ModelConfig.kt` / `TranslationManager.kt`；模型体积大） | 作为**离线可选引擎**；模型不要打进 APK，用户确认许可后按需下载，并在 AI 设置/关于页放许可与署名；上线前核对是否属于商业使用 |
| [ggml-org/llama.cpp](https://github.com/ggml-org/llama.cpp) + GGUF 小模型（如 Qwen2.5-1.5B / Sakura 日译小模型） | llama.cpp MIT；模型许可逐个核对（Qwen 多数 Apache-2.0，Sakura 需核对） | 离线 CPU/NPU，JNI；`examples/llama.android` 可参考 | 中–高（上下文强，但速度/发热明显） | 中–高（JNI、模型管理、内存/线程调优） | 进阶选项，旗舰机试点，不纳入首期 |
| LibreTranslate（自建服务） | 服务端 AGPL-3.0；客户端只是 HTTP 调用 | 用户自建/自托管 HTTP 端点 | 中 | 低（做自定义 HTTP 引擎适配） | 作为「自定义翻译端点」支持即可，不打包服务端 |
| Helsinki-NLP opus-mt / NLLB + onnxruntime-android | 模型许可各异（NLLB 为 CC-BY-NC-4.0；opus-mt 需逐个看） | 离线，但需自备 tokenizer/beam search/模型导出 | 中 | 高 | 不优先，除非离线 MT 要求完全避开 VoxNexus 许可 |

### 5.3 推荐架构（与 Kiite 现有分层对齐）

遵循现有 `core / data / domain / ui` 单向依赖，不引入 DI 框架。

```
core/
  AiSubtitle.kt          # TimedLine 复用；AI 字幕/译文数据结构、指纹、分块与映射校验
  TranslationPrompt.kt   # 在线翻译的提示词、编号对齐与结果校验（纯 JVM 可单测）
data/
  AiModelStore.kt        # 模型清单、下载状态、SHA-256、许可证文本/确认记录（filesDir/models）
  AiCacheStore.kt        # AI 字幕与译文缓存（filesDir/ai/…，key=文件路径+大小+mtime+引擎+模型+语言）
  OpenAiCompatibleClient.kt  # Chat Completions（非流式/SSE 均可），用户配置 baseUrl/model/apiKey
  LocalMlClient.kt       # 本地模型下载/校验（不打包进 APK）
domain/
  TranslationController.kt   # 翻译当前台本/整部作品，进度、取消、缓存、错误文案
  AiSubtitleController.kt    # 生成字幕任务调度、前台服务绑定、结果写入与 ScriptController 对接
  AiEngine.kt                # interface TranslationEngine / AsrEngine，方便换引擎
playback/
  PcmDecoder.kt          # MediaExtractor + MediaCodec 解出 16k mono PCM（视频取音轨）
  AiJobService.kt        # 前台服务（mediaProcessing 类型，targetSdk 35 需声明对应权限与 FGS 类型）
ui/
  SettingsScreen.kt      # 新增「AI 与字幕」分组/二级页入口
  AiSettingsScreen.kt    # 引擎选择、API Key/端点、模型下载与许可确认、缓存清理、隐私说明
  PlayerScreen.kt        # 台本卡「AI 生成字幕 / AI 翻译 / 原文·译文·双语」；视频字幕叠层
  LyricOverlay.kt        # 可选：桌面歌词显示译文行
```

#### AI 字幕数据流

1. 入口：当前曲目无可用台本时，在台本卡/「更多 → 台本」显示「AI 生成字幕（本地）」；有台本时不强制重做（可选「重新生成」）。
2. 音频解码：`PcmDecoder` 把音频/视频音轨解码为 16kHz 单声道 PCM（ASMR 常见 mp3 / flac / m4a / wav / ogg / opus；不支持的 APE 等给出明确失败提示）。
3. VAD 切句 + ASR：用 sherpa-onnx 的 VAD（Silero）分段，将每段送入 SenseVoice 或 Whisper 模型；每段产出 `TimedLine(startMs, endMs, text)`。
   - 默认建议：SenseVoice（多语种、快）或 Whisper base/small（按机型与实测选择）；模型选择器允许用户下载多个、删除不用的。
4. 结果存储：写入 `filesDir/ai/subtitles/<trackKey>.json`，不覆盖用户原台本；在台本选择里作为「AI 字幕」来源出现，支持重新生成、导出为 `.srt/.lrc` 到作品目录（可选）。
5. 在 `ScriptController` 里把 AI 字幕作为伪 `ScriptAttachment`（或独立 `ParsedScript` 覆盖层）接入 → 直接复用现有逐句高亮、点句跳转、校准、全屏阅读、桌面歌词。
6. 视频全屏/视频播放页：按当前播放位置从 AI 字幕取当前句，显示底部双语字幕（原文 + 译文，可开关）；只在视频场景叠加，不阻塞控制条。

#### AI 翻译数据流

1. 输入：当前台本的 `timedLines` 原文（或纯文本段落）；如果还没有台本，先走 AI 字幕。
2. 分块：按句号/行编号分组（建议每块 20–40 句），保留前后文摘要；要求模型按 `id` 原样返回译文数组。
3. 校验：块内行数/编号必须一一对应；失败重试一次；仍失败则该块标记失败并允许重试，**绝不把错位译文错配到别的句子**。
4. 缓存：key 包含 `台本内容指纹 + 目标语言 + 引擎 + 模型 + prompt 版本`，同一台本、同一引擎只翻一次；用户可清理缓存。原文台本永不改写。
5. 展示：
   - 台本卡/全屏阅读：增加「原文 / 译文 / 双语」切换（有译文时默认双语）；
   - 桌面歌词：设置项「显示译文」可选；开启后当前句下方显示译文，下一句位置相应调整（需同步修改 `applyTextMetrics` 的高度计算）；
   - 导出：可选导出中文 SRT/LRC 到作品文件夹。
6. 引擎实现：
   - `OnlineOpenAiEngine`：用户填写 baseUrl、model、apiKey（存 App 私有 DataStore，不写日志、不打包默认 Key）；支持 Ollama 等本地 HTTP 端点时需处理 Android 明文 HTTP 限制（仅对用户明确配置的本地地址放行，或在网络配置中声明，默认仍强制 HTTPS）。
   - `SherpaOnnxMtEngine`：仅当用户下载 VoxNexus 模型并通过许可确认页后可用；首次显示许可与 “Powered by VoxNexus” 署名；无网络可用。
   - `CustomHttpEngine`（可选）：兼容 LibreTranslate 等自建端点。
7. 隐私：首次启用在线翻译时明确提示「台本文字将发送到您填写的服务地址，音频不会上传」；离线模式默认可用（需下载本地模型）。

### 5.4 分期实施建议

| 阶段 | 内容 | 产出 | 主要风险 |
|---|---|---|---|
| A（先做） | 翻译抽象层 + OpenAI 兼容引擎 + 译文缓存 + 台本双语显示（先不做离线模型） | 有台本的作品可一键翻译并在播放页/全屏阅读看双语 | API Key 存放与明文 HTTP、长文本分块对齐、成本提示 |
| B | 接入 sherpa-onnx ASR（AAR/JNI）+ 模型管理页 + 前台任务服务 + `PcmDecoder` + AI 字幕接入台本系统 | 无台本音频/视频可本地生成带时间轴字幕，可校准、可导出 | 包体/ABI 体积、模型下载与许可、长音频耗时/发热/中断恢复、解码器兼容性 |
| C | 离线 MT（VoxNexus MT 0.6B INT4）可选下载 + 桌面歌词译文 + 视频字幕叠层 + 可选 llama.cpp 本地 LLM 评估 | 全离线字幕+翻译链路与视频字幕 | 模型许可与署名、低端机性能、内存占用 |
| D（可选） | 自建 LibreTranslate / 自定义端点、术语表、批量整部作品翻译队列 | 进阶用户能力 | 接口差异、速率限制 |

### 5.5 AI 可行性验收

1. 关闭网络（飞行模式）且已下载本地 ASR 模型：对一段无台本日语音频生成带时间轴字幕，结果可被现有台本 UI 高亮与校准。
2. 台本翻译：用测试 Key 翻译 100 句以上台本，断网重试/中途取消/继续均不产生错位或重复扣费式重复请求（有缓存）。
3. 原文台本文件不被修改；AI 字幕/译文可单独删除/清理，删除后恢复原台本显示。
4. 低端机/旗舰机各测一遍：内存峰值、耗时、发热、前后台切换；失败必须给出原因（无模型、空间不足、解码失败、网络/鉴权失败）。
5. 许可与关于页：模型来源、许可证、署名（如使用 VoxNexus 显示 “Powered by VoxNexus”）、隐私说明齐全；APK 内不包含受限模型权重。
6. 静态门禁与单测：新增 core 纯逻辑（分块、对齐校验、缓存 key）有 JVM 单测；`check_ui_tokens.py` 通过；`assembleRelease` 签名构建通过。

---

## 6. 预计改动文件清单（实施时用 `scripts/changes_md.py` 重新生成）

### 修复批次（1–4）

| 文件 | 改动 |
|---|---|
| `app/src/main/java/com/kiite/player/playback/LyricOverlay.kt` | `OutlinedTextView`、仅歌词模式白字深描边、长句字号自适应 |
| `app/src/main/java/com/kiite/player/ui/LibraryScreen.kt` | 无封面时禁用手势接管与按钮渐隐；无封面占位入口 |
| `app/src/main/java/com/kiite/player/data/SettingsStore.kt` | `hideR18` 默认关闭 |
| `app/src/main/java/com/kiite/player/ui/MainViewModel.kt` | 下载完成后被隐藏 R18 作品的提示与去重 |
| `app/src/main/java/com/kiite/player/domain/DlsiteController.kt` | 元数据补抓后的提示去重/衔接 |
| `app/src/main/java/com/kiite/player/domain/AsmrOneController.kt` / `AsmrOneDownloads.kt` | 下载完成事件携带 R18 来源标记 |
| `app/src/main/java/com/kiite/player/domain/LibraryController.kt` | 扫描完成回调（若需要） |
| `app/src/main/java/com/kiite/player/ui/PlayerScreen.kt` | 全屏退出图标自动隐藏、容器层侧滑返回、阈值与方向修正 |
| `docs/CHANGELOG.md` | 按发布规范补用户可感知条目（不写类名/文件名） |

### AI 批次（立项后）

新增：

- `core/AiSubtitle.kt`
- `core/TranslationPrompt.kt`
- `data/AiModelStore.kt`
- `data/AiCacheStore.kt`
- `data/OpenAiCompatibleClient.kt`
- `data/LocalMlClient.kt`
- `domain/AiEngine.kt`
- `domain/TranslationController.kt`
- `domain/AiSubtitleController.kt`
- `playback/PcmDecoder.kt`
- `playback/AiJobService.kt`
- `ui/AiSettingsScreen.kt`

修改：

- `domain/ScriptController.kt`（AI 字幕源 / 译文叠加）
- `ui/PlayerScreen.kt`（台本双语、视频字幕叠层）
- `ui/SettingsScreen.kt`（AI 设置入口）
- `ui/MainViewModel.kt`（控制器接线）
- `playback/LyricOverlay.kt`（可选译文行）
- `app/build.gradle.kts` / `gradle/libs.versions.toml`（sherpa-onnx AAR 或 JNI 打包、ABI 配置）
- `app/src/main/AndroidManifest.xml`（AI 任务前台服务类型与权限）
- `docs/CHANGELOG.md`

---

## 7. 实施顺序与验证命令

1. 先做 1 / 2 / 3 / 4 修复，分开提交（业务修复与发布流程分开；按 `AGENTS.md` 默认预发布）。
2. 修复批次验证：
   - 单测：`./gradlew :app:testDebugUnitTest`
   - 静态门禁：`python scripts/check_ui_tokens.py`、`python scripts/check_a11y.py`
   - 构建：`./gradlew :app:assembleDebug`（发版时按仓库签名流程跑 `assembleRelease`）
   - 真机/模拟器手测按各节验收逐条走；桌面歌词需在浅色/深色壁纸各截一张对比图。
3. AI 批次另开分支/排期，先做 Phase A（在线翻译 + 双语显示），再做 Phase B（sherpa-onnx ASR + 模型下载 + 前台任务），Phase C 视实测效果与许可确认决定是否保留 VoxNexus 离线 MT。

---

## 8. 假设与待确认

1. **桌面歌词**：默认保持「只显示歌词」模式；浅色主题下也使用白字深描边，不跟随主题变黑。若希望「卡片模式」也改成白字描边，可再调整。
2. **背景自适应**：真正的壁纸取色需要 `MediaProjection` 截屏，首期以「白字 + 深色描边」作为通用高对比方案，不申请录屏权限。
3. **详情页手势方向**：按当前实现的「顶部下拉看头图」修复；用户所说的「上滑」若确指手势方向要改，需单独确认，不在本次顺手反转。
4. **R18 默认值**：`hideR18 = false` 作为缺省值；已显式保存为 `true` 的老用户保持开启。若希望连同老用户一起强制关闭，需要额外迁移逻辑（当前计划不做，避免覆盖用户主动选择）。
5. **R18 提示范围**：只对「下载完成且实际被隐藏」提示，不做启动引导弹窗；默认关闭后普通新用户不会看到这条提示。
6. **AI 模型体积与性能**：具体模型大小、速度、内存占用需在目标机型实测后写死最低配置要求；首期模型不打包进 APK，全部按需下载并校验。
7. **VoxNexus 许可**：若 Kiite 未来涉及商业分发，必须重新评估 VoxNexus/Gemma 条款；当前按个人非商业开源项目使用，仍需保留许可证与署名。
8. **AI 翻译默认引擎**：首期只提供「用户自配 OpenAI 兼容端点」，不内置任何 API Key；离线 MT 作为可选下载，首次使用前展示许可确认。
