# 跨页 UI 一致性收口 + 定时停止自由调时 · 计划书

> 生成日期：2026-12-05
> 触发：用户反馈「仍存在页面 UI 不统一」，并要把「定时停止」从固定档位改成可自由调时间。
> 目标读者：接手的 AI / 开发者。本文只写「现象 → 根因 → 改哪 → 怎么验」，不含补丁。
> 范围约束：两件事分开做、分开提交，互不纠缠；UI 收口不动竖屏/横屏布局结构，定时改造不动播放服务核心倒计时。

---

## 0. 执行前必读

1. 仓库根：`asmr-player`，源码 `app/src/main/java/com/kiite/player`。规则入口 `AGENTS.md`。
2. UI 令牌门禁：`python scripts/check_ui_tokens.py`。它只拦「比基线新增」的裸 `Color(0x…)` / 裸 `N.dp` / 裸 `tween/spring`，**拦不住「同一角色用不同控件/尺寸」这类语义不统一**——这正是本次要收口的部分。
3. 构建（绝对路径 + `-p`）：
   ```bash
   export JAVA_HOME=/d/android-dev/jdk/jdk-17.0.20.1+1
   export ANDROID_HOME=/d/android-dev/sdk
   export GRADLE_USER_HOME=/d/android-dev/gradle-home
   ./gradlew -p <repo> :app:testDebugUnitTest :app:assembleDebug --offline --console=plain
   ```
4. UI 回归：`scripts/ui_verify.sh <apk> <out> <mode>`，一次脚本跑完、不接管道。
5. 发版默认**预发布**（`2.6.1-beta4`，Pre-release，不动 `version.json`）。
6. 交付给文件路径清单：`python scripts/changes_md.py`。

---

# 第一部分：跨页 UI 一致性收口

## 1. 现象（用户定性）

「不同页面控件风格不一」+「圆角 / 间距 / 描边细节不齐」。没有具体截图，但代码扫出来的一致性问题集中在**「同类角色在不同页面写了不同实现」**，不是单个页面的 bug。

## 2. 根因（已定位到具体代码）

### 2.1 每个页面各有一份私有尺寸对象，同一角色三个数值

`grep "private object.*Dim"` 的结果：

| 文件 | 私有尺寸对象 | 图标按钮高度/尺寸 |
|---|---|---|
| `AppRoot.kt` | `RootDim` | `height40 = 40.dp`、`iconBtn40 = 40.dp` |
| `PlayerScreen.kt` | `PlayerDim` | `box34 = 34.dp`、`height32 = 32.dp`、`iconBtn40 = 40.dp` |
| `LibraryScreen.kt` | `LibraryDim` | `box48 = 48.dp` |
| `HomeScreen.kt` | `HomeDim` | （未逐一展开） |
| `SettingsScreen.kt` | `SettingsDim` | （未逐一展开） |
| `ScriptCalibrationUi.kt` | `CalibrationDim` | — |
| `DownloadProgress.kt` / `DlsiteDownloadScreen.kt` / `AsmrOnePickerScreen.kt` | 各自 `*Dim` | — |
| `components/*.kt` | `HeaderDim` / `StateDim` / `GlyphDim` / `CardDim` | — |

**结论**：同样的「图标按钮」角色，曲库用 48dp、播放页走带用 32dp、顶栏用 40dp、播放页台本角标用 34dp。`theme/Dimens.kt` 里明明有 `TouchTarget.min = 48.dp` 的规范，但页面层的 `*Dim` 对象各自为政，令牌门禁又因为「具名常量」被 `DECL_RE` 放行，拦不住这种碎片化。

### 2.2 同一「操作按钮」三种写法并存

- 主操作：有的用 `Button`（`PlayerScreen` 的「选择台本」），有的用自定义 `DetailAction`（作品详情），有的用 `TextButton`（对话框确认/播放页定时）。
- 语义相同的「确认/取消」在 `AppDialog`（`AlertDialog` 的 `TextButton`）与 `PlayerScreen`（`DropdownMenu` 里的 `DropdownMenuItem`）里长得完全不一样。
- 这是「不同页面控件风格不一」的直接来源：不是配色不对，是**控件类型本身没统一**。

### 2.3 圆角/描边还有残留的语义位差

- `AppDialog.kt` 对话框用 `Radius.xl`（20dp），`ConfirmDialog` 也用 `Radius.xl`，但底部弹层 `AppBottomSheet` 用的是 `asmrTopShape(Radius.xxl)`（24dp）——对话框和弹层的「顶角/整角」语义在 20 与 24 之间没对齐（这是设计取舍还是漏网，需人工确认，见 3.2）。
- 描边厚度令牌 `Stroke`（2/3/4dp）已定义，但页面里「选中描边」是否全部落到 `Stroke.thin` 未全面核对；`1.dp` 发丝线门禁放行、满屏都是，但「发丝线 vs 2dp 分隔线」在哪些场合该用哪个没有落到规范文字里。

### 2.4 无「控件层」沉淀

`components/` 下已有 `AppBottomSheet` / `AppDialog` / `AsmrControls` / `TrackListItem` / `SectionHeader` / `StateViews` 等，但「操作按钮」「图标按钮」「chip/胶囊」这些高频角色仍散在页面里手写，没有统一封装。这是碎片化会反复回潮的结构性原因。

## 3. 方案（分三档，按性价比推进）

### 3.1 P0：清点 + 收敛「控件尺寸」到令牌（先量后改，不改观感）

1. 用 `grep` 把所有 `*Dim` 对象里的「图标按钮高度 / 尺寸」字段全部列成一张表（文件 → 字段名 → 数值 → 语义）。
2. 对照 `theme/Dimens.kt` 的 `TouchTarget.min = 48.dp`，定三条规则：
   - **顶栏 / 悬浮栏图标钮**：统一 40dp（现状就是 40，收口不改数，只消掉重复定义）。
   - **列表尾部 / 走带内嵌小钮**：统一 34dp（现状 32/34 并存，归到 34）。
   - **整块主按钮 / 详情操作**：统一 `TouchTarget.min`（48dp）。
3. 把这些值从各自 `*Dim` 上移到 `Dimens.kt`（新增 `ControlSize` 对象：`iconBar=40` / `iconInline=34` / `action=48`），页面 `*Dim` 里的同名字段改为引用，**不要**直接删 `*Dim`（避免一次大改引入回归，删是 P1 的事）。
4. 验收：`check_ui_tokens.py` 0 违规；`grep` 确认 32dp 图标钮已消失、34/40/48 三类各自唯一来源。

### 3.2 P0：统一「操作按钮」封装

1. 在 `components/` 新增 `ActionButton.kt`（或并入现有 `AsmrControls.kt`），提供三个具名组件，语义定死：
   - `PrimaryAction`：实心主色，`Surface` + `asmrShape(Radius.pill)`，高 48dp。
   - `SecondaryAction`：`surfaceVariant` 底 + `asmrBorder` 发丝边，高 48dp（对齐已有的 `DetailAction`）。
   - `TextAction`：无底文字钮（对话框里的「取消」这类）。
2. 把 `PlayerScreen` 的「选择台本」`Button`、`AppDialog`/`ConfirmDialog` 的 `TextButton`、作品详情 `DetailAction` 逐步替换为这三个（`DetailAction` 可直接改名为 `SecondaryAction` 或让其内部调用）。
3. 对话框 vs 弹层的圆角语义：先确认设计意图——若「对话框=20 / 弹层=24」是有意分层，写进 `docs/UI-SPEC.md`；若是漏网，统一到一个值。**这一步必须先问/先读设计规范，不擅自改数**。

### 3.3 P1：把 `*Dim` 对象收编到 `Dimens.kt`

在 P0 稳定后，逐个把 `RootDim/PlayerDim/LibraryDim/HomeDim/SettingsDim/…` 里「纯间距/圆角/尺寸」的字段上移到 `Dimens.kt`（或 `ControlSize` / 现有 `Containers`），页面只剩「页面特有的布局常量」（如 `box600` 宽屏阈值、`box132` 封面档位这类**真的只有这一页用**的）。目标：`grep "private object.*Dim"` 的数量减到 0 或只剩「真正页级专属」的 1-2 个。

### 3.4 验收清单（第一部分）

- [ ] `check_ui_tokens.py` 0 违规、无新增回归。
- [ ] 图标按钮尺寸三类（40/34/48）各自唯一来源，无 32dp。
- [ ] 「选择台本」「确认/取消」「作品详情操作」等同一角色跨页面观感一致（截图对比）。
- [ ] 对话框与弹层圆角语义在 `UI-SPEC.md` 有定论。
- [ ] 浅色/深色两套都截一遍（曲库、播放、设置、首页、弹层）。
- [ ] 竖屏/横屏布局结构无回归。

---

# 第二部分：定时停止改为可自由调整时间

## 4. 现状（已定位）

- 档位硬编码在 `playback/SleepTimer.kt:62`：
  ```kotlin
  val MINUTE_OPTIONS: List<Int> = listOf(5, 10, 15, 30, 45, 60, 90)
  ```
- UI 在 `PlayerScreen.kt:3887-3913` 的 `DropdownMenu` 里把 `MINUTE_OPTIONS` 平铺成 `DropdownMenuItem`，另有一条「10 秒后停止（测试用）」硬编码。
- 状态模型 `SleepState(mode = DURATION/END_OF_TRACK/END_OF_WORK, remainingMs, totalMs, fadeMs)` 已支持任意 `totalMs`，倒计时核心 `SleepMath.step()` 是纯函数、`PlaybackService.armDuration(ms, fadeMs)` 已吃任意毫秒——**底层完全支持任意时长，只差 UI 不给自由输入**。
- 入口链路：`PlayerScreen` → `onSetSleep(Long?)` → `MainViewModel.setSleepDuration(seconds)` → `PlaybackService.armDuration(seconds*1000, fadeMs)`。

## 5. 方案

### 5.1 交互：从「下拉菜单」改成「档位 chips + 自定义输入」

保留原 `DropdownMenu` 作为容器，重排内容为三块：

1. **快捷档位 chips**：仍给 `5 / 10 / 15 / 30 / 45 / 60 / 90` 分钟，改成 `FlowRow` 里的 `FilterChip`（选中态高亮），点击即 `onSetSleep(m*60)`。快捷档的意义是「睡前顺手点」，不能因为加了自定义就删掉。
2. **自定义输入**：新增一行「自定义：`[小时]` 时 `[分钟]` 分」或一个「自定义分钟」入口，拉起数字输入（复用项目已有的输入组件，或一个带 `TextField` 的小弹层 / `NumberPicker`）。确认后 `onSetSleep(总秒)`。
   - 下限建议 1 分钟（<60s 的场景已有「播完本章/本作品停」覆盖，自由输入做秒级会引入误触与心智负担）；上限建议 24 小时。
   - 输入非法（空 / 0 / 越界）时禁用确认键，不弹错误提示。
3. **边界停止**：保留「播完本章后停止 / 播完本作品后停止」两个 `SleepStopItem`。
4. **渐停切换**：保留现有 `fadeLabel` 点按切换。
5. **移除**「10 秒后停止（测试用）」这条硬编码测试项（它本不该出现在正式交互里；若需要测试手段，改在测试脚本里直接调 `armDuration`）。

### 5.2 数据/逻辑层（基本不用动，确认三点）

1. `SleepState` / `SleepMath` / `PlaybackService.armDuration` 已支持任意时长，**不改**。
2. `MainViewModel.setSleepDuration` 入口签名保持 `(Long?)`，UI 把「时分」换算成秒后传入即可；需要的话加一个 `setSleepCustom(hours, minutes)` 转发，内部还是走 `setSleepDuration`。
3. 若走「自定义弹层」而非内联输入，弹层用统一的 `AppDialog`（复用第一部分收口后的封装），风格与「更多」抽屉一致。

### 5.3 需要新增/改动的位置

| 位置 | 改动 |
|---|---|
| `PlayerScreen.kt:3862-3919` | 重排定时菜单：chips + 自定义入口 + 边界停 + 渐停 |
| `playback/SleepTimer.kt:62` | `MINUTE_OPTIONS` 保留（供 chips 用），删除硬编码的「10 秒测试」路径（该路径在 UI 层） |
| `MainViewModel.kt` | 可选：加 `setSleepCustom(hours, minutes)` 转发（换算秒） |
| 新组件（可选） | 一个极简的时分输入行 / 弹层，走统一控件风格 |

### 5.4 验收清单（第二部分）

- [ ] 定时菜单：快捷 chips 点击立即生效、选中态正确。
- [ ] 自定义：输入「1 时 30 分」→ 按钮文案显示 `定时 1:30`（复用 `buttonLabel`，注意它当前用 `formatRemaining` 输出 `m:ss`，超过 60 分钟要确认显示成 `1:30:00` 还是 `90:00`，见 5.5）。
- [ ] 边界：1 分钟下限、24 小时上限、非法输入禁用确认。
- [ ] 「播完本章/本作品停」与「渐停」行为不变。
- [ ] 定时真的停：设 1 分钟后播放，到点暂停（真机或模拟器计时验证）。
- [ ] 无「10 秒测试」残留。

### 5.5 一个必须先定的显示细节

`SleepMath.buttonLabel`（`SleepTimer.kt:105-112`）对 `DURATION` 用 `formatRemaining(remainingMs)`，输出是 `m:ss`（如 `90:00`）。自由输入支持到 24 小时后，`m:ss` 会出现 `720:00` 这种读数。**需定**：超过 60 分钟用 `h:mm:ss` 还是保持 `m:ss`。建议 `h:mm:ss`（≥1h 时），并补一条 `formatRemaining` 的单测。这一步在写代码前确认，别做完才发现按钮读数怪。

---

## 6. 影响文件与交付

预计改动（以实际为准）：

- `app/src/main/java/com/kiite/player/ui/theme/Dimens.kt`（新增 `ControlSize`，收敛尺寸）
- `app/src/main/java/com/kiite/player/ui/components/`（新增/调整 `ActionButton` 或并入 `AsmrControls`）
- `app/src/main/java/com/kiite/player/ui/PlayerScreen.kt`（定时菜单重排 + 控件替换）
- `app/src/main/java/com/kiite/player/ui/AppDialog.kt` / `SettingsScreen.kt` / `LibraryScreen.kt` / `HomeScreen.kt`（控件收敛，视 P0/P1 范围）
- `app/src/main/java/com/kiite/player/playback/SleepTimer.kt`（`buttonLabel` 长时间格式 + 单测）
- `app/src/main/java/com/kiite/player/ui/MainViewModel.kt`（可选 `setSleepCustom`）
- `docs/UI-SPEC.md`（圆角语义、控件尺寸规范）
- `app/src/main/assets/CHANGELOG.md`（两条：修复/调整）

交付时给文件路径清单（`scripts/changes_md.py`），两件事分开提交，版本走预发布通道。

---

## 7. 风险

| 风险 | 说明 | 处置 |
|---|---|---|
| 收口控件尺寸时「统一」反而改了既有观感 | 用户要的是「统一」不是「变大」 | P0 只消重复定义、不擅自改数；34/40/48 哪类归谁先列表现确认 |
| 大改 `*Dim` 引入回归 | 尺寸散在几十处 | P0 先引用、不删对象；删对象放 P1，逐个页面回归 |
| 自由调时改坏倒计时 | 底层已支持任意时长，风险低 | 只动 UI，`SleepMath`/`armDuration` 不碰；补 `buttonLabel` 单测 |
| 24 小时时长读数怪 | `m:ss` 会显示 `720:00` | 5.5 先定 `h:mm:ss` 格式 |
| 对话框 vs 弹层圆角语义是设计取舍 | 擅自统一可能违背原意 | 写进 UI-SPEC 前先确认，不拍脑袋 |

---

## 8. 建议执行顺序

1. **第一部分 P0**（控件尺寸收敛 + 操作按钮封装）——产出可见、风险低，先做。
2. **第二部分**（定时自由调时）——逻辑简单，UI 重排为主，独立提交。
3. **第一部分 P1**（`*Dim` 收编）——最后做，留足回归时间。
