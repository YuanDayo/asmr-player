# 详情页三处体验修复计划书

> 版本：v1.0 · 日期：2026-12-11
> 范围：① 详情页下拉查看头图（无缝切换）② 单个作品识别为 R18 后消失却无提示 ③ 非时间轴台本（PDF/TXT）无法正常显示。
> 面向对象：AI 开发（可作为逐步实现的操作手册）。
> 硬约束：**不新增无关功能**；只补交互缺口，不动数据层写路径；沿用 UI-SPEC / AGENTS.md 的令牌与三件套按钮。

---

## 0. 现状与结论（AI 必须先读）

三条问题的根因都已在代码里定位，下面是「现状 → 缺口 → 改法」的结论，后续章节给落地细节。

### 0.1 ① 详情页下拉查看头图

- **现状**：详情页 `ProjectDetail`（`ui/LibraryScreen.kt` 约 2858 行起）整页一个 `LazyColumn`（`detailListState`，3195 行）。头图是第一个列表项 `item(key="hero")`（3200 行），内部 `BoxWithConstraints`（3217 行）按封面比例算高度、底部叠渐变、标题/胶囊/返回/更多浮在图上。点封面 `coverViewer = true`（3233 行）→ 打开 `ImageViewer(...)`（3101 行调用；实现见 `ui/PlayerScreen.kt` 3465 行）：一个**黑底全屏 `Dialog`、硬切、无过渡**。
- **缺口**：要「全屏看封面」必须点一下封面，且是黑底硬切；用户要的是**在列表顶部下拉**，封面跟随手指放大成无遮挡全屏、松手吸合、反向收起无缝。
- **结论**：头图已经是独立的、全宽、可定位的列表项，适合做「下拉放大」的变换源；`AppRoot` 已套 `SharedTransitionLayout`（`ui/AppRoot.kt` 610 行）并下发 `LocalSharedTransitionScope / LocalSharedElementScope`（`ui/theme/SharedTransition.kt`），播放页封面已有共享元素转场先例（见 `docs/UI-SPEC.md` §6.1）。**不新增图片加载路径、不复制 ImageViewer 的渲染**，做「变换 + 吸合」而不是另写一套看图器。

### 0.2 ② 单个作品识别为 R18 后消失、无提示

- **现状**：分级由 DLsite 元数据推导 —— `MainViewModel.ratingOf`（715 行）→ `WorkMetaController.ratingOf`（`domain/WorkMetaController.kt`，`r18 → WorkRating.R18`）。列表过滤走 `hidesR18`（`core/Rating.kt` 23 行）/ `shouldHideR18`（`MainViewModel.kt` 455 行）/ `hiddenR18Paths`（462 行）/ 曲库 `base` 过滤（`LibraryScreen.kt` 约 1010 行）。
- **通知点**：只有 `DlsiteController.fetchOne`（321–355 行）在「成功识别且 R18 且 hideR18 开」时，Snackbar 末尾附一句「该作品为 R18，因「隐藏 R18」设置暂不显示」；`fetchAll`（247–306 行）只报一个总数「其中 N 部 R18…」；`chooseTitleMatch`（967 行）最终也走 `fetchOne`。
- **缺口**：Snackbar 是瞬时的，而用户此刻通常还停在**详情页**上；返回列表时条目已经没了，只剩「刚才那部作品去哪了」的疑惑 —— 观感就是「直接消失、没有提示」。且批量识别只有计数、不知道具体是哪部。
- **结论**：不是「没发通知」，是「通知瞬态 + 消失无痕 + 批量不点名」。改法是把「单作品被 R18 隐藏」变成一条**不消失、可操作**的提示，并在详情页内给常驻的 R18 状态。

### 0.3 ③ 非时间轴台本（PDF/TXT）无法正常显示

- **现状**：解析器 `core/ScriptParser.kt` 对 txt/md/docx/pdf 都产出 `ParsedScript.plainText`（`timedLines` 为空）；渲染层 `ScriptPanel`（`PlayerScreen.kt` 4220 行）**已有**纯文本兜底 `PlainScript`（4464 行，可滚动、按进度自动跟随）。所以小卡片里纯文本**是能显示的**。
- **缺口**：真正的「显示」入口 —— **台本全屏阅读**（`readMode`）被 `script.parsed?.timedLines?.isNotEmpty() == true` 卡死，出现在三处：阅读态判定 683 行、菜单「台本全屏阅读」746–751 行、卡片标题旁按钮 1183–1190 行。非时间轴台本因此**没有全屏阅读**，长 PDF/长 TXT 只能在小卡里滚动；扫描件 PDF 抽取失败时走空态，文案也只一句「无法从 PDF 提取文本（可能是扫描件）」，没有出路。
- **结论**：解析与纯文本渲染都已就绪，缺的是**把全屏阅读放开到纯文本** + 抽取失败的友好兜底。

---

## 1. ① 详情页下拉查看头图（P0）

### 1.1 交互定义

- 手势：**详情页 `LazyColumn` 已滚到顶**（`firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0`）时继续**向下拖**，进入「头图下拉」态；向上推回即还原。
- 视觉：封面以**列表头图位置为锚点**，随手指位移**放大并铺满**，同时头图上的渐变、标题、元信息胶囊、返回/更多按钮**渐隐**，顶部磨砂栏、底部迷你条**让位隐藏**，达到「无遮挡」。
- 释放：超过阈值（约 `0.55 × 最大位移`）→ 动画吸合到全屏；未过阈值 → 回弹原位。全屏态支持**继续下滑关闭**（反向无缝），关闭时封面缩回列表头图位。
- 全屏态提供：黑底、隐藏系统栏、右上「关闭」、底部「保存到相册」。**v1 不做双击缩放/平移**（原 Dialog 里的 1x↔2.5x 留待后续；详情页的「保存到相册」能力不丢），**多图「1/N」也不在本期**（当前头图仍是单图，见 §4）。
- **已定：下拉只做「看头图」**，不触发刷新、不触发返回上一级。曲库页的「下拉刷新」是另一个页面的事，见 §1.4。

### 1.2 落地方式（推荐）

1. **手势**：给详情页 `LazyColumn` 挂一个 `NestedScrollConnection`（`androidx.compose.ui.input.nestedscroll`，当前项目尚无先例，属新增）。`onPreScroll` 里只在「已到顶 + 向下拖」时消费增量，累计进一个 `Animatable<Float>` / `mutableStateOf` 的 `pullProgress`；`onPostScroll` 负责其余正常滚动。`detailListState` 已存在（3195 行）。
2. **变换**：`item("hero")` 的封面 `AsyncImage` 加 `graphicsLayer { scaleX/scaleY/translationY }`，由 `pullProgress` 驱动；顶部返回/更多 Row、底部渐变、标题胶囊的 `alpha` 用同一进度反向淡出（都在 hero 的 `Box` 内，直接读同一个 state）。
3. **吸合**：松手后 `Animatable.animateTo(0f 或 1f)`（`Motion.MEDIUM`/`LONG` 档，曲线用 `Motion.Decelerate/Accelerate`）。到 1f 时切到「全屏覆盖层」。
4. **全屏覆盖层（已定：放弃 Dialog）**：新增私有 `CoverReveal`（放 `LibraryScreen.kt` 内部），不套 `Dialog` —— Dialog 是独立窗口，手指进度没法连续驱动它，只能硬切。改为页面内 `Box(fillMaxSize)` 覆盖层：黑底 alpha 跟 [progress] 走、封面从列表头图的位置/尺寸长到 `ContentScale.Fit` 全屏。系统栏隐藏/还原沿用 `ImageViewer` 的 `DisposableEffect` 写法（`PlayerScreen.kt` 3494–3503 行）。
   实现取「几何近似」而不是 `sharedElement`：横向本来就居中，只需要 `scale` + `translationY` 两个量，`startOffsetY = 头图中心 − 屏心`，随进度归零。这样不依赖详情页能拿到 `LocalSharedElementScope`（它只在 `AnimatedVisibility` 子树里有），也不会因为拿不到作用域而退化成「先吸合再出现」。
5. **让位**：全屏态隐藏迷你条 / 顶栏 —— 复用既有 `LocalBottomBarInset` 逻辑之外的开关：详情页进入 reveal 态时通知 `AppRoot` 隐藏悬浮栏（可复用现有「播放页整页隐藏底栏」的 `showFloatingBar` 分支思路，见 `AppRoot.kt`）。

### 1.3 组件与状态

- 新增 `var coverPull by remember { mutableStateOf(0f) }`、`var revealOpen by remember { mutableStateOf(false) }`（可 `rememberSaveable(project.path)` 保持进程内恢复）。
- 新增私有 `CoverReveal(...)`；`ImageViewer` **保持不动**（播放页、图片列表仍用）。
- 阈值、最大位移写成具名常量（`private object DetailRevealDim`），不裸 dp。

### 1.4 曲库页下拉刷新（同批新增）

- 交互：曲库列表在顶部继续下拉 → 出现下拉指示器 → 松手触发 `vm.rescan()`；扫描期间指示器保持转圈，扫描结束后收起。
- 落地：`ProjectList` 里的根 `LazyColumn`（`LibraryScreen.kt` 约 1722 行）外面套 `PullToRefreshBox`（`androidx.compose.material3.pulltorefresh.PullToRefreshBox`）：
  `isRefreshing = scanning && !searchOnly`、`onRefresh = { if (!searchOnly) vm.rescan() }`。
- 只在「曲库列表」生效：独立搜索页（`searchOnly`）的下拉不触发扫描 —— 那里刷的是筛选结果，不是曲库。
- 指示器用 Material3 默认那颗，不自己画；样式走主题色，不硬编码。

---

## 2. ② R18 消失无提示（P0）

### 2.1 目标行为

单个作品「识别 / 重新识别 / 按标题识别」后分级变成 R18 且「隐藏 R18」开启时：

1. 列表里它会被隐藏（**现状保持**），但必须同时给出**一条可操作提示**：
   `已识别为成人作品「<名>」，按「隐藏 R18」设置不再显示 —— [去设置关闭] [暂时显示]`（Snackbar + 两个动作，`vm.say`/`emitUndo` 通道已有）。
   - 「去设置关闭」→ 跳设置页「隐藏 R18」开关。
   - 「暂时显示」→ 本次会话内把该作品从隐藏集合里豁免（内存态即可，见 §2.3）。
2. **详情页内常驻**：用户还停在详情页时，头部/信息卡给一个「成人（R18）· 已被隐藏」的常驻徽标，点它同样给上面两个动作。避免「详情页还开着、返回就找不到了」的割裂感。
3. **批量识别**（`fetchAll`）：除保留总数外，把「本次新被隐藏的作品名」拼进同一条通知（≤ 3 个名字 + 「等 N 部」），不再只报数字。

### 2.2 改动点

- `domain/DlsiteController.kt`：
  - `fetchOne` 成功分支（约 337–342 行）：把 R18 子句从「拼进一句话」改成**发出一条带动作的独立通知**（新增一个 `onR18Hidden(name)` 回调或复用 `emitUndo` 语义）。
  - `fetchAll`（247–306 行）：`hiddenR18` 从 `Int` 改为收集被隐藏作品名，通知里点名。
  - `chooseTitleMatch`（967 行）最终走 `fetchOne`，自动继承。
- `ui/MainViewModel.kt`：新增「豁免隐藏」的会话级状态（`mutableStateOf<Set<String>>`，键 = 作品 path），并让 `shouldHideR18`/`hiddenR18Paths` 读取它；新增 `revealHiddenR18(path)` 与跳转设置的动作转发。
- `ui/LibraryScreen.kt`：
  - 详情页头部/信息卡：当 `rating == R18 && vm.shouldHideR18(project)` 时显示常驻徽标 + 动作（复用三件套/`TextAction`）。
  - 曲库 `base` 过滤（约 1010 行）改为同时读豁免集合（实际过滤逻辑在 `hiddenR18Paths`，改 VM 即可，UI 无需动过滤代码）。

### 2.3 边界与回归

- 「暂时显示」只影响本次运行；重启后仍按「隐藏 R18」设置隐藏 —— **不写任何存储**。
- 手动把作品标成 R18（`setRating`）后触发隐藏的提示，复用同一条通知出口（可顺带覆盖，避免出现第二条无提示路径）。
- 「隐藏 R18」关闭时一切照旧，不弹任何东西。

---

## 3. ③ 非时间轴台本全屏阅读（P0 主体 + P2 兜底）

### 3.1 改动点（核心）

`ui/PlayerScreen.kt` 三处把 `timedLines.isNotEmpty()` 放宽为「**有时间轴 或 有正文可读**」：

1. 阅读态判定（683–686 行）：
   ```kotlin
   val readable = script.parsed?.let { it.timedLines.isNotEmpty() || it.plainText.isNotBlank() } == true
   val reading = readMode && !wide && layout != "big" && readable
   ```
2. 「台本全屏阅读」菜单项（746–751 行）：`if (!wide && readable)` 才显示，纯文本也可点。
3. 卡片标题旁入口（1183–1190 行）：同上条件。

### 3.2 全屏阅读内的纯文本渲染

- 阅读模式的内容区现在喂 `ScriptPanel`（989 行）→ 非时间轴自动走 `PlainScript`（4464 行），**已支持滚动 + 进度跟随**。需确认阅读模式的容器给了它完整高度（阅读模式已收起顶栏，见 1220 行注释），纯文本与时间轴共用即可，无需新组件。
- 唯一要补：`PlainScript` 里的自动跟随是按「播放进度占总时长比例」滚动的（4480–4484 行），对纯文本仍适用；若用户更想要「顶部对齐滚动到当前比例」，保持现状即可，不额外造功能。

### 3.3 抽取失败兜底（P2）

- `ScriptParser.parsePdf`（77–81 行）扫描件返回 `warning`，空态文案已有。补一个**出路**：空态（`PlayerScreen.kt` 1010–1030 行的 `else` 分支）在 `script.error` 非空时，除了「选择台本」，加一句「PDF 若是扫描件请用文字版台本（txt/lrc）替代」的引导，不新增能力。

---

## 4. 数据与接口影响

- **零存储改动、零网络新增**：三处都只改 UI 交互与内存态，不碰 `WorkMetaStore / DlsiteStore / RatingStore / TagStore`，不新增写路径。
- ② 的「暂时显示」用内存 `Set<String>`；重启即失效（明确注释，避免被误当成持久功能）。
- ① 复用 `heroCoverPath`（`vm.dlsiteCoverOf`），不新增多图数据源；「1/N」留待未来（当前单图）。
- ③ 依赖的 `plainText` / `timedLines` 字段已存在，无需改模型。

---

## 5. 需改动的文件 / 模块清单

| 文件 | 改动类型 | 说明 |
|---|---|---|
| `app/src/main/java/com/kiite/player/ui/LibraryScreen.kt` | 修改（主要） | ① 头图下拉手势 + 变换 + `CoverReveal` 覆盖层；② 详情页 R18 常驻徽标；曲库过滤读豁免集合 |
| `app/src/main/java/com/kiite/player/ui/PlayerScreen.kt` | 修改 | ③ 三处阅读门槛放宽；空态兜底文案（可选） |
| `app/src/main/java/com/kiite/player/domain/DlsiteController.kt` | 修改 | ② `fetchOne`/`fetchAll` 的 R18 通知改「点名 + 动作」 |
| `app/src/main/java/com/kiite/player/ui/MainViewModel.kt` | 修改 | ② 会话级 R18 豁免集合 + `shouldHideR18` 读取 + 动作转发 |
| `app/src/main/java/com/kiite/player/ui/AppRoot.kt` | 修改 | ① 经 `onOverlayChange` 让悬浮底栏让位；② Snackbar 支持自定义动作文案（`UndoRequest.actionLabel`） |
| `app/src/main/java/com/kiite/player/domain/Undo.kt` | 修改 | ② `UndoRequest` 增加 `actionLabel`（默认「撤销」），承载「暂时显示」 |
| `docs/CHANGELOG.md` | 修改 | 按发布规范补「新增/调整/修复」条目（一条一行 ≤60 字，不写文件名） |

> 交付时用 `python scripts/changes_md.py` 生成文件清单，禁止手抄。

---

## 6. 任务拆解（按依赖顺序）

- **T0 · 曲库下拉刷新**：`PullToRefreshBox` 包住曲库列表（`ProjectList`），搜页不触发。依赖：无。
- **T1 · ② R18 通知**：`DlsiteController` 点名通知 + `MainViewModel` 豁免集合 + 详情页常驻徽标。依赖：无（独立、低风险）。
- **T2 · ③ 纯文本全屏阅读**：放开三处 `readable` 门槛，验证纯文本在阅读模式可用。依赖：无。
- **T3 · ① 下拉手势与变换**：`NestedScrollConnection` + hero `graphicsLayer` + 渐变/标题/按钮淡出。依赖：无（独立视觉）。
- **T4 · ① 吸合与覆盖层**：松手阈值 + `CoverReveal` + `sharedElement` 无缝过渡 + 隐藏系统栏/悬浮栏。依赖：T3。
- **T5 · ③ 空态兜底文案**（P2，可单独砍）。依赖：T2。
- **T6 · 视觉打磨与双皮肤核对**：浅/深/玻璃/经典皮肤各过一遍；① 的下拉在宽屏（详情在右栏）要降级为「仍点封面打开」或禁用下拉。依赖：T1–T4。
- **T7 · 回归验证**：播放/队列/收藏/编辑/识别/分级/台本/解压/看大图全走一遍 + 手势语义表（UI-SPEC §4）随机抽 10 条。依赖：T1–T6。

**建议实现顺序**：T0 → T1 → T2 → T3 → T4 → T6 → T5 → T7（T5 放最后可砍）。

---

## 7. 优先级

| 优先级 | 任务 | 理由 |
|---|---|---|
| **P0（必做）** | T0、T1、T2、T3、T4 | 用户报的三件事 + 曲库下拉刷新；T3+T4 是「下拉看头图」的完整闭环 |
| **P1（应做）** | T6 双皮肤/宽屏打磨、T7 回归 | 保证交付质量 |
| **P2（可降级）** | T5 扫描件兜底文案 | 能力边界明确，非核心 |

---

## 8. 验收标准

1. **① 下拉看头图**：详情页顶部下拉封面连续放大、无标题/胶囊/按钮/顶栏/迷你条遮挡；松手过阈值吸合全屏、不过回弹；全屏可下滑关闭且封面缩回原处；双击缩放、平移、保存、翻页与现有 `ImageViewer` 一致；宽屏（右栏详情）行为明确（降级为点击打开，不报错）。
2. **② R18 提示**：单个作品识别成 R18 且「隐藏 R18」开 → 出现可操作提示（去设置 / 暂时显示）；「暂时显示」后列表里可见、详情页有常驻徽标；重启后恢复隐藏；批量识别通知点名作品；「隐藏 R18」关时无任何多余提示。
3. **③ 纯文本台本**：txt/md/docx/pdf（含纯文本）都能进全屏阅读、可滚动、可退出；时间轴台本行为不变；扫描件 PDF 空态给引导文案。
4. **代码合规**：令牌门禁 `python scripts/check_ui_tokens.py` 0 违规；页面级操作只认三件套按钮；无 `Toast`；无新增硬编码色/裸 dp；无新增写路径、存储字段、网络请求。
5. **构建通过**：`./gradlew :app:testDebugUnitTest :app:assembleDebug`（本地无 JDK 时以 CI 的 Release APK workflow 结果为准）。
6. **交付清单**：`scripts/changes_md.py` 生成，CHANGELOG 补条目。

---

## 9. 不确定项（需用户/AI 澄清后再定）

1. ~~**① 下拉阈值与方向语义**~~ → **已定（2026-12-11）：详情页下拉只做「看头图」**；曲库页另做下拉刷新（§1.4）。
2. **① 宽屏右栏**：右栏详情（无独立列表滚动）是否也支持下拉？建议宽屏禁用下拉、仍走点封面（见 T6）。
3. ~~**① 全屏态是否复用 `ImageViewer` 的 `Dialog`**~~ → **已定（2026-12-11）：放弃 Dialog**，用页面内覆盖层。代价是 v1 不带双击缩放/平移（见 §1.1）。
4. **②「暂时显示」的存活范围**：仅本次运行，还是「本次识别动作后的一段时间」？本计划取「本次运行」。
5. **③ 纯文本全屏阅读的自动跟随**：按播放进度比例滚动即可，还是要「当前行高亮」（需对纯文本做无时间的行切分，成本更高）？本计划取前者。

---

## 10. 风险与注意事项

- **① 手势冲突**：下拉手势必须「已到顶且向下」才消费，其余滚动仍交给 `LazyColumn`，不能吞掉正常列表滚动；与「回到顶部 FAB」「连续点 Tab 回顶」无交集，但要注意与左滑切 Tab（`AppRoot.swipeBetweenTabs`，见 UI-SPEC §4）不打架——详情页的下拉是纵向，左滑是横向，天然隔离。
- **① 共享元素转场**：详情页的封面要能拿到 `LocalSharedTransitionScope`（它在 `AppRoot` 里、详情页在其下），但详情页自身不是 `AnimatedVisibility` 子树时可能拿不到 `LocalSharedElementScope`；拿不到时扩展函数应原样返回（`theme/SharedTransition.kt` 已保证），此时退化为「先吸合再出现全屏」，不崩。
- **② 通知重复**：`fetchOne` 的「R18 隐藏」与 `setRating` 手动标 R18 可能都触发；要做成幂等（同一作品短时间只弹一次）。
- **③ 阅读模式高度**：纯文本长文在阅读模式下要确认 `PlainScript` 拿到了整页高度（而不是被内容卡限高），否则「全屏」名不副实。
- **不新增无关功能**：三处都只补现有能力的缺口；「暂时显示」「下拉看头图」都不落盘、不加网络请求、不改数据模型。
