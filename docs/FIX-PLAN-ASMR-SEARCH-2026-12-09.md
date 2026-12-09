# asmr.one 标题检索：头图不显示 + 跳转作品页按钮被挡 · 计划书

> 生成日期：2026-12-09
> 触发：用户反馈「按照标题检索作品没抓取头图，且跳转作品页按钮被挡住」。
> 目标读者：接手的 AI / 开发者。本文只写「现象 → 根因 → 改哪 → 怎么验」，不含补丁。
> 范围约束：只动 asmr.one 在线搜索这条链路（`AsmrOneClient` + `LibraryScreen` 搜索结果行 + `AsmrOneWork` 模型），不碰 DLsite 搜索、不碰曲库本地搜索。

---

## 0. 执行前必读

1. 仓库根：`asmr-player`，源码 `app/src/main/java/com/kiite/player`。规则入口 `AGENTS.md`。
2. 构建（绝对路径 + `-p`，工作目录易漂移）：
   ```bash
   export JAVA_HOME=/d/android-dev/jdk/jdk-17.0.20.1+1
   export ANDROID_HOME=/d/android-dev/sdk
   export GRADLE_USER_HOME=/d/android-dev/gradle-home
   ./gradlew -p <repo> :app:testDebugUnitTest :app:assembleDebug --offline --console=plain
   ```
3. UI 回归：`scripts/ui_verify.sh <apk> <out> <mode>`，一次脚本跑完、不接管道。
4. 发版默认**预发布**（下一版 `2.6.2-beta1`，Pre-release，不动 `version.json`）。
5. 交付给文件路径清单：`python scripts/changes_md.py`。
6. **在线链路只能真机验**：模拟器 IPv6 连不上 `api.asmr.one`，头图 / 搜索 / 作品页 WebView 都只能真机截图确认（见工作记忆「环境坑」）。

---

# 第一部分：标题检索没抓取头图

## 1. 现象

在曲库搜索页切到「asmr.one」Tab、按标题搜索，结果列表里每一条**没有作品头图**，只显示一个 `LibraryMusic` 占位图标（灰色音符号）。

## 2. 根因（已定位到具体代码）

### 2.1 展示层只认 `thumbnailCoverUrl`，没有兜底

`LibraryScreen.kt:2071-2081`：

```kotlin
if (w.thumbnailCoverUrl != null) {
    AsyncImage(model = w.thumbnailCoverUrl, ...)
} else {
    Icon(Icons.Default.LibraryMusic, null, Modifier.size(IconSize.md))  // ← 占位图标
}
```

只要 `thumbnailCoverUrl == null`，就直接掉进占位图标。没有任何回退到 `mainCoverUrl`、也没有按 RJ 编号算封面的兜底路径。

### 2.2 模型字段是「有则取、无则 null」，接口不一定给

`core/AsmrOne.kt:41-42`：

```kotlin
@SerialName("mainCoverUrl")      val mainCoverUrl: String? = null,
@SerialName("thumbnailCoverUrl") val thumbnailCoverUrl: String? = null,
```

`AsmrOneParseTest` 的样例里这两个字段都返回了（`https://api.asmr.one/api/cover/285384.jpg?type=main` / `?type=240x240`），说明**官方 kikoeru 接口在标准情况下会返回**。但存在两类情况会导致 null：

1. **旧版接口 / 自建镜像 / 字段改名**：`mainCoverUrl` / `thumbnailCoverUrl` 是 kikoeru 较新版本的字段名，部分镜像或历史缓存里可能没有，或换成了别的名字（如 `cover` / `image`）。`ignoreUnknownKeys` 只保证「不报错」，不保证「取得到」。
2. **封面本身缺失**：部分作品确实没有封面，接口直接不给这两个字段。

### 2.3 项目里已有「按编号算封面」的成熟兜底，但没用上

DLsite 线已经解决了同类问题：**封面地址按作品编号直接算，不依赖作品页**（见 `core/Dlsite.kt` 的 `coverUrlsForCode` / `coverUrlFor`，工作记忆「DLsite」条）。asmr.one 的作品都有 `source_id`（RJ 编号），理论上可以复用这条 DLsite 图片 CDN 兜底：`img.dlsite.jp/modpub/images2/work/doujin/<编号ceil到千>/<编号>_img_main.jpg`。但当前 asmr.one 搜索结果行完全没接这条。

## 3. 方案

### 3.1 给 `AsmrOneWork` 加一个「最终封面」计算属性

在 `core/AsmrOne.kt` 的 `AsmrOneWork` 里加一个取值优先级明确的属性（纯函数，可单测）：

```kotlin
/** 结果行头图：优先缩略图，其次主图；都没有时按 RJ 编号走 DLsite 图片 CDN 兜底。 */
val coverUrl: String?
    get() = thumbnailCoverUrl
        ?: mainCoverUrl
        ?: code?.let { DlsiteParse.coverUrlsForCode(it).firstOrNull() }
```

优先级：
1. `thumbnailCoverUrl`（240×240，列表小图最合适，流量小）；
2. `mainCoverUrl`（大图，兜底用，展示层会被 `ContentScale.Crop` 裁成方形）；
3. `code`（RJ 编号）→ `DlsiteParse.coverUrlsForCode(code).firstOrNull()`（DLsite 图片 CDN 兜底）。

> 注意：`DlsiteParse.coverUrlsForCode` 返回的候选里第一张是主图 `_img_main.jpg`，没有主图时才落到 `_img_smp1.jpg`（见工作记忆「DLsite」条）。这里直接取 `.firstOrNull()` 即可，不需要自己再拼 URL。

### 3.2 展示层改用 `coverUrl`

`LibraryScreen.kt:2071` 的 `if (w.thumbnailCoverUrl != null)` 改成 `w.coverUrl?.let { ... }`，否则仍显示占位图标（真正没封面的作品保留占位，不硬塞一张错图）。

### 3.3 需要确认的一点（写代码前先核）

`DlsiteParse.coverUrlsForCode` 是否 `public`、是否在 `core` 包内可直接引用（`AsmrOneWork` 也在 `core` 包，同包无 import 障碍）。若它当前是 `internal` 或依赖了 `DlsiteParse` 的私有 helper，需要把封装边界理清——最省事的做法是**在 `AsmrOneWork` 内只做字段合并（thumbnail ?: main），RJ 兜底放到展示层或 `AsmrOneClient` 里调**，避免 `core` 数据模型反向依赖解析逻辑。

### 3.4 补单测

在 `AsmrOneParseTest.kt` 或新增用例里补：
- `thumbnailCoverUrl` 有 → 取 thumbnail；
- 只有 `mainCoverUrl` → 取 main；
- 两个都没有但有合法 `RJ` code → 走 DLsite 兜底得到非空 URL；
- 两个都没有且 code 非法（如 `BJ999999`）→ null，展示层走占位图标。

---

# 第二部分：跳转作品页按钮被挡住

## 4. 现象

搜索结果行的「浏览」（= 打开作品页 WebView）按钮被挡住 / 点不到，用户无法跳转作品页。

## 5. 根因（已定位到具体代码）

### 5.1 搜索结果行的 Row 布局没有「防溢出」约束

`LibraryScreen.kt:2052-2133`，每行是一个 `Row`：

```
[封面 44dp] 间距 [Column(weight 1f)：标题2行 + 副标题1行 + 可选进度条/详情] [TextButton「浏览」] [TextButton「下载/取消」]
```

问题链：

1. 中间 `Column(Modifier.weight(1f))` 的文字虽然 `overflow = Ellipsis`，**但 TextButton 是「固定内容宽」**（「浏览」「下载」「下载中…」「取消」四个文案宽度不一）。
2. 当作品处于**下载中 / 已完成 / 失败**状态时，中间 `Column` 里会多出 `DownloadProgressBar` + `downloadDetailText`（`maxLines=2`），这部分虽然不横向撑宽，但**会让整行高度变化**，右侧按钮在视觉上被往下挤，若行容器没有足够 `verticalAlignment` 处理，可能出现「按钮部分被 clip / 被进度条盖住」。
3. 更直接的一层：`Row` 没有 `.widthIn(max = ...)` / 没有 `horizontalScroll`，也没有让按钮 `wrapContentWidth` 之外再限制。当「标题副标题」较长 + 「下载中…」三个字按钮 + 「浏览」两个按钮总宽超过屏幕时，**右侧最末的按钮（「下载」或「取消」）会被挤出屏幕 / 被 `fillMaxWidth` 的 Row 裁掉**；而「浏览」紧挨它，同样可能被挤压到不可点。

### 5.2 与 DLsite 结果行对比

DLsite 结果行（`LibraryScreen.kt:2021`）右侧**只有一个** `TextButton`（「下载」或「购买页」），而 asmr.one 行右侧有**两个** `TextButton`（「浏览」+「下载」）。这是 asmr.one 行更容易溢出的结构性原因——它比 DLsite 行多一个固定宽按钮。

## 6. 方案

### 6.1 给右侧按钮区收口，消除横向溢出

把「浏览」和「下载/取消」两个 TextButton 放进一个 `Row`（或 `FlowRow`）并显式约束：

- 按钮区不加 `weight`（保持内容宽），但**给整行 `Row` 加 `.heightIn(min = ...)` 并对齐**，避免下载态高度变化把按钮往下挤；
- 若仍可能溢出：把「浏览」改成图标按钮（`IconButton` + `OpenInNew`/`Web` 图标，`contentDescription = "打开作品页"`），只占 48dp 固定宽，替换掉文字「浏览」占的可变宽。这样右侧按钮区的总宽是「固定 48 + 固定「下载」」，基本不会溢出。

### 6.2 明确「浏览」按钮的触控层级

当前「浏览」是 `TextButton`，与「下载」并排。若判断「被挡」是「下载态进度条把它盖住」而非「横向溢出」，则应：

- 把下载进度条 / 详情文字**从中间 `Column` 里挪到整行底部**（或限制 `Column` 的 `maxLines` 让整行高度稳定），保证右侧按钮始终垂直居中、不被进度条顶到 clip 边界。

### 6.3 需要先定的交互细节（写代码前确认）

- 「浏览」是否必须保留文字？改成图标（外链图标 + `contentDescription`）会省宽度，但要确认用户能看懂图标含义；若不改图标，则保留文字但给按钮区独立 `Row` 并限制宽度。
- 「下载中…」状态下右侧按钮是「取消」，此时「浏览」是否仍要保留？建议保留（下载中可以边下边看作品页），但要确保两按钮不重叠。

### 6.4 验收（真机）

- [ ] 按标题搜索，结果行头图正常显示（有图作品有图、无图作品是占位图标而非错图/白块）。
- [ ] 「浏览」按钮在任何状态（空闲 / 下载中 / 已完成 / 失败）都可点、不被裁、不被进度条盖住。
- [ ] 「下载」「取消」按钮同样完整可点。
- [ ] 浅色 / 深色两套都截一遍（搜索页 asmr.one 结果）。
- [ ] 窄屏（小字号 / 横屏）下右侧按钮不溢出。

---

## 7. 影响文件

预计改动（以实际为准）：

- `app/src/main/java/com/kiite/player/core/AsmrOne.kt`（`AsmrOneWork` 加 `coverUrl` 计算属性，或加字段合并）
- `app/src/main/java/com/kiite/player/ui/LibraryScreen.kt`（结果行：头图取 `coverUrl` + 右侧按钮区收口）
- `app/src/main/java/com/kiite/player/core/DlsiteParse.kt`（如 `coverUrlsForCode` 非 public，需放开封装）
- `app/src/test/java/com/kiite/player/core/AsmrOneParseTest.kt`（补封面优先级用例）
- `app/src/main/assets/CHANGELOG.md`（两条：修复 头图 / 修复 按钮被挡）

交付时给文件路径清单（`scripts/changes_md.py`），两件事**分开提交**（头图一个 commit、按钮一个 commit），版本走预发布通道。

---

## 8. 风险

| 风险 | 说明 | 处置 |
|---|---|---|
| RJ 兜底封面取到 DLsite 站内横幅/样图 | DLsite 无会话时封面请求会重定向成横幅 | 复用 `DlsiteParse.coverUrlsForCode` 已有的「尺寸校验 / 编号匹配」守卫，不自己拼 URL |
| `core` 模型反向依赖解析逻辑 | `AsmrOneWork` 是纯数据类，不宜 import `DlsiteParse` | 字段合并放模型，RJ 兜底放展示层或 `AsmrOneClient`（见 3.3） |
| 按钮改成图标后用户看不懂 | 省宽度 vs 可读性的取舍 | 6.3 先定；默认保留文字 + 独立 Row 约束，图标是兜底 |
| 在线链路只能真机验 | 模拟器连不上 asmr.one | 验收全在真机截图，不依赖模拟器 |
| 下载态整行高度变化挤按钮 | 进度条 + 详情文字让行变高 | 6.2 约束高度 / 挪进度条，保证按钮垂直居中 |

---

## 9. 建议执行顺序

1. **第一部分**（头图）——根因清楚、改动小，先做；`coverUrl` 优先级 + 单测一条龙。
2. **第二部分**（按钮被挡）——真机先截一张「下载中」和「空闲」两张现状图确认是横向溢出还是被进度条盖住，再定 6.1 / 6.2 走哪条。
3. 两处分开 commit、各自 CHANGELOG 一条，一起走 `2.6.2-beta1` 预发布。
