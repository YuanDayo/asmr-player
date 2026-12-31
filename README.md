# Kiite Player

**本地优先的 ASMR 作品库与播放器**：Android 正式版已发布，**Windows 版即将上线**

作品页 AI 台本按轨识别 / 翻译 / 多选批量 · 本地 AI 字幕与翻译 · 在线资源直达下载 · 备份恢复与换机

[![最新正式版](https://img.shields.io/github/v/release/YuanDayo/asmr-player?label=最新正式版&color=2ea44f)](https://github.com/YuanDayo/asmr-player/releases/latest) [![最新测试版](https://img.shields.io/github/v/release/YuanDayo/asmr-player?include_prereleases&label=最新测试版&color=fb8c00)](https://github.com/YuanDayo/asmr-player/releases)
[![累计下载](https://img.shields.io/github/downloads/YuanDayo/asmr-player/total?label=累计下载&color=blue)](https://github.com/YuanDayo/asmr-player/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-3ddc84?logo=android&logoColor=white)](https://developer.android.com)
[![Windows](https://img.shields.io/badge/Windows-10%20%2F%2011%20%E5%8D%B3%E5%B0%86%E4%B8%8A%E7%BA%BF-4f74b8?logo=windows&logoColor=white)](#windows-版即将上线)
[![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20%26%20Desktop-7f52ff?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![License](https://img.shields.io/github/license/YuanDayo/asmr-player?label=License&color=lightgrey)](LICENSE)

[**⬇ 下载 Android 正式版（稳定）**](https://github.com/YuanDayo/asmr-player/releases/latest) ｜ [下载测试版（Pre-release）](https://github.com/YuanDayo/asmr-player/releases) ｜ [Windows 版预告](#windows-版即将上线) ｜ [更新日志](CHANGELOG.md) ｜ [**使用说明**](docs/USER-GUIDE.md) ｜ [常见问题](#常见问题)

![Kiite Player](docs/promo/banner-2.6.6.png)

> 作者 **@Lipal_Desu** ｜ B 站主页：<https://space.bilibili.com/636898526> ｜ 开源地址：<https://github.com/YuanDayo/asmr-player> ｜ 反馈与建议：[Issues](https://github.com/YuanDayo/asmr-player/issues)

---

## 为什么选 Kiite Player

- **不用整理文件**：散落在各子文件夹里的音频、视频、图片、台本自动归成一部作品，不改文件名、不挪位置。
- **台本真的能用**：六档自动匹配 + 逐句高亮跟读；作品页可按音轨识别、翻译或续译，也能多选音轨批量处理，支持双语对照与导出。
- **本地优先、无套路**：曲库与记录都在本机，无需注册、没有广告与付费功能；备份恢复、一键换机、失效路径重定位都考虑到了。
- **一处曲库，双端体验**：Android 现在就能用；Windows 桌面版正在上线前最后验收，源码已在同一仓库持续开发。

## 下载与安装（新用户看这里）

**1. 下载安装包**

打开 [Releases 页面](https://github.com/YuanDayo/asmr-player/releases)：

| 通道 | 适合谁 | 说明 | 去哪下 |
| --- | --- | --- | --- |
| **Android 正式版（稳定）** | 只想稳定使用、不想折腾的用户 | 不带 `beta` 后缀；应用内「检查更新」对正式版用户只推正式版 | [**下载最新正式版**](https://github.com/YuanDayo/asmr-player/releases/latest)（自动跳到最新正式 Release） |
| Android 测试版（Pre-release） | 想提前体验新功能的用户 | 带 `beta` 后缀，在 [Releases 页面](https://github.com/YuanDayo/asmr-player/releases) 置顶显示；新功能先发测试版，稳定后进入正式通道 | [查看测试版](https://github.com/YuanDayo/asmr-player/releases)（点开最上面一条带 `Pre-release` 的版本） |
| 历史版本 | 需要回退或对比 | 全部旧版本都留在 Releases 里 | [全部 Releases](https://github.com/YuanDayo/asmr-player/releases) |
| **Windows 版（即将上线）** | 想在电脑上用的用户 | Windows 10 22H2 / 11 x64 · 桌面端安装包；正在做上线前最后验收与签名流程 | **暂未开放**，上线后在本页与 Releases 同步公布 |

> **Windows 版预告**：桌面端已完成主要功能与发布候选构建，目前处于上线前最后验收阶段，**下载入口尚未开放**。届时会与 Android 版共用本仓库的 Releases，源码也已放在同一仓库的 `shared/` 与 `desktopApp/` 模块，详见 [Windows 版即将上线](#windows-版即将上线)。

- 每个 Android Release 下都有 `com.kiite.player-<版本号>.apk` 安装包，以及 `v<版本号>-sha256.txt` 校验文件（可选核对）。
- 文件名带 `beta` / `alpha` / `rc` 的是测试版（GitHub 上标为 *Pre-release*）；不带的是正式版。**测试版可以直接装正式版，正式版不会收到测试版推送。** 两个入口：只想稳定用就点「下载正式版」，想尝鲜就点「测试版」。

**2. 安装**

- 系统要求：**Android 8.0（API 26）及以上**。
- 手机点开下载好的 APK；系统提示时允许浏览器 / 文件管理器「安装未知应用」，按提示完成安装。
- 升级安装会保留数据；只有卸载重装才会清空应用数据（曲库文件夹本身不受影响）。

**3. 首次启动**

1. 看完功能介绍与使用须知（引导可随时在「设置 → 其他 → 关于 → 功能介绍与教程」重看）。
2. 允许**所有文件访问权限**（台本、封面可能是任意文件类型，只给音频权限会读不到）。
3. 到「曲库 → 选择文件夹」，选中存放作品的根目录，等待扫描完成即可播放。

**4. 更新**

- **应用内更新**：「设置 → 其他 → 关于 → 检查更新」。发现新版本后可直接在应用内**下载安装包 → 校验 SHA-256 → 拉起系统安装器**；断网可续传，校验不一致会删除下载文件并拒绝安装。测试版用户也能收到更高的测试版。
- 也可以回到 Releases 手动下载新版覆盖安装（数据保留）。
- 应用启动后会在后台静默检查一次更新；不想弹窗可在「设置 → 其他 → 关于」打开「启动时不提示更新」，仍可手动检查。

### 权限说明（都只在用到时引导）

| 权限 | 用途 |
| --- | --- |
| 所有文件访问 | 扫描曲库目录中的音频、视频、图片与台本（txt / lrc / srt / ass / docx / pdf 等） |
| 通知 | 后台播放控制、下载进度、更新与导入提示 |
| 显示在其他应用上层 | 「桌面歌词」浮窗（不用可不给） |
| 安装未知应用 | 应用内更新下载校验完成后拉起系统安装器（不用应用内更新可不给） |
| 忽略电池优化 | 可选：长时间后台播放更稳（设置 → 系统兼容与权限里自检） |

---

## 这是什么

把解压好的 ASMR 作品文件夹交给它就行，**文件不用改名，也不用挪位置**：

- 自动把每部作品识别成一个「总项目」，把散落在各子文件夹里的音频、视频、图片、台本统合在一起；
- 自动匹配台本并在播放时逐句高亮跟读，匹配不理想可以手动指定；
- 接入 **DLsite**（按 RJ 编号识别作品信息、登录、已购同步与下载）与 **asmr.one**（搜索免费作品并原生下载入库）；
- 所有曲库与记录都存在本机，**不需要注册账号，没有广告，也没有付费功能**。

一个典型的曲库目录：

```text
asmr/
└── RJ01234567_作品名/
    ├── 01_track.mp3
    ├── 01_track.lrc
    ├── script/01_track.txt
    ├── images/01.png
    └── cover.jpg
```

## 功能亮点

### 曲库与播放

- **自动识别项目与章节**：按曲库根目录第一级子目录归并作品，识别 RJ / VJ / BJ 等编号；作品内再按子文件夹切分章节。
- **多格式**：音频 mp3 / flac / m4a / wav / ogg / opus / ape 等；同时支持**视频播放**（mp4 / mkv / webm 等）与作品**图片查看**（可全屏翻看）。
- **播放列表与后台**：跨章节、跨格式统合当前作品的全部曲目；Media3 后台播放，通知栏 / 锁屏控制，点击通知回到应用。
- **桌面歌词**：播放页外悬浮显示当前歌词，可拖动、自动贴边、双击回到应用。
- **听感与习惯**：五段均衡 + 低音增强 / 环绕 / 响度增益（只作用于播放输出，不改源文件）；倍速、A-B 循环、睡眠定时（1 分钟～24 小时，可渐停）；日 / 周 / 月收听统计与每日目标。

### 台本

- **自动匹配六档**：同名 → 同编号 → 父子目录 → 同作品不同子文件夹 → 整项目共用 → 名称相似（编号不同不会误配）。
- **多格式**：txt / md / lrc / srt / **vtt** / ass / docx / pdf；带时间轴或行首标时间的纯文本都能逐句高亮、点句跳转。
- **阅读体验**：重新打开自动回到**上次读到的位置**；台本与插图可**同屏分栏**并拖动比例；时间轴支持单句微调、整体偏移、批量复制到其他集。
- **手动指定**：任意曲目可手动选择台本覆盖自动匹配，随时清除回落。
- **可选写入标签**：默认绝不改原文件；主动操作时才把歌词写进 MP3 `USLT` / FLAC `LYRICS` / M4A `©lyr`。
- **AI 字幕与自动翻译**：本地 Silero VAD + SenseVoiceSmall 识别生成带时间轴字幕（默认本地 Hy-MT3 翻译，也可用自配的 OpenAI 兼容云端 API），模型应用内按需下载或导入，支持原文/译文/双语与导出 SRT/VTT；作品页可**多选音轨批量翻译 / 识别**，按顺序串行处理；详见 [使用说明 · AI 字幕与自动翻译](docs/USER-GUIDE.md#4-ai-字幕与自动翻译重点)。

### 在线资源与下载

- **DLsite**：内置登录、已购作品同步、在线搜索与直接下载；作品名 / 社团 / 封面 / 标签 / 声优按 RJ 编号自动补全。
- **asmr.one**：搜索免费作品，树形勾选具体文件，默认勾选推荐音频（mp3 > wav > flac 去重），保持站内目录结构落盘后自动重扫。
- **下载队列**：暂停 / 续传 / 取消 / 重试，重启应用后接着跑；压缩包下载完可直接**原子解压入库**，重名自动另存，损坏包不留半成品。
- **作品体检 / 台本匹配报告**：空作品、可疑小文件、跨作品重复、缺台本的逐首清单，设置主页一键进入。

### 数据安全、备份与换机

- **原子写入**：设置与各类记录统一临时文件 + fsync + 原子移动；损坏文件会改名为 `.corrupt` 留证，不再静默丢一整张表。
- **备份清单（v2）**：导出的备份记录每个数据文件的大小与 SHA-256；导出前自校验、写临时文件再落盘；**DLsite 登录状态（Cookie）默认不导出**，只在确认框单独勾选才带。
- **恢复先预览**：导入时先展示来源、目标目录、兼容性、逐文件恢复计划（合并 / 覆盖两种模式），确认后才写入；合并模式默认只补缺失的数据文件，设置与头像需单独勾选「恢复设置与头像」（覆盖模式默认勾选）；覆盖前自动快照，失败自动回滚；内容相同的文件跳过，重复导入幂等。
- **一键换机**：旧手机直传新手机，逐个文件校验摘要，不一致时报错并保留新机原文件；设置类恢复失败会回滚。
- **失效路径重定位**：作品改名或整个曲库换位置后，重新扫描时自动把历史、书签与续播进度里的旧路径换到新位置（有歧义时保持原样，不删记录）。

### 界面与易用性

- 看板娘全新图标、默认冰青主题：HyperOS 风格组件、大标题随滚动收进磨砂条、悬浮胶囊底栏；浅色 / 深色 / 跟随系统，多套配色皮肤、背景预设与自定义背景图。
- 无障碍：图标按钮与可点击图片带读屏描述；浅色 / 深色 / 大字体（1.3x+）均有界面预览与静态门禁检查。
- **更新引导**：首次启动引导带要点说明；更新后只自动弹出一次更新日志，新功能教程可从更新日志或「设置 → 其他 → 关于 → 功能介绍与教程」手动进入。

## Windows 版即将上线

Windows 桌面端定位为**本地优先的桌面曲库与播放器**，与 Android 共用 `shared:core` 的扫描、台本与数据模型，界面使用 Compose Desktop：

- **本地曲库与播放**：大曲库快速扫描与增量更新、音频播放、视频嵌入播放页、台本逐句跟读、书签与播放进度。
- **整理与安全**：作品信息与标签整理、校准与备份恢复；SQLite 本地存储、源文件只读保护、路径重解析点防护。
- **首发边界**：Windows V1 不包含在线下载、AI 字幕/翻译与跨设备联动；联动仅保留契约文档与代码级边界，不监听任何端口、不添加防火墙规则。
- **当前状态**：功能、性能与发布候选门禁已完成，正在做 Windows 10 22H2 干净环境、正式代码签名与长时间稳定性验收。**下载入口尚未开放**，正式安装包与发布说明会在上线时于本页和 Releases 公布。

开发计划、架构决策与验收记录见 [docs/windows/](docs/windows/) 与 [docs/adr/](docs/adr/)。

## 常见问题

**Q：Windows 版什么时候可以下载？**
Windows 版已完成主要功能与发布候选构建，正在做上线前最后验收与签名流程，**暂未开放下载**；上线后会第一时间在本页与 [Releases](https://github.com/YuanDayo/asmr-player/releases) 公布，详见 [Windows 版即将上线](#windows-版即将上线)。

**Q：为什么一定要「所有文件访问」权限？**
台本与封面可能是 txt / pdf / docx / 任意图片类型，只申请音频读取权限无法读取它们；权限只在首次使用曲库时引导。

**Q：台本没匹配上怎么办？**
先在「设置 → 工具 → 台本匹配报告」看看哪些作品缺台本；进入作品详情后可在具体曲目旁手动指定台本。

**Q：备份会带走登录状态吗？**
默认**不会**。导出弹窗里勾选「同时包含 DLsite 登录状态」才会带 Cookie；导入时也要单独勾选才会写回。备份文件没有加密，请妥善保管。

**Q：换手机怎么办？**
同一局域网下用「设置 → 一键换机」直接直传数据与曲库，或先导出备份文件到新手机导入，再重新选择曲库目录。

**Q：桌面歌词没有显示？**
它需要「显示在其他应用上层」权限；到「设置 → 系统兼容与权限」检查悬浮窗授权与省电策略。

**Q：怎么支持作者？**
应用免费且无广告、无付费功能。如果愿意请作者吃顿饭，可在「设置 → 其他 → 捐赠支持」内自愿扫码；捐赠不解锁任何功能。

**Q：打不开 GitHub 下载怎么办？**
可尝试在 Releases 页面换网络环境，或手机浏览器里打开同一链接；应用内更新也使用 GitHub 发布源。

## 开发与构建

需要 **JDK 17** 与 **Android SDK**（compileSdk / targetSdk 35，minSdk 26）。

```bash
# 单元测试（纯 JVM，不依赖设备）
./gradlew :app:testDebugUnitTest --offline

# Debug 包
./gradlew :app:assembleDebug --offline
```

Windows 桌面端与共享核心（打包需额外的 WiX / jpackage 工具链，见 [docs/windows/install-and-uninstall.md](docs/windows/install-and-uninstall.md)）：

```bash
# 共享核心与桌面端测试
./gradlew :shared:core:test :shared:contract:test :desktopApp:test --offline
```

- Release 签名包需要本地的 `keystore.properties`（见 `docs/SECURITY.md` 与 `docs/RELEASE-SPEC.md`）：
  `./gradlew :app:assembleRelease --offline -PrequireReleaseSigning=true`
- 版本号唯一权威源是 `app/build.gradle.kts` 顶部的 `appVersionName` / `appVersionCode`，发布流程见 [docs/RELEASE-SPEC.md](docs/RELEASE-SPEC.md)。
- 质量门禁：`python scripts/check_version.py`、`python scripts/check_ui_tokens.py`、`python scripts/check_a11y.py`、`python scripts/sync_changelog.py --check`。

### 项目结构

```text
asmr-player/
├── app/                     Android 应用（Jetpack Compose）
│   └── src/main/java/com/kiite/player/
│       ├── core/            纯 Kotlin 逻辑：扫描、台本解析/匹配、标签读写、路径重定位、教程数据、格式化
│       ├── data/            持久化与网络：设置、各类 JSON 存储、原子写、备份/恢复、DLsite / asmr.one 客户端、更新检查
│       ├── domain/          Controller：把 data 能力包成 StateFlow + 挂起函数
│       ├── ai/              本地语音识别（Sherpa-ONNX）与翻译（Hy-MT3 / OpenAI 兼容云端）
│       ├── ui/              Compose 界面 + MainViewModel（唯一 ViewModel）与组件、主题令牌
│       ├── playback/        Media3 ExoPlayer、MediaSessionService、A-B 循环、音效、睡眠定时、桌面歌词
│       ├── download/        下载前台服务与通知
│       ├── update/          应用内更新：下载（断点续传）、SHA-256 校验、拉起安装器
│       ├── transfer/        一键换机：发现、协议与传输引擎
│       ├── pdf/             PDFBox 抽取台本文字
│       └── util/            SAF 路径还原、权限、相册保存
├── shared/                  Android 与 Windows 共用的纯 Kotlin 核心与联动契约
│   ├── core/                扫描、台本、路径键、数据模型与业务纯逻辑（零 Android 依赖）
│   └── contract/            设备联动预留契约（V1 不实现网络功能）
├── desktopApp/              Windows 桌面端（Compose Desktop + libvlc 播放 + SQLite）
├── app/src/test/            Android 纯 JVM 单元测试
├── docs/                    架构、测试、UI 规范、发布流程、Windows 计划与验收报告
└── scripts/                 版本/日志/UI 令牌/无障碍/桌面打包检查与设备验收脚本
```

### 更多文档

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)：模块划分与关键设计
- [docs/TESTING.md](docs/TESTING.md)：测试分层与门禁
- [docs/UI-SPEC.md](docs/UI-SPEC.md)：界面令牌与交互规范
- [docs/RELEASE-SPEC.md](docs/RELEASE-SPEC.md)：版本与发布规则
- [docs/SECURITY.md](docs/SECURITY.md)：签名证书与数据说明
- [docs/windows/m4-rc-gate-report.md](docs/windows/m4-rc-gate-report.md)：Windows 端发布候选门禁验收报告
- [docs/regression-checklist.md](docs/regression-checklist.md)：真机回归清单与已验记录
- [docs/performance-report.md](docs/performance-report.md)：JVM 基线与真机性能采样
- [CHANGELOG.md](CHANGELOG.md)：完整更新日志

## 感谢名单

- 特别鸣谢“外卖被绑架”的捐赠

感谢每一位愿意支持 Kiite Player 的朋友。应用内「设置 → 其他 → 关于」或「设置 → 其他 → 捐赠支持」也能看到感谢名单；捐赠完全自愿，不解锁任何功能。

## 许可

代码以 [MIT License](LICENSE) 开源，© 2026 Lipal_Desu。`pdfbox-android` 遵循 Apache-2.0。
