# Kiite Player 液态玻璃（Liquid Glass）UI 与操作逻辑优化计划书

> 文档版本：v1.0（计划稿，未实施）
> 日期：2026-12-13
> 范围：只做「调研 + 计划」，本轮不改任何代码、不发版。
> 配套规范：`docs/UI-SPEC.md`、`docs/MOTION-SPEC.md`、`docs/ARCHITECTURE.md`、`HANDOVER.md`
> 内部视觉参考：仓库根 `liquid-glass-player/index.html`（自制的液态玻璃播放器 HTML 原型）

---

## 0. 一句话结论

把现在「iOS 玻璃」皮肤的**毛玻璃（frosted/haze）**升级为**液态玻璃（Liquid Glass）**：
在既有 `Haze + asmrShape + litEdge` 材质体系上补三类东西——**镜面高光随动、折射/色散、封面取色的环境光**，
并把播放页的「一张卡长大」形变与「封面↔迷你条」共享元素，扩展成更完整的**玻璃面板形变 + 交互按压**。
操作逻辑保持现有 `UI-SPEC §4` 手势语义表不变，只优化**材质反馈**与**面板进出场**，不重排信息架构。

> 关键边界：Android / Compose 无法调用 Apple 的 `glassEffect` 私有渲染管线。
> 本计划是「借鉴 iOS 26 Liquid Glass 的设计语言与开源 SwiftUI 播放器的交互做法，
> 用 Compose + Haze + 自定义绘制在 Android 上复刻」，不是移植 SwiftUI 代码。

---

## 1. 参考项目调研结论

### 1.1 设计语言本身：Apple Liquid Glass（iOS 26）

Apple 官方对 Liquid Glass 的定义是「一种半透明的新材质，像真实玻璃一样反射、折射周围环境，
颜色随内容和明暗环境智能变化，用实时渲染对动作做出镜面高光（specular highlights）反应」。
它从按钮、滑块、开关等最小元素，一直延伸到标签栏、侧边栏等导航层。

来源：Apple Newsroom（中文）[^apple]、liquid-glass.cc[^lgcc]

社区提炼的三条用法原则（直接指导本计划的分层策略）：

1. **玻璃只给「浮在内容之上的导航层」**（标签栏、侧边栏、顶栏），内容本身别全糊成玻璃；
2. 玻璃之上的元素用 fill / transparency / vibrancy，让它「属于这块材质」；
3. 稳态时避免内容与玻璃边缘相交，必要时重排或缩放以保证清晰。

来源：liquid-glass.cc[^lgcc]

### 1.2 开源播放器项目（重点参考）

| 项目 | 平台 / 技术栈 | 最值得借鉴的点 | 许可证 / 链接 |
|---|---|---|---|
| **Beans Music** | iOS，纯 SwiftUI，聚合网易云/QQ | iOS 26 原生液态玻璃 + 深浅自适应 + 9 套主题色 + 「液态/磨砂」可切换 + 封面动态取色驱动进度条/按钮/歌词高亮 | MIT，[Beans-Music](https://xiaodou0416.github.io/Beans-Music/) |
| **JellyAmp** | iOS / watchOS，SwiftUI + AVFoundation | iOS 26 Liquid Glass 效果 + 后台播放 + 锁屏控制，结构清爽可当「播放器壳」参考 | [JellyAmp](https://satsdisco.github.io/JellyAmp/) |
| **rift-music-app** | macOS，SwiftUI（AppKit 混合） | Liquid Glass UI + 灵动岛 + 离线下载，可看「桌面端怎么用玻璃」 | GPL-3.0，[repo](https://helpwanted.dev/projects/MustafaPatharia/rift-music-app) |
| **Aura Music** | iOS SwiftUI + Web | 「liquid-glass 播放器」从迷你条到全屏的完整层级，blur+saturation+depth | [Aura](https://quilio.dev/products/aura) |
| **AlgerMusicPlayer** | Vue3 + Electron（跨平台） | Apple Music 式「动态流态 UI」：全屏播放页从专辑封面采样生成磨砂流光，玻璃拟态 | [AlgerMusicPlayer](https://gh-proxy.com/en/blog/algermusicplayer/) |
| **LIZI（liziair）** | 桌面/移动/Web，`liquid-glass.js` | 折射型液态玻璃渲染引擎 + 100 种可视化形态 + 歌词演出，可拆读其 glass 实现 | [CSDN 介绍](https://blog.csdn.net/weixin_45787934/article/details/171315791) |

**最直接对标的是 Beans Music**：它既是「播放器」又是「液态玻璃」，且源码 MIT 可 Fork。
其余几个主要用来借鉴「播放器层级怎么分配玻璃 / 内容」和「封面取色」两条。

### 1.3 组件与效果实现库（用于理解「怎么画」，不直接引用）

| 项目 | 说明 | 参考价值 |
|---|---|---|
| `onlymoein/liquidglass-swift` | 用公开 API 在 SwiftUI 复刻 iOS 27 Liquid Glass（iOS 上走 Apple 自己的 glass） | 看 `.regular/.clear/.tint/.interactive()` 这套**材质状态划分** |
| `valzevul/Theseus` | 把 Liquid Glass 观感下放到 iOS 13+ | 看「低版本降级」怎么做得不像两个 App |
| `HoYeonPark1221/LiquidGlassEffects` | 暴露 macOS 全部 24 种 Glass 变体 + 53 种子变体 | 看「材质变体」颗粒度 |
| `rguillen-dev/LiquidGlass` | `glassEffect` 修饰符封装 | 看最小 API 面 |
| `liquid_glass_native`（Flutter） | iOS 26 原生玻璃、iOS 16–25 系统控件回退 | 看**分级回退**矩阵 |

汇总页：[Swift Package Index - liquid-glass](https://swiftpackageindex.com/keywords/liquid-glass)、
[Flutter liquid_glass_native](https://pub.dev/packages/liquid_glass_native/versions/0.1.0)

### 1.4 设计文章（规范来源）

`liquidglassdesign.com` 系列中文文章与本计划直接相关：

- [Liquid Glass 音乐播放器 UI：8 个设计和可以借鉴的做法](https://liquidglassdesign.com/zh/blog/liquid-glass-music-player) —— 播放页主参考；
- [SwiftUI Liquid Glass：glassEffect、容器和形变](https://liquidglassdesign.com/zh/blog/swiftui-liquid-glass) —— `glassEffectID` 形变；
- [Liquid Glass 控件：滑块、开关、菜单和搜索框](https://liquidglassdesign.com/zh/blog/liquid-glass-controls)；
- [Liquid Glass 标签栏和导航栏](https://liquidglassdesign.com/zh/blog/liquid-glass-tab-bar)；
- [Liquid Glass 卡片设计](https://liquidglassdesign.com/zh/blog/liquid-glass-card) —— 「什么时候该玻璃、什么时候保持普通」；
- [Apple glassmorphism 与 Liquid Glass：怎么一眼分清](https://liquidglassdesign.com/zh/blog/liquid-glass-vs-glassmorphism)；
- [Liquid Glass 无障碍：降低透明度、对比度](https://liquidglassdesign.com/zh/blog/liquid-glass-accessibility)；
- [网页上的 Liquid Glass：性能与回退](https://liquidglassdesign.com/zh/blog/liquid-glass-web-performance-fallbacks)；
- [Liquid Glass 背景与壁纸：什么样的背景好用](https://liquidglassdesign.com/zh/blog/liquid-glass-background)。

---

## 2. 现状盘点（kiiteplayer 已有什么）

- **玻璃皮肤已有**：`SkinStyle.EDITORIAL`（`id=kiite`，默认「iOS 玻璃（新）」），另有 CLASSIC / BRIGHT /
  DEEP_SEA / MINT / SAKURA / PAPER 六套皮肤。见 `ui/theme/Theme.kt`。
- **磨砂材质已有**：`dev.chrisbanes.haze` 的 `HazeState`；`AsmrCard.kt` 里
  `Modifier.asmrFrost()`（模糊+叠色，半径 20dp，浅色 tint 0.72 / 深色 0.60）与
  `Modifier.asmrBackdropBlur()`（只模糊不上色，给「玻璃压封面」用）。
- **形状 / 描边已有**：`asmrShape()`（玻璃皮肤 squircle、≥10dp）、`asmrTopShape()`、
  `asmrBorder()` / `glassEdge()`（上亮下淡的 1dp 渐变高光边）。
- **层级已有**：顶栏 / 底栏导航胶囊走玻璃，列表卡片走「半透明 + 大圆角」轻玻璃；
  深色下「大卡包小卡」已用透明行 + 分隔线规避。
- **形变已有**：播放页两档 `progress(0/1)` 是「同一张卡长大」；`LocalSharedElementScope` 做
  封面↔迷你条共享元素飞行；`MOTION-SPEC` 规定时长 / 曲线 / 可打断。
- **降级已有**：设置里的「实时毛玻璃」开关（`LocalLiveBlur`），关闭后退回半透明纯色；
  `MainActivity.isEmulator()` 下强制关实时毛玻璃；`Motion.scale` 简化动效。
- **内部原型已有**：`liquid-glass-player/index.html` 已用 CSS 做出一套更完整的液态玻璃观感
  （径向渐变高光 + 内阴影 + 描边 mask + 噪点 grain + 封面环境光 + 玻璃面板），是现成的「观感目标」。

---

## 3. 差距分析（核心）

当前「iOS 玻璃」本质是 **frosted glass / glassmorphism（高斯模糊 + 半透明叠色 + 静态上亮边）**；
离「Liquid Glass」差在下面几条。每条都对应一个明确动作。

| # | 维度 | Liquid Glass / 参考做法 | 现状 | 差距与动作 |
|---|---|---|---|---|
| G1 | 镜面高光（随动） | 高光随手势/姿态移动，实时渲染 | 只有静态 `litEdge` 上亮下淡 | 新增可随按压/滚动轻移的高光层（见 P2） |
| G2 | 折射 / 色散 | 玻璃边缘对身后内容做折射、棱镜色散 | 只有高斯模糊，无位移/色散 | 新增折射近似层（可降级，见 P1/P4） |
| G3 | 封面取色环境光 | 专辑封面采样生成模糊环境光 + 主色 | 只有背景预设 + 手动背景图 | 播放页自动封面取色 + 环境光（见 P1） |
| G4 | 交互玻璃（按压形变） | 按下玻璃轻微下沉/缩放 + 高光位移 | 标准 Miuix 按压反馈 | 统一 `PressFeedback` 为液态按压（见 P2） |
| G5 | 玻璃只给导航层 | 内容不玻璃、导航层玻璃 | 部分列表卡片也半透明 | 收紧「玻璃/非玻璃」分层规则（见 P3） |
| G6 | 面板形变（glassEffectID） | 小胶囊「长成」整张面板 | 已有播放页两档 + 封面飞行 | 扩展到更多/队列/歌词面板进出场（见 P3） |
| G7 | 深浅自适应 + tint | 玻璃随内容/明暗自适应 | 每皮肤固定 tint，不随封面变 | 玻璃 tint 可被封面主色驱动（见 P1） |
| G8 | 噪点 / 颗粒 | 玻璃带极淡噪点 grain | `noiseFactor = 0f` | 增加可选噪点层（见 P1，注意性能） |
| G9 | 无障碍降级 | Reduce Transparency / 增强对比 | 有 liveBlur 开关，但无对比增强 | 补「减少透明 + 对比度」档（见 P4） |

---

## 4. 优化方案（分阶段）

> 原则：**先材质原语，再逐页套用；操作逻辑只动反馈与进出场，不重排信息架构；每阶段可独立编译、
> 独立验收、独立提交。** 全程遵守 `UI-SPEC`（令牌、组件、手势）与 `MOTION-SPEC`（时长/曲线/可打断）。

### 阶段 0 —— 建立「液态玻璃」材质原语（地基）

目标：把液态玻璃的构成拆成可组合的令牌与绘制函数，其余阶段只做「套用」。

- 新增 `ui/theme/GlassSpec.kt`（或并入 `Dimens.kt` / `AsmrCard.kt`），定义材质令牌：
  - `Specular`（镜面高光：位置、强度、随动范围）
  - `Refraction`（折射：位移强度、色散强度、是否启用）
  - `EdgeLight`（边缘光：复用 `litEdge`，增强玻璃档）
  - `Tint`（玻璃 tint：默认 / 封面主色驱动）
  - `Grain`（噪点强度，默认 0 或极小）
  - `Bezel`（包边：iOS 27 的 bezel 观感，用内描边近似）
- 扩展 `AsmrCard.kt`，在 `asmrFrost` / `asmrBackdropBlur` 之上新增组合材质：
  `asmrLiquidGlass(shape, tint, interactive)`：模糊层 → 折射层 → 高光层 → 边缘光 → 噪点层。
  非玻璃皮肤 / 关 liveBlur / 滚动中按既有规则退化为纯色底（不新开退路分支）。
- **每个原语都要有性能开关**：折射与随动高光是最贵的两项，默认「轻量」，重效果留给播放页
  全屏态（有整屏封面当模糊源，收益最大）。

验收：`check_ui_tokens.py` 0 违规；`@Preview` 补齐浅/深/大字体；`assembleDebug` 通过。

### 阶段 1 —— 播放页视觉升级（最高 ROI）

目标：播放页是玻璃感最强、用户停留最久的地方，先在这里把 G1/G2/G3/G7/G8 落地。

1. **封面 → 环境光**：播放页把当前封面做「大模糊 + 提饱和 + 压暗」铺底（复用 HTML 原型
   `.bg-layer` 的思路），作为整页玻璃的模糊源；同时从封面采样一个主色，驱动进度条、播放键高光、
   歌词高亮的 tint（对标 Beans Music / AlgerMusicPlayer）。
2. **中央播放键液态化**：走带中间那颗大播放键加「径向高光 + 内阴影 + 按压缩放 + 主色内辉光」，
   观感对齐 `liquid-glass-player/index.html` 的 `.play`。
3. **进度条 / 音量条 / 滑块**：进度条加「内凹轨道 + 玻璃填充 + 拖动时高光跟随」；
   音量与 EQ 滑块统一用同一套玻璃滑块（对标「Liquid Glass 控件」）。
4. **玻璃面板形变起点**：播放页「更多」抽屉、播放列表、歌词、图片四张面板，从入口胶囊
   「长成」整张玻璃面板（扩展已有 `progress` 一张卡长大的思路，见 P3 的 G6）。

验收：真封面 + 真机/稳态模拟器截图对比；`scripts/ui_verify.sh` 走播放页全路径；
`scripts/jank_probe.sh` 前后掉帧率对比。

### 阶段 2 —— 交互反馈统一（操作逻辑的核心改动）

目标：把「液态玻璃的按压/滑动反馈」做成全项目一套，不破坏 `UI-SPEC §4` 的手势语义。

1. **统一 `PressFeedback`**：`ui/theme/PressFeedback.kt` 增加「液态按压」——按下时玻璃
   `scale ≈ 0.96` + 高光点向按压位置轻微移动 + 亮度微升；松开回弹走 `Motion` 可打断曲线。
   替换 `IconButton` / 走带钮 / 列表尾部操作 / 详情按钮的默认反馈（仅玻璃皮肤）。
2. **高光随动**：滚动或拖动进度时，玻璃高光沿运动方向做一次小幅、慢衰减的位移（G1）。
   只做「轻量位移」，不做真实物理折射，控制每帧成本。
3. **可点击玻璃的语义**：玻璃按钮 / 胶囊保持 ≥48dp 触控目标、带 `contentDescription`，
   不因材质变化吃掉 TalkBack 读法（延续 `UI-SPEC §2`）。

验收：随机抽 10 条操作路径核对与 `UI-SPEC §4` 一致；按压反馈在浅/深色下都清晰；无新增掉帧。

### 阶段 3 —— 全局分层 + 面板形变（G5/G6）

目标：把「玻璃只给导航层、内容保持普通」这条规则坐实，并把面板进出场从「硬切/淡入」升级为形变。

1. **分层规则坐实**：
   - 玻璃：顶栏、底栏导航胶囊、迷你条、弹层 / 抽屉 / 面板、播放页卡片。
   - 非玻璃：曲库作品卡、设置分组卡、列表行（浅色保留轻玻璃观感，深色已透明行）。
   - 写入 `UI-SPEC §2`，并让 `check_ui_tokens.py` 对「内容卡误用玻璃」给出提示（可选门禁）。
2. **面板形变**：把播放页已用的 `progress(0/1) 一张卡长大` 抽象成
   `MorphPanel`（入口胶囊 → 面板）通用转场，套到：更多抽屉、播放列表、歌词、图片、排序/筛选弹层。
   保留 `MOTION-SPEC` 的「一个进度量驱动全部、组合阶段不读 progress、布局高度恒定」三条硬约束。
3. **深浅与 tint 自适应**：玻璃 tint 在「无封面」时用皮肤固定值；「有封面」时用封面主色插值
   （G7），只在玻璃皮肤 + 实时毛玻璃开启时生效。

验收：三向切页 + 各面板进出场无跳版；深浅切换不残留旧色；`check_ui_tokens.py` 不新增违规。

### 阶段 4 —— 性能与无障碍降级（G9 + 兜底）

目标：液态玻璃越「重」，降级越要稳。

1. **折射成本评估（决策点）**：折射/色散在 Android 上没有便宜的通用 API（RenderScript 已废、
   自定义 shader 要引入 RenderNode/RenderEffect，风险高）。计划内先做**两档**：
   - 轻量档（默认）：只做「模糊 + 高光 + 边缘光 + 极淡色散描边」，不做真实位移折射；
   - 实验档（开关，仅真机 GPU 验证）：位移贴图 / 自定义 `RenderEffect` 近似折射。
   若实验档掉帧或兼容性差，则只保留轻量档 —— 观感已明显高于现有毛玻璃。
2. **无障碍**：新增「减少透明」档（对齐 iOS Reduce Transparency）：关透明、退回不透明底、
   关折射与随动高光，保留对比度；「增强对比」给玻璃文字加对比（对标「Liquid Glass 无障碍」）。
   与现有「实时毛玻璃」「简化动效」合成一套「性能与无障碍」三级降级矩阵。
3. **模拟器策略**：沿用 `isEmulator()` 强制关实时毛玻璃；`ui_verify.sh` 用半分辨率 +
   `wm size` 降载；真机才验折射/随动高光与帧率。

验收：三档降级矩阵逐档截图；系统关动画（animator_scale=0）功能照常；低端机不掉帧。

### 阶段 5 —— 验收与回归（收口）

- 全量回归 `MOTION-SPEC` 回归清单 + `UI-SPEC §7` 验收清单。
- 跑 `scripts/jank_probe.sh`（三组 `gfxinfo`）、`scripts/ui_verify.sh`（曲库/播放/设置全路径）。
- 确认 `check_ui_tokens.py` 基线仍为 0；`testDebugUnitTest` 全过。
- 更新 `docs/UI-SPEC.md` / `docs/MOTION-SPEC.md` 增补「液态玻璃材质」章节（把本计划落地后的
  规则固化进规范，避免回潮）。

---

## 5. 优先级与工作量估算

| 阶段 | 优先级 | 工作量 | 收益 / 风险 |
|---|---|---|---|
| 0 材质原语 | P0 | M | 地基，后续所有阶段依赖 |
| 1 播放页视觉 | P0 | L | ROI 最高，直接可见；风险：每帧成本 |
| 2 交互反馈 | P1 | M | 操作逻辑的核心观感提升；风险：反馈误伤可打断性 |
| 3 分层 + 面板形变 | P1 | L | 观感一致性；风险：形变组合阶段读 progress 的老坑 |
| 4 性能与无障碍 | P0 | M | 必须与 1 并行评估，不能最后补 |
| 5 验收回归 | P1 | S | 收口 |

建议执行顺序：**0 →（1 与 4 并行评估）→ 2 → 3 → 5**。
每次只发一个 commit，版本号 / CHANGELOG / 代码分开提交（沿用 `HANDOVER` 铁律）。

---

## 6. 验收清单（发版前逐项打勾）

- [ ] 玻璃材质有统一入口，页面层不再手写模糊 / 高光 / 折射
- [ ] 玻璃只出现在导航层与面板，内容卡未误用玻璃
- [ ] 播放页封面取色环境光 + 主色 tint 生效（换曲不残留旧色）
- [ ] 中央播放键、进度条、音量/EQ 滑块为同一套玻璃语言
- [ ] 按压/滑动反馈可打断、不破坏 `UI-SPEC §4` 手势语义
- [ ] 更多/播放列表/歌词/图片面板进出场为形变而非硬切
- [ ] 浅色 / 深色 / 大字体（1.3x）三态关键信息不截断
- [ ] 「减少透明 / 增强对比 / 实时毛玻璃 / 简化动效」降级矩阵逐档可用
- [ ] 系统关闭动画（animator_duration_scale=0）功能照常
- [ ] `check_ui_tokens.py` 基线 0、`testDebugUnitTest` 全过、jank 掉帧率不劣化

---

## 7. 风险与边界

1. **折射是最大不确定项**：真实折射/色散在 Android 无便宜通路，可能只能做到「轻量档」。
   计划已把它拆成可降级的实验档，不阻塞其余阶段。
2. **每帧成本**：随动高光 + 折射 + 噪点叠加会放大「让本来就在的东西每帧重画」这个既有教训
   （`MOTION-SPEC §7`）。所有随动都要求**在 draw/graphicsLayer 相位读状态**，禁止触发重组。
3. **形变老坑**：面板形变复用「一个进度量、组合阶段不读 progress、布局高度恒定」三条硬约束，
   不重蹈 `MOTION-SPEC §2.4` 的测量死锁。
4. **不重排信息架构**：本计划不改变一级标签、首页入口落点、手势语义表；如需「导航模型级改动」
   单独立项，不与本次混批。
5. **非玻璃皮肤不受影响**：所有新材质默认只在 `SkinStyle.EDITORIAL` + `LocalLiveBlur` 生效，
   经典/明快/深海等皮肤保持现状。

---

## 8. 参考链接汇总

[^apple]: Apple Newsroom（中文）：Apple 推出灵动活泼、赏心悦目的新软件设计（Liquid Glass），
  https://www.apple.com.cn/newsroom/2025/06/apple-introduces-a-delightful-and-elegant-new-software-design/
[^lgcc]: Liquid Glass — The Future of Apple Interface Design（含 Best Practices），https://liquid-glass.cc/

开源播放器 / 组件 / 文章链接见 §1.2 / §1.3 / §1.4。
