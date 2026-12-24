# UI 规范（Kiite Player）

本文件是界面与交互的唯一标准。新增页面、改列表、加弹层之前先读它；评审时按这里的条目逐项核对。
配套计划书：《Kiite Player UI 统一与操作逻辑优化计划书 v1.0》。

设计原则只有三条：

1. **一套令牌**：间距、圆角、图标、动效全部走 `ui/theme/Dimens.kt`，页面不写魔法值。
2. **一套组件**：列表行、空态、弹层、确认框只有一份实现，页面只做组装。
3. **一套手势**：同一种手势在任何列表里含义相同（见第 4 节）。

---

## 1. 设计令牌

代码位置：`app/src/main/java/com/kiite/player/ui/theme/Dimens.kt`

### 1.1 间距 `Spacing`

| 令牌 | 值 | 用途 |
|---|---|---|
| `Spacing.xxs` | 2dp | 紧贴元素（标签与数字） |
| `Spacing.xs` | 4dp | 图标与文字 |
| `Spacing.sm` | 8dp | 组内元素间隔 |
| `Spacing.md` | 12dp | 列表行左右内边距 |
| `Spacing.lg` | 16dp | 页面左右、卡片内边距 |
| `Spacing.section` | 20dp | 分区之间 |
| `Spacing.xl` | 24dp | 对话框内边距、大块间隔 |
| `Spacing.xxl` | 32dp | 整页空态边距 |
| `Spacing.itemGap` | 6dp | 列表项之间的垂直间隔 |
| `Spacing.barClearance` | 4dp | 滚动内容与悬浮底栏之间的额外留白 |
| `Spacing.gap10` | 10dp | 卡片纵向内边距（半档） |
| `Spacing.gap14` | 14dp | 封面与文字的间隔（半档） |
| `Spacing.gap18` | 18dp | 作品卡横向内边距（半档） |

最后三个是**半档**：不在 4dp 网格上，但存量代码里用量很大且语义各自固定。
收进令牌的理由不是「好看」，而是此前同一类卡片的内边距在不同页面分别是 14/16/18，
谁都不知道哪个才是对的。收进来之后至少保证「同一个名字到哪都是同一个数」。

用法：`padding(horizontal = Spacing.lg)`，**不要**写 `padding(horizontal = 16.dp)`。

### 1.2 圆角 `Radius`

`xxs 2 / xs 8 / sm 10 / md 12 / lg 16 / xl 20 / xxl 24 / pill 999`

必须配 `asmrShape(Radius.md)` 使用，不要直接 `RoundedCornerShape(12.dp)` ——
`asmrShape` 会在「iOS 玻璃」皮肤下把小于 10dp 的圆角抬到 10dp，这是皮肤的一部分。

#### 圆角规范（§4 定稿）

**1）只有一个入口。** 所有「面」的圆角走 `asmrShape(Radius.*)`：背景、裁剪、描边、阴影。

- 不要写 `RoundedCornerShape(12.dp)`：绕过了皮肤的圆角下限。
- 不要再用 `SmoothRoundedCornerShape(...)` 另开一套。两套形状家族并存时，同一类行在曲库是
  连续曲率、在队列是正圆角，并排看就是「折角差」—— 这正是此前 R 角观感不统一的根源。
- 只有上沿两角的面（底部弹层）用 `asmrTopShape(Radius.xxl)`，别拿全圆角形状硬裁。

**2）档位按语义取，不按页面取。**

| 面 | 令牌 |
|---|---|
| 整页弹层 / 底部卡片 / 大封面 | `Radius.xxl`（24） |
| 作品卡、对话框 | `Radius.xl`（20） |
| 卡片、对话框内容区 | `Radius.lg`（16） |
| 列表行、行内小卡 | `Radius.md`（12） |
| 封面缩略图、小徽标 | `Radius.xs`（8） |
| 选中指示条、进度端点 | `Radius.xxs`（2） |
| 按钮、胶囊、倍数档 | `Radius.pill` |

`MaterialTheme.shapes` 与这张表是同一套数字（`Theme.kt` 由 `RadiusScale()` 派生），
所以 `AsmrCard` 和页面手写的卡不会差出 2dp。

**对话框 20 vs 底部弹层 24 是分层，不是漏网。** 两道判断，别把其中一个「统一」掉：

- 对话框是**悬浮**的整块面，四周都有背景露出，用 20 才不像一颗巨型胶囊；
- 底部弹层是**从屏幕边缘长出来**的面，只有上沿两角可见，用 24 与底栏胶囊同档，
  收起时才和屏幕下沿「连得上」。
- 两者嵌套时（对话框里再放列表）按下一条走同心圆角，不要跨层借值。

**3）同心圆角：内层 R = 外层 R − 内边距。**
子面**贴着**父面圆角时（图片铺满卡片、选中胶囊铺满底栏）用
`concentricRadius(Radius.xxl, Spacing.sm)`，两层弧才连成一条；各按语义取档会在角上留下一道折角。
四周都有留白、不贴父面圆角的嵌套卡片不适用这条，按上表取档即可。

### 1.3 图标、控件尺寸与触控

- `IconSize.xs 16 / sm 18 / md 20 / lg 24 / hero 56`
- 播放控制类图标固定 `IconSize.lg`，列表尾部操作 `IconSize.md`，章节播放 `IconSize.sm`。

**控件尺寸按角色取，不按页面取**（`ControlSize`，2026-12 收口）：

| 令牌 | 值 | 用在哪 | 现状 |
|---|---|---|---|
| `ControlSize.action` | 48dp | 页面级操作、列表尾部操作、详情页按钮 | 与 `TouchTarget.min` 同值 |
| `ControlSize.transport` | 44dp | 走带两侧的上一首 / 下一首 | 播放键本身走 `IconSize.hero`（56） |
| `ControlSize.bar` | 40dp | 紧凑顶栏 / 悬浮栏图标钮（播放页出口 ⌄、主题开关、迷你条播放键） | 顶栏行高也是这个数 |
| `ControlSize.inline` | 34dp | 卡片头部角标、列表行 / 走带内嵌的小图标钮 | 原来的 32 已并入 |

规则：

- **新控件默认 `action`**。要往小里走，先在注释里写清「它让位给谁」（顶栏行高、卡片同一行还有标题）。
- 三个小于 48 的档**只出现在有让位的紧凑区**；同一屏里出现两种「同类钮不同尺寸」时，
  先看是不是把某一处写成了页面私有常量 —— 那是回潮的信号。
- `IconButton` 默认就是 48dp，别用 `Modifier.size(...)` 压它，除非确实要进紧凑区。

### 1.4 描边与容器

| 令牌 | 值 | 用途 |
|---|---|---|
| `Stroke.thin` | 2dp | 分隔线、进度条、选中描边 |
| `Stroke.medium` | 3dp | 章节左侧竖条等细指示条 |
| `Stroke.thick` | 4dp | 加粗进度条、卡片强调边 |
| `Containers.scrollMaxHeight` | 420dp | 弹层内可滚动列表的最大高度 |
| `Containers.dialogMinWidth` / `dialogMaxWidth` | 280 / 560dp | 对话框宽度区间 |
| `Containers.menuMinWidth` / `menuMaxWidth` | 300 / 340dp | 带 chip 行的下拉菜单宽度区间 |

`scrollMaxHeight` 收这一档之前，同类弹层列表的上限散落着 300/380/420/430/440 五种值，
同一台手机上不同弹层的收起高度能差 140dp。1dp 发丝线不建令牌（门禁也放行）。

带 chip 行的菜单必须给区间：内容宽度会随「平板 / 横屏 / 大字体」失控，手机上该是巴掌大的
浮层，平板上不该变成一条横贯屏幕的条。

### 1.5 动效 `Motion`

- 时长：`SHORT 150`（状态切换）/ `MEDIUM 220`（展开、页面切换）/ `LONG 400`（大范围布局变化）。
- 缓动：进入用 `Motion.Decelerate`，离开用 `Motion.Accelerate`，通用 `Motion.Standard`。
- 列表增删用 `Modifier.animateItem()`；禁止用默认 spring 做跟手操作（中途掉帧很明显）。

### 1.6 颜色

颜色全部来自 `MaterialTheme.colorScheme`。页面层**禁止** `Color(0xFF...)`。
皮肤（EDITORIAL / CLASSIC / BRIGHT / DEEP_SEA / MINT / SAKURA / PAPER）只影响配色与圆角下限，
间距梯度全局一致 —— 所以令牌里没有按皮肤分叉。

### 1.7 液态玻璃材质 `LiquidGlassSpec`

代码位置：`ui/theme/GlassSpec.kt`（令牌）、`ui/AsmrCard.kt`（绘制入口）。

「iOS 玻璃」皮肤下，玻璃不是「模糊 + 半透明白底」两件事，而是六层叠出来的：

| 层 | 令牌 | 作用 |
|---|---|---|
| 模糊 | `HazeStyle(blurRadius = 20dp)` | 把身后内容糊掉，**不带 tint** |
| 底色 | `LiquidGlassPanel(base = …)` | 半透明 surface，颜色越淡玻璃越透 |
| 折射 | `RefractionSpec` | 本版只做边缘色散描边；真实位移折射没有便宜通路 |
| 镜面高光 | `SpecularSpec` | 顶部径向高光 + 158° 纱光，可按压轻移 |
| 边缘光 / 包边 | `EdgeLightSpec` / `BezelSpec` | 上亮下淡的 1dp 内描边，画在裁剪路径内侧 |
| 噪点 | `GrainSpec` | 96×96 灰噪声，Overlay 混合，默认极淡 |

三条使用规则：

1. **一块玻璃只有一个写法**：`LiquidGlassPanel(shape, base, tint, press)`；容器自己裁剪的
   （播放页那张会改圆角的卡片）用 `Modifier.asmrLiquidGlassPath(path, …)`。
   页面里不许再拼 `background + border + 渐变` —— 三层顺序写反一次，观感就从玻璃变塑料。
2. **玻璃只给「浮在内容之上」的那一层**：顶栏、导航胶囊、迷你条、播放页卡片、抽屉 / 面板。
   曲库作品卡、设置分组卡、列表行保持纸面（浅色可有轻玻璃感，深色走透明行 + 分隔线）。
3. **取色跟内容走**：`rememberCoverTint(cover)` 从封面采一个主色，喂给玻璃 tint、走带滑块、
   播放键内辉光；采不到（灰阶封面）返回 `null`，各处退回皮肤主色，不要硬造颜色。

档位与降级（设置 → 外观）：

| 档 | 内容 | 场景 |
|---|---|---|
| 关闭 | 全部层不画，退回半透明纯色 | 低端机 / 只想省电 |
| 轻量（默认） | 模糊 + 高光 + 边缘光 + 极淡色散 | 日常 |
| 重效果 | 再加深色散与噪点 | 真机验过帧率再用 |
| 减少透明 | 关玻璃层 + 关模糊，底色不透明 | 无障碍：强光下看不清字 |

关闭路径统一收在 `LiquidGlassSpec.Off`：非 iOS 玻璃皮肤、关实时毛玻璃、减少透明，三种情况
`enabled=false`，`asmrLiquidGlass` 原样返回 Modifier —— **页面不写 `if (玻璃)` 分支**。

### 1.8 字体层级与间距节奏

字号只有这几档，页面不要自己 `fontSize = …sp`：

| 角色 | 样式 | 颜色 | 用在哪 |
|---|---|---|---|
| 页面大标题 | `headlineMedium` + Bold | `onBackground` | 曲库 / 设置 / 首页顶部 |
| 卡片主标题 | `titleMedium` / `titleSmall` + SemiBold | `onSurface` | 作品名、卡片标题、设置行标题 |
| **小标题（分区）** | `labelLarge` + SemiBold（字距 0.6） | `onSurfaceVariant` | 「最近在听」「建议」、`SectionHeader`、设置分区标题 |
| 正文 / 字段标签 | `bodyMedium` + Medium | `onSurface` | 行内容、setters 里的「背景预设」「液态玻璃」 |
| 说明 | `bodySmall` | `onSurfaceVariant` | 副标题、解释、脚注 |
| 数字 / 时间 | `labelSmall` + 等宽数字 | `onSurfaceVariant` | 时长、进度、计数 |

三条铁律：

1. **强调色只表示「可点 / 已选中」**。分区标题、说明文字一律不用 `primary`
   —— 以前设置页的分区标题是蓝色的，读起来像「这一行能点」。
2. **同一屏的小标题只有一种长相**：14sp / SemiBold / 灰，可加 3dp 主色竖条，不要有的 12 号黑、有的 14 号蓝。
3. **说明文字统一 12sp 灰**。正文是 14/15，说明比正文小一档、浅一档，眼睛才分得开层次。

**卡片内间距节奏**（设置 / 详情类卡片）：

| 关系 | 间距 |
|---|---|
| 分区标题 → 第一个字段 | `Spacing.md`（12） |
| 字段标签 → 控件 | `Spacing.xs`（4）～`Spacing.sm`（8） |
| 同一卡片内两个字段块之间 | `Spacing.lg`（16） |
| 控件 → 它的说明文字 | `Spacing.xs`（4） |
| 卡片内边距 | `Spacing.lg`（16） |
| 卡片之间 | `Spacing.sm`（8） |
| 分组之间（大段留白） | `Spacing.section`（20） |

**按钮只用三种尺寸**（见 §1.3）：页面级 `ControlSize.action`（48）、栏内 `ControlSize.bar`（40）、
卡片内嵌 `ControlSize.inline`（34）。同一屏出现「同类按钮两种尺寸」时，先查是不是某处写了私有常量。

**全站不画装饰性描边**（2026-12-13 用户要求）：

- 卡片、列表行、胶囊、chip、菜单、对话框一律不加 1dp 边，层次靠**底色差**：
  浅色 `#FFFFFF` on `#F2F2F7`，深色 `#1C1C1E`（抬亮 10%）on `#000000`。
- `asmrBorder()` 现在是 no-op；`asmrMenuBorder()` 在玻璃皮肤下返回 `null`。
  别再为了「看出边界」把它改回 `border` —— 一屏十几张卡时那就是一圈框。
- 筛选 chip 未选中是 `surfaceVariant` 实底（`AsmrFilterChip`），不是描边胶囊。
- 悬浮栏的 `glassEdge` 只保留很淡的上沿扫光（浅 0.28 / 深 0.10），玻璃面板的边缘光
  上限 0.55 —— 超过就不是「光」，是「线」。
- **唯一例外是输入框**（`OutlinedTextField`）：那一圈线表示「这里可以输入」，是功能语义。

---

## 2. 通用组件

包：`com.kiite.player.ui.components`

| 组件 | 用途 | 不要再用 |
|---|---|---|
| `TrackListItem` | 曲目行（曲库 / 队列 / 搜索） | `ListItem` 手写 headline/supporting/leading/trailing |
| `SectionHeader` | 章节、设置分组、结果区块标题 | 各写一份 Row + 竖条 |
| `EmptyState` / `ErrorState` / `LoadingState` | 三态 | 空白页、Toast 报错、转圈 |
| `AppBottomSheet` + `SheetAction` + `SheetSectionLabel` | 排序、筛选、操作菜单 | 零散 `DropdownMenu`、各处自己写 `ModalBottomSheet` |
| `AppDialog` / `ConfirmDialog` | 内容弹窗 / 破坏性二次确认 | 直接 `AlertDialog` 各写一份样式 |
| `PrimaryAction` / `SecondaryAction` / `TextAction` | 页面级主操作 / 次操作 / 轻量文字钮 | `Button`、`TextButton`、页面私有的 `DetailAction` |
| `AsmrCard` / `asmrShape` / `asmrBorder` / `asmrFrost` | 卡片容器与皮肤材质 | 自写 `Card` + 圆角 |
| `LiquidGlassPanel` / `asmrLiquidGlass` | 液态玻璃面板与高光层（见 §1.7） | 自己拼 background + 渐变 + 描边 |

约定：

- 页面层不得引用另一个页面的私有 Composable。要复用就抽到 `ui/components`。
- 组件默认带 `semantics(mergeDescendants = true)`（列表行），TalkBack 读整行而不是逐元素。
- 每个核心组件在文件里提供 `@Preview` 覆盖浅色 / 深色 / 大字体（新增组件必须带）。
- **动作多的底部抽屉用图标砖，不用长列表**：同一份动作表按「分组小标题 + 每行 4 列」排，
  每格是「图标 + 短标签」。行尾不满时用等权 `Spacer` 补位，保证各格等宽；
  选中态用 `primary` 10% 底 + `primary` 图标文字，别只改文字颜色。
  动作表只写一份，抽屉（图标砖）与下拉（带图标行）共用，避免两处菜单跑偏。
- **数值型参数不铺砖**：倍速这类「有档位、要能加减」的参数用一行「减 / 当前值 / 加」，
  档次走固定序列、到头禁用按钮；平铺成 N 块磁贴既占行数，也看不出当前值。
- **页面级操作按钮只认三种语义**（`components/ActionButton.kt`）：一段区域里唯一的主动作用
  `PrimaryAction`（实心主色胶囊）、与它并列的其他操作 `SecondaryAction`（`surfaceVariant` 底 +
  发丝边）、对话框与菜单里的轻量按钮 `TextAction`（无底色）。高度一律 `ControlSize.action`（48dp），
  FlowRow 里的间距 8dp。淡灰无边的 Pill 在浅色页面上分不清边界，不要再用。
  - 以前同一件事有四种写法：`Button`、`TextButton`、自写 `DetailAction`、`DropdownMenuItem`，
    这就是「不同页面控件风格不一」最直接的来源 —— 新代码不要再引 `Button` / `TextButton`。
  - 首启引导那种全宽按钮仍用 `PrimaryAction`，只是额外加 `fillMaxWidth() + heightIn(min = TouchTarget.row)`。
- **深色下不要「大卡包小卡」**：分组大卡里已经有底色时，行用透明背景 + 分隔线，
  不要给每行再贴一张抬亮的卡；浅色不受此限。

---

## 3. 三态规范

| 状态 | 组件 | 规则 |
|---|---|---|
| 空 | `EmptyState` | 说明「为什么空」+ 一个「接下来能做什么」的主按钮 |
| 加载 | `LoadingState` | 骨架屏优先，形状与真实列表一致，避免加载完成时跳版 |
| 错误 | `ErrorState` | 说明发生了什么 + 重试入口；图标用 `colorScheme.error` |
| 行内短操作 | `InlineLoading` | 嵌在列表项 / 面板里、几秒内结束的「搜索中 / 等待连接 / 整理中」；小转圈 + 一行说明，**不替代**整页 `LoadingState` 骨架屏 |

文案要求：空态不能只写「暂无数据」。必须能回答「我该做什么」。
错误态必须区分「网络/权限/数据本身没有」，不要把三种原因写成同一句「加载失败」。

反馈通道：

- 轻量结果 → Snackbar（`vm.say(...)`）
- 可撤销操作 → Snackbar + `撤销`（`vm.undo` / `emitUndo(UndoRequest(...))`）
- 阻塞性错误 → Dialog
- **禁止 Toast**（`Toast.makeText` 在 `ui/` 里已清零，新代码不要加回来）

---

## 4. 手势语义表（全项目唯一标准）

| 对象 | 单击 | 长按 | 左滑 |
|---|---|---|---|
| 曲目行（曲库/详情） | 播放 | 操作菜单（播放 / 加入播放列表 / 选择台本） | 未启用 |
| 队列行 | 跳转播放 | — | 未启用（尾部有移除按钮） |
| 队列行首把手 | — | 按住上下拖动 = 跟手调整播放顺序（拖拽中该行抬起；靠近列表上下边缘自动滚动） | 拖动把手触发（不误触行点击） |
| 作品卡 / 列表行 | 进入详情 | 快捷编辑菜单 | 未启用 |
| MiniPlayer | 展开播放页 | — | 未启用（保留关闭按钮位） |
| 播放页封面 | 播放 / 暂停 | 查看大图 | — |

补充规则：

- 破坏性且**不可恢复**（删除播放列表、清空历史）→ 必须 `ConfirmDialog` 二次确认。
- 破坏性但**可恢复**（移出队列）→ 不弹框，执行后 Snackbar 给「撤销」，撤销要还原到原位置。
- 连续点同一 Tab 回到该 Tab 顶部（`LocalTabReselect`：曲库/设置已生效）。
- **左右划切换一级标签**（曲库 ⇄ 播放 ⇄ 设置）：横向位移 ≥ 72dp 且明显大于纵向才触发。
  手势挂在页面内容层（`AppRoot.swipeBetweenTabs`），里层先拿事件 —— 列表纵向滚动、chip 行、
  滑块、图片翻页谁消费了就不抢；没接管时不消费任何事件，点击/长按语义不变。
  新增横向可拖组件时不用改它，只要组件自己消费事件即可。
- 返回键按层级退：播放/设置 → 曲库 → 作品详情 → 列表 → 退后台；播放页内部的覆盖态（阅读模式、
  大图）各自有更里层的 `BackHandler`，先于外层命中。

---

## 5. 页面骨架

一级页面统一结构：

```
TopBar（标题 + 右侧操作）
  └ 可选：搜索框 / 筛选 Chip 行
列表
MiniPlayer（全局唯一，AppRoot 里的悬浮底栏）
```

- MiniPlayer 只有一份实例，挂在 `AppRoot` 的悬浮底栏里，**页面不得自己再挂一个**。
- 排序 / 筛选入口统一收进 TopBar 右侧图标 → `AppBottomSheet`，禁止页面内散落下拉框。
- 滚动容器的底部留白用 `LocalBottomBarInset.current`，不要写死数值。
- `LocalBottomBarInset` 是「窗口底边 → 悬浮栏顶部 → 再留一段空气」的**总占位**，
  必须含系统手势条：`手势条 + 栏底下内边距 + 导航胶囊 + （迷你条） + Spacing.md`。
  以前用 `栏高 + 14dp` 顶替手势条，手势条在多数机型是 24dp，于是播放页走带正好探进
  胶囊顶部 10dp —— 走带中间那颗播放键被压掉一条边（2.5.5 用户截图）。
  这个值只在「迷你条在不在」翻转时变一次，**不跟动画走**，否则页面会逐帧重排。
- **播放页三档（紧凑 / 大封面 / 全页大图）都必须给「播放列表」和「图片」留落点**：
  同一组四格入口在每个档位都得点得开。全页大图的办法是让面板顶替封面区、四格与走带原地不动
  —— 只把状态切过去却没有绘制位置，用户看到的是「按钮没反应」（2.5.3 踩过）。
  同理，新加的任何面板别默认「只在大封面档存在」。

### 5.1 悬浮层与遮挡纪律（2026-12 重构，硬规则）

顶栏与底部导航胶囊都是**浮在内容之上**的层，页面必须让出它们占的高度；这正是参考截图里
「底部玻璃胶囊压住正文」事故的根因。规则如下：

1. **统一骨架消费 inset，页面不手写固定 bottom dp**
   - 二级页（设置子页 / 关于 / 开源许可 / 法律 / 更新日志）统一走
     `SubPageScaffold(title, onBack, scrollState = …)`：顶部 `LocalTopBarMetrics.current.total`、
     底部 `LocalBottomBarInset.current + Spacing.md`，并内置 `BackHandler` 与 `TrackScroll`。
     有吸底主按钮的页面用 `extraBottom` 声明额外高度（如下载管理的「解压并入库」条），
     不得再自己 `padding(bottom = 72.dp)`。
   - 一级 Tab 页整页滚动走 `KiitePageScaffold(scrollState = …)`：顶部只让 `safeTop`
     （大标题跟着内容滚走），底部消费 `LocalBottomBarInset`。列表型一级页走各自的
     `contentPadding`，数值仍来自同一组令牌。
2. **阅读型二级页不挂底部功能胶囊**：关于、开源许可、法律页只避让全局导航胶囊，
   不另加工具条；静止时内容与胶囊之间至少留 `Spacing.barClearance` 净距。
3. **零遮挡可自动断言**：`scripts/check_overlap.py` 解析 `uiautomator dump`，用胶囊的
   `resource-id="kiite_nav_capsule"`（`FloatingNavBar` 通过 `testTagsAsResourceId` 暴露）
   取 bounds，断言应用所有可见正文/可点节点不与胶囊相交、底边 ≤ 胶囊顶边 − 净距、
   不落在胶囊下方。页面本就不显示底栏时（播放页展开态、整屏 WebView 二级页）传
   `--allow-no-capsule`。
4. **alpha 归零即离组合**：悬浮层隐藏必须退出组合（`AnimatedVisibility` 退场结束即移除，
   或绘制前 `alpha ≤ 0.05` 直接返回）。删除/隐藏后的层不能留在原地吃点击，也不能继续
   出现在 uiautomator / TalkBack 语义树里。隐藏时**测量高度不得跟着归零** ——
   `LocalBottomBarInset` 只在迷你条显隐翻转时变一次，不跟动画逐帧变。
5. **进出场不裁切尺寸**：悬浮条只做短时长 alpha + 少量沉降位移（`fadeIn/out` +
   `slideIn/outVertically` 小幅位移），不用 `expand/shrinkVertically` 裁切阴影。
6. **门禁**：
   - `python scripts/check_ui_tokens.py`：未收口按钮（`Button` / `TextButton` /
     `OutlinedButton` / `FilledButton` / `ElevatedButton`）与裸圆角形状
     （`RoundedCornerShape` / `SmoothRoundedCornerShape`）计入 `legacy` 基线，新增即失败；
     三件套实现 `ActionButton.kt` 与形状实现 `AsmrCard.kt` 豁免。基线只许下降。
   - `python scripts/check_overlap.py --selftest`：解析器自测，无设备也能跑。
   - `python scripts/check_a11y.py`：图标按钮描述与语义合并检查（沿用）。

---

## 6. 落地状态与待办

已完成（2.5.3 开发批）：

- [x] `Dimens.kt` 令牌 + `LocalSpacing` / `LocalRadius`
- [x] `ui/components` 五个组件（TrackListItem / StateViews / SectionHeader / AppBottomSheet / AppDialog）
- [x] 曲库：空态、目录失效错误态、章节头、曲目行 + 长按菜单
- [x] 队列行统一 + 移出队列可撤销（还原原位置）
- [x] 筛选弹层改 `AppBottomSheet`；设置页分组卡片走令牌、开关行触控目标 48dp
- [x] Toast 清零（`ui/` 内已无 `Toast.makeText`）
- [x] **连续点同一 Tab 回到顶部**：`LocalTabReselect` 计数，曲库/设置各自监听；曲库有二级页面时先退回列表
- [x] **队列拖拽排序**：行首 `DragHandle` 把手 + 抬升阴影，`PlaybackController.queueMove(path, ±1)` 按路径定位，重排走 `animateItem()`
- [x] **`@Preview` 补齐**：列表行（浅/深/1.3x）、三态、分区标题（两套皮肤）、弹层与对话框（抽出内容框以便预览）
- [x] **令牌门禁**：`scripts/check_ui_tokens.py` + `.ui-token-baseline.json`，CI 的 validate 阶段拦截新增的 `Color(0x` 与裸 dp
- [x] **MiniPlayer → 播放页的共享元素转场**：`SharedTransitionLayout` + 两个 CompositionLocal；
      迷你条改为常驻 `AnimatedVisibility`，切页动画期间它仍在组合中，封面才能飞过去（见 6.1）
- [x] **页面层裸 dp 清零**：641 → 0。490 处等值替换成令牌、34 处 ±2dp 内吸附归一、
      其余提成本页具名常量（`PlayerDim` / `LibraryDim` 等）
- [x] **门禁升级**：具名常量放行、KDoc 代码示例不再误报、新增「令牌跨家族误用」检查
- [x] **应用内更新下载与校验**（2.7）：`UpdateDialog` 走 `AppDialog` + 三件套按钮；应用内下载（`.part` + Range 续传）→ 整包 SHA-256 校验 → 安装前结果展示 → `UpdateInstaller` 拉起系统安装器；校验不一致直接删除并拒绝安装
- [x] **状态反馈收口**（2.7）：`ui/` 内 `Toast.makeText` 清零（asmr.one 选集页改 Snackbar）；整页加载改用 `LoadingState`（曲库扫描、台本解析）；行内转圈统一走 `InlineLoading`；仅保留首页「今日目标」确定进度环
- [x] **台本阅读状态**（2.7 B4）：阅读位置按「曲目 + 台本来源」持久化（行号/偏移与纯文本比例），退出再进恢复；切台本按新键重建，旧位置不串台本
- [x] **图文并行阅读**（2.7 B5）：阅读模式可同屏显示台本与图片（上/下分栏，分隔条拖动调比例并持久化）；图片切换、点图全屏缩放、加载失败只在图片区域降级提示
- [x] **资源诊断**（2.7 B6）：播放页「更多 → 高级与作品管理 → 资源诊断」，只读分类报告（文件缺失 / 未找到 / 格式不支持 / 解析失败 / 台本为空 / 时间轴无效 / 无时间轴 / 编码异常 / 并列候选）
- [x] **扫描失败报告**（2.7 C1）：曲库列表顶部常驻「上次扫描失败」卡片（原因 + 重试），不再只靠一闪而过的提示
- [x] **筛选状态可见可恢复**（2.7 C2）：筛选条件由 `LibraryFilterSpec` 统一匹配（社团/类别/声优/自定义标签/系列均可组合）；每条生效条件单独成 chip 可逐项撤销；支持清除全部筛选；`LibraryFilterState` 用 `rememberSaveable` 保存；筛选为空时给出条件摘要 + 清除入口的空态
- [x] **元数据来源与恢复**（2.7 C3）：手动编辑 > DLsite > 文件夹；「编辑作品」显示当前生效来源与「恢复自动」；详情信息卡显示名称来源 / 简介来源
- [x] **DLsite 分项状态**（2.7 C4）：信息 / 封面 / 标签 / 声优 / 简介独立记录；详情信息卡显示抓取状态，封面失败可在详情或头图菜单「重试封面」，旧封面保留不被清空
- [x] **批量操作**（2.7 C5）：批量收藏/加队列可撤销；批量删除确认框走 `AppDialog` 并显示影响作品数/曲目数；部分失败弹报告列明原因；「全选」只选当前筛选结果
- [x] **曲库体检扩展**（2.7 C6）：体检报告新增「上次扫描后未见到」与「疑似移动」列表（按作品编号/文件夹名匹配），只报告不删除数据；重复规则在报告中写明（同名+同大小强重复，同名不同大小仅弱候选）
- [x] **下载任务队列**（2.7 D1）：设置 → 下载管理显示完整任务列表（排队 / 下载中 / 已暂停 / 已完成·已导入 / 失败·类别 / 已取消）；可暂停 / 继续 / 取消 / 重试 / 移除；DLsite 暂停保留 `.kiite-part` 并按 Range 续传；应用重启后上次运行中的任务显示「已中断（可继续）」；同一任务重复触发不重复下载，失败显示分类原因与下一步提示
- [x] **下载落盘与导入**（2.7 D2）：重名不覆盖（自动保存为 `名字 (2).ext`）；下载前按可用空间预检并预留 16MB；DLsite zip 解压到临时目录成功后整体改名，目标目录已存在时落到 `名字 (2)`；损坏/空包报错并保留原压缩包；任务标注「已完成 · 已导入」后不再重复解压
- [x] **下载与系统兼容反馈**（2.7 D1/D4/D5）：DLsite 下载失败按类别给提示（登录/直链过期、空间不足、权限、网络等）；「设置 → 系统兼容与权限」列出通知 / 省电白名单 / 悬浮窗 / 小米自启动（仅小米系）状态、原因与系统设置入口，并写明「不需要关闭全部系统保护」
- [x] **播放中断与设备策略**（2.7 D3/D4）：临时焦点丢失暂停后可恢复，永久失去焦点 / 耳机蓝牙断开 / 输出设备移除只暂停不自动播；设备接入不擅自恢复；耳机按键同一次按压的重复上报在 350ms 内去抖；划掉最近任务仅在未播放或队列为空时停服务
- [x] **备份与恢复**（2.7 E2/E3）：导出确认默认不勾登录状态，勾选后给出风险提示；导入先预览来源/时间/版本兼容/内容摘要/目标目录/逐文件恢复计划（合并或覆盖）再确认，不直接写入；恢复结果单独弹窗说明是否需重启，失败显示已回滚与快照位置；换机接收页在设置未通过校验或回滚时说明原因
- [x] **无障碍静态门禁**（2.7 F/G）：新增 `scripts/check_a11y.py`（本地/发布前门禁；CI 的 `release.yml` 接入步骤待带 workflow 权限的令牌补上）——图标按钮必须有非空 `contentDescription` / 可见文字 / `semantics`，`SubcomposeAsyncImage` 不允许 `contentDescription = null`；补齐主题切换按钮的可读名称（顶栏与设置页）与图片缩略图的「查看第 N 张图片」描述；`TintedIconTile`、`AsmrControls`、`AudioFxControls` 补浅/深色与 1.3x 大字体 `@Preview`（共 40 处预览）

待办：

- [x] **控件尺寸按角色收敛**（2026-12）：`ControlSize` 四档（action 48 / transport 44 / bar 40 /
      inline 34），`RootDim.height40`、`RootDim.iconBtn40`、`PlayerDim.box34/iconBtn34/iconBtn40/iconBtn44/height32`
      全部改为引用，同值重复定义清零。结论：**不是**一律抬到 48 —— 紧凑顶栏与卡内角标各有让位理由，
      统一的是「同一个角色只有一个数」，不是「所有钮一样大」。
- [x] **操作按钮收成三件套**（2026-12）：`PrimaryAction` / `SecondaryAction` / `TextAction`，
      替换掉八处 `Button`、对话框的 `TextButton` 与页面私有的 `DetailAction`
- [x] **对话框 / 弹层圆角定论**（2026-12）：20 与 24 是分层，写进 §1.2
- [x] **队列拖到列表边缘时自动滚动**（2.7）：`PlaylistPanel` 改为跟手拖拽（`graphicsLayer` 位移），拖到上/下边缘每帧 `scrollBy` 并把滚动量折算进拖拽位移继续换位（`QueueDragMath`）

### 6.1 共享元素转场是怎么成立的

关键在于「两个封面必须同时在场」：

- MiniPlayer 原来是 `if (tab != 1) { AnimatedVisibility(...) }`，切到播放页时整个子树被摘掉，
  元素在这一帧就不存在了，`sharedBounds` 只能得到硬切；
- 改成 `AnimatedVisibility(visible = tab != 1 && current != null)` 之后，退出动画（220ms，
  与 tab 切换同长）期间它仍在组合中，播放页的封面同时出现，两者才能配对。

两个作用域经 CompositionLocal 下发（`LocalSharedTransitionScope` / `LocalSharedElementScope`），
因为播放页的封面藏在 `PlayerScreen → TrackCard → CoverBox` 三层之下，逐层传参会把业务参数污染成动画参数。
取不到作用域时扩展函数原样返回 Modifier，所以 Preview、单测、未套 `SharedTransitionLayout` 的宿主都照常渲染。

降级策略不看机型，看系统「动画时长缩放」：为 0 视为用户关了动画，直接不做共享元素。
这比按 SDK 版本猜性能可靠得多 —— 开发者选项和无障碍设置里关掉动画的人比想象中多。

**圆角必须交给覆盖层自己裁**：过渡期间元素画在 `SharedTransitionLayout` 的覆盖层里，
两端各自的 `clip()`（父 Box 的圆角）不参与这层绘制 —— 只做 `sharedBounds` 的话，飞行途中
是一块方形的图，落地才变回圆角。所以要显式给 `clipInOverlayDuringTransition`。
按 dp 写死也不对：起点 36dp 圆角 8dp（比例 0.22）、终点 132dp 圆角 14dp（比例 0.11），
同一个 dp 值在一头必然不对；现在按短边比例算（0.15，上限 16dp），全程连续，两端各差 2～3dp。

**切页卡顿**：转场那 220ms 里实时磨砂每帧都要把身后内容重新捕获 + 高斯，是「切到播放页
顿一下」的主要来源。`MainScaffold` 在换标签时把 `ScrollActivity` 置为 true，磨砂退回
半透明纯色，转场结束 80ms 后恢复（`asmrFrost` 里判断）。


---

## 7. 验收清单

- [ ] 新增页面只组装组件，没有新的列表行 / 空态 / 弹层实现
- [ ] 页面层没有新的硬编码颜色；新增间距用的是 `Spacing.*`
- [ ] 手势行为与本文件第 4 节一致（随机抽 10 条操作路径核对）
- [ ] 删除类操作有撤销，或（不可恢复时）有二次确认
- [ ] 图标按钮可点击区域 ≥ 48dp，都有 `contentDescription`
- [ ] 浅色 / 深色 / 大字体（1.3x）三态下关键信息不截断
- [ ] 加载态用骨架屏，且加载完成不跳版
- [ ] 液态玻璃只在导航层与面板上（内容卡没有误用），关闭路径（非玻璃皮肤 / 关毛玻璃 / 减少透明）逐档可用
- [ ] 换曲后封面取色跟着变、旧色不残留；灰阶封面退回皮肤主色


---

## 8. 新功能教程、首启引导与捐赠页（2026-12-24）

- **首启引导**：每页增加 2 条要点（入口/结果而非只讲概念）；顶部「第 n / N 页」进度 + 「跳过」；底部「上一页 / 下一页 / 继续」；正文可滚动防 1.3x 字体溢出；从条款页点「返回」保留原页码（pager 状态提到屏幕层）。结构仍是 5 页功能 + 条款，`ONBOARDING_GUIDE_VERSION` 保持 1，不逼老用户重看。
- **更新后新功能教程**（`FeatureTourScreen`，数据在 `core/FeatureTour.kt`）：升级后自动弹一次（5 步：备份与恢复 / 路径重定位 / 台本阅读 / 下载与更新 / 关于与支持）；进度 n/N、跳过、上一页/下一步、要点列表；更新日志弹窗与「设置 → 关于」都可手动重看。已同意过且看过当前教程版本的用户不再弹，新装用户走完首启引导直接记为已看。
- **捐赠页**（设置 → 其他 → 捐赠支持）：一级页顶部一句实话「作者没生活费了，随便来点呗qwq」，明确自愿、不解锁功能；下方只列「支付宝 / 微信支付」两个带收款人与 chevron 的入口行。点进**二级页**才显示对应的一张收款码（保持原图比例、带可读描述用于读屏）、收款人与「怎么扫」说明，并有「返回捐赠方式」与系统返回键先回一级页。一级页与收款码二级页各有浅色 / 深色 / 1.3x 大字体预览。

- **更新检查入口**：设置主页「其他」与「设置 → 关于」都提供「检查更新」（显示当前版本，触发多来源取最高的更新检查）；发现新版本弹窗支持应用内下载、SHA-256 校验通过后拉起系统安装器。
