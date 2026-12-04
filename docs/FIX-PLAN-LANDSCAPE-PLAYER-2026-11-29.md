# 横屏播放页渲染错乱 · 修复计划书

> 生成日期：2026-11-29
> 触发：真机/平板横屏，从曲库点开播放页后，播放页与曲库叠在一起。
> 目标读者：接手的 AI / 开发者。本文只写「现象 → 根因 → 改哪 → 怎么验」，不含补丁。
> 范围约束：**只修横屏（wide）播放页，竖屏分支一行不动**，避免把 morph / 半屏那套改坏。

---

## 0. 执行前必读

1. 仓库根：`asmr-player`，源码 `app/src/main/java/com/kiite/player`。规则入口 `AGENTS.md`。
2. 构建（绝对路径 + `-p`）：
   ```bash
   export JAVA_HOME=/d/android-dev/jdk/jdk-17.0.20.1+1
   export ANDROID_HOME=/d/android-dev/sdk
   export GRADLE_USER_HOME=/d/android-dev/gradle-home
   ./gradlew -p <repo> :app:testDebugUnitTest :app:assembleDebug --offline --console=plain
   ```
3. UI 回归：`scripts/ui_verify.sh <apk> <out> <mode>`，一次脚本跑完、不接管道；装完核对 `versionName`。
4. 版本按默认通道发**预发布**（`2.6.1-beta3`，Pre-release，不动 `version.json`）。
5. 交付给文件路径清单：`python scripts/changes_md.py`。

---

## 1. 现象（按截图逐条编号，便于验收对照）

横屏（宽 ≥ 600dp，走 `PlayerScreen` 的 `if (wide)` 分支）打开播放页后：

1. **左栏上下两块、中间大片空白**：曲目卡 + 四格快捷入口贴在顶部，走带（进度条 + 播放键 + 章节信息 "4 章 · 16 首 · 0 份台本" + 定时停止 / 书签 + 时间）压在底部，中间约半屏区域什么都没有。
2. **空白处露出曲库列表**：带动画封面、"已匹配台本"胶囊、"2 章 · 2 首 · 1 份台本"统计的作品卡直接从空白区透出来，视觉上像「两个页面叠着」。
3. **曲库顶栏没退场**：顶部那行「曲库 + 搜索 / 刷新 / 换目录 + 主题」仍在，压着播放页的曲目卡。
4. **左栏首元素贴屏幕左沿**：`TrackCard` 自带 `padding(horizontal = Spacing.lg)`，实际却是卡片底色从 x≈0 开始、封面左上被切；右栏台本卡右缘也几乎贴着屏幕右边。
5. **底部被系统手势条压**：走带最底一行紧贴屏幕下沿，播放键与时间读起来"贴边"。

> 待真机补一条：**点在空白区**会不会穿透到底下的曲库卡片（换作品 / 开详情）。代码上大概率会，见 2.2。

---

## 2. 根因（已定位到具体代码）

### 2.1 主因：wide 分支没有整页不透明底

- `ui/PlayerScreen.kt:1199-1223` 的 wide 分支：
  ```
  Row(fillMaxSize().padding(top = topBarReserve, bottom = LocalBottomBarInset.current)) {
      Column(weight 1f) { header(...); arrivingQuickActions(); Spacer(weight 1f); arrivingControls() }
      Box(1dp 竖线)
      Box(weight 1f).padding(vertical = itemGap) { contentCard() }
  }
  ```
  这个 `Row` **没有任何 background**；左栏中间是 `Spacer(weight(1f))`，纯透明。
- 竖屏为什么没事：`PlayerArtwork`（`PlayerScreen.kt:333-372`，调用点 `1547`）用整页封面 + 底部渐变压暗铺满，再叠纸面卡片；横屏分支**完全没有这一层**。
- 播放页在 `AppRoot.kt:927-965` 是 `if (playerOpen)` 的**叠层**，下层曲库仍在组合里绘制（注释写明是为了「封面从迷你条长出来那几帧背后能看见主页」）。竖屏被封面/卡片盖住，横屏就露出来了。

**结论：不是"渲染错位"，是横屏播放页从来就没有自己的底。** 截图里的作品卡、封面、徽章都是下层的曲库。

### 2.2 次生：透明区域不吃触摸

`Spacer` 不消费事件。Compose 命中测试不看 alpha（见 `AGENTS.md` 里的教训条目），点空白会落到下层曲库的 `LazyColumn` → 触发 `selectProject` / 换曲。用户感知就是「点播放页乱跳 / 点了没反应」。

### 2.3 顶栏未收（chrome 只在竖屏收）

`PlayerScreen.kt:1244-1259` 的 `setChromeHidden(...)` 写在 **else（竖屏）分支**里，wide 分支没有等价逻辑。所以横屏进播放页后 `chromeHidden` 一直是 false，「曲库」顶栏继续显示。
（底栏本身没问题：`AppRoot.kt:570-571` 的 `showFloatingBar` / `miniBarShown` 都已排除 `playerOpen`。）

### 2.4 底部让位口径用错

`PlayerScreen.kt:1206` 用 `LocalBottomBarInset.current`。这个值是**曲库悬浮栏**的口径（手势条 + 栏高 + 导航胶囊 + 迷你条 + `Spacing.md`），而播放页打开时 `showFloatingBar=false` → `bottomBarInset = 0.dp`（`AppRoot.kt:582-586`）→ 播放页只剩 0 让位，走带直接顶到手势条。
正解是横屏播放页按**自己的**占位算：系统导航栏 inset + 一点呼吸。

### 2.5 水平方向没人管

- wide 分支只 `padding(top = topBarReserve)`，左右既不读 `displayCutout`（横屏挖孔在侧边时会被裁），也没给双栏一个统一外边距。
- 截图里「左栏贴边」有三个候选，需按 3.1 的方式量一次再定：
  a) 左栏确实没让位（`Spacing.lg` 被更外层的负偏移/裁切吃掉）；
  b) 观感来自下层曲库卡片（左边距本来就是 0）；
  c) 横屏 cutout 左 inset 未让位。

### 2.6 横屏没有进出场（附带问题）

`morph` / `dismissed` / `closeNow` 全在 else 分支定义。横屏是**硬切**：点开瞬间整页出现，没有任何过渡；`onExit` 也只能靠 `⌄`（`AppRoot.kt:973-1002`，位置在 TopStart + topBarInsets）或返回键。

---

## 3. 修复方案

### 3.1 P0（本次必修）

**① 给 wide 一层不透明底**
- 在 wide 分支最外层包 `Box(fillMaxSize().background(MaterialTheme.colorScheme.background))`，`Row` 放进里面。
- 用**实色** `colorScheme.background`，不要用 `LocalCardAlpha` / 半透明纸面：用户把卡片透明度调低时仍会透出曲库。
- 可选加一层很淡的封面底（复用 `PlayerArtwork` 的低 alpha 版本）提升"这是播放页"的识别度，但**底必须是不透明**。
- 验收时注意：不得把竖屏 `PlayerArtwork` 的逻辑搬进 wide（它会带来整页 scale/alpha 的每帧绘制）。

**② 吃掉空白区的触摸**
- 整页加一个不显示反馈的点击拦截（`clickable(interactionSource, indication = null)` 或 `pointerInput { detectTapGestures { } }`），确保空白区点击不再穿透。
- 拦截层必须**在内容之下**，不能盖住曲目卡 / 四格 / 走带 / 台本滚动。

**③ chrome 收口提到两分支共用**
- 把 `setChromeHidden(true/false)` 与 `setReaderMode(false)` 的 `LaunchedEffect`/`DisposableEffect` 从 else 分支提到 `BoxWithConstraints` 作用域（wide 判定之后、两分支之前）。
- wide 分支固定 `chromeHidden = true`（播放页自带 `⌄` 退出），离开页面时复位。
- 顺带确认：收起后 `topBarReserve` 是否还该用 `LocalTopBarMetrics.total`（含栏高）。当前保留 total 是为了让开左上那颗 `⌄`（40dp）——**保留**，但要在截图里确认顶部没有多余空白；若有多余，改成 `safeTop + RootDim.height40`，不要让曲目卡顶到 `⌄` 底下。

**④ 底部让位改成播放页自己的口径**
- wide 分支 `bottom` 改为：`WindowInsets.navigationBars.getBottom(density).toDp() + Spacing.md`（或用 `WindowInsets.navigationBars.asPaddingValues()`）。
- 不再读 `LocalBottomBarInset`。理由见 2.4：那个值在播放页恒为 0，且语义是曲库底栏。

**⑤ 水平边距 + 横向安全区**
- `Row` 加 `padding(horizontal = Spacing.md)`；两栏之间的 1dp 竖线两侧各留 `Spacing.sm`。
- 外层补 `windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))`，覆盖横屏挖孔在侧边的机型。
- 若 3.1 的量测显示是「整层被平移」，先修掉平移源（多半在 `AppRoot` 的容器 padding），再加外边距，否则会叠成双份。

**⑥ 定位"左栏贴边"的真实原因（先量后改）**
- 手段任选：Layout Inspector 看 `TrackCard` 的 bounds；或在 `TrackCard` 的根 `AsmrCard` 上临时打一条 `boundsInRoot()` 日志，横屏抓一次。
- 判据：若 left ≈ 0 → 卡片没拿到 padding（继续查父链 `padding` 是否被后续 `fillMaxSize`/`graphicsLayer` 抵消）；若 left ≈ 52px 而截图看着贴边 → 是 2.5(b)，只补外边距即可。

### 3.2 P1（同批可做，控制在一处）

**⑦ 横屏最小转场**
- 现状硬切。给 wide 一个轻量进场：整页 `fadeIn` + 8dp 上浮（复用 `Motion.enter(Motion.SHORT)`），不引入 morph。
- 出场沿用 `⌄`/返回键；若要横屏下滑关闭，需单独设计手势区，本次不做。

**⑧ 矮横屏的左栏可滚动**
- `tightHeight = maxHeight < PlayerDim.box600` 时，header 已强制紧凑，但曲目卡 + 四格 + 走带加起来仍可能超出。矮横屏左栏改为 `verticalScroll`（走带不参与滚动，仍钉底），避免"走带被切"。

**⑨ 复查 `⌄` 与曲目卡的关系**
- `⌄` 是 `TopStart` + `topBarInsets` + `Spacing.sm` 的浮层，横屏压在左栏封面左上角。若与封面重叠，把左栏 header 的 `padding(start)` 让出 40dp，或把 `⌄` 移到分隔线左侧的空白带。

### 3.3 不要动的地方

- 竖屏的 `morph` / `dismissed` / `lift` 系列、`PlayerArtwork` 的进度耦合、`LocalBottomBarInset` 的定义。
- `AppRoot` 的叠层结构（`if (playerOpen)`）：横屏不透明底加上后，下层曲库仍会被完全遮住，不必删。

---

## 4. 验收清单（逐条对照第 1 节）

- [ ] 横屏进播放页：左栏中间**不再出现**任何作品卡 / 封面 / "已匹配台本"胶囊。
- [ ] 顶部只剩 `⌄`，没有「曲库」标题行。
- [ ] 点左栏空白区：不换曲、不开详情、不跳页（真机点 5 次以上）。
- [ ] 走带整块可见：进度条、大播放键、时间、定时停止 / 书签都不被手势条或导航胶囊压住。
- [ ] 左右各有可见外边距（≥ 12dp），横屏挖孔机型不压字。
- [ ] 右栏台本滚动、句高亮、校准入口正常；横屏不出现「台本全屏阅读」入口。
- [ ] 平板竖屏（宽 ≥ 600dp、高充足）：布局正常，`bigCover` 可用，无空白带。
- [ ] 竖屏全链路零回归：紧凑 / 大封面 / 全页大图、半屏上滑、下滑关闭、桌面歌词。
- [ ] 附前后抓帧对比（`scripts/ui_verify.sh`，`png_diff.py`）。

---

## 5. 风险

| 风险 | 说明 | 处置 |
|---|---|---|
| 不透明底影响"从迷你条长出"的连贯 | 竖屏靠下层曲库可见做无缝 | 只在 wide 加底，竖屏分支不动 |
| 拦截层吃掉台本滚动 | 拦截层放错层级 | 拦截层必须在内容之下 |
| 去掉 `LocalBottomBarInset` 后与胶囊重叠 | 播放页本就不显示胶囊 | 已确认 `showFloatingBar` 排除 `playerOpen` |
| 横屏 `topBarReserve` 取 total 多一条空白 | 为让 `⌄` | 抓帧确认，必要时改 `safeTop + 40dp` |
| 裁切是系统级（窗口比屏幕宽） | 见 2.5 / 3.1⑥ 的候选 | 先量再改，别用负 offset 硬怼 |

---

## 6. 影响文件与交付

预计改动（以实际为准）：

- `app/src/main/java/com/kiite/player/ui/PlayerScreen.kt`（wide 分支 + chrome 收口）
- `app/src/main/java/com/kiite/player/ui/AppRoot.kt`（仅当需要调整叠层 / 顶栏可见性时）
- `app/src/main/assets/CHANGELOG.md`（`修复：横屏播放页…`，一条一行 ≤60 字）
- `docs/`（本计划书）

交付时给文件路径清单（`scripts/changes_md.py`），版本走预发布通道。
