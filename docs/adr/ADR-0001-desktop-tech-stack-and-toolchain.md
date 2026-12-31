# ADR-0001：Windows 桌面技术栈、工具链、存储引擎与打包链路锁定

- 状态：已接受（M0 锁定）
- 日期：2026-12-31
- 适用范围：Kiite Windows V1（M0–GA）

## 背景

计划书要求在 M0 锁定 Compose Multiplatform、Kotlin、JDK 17 小版本、WiX 3.14、JVM PDFBox、SQLite 方案与图片加载方案，同时保证桌面构建与 Android 构建解耦（桌面任务不要求 Android SDK）。

## 决策

### 1. 技术栈与版本锁定

| 组件 | 锁定版本 | 说明 |
|---|---|---|
| 构建 JDK | Microsoft OpenJDK **17.0.20.1+1** | `jvmToolchain(17)`；jpackage 与 WiX 3.14 均在该 JDK 上实测 |
| Gradle | **8.11.1** | 沿用仓库 wrapper |
| Kotlin | **2.2.21** | 与 Android 基线一致，不升级安卓 Miuix/AGP |
| Compose Multiplatform | **1.8.2** | `org.jetbrains.compose` + `org.jetbrains.kotlin.plugin.compose` |
| `shared:core` | Kotlin/JVM 模块 | 58 个原 `core` 文件 + 3 个纯 playback 规则文件；包名不变；零 Android/Compose 导入 |
| `shared:contract` | Kotlin/JVM 纯数据模块 | 仅基础枚举与 ID/分页值类型；无 IO/网络/SQL |
| `desktopApp` | 单一桌面模块（包分层） | 包：`bootstrap` / `app` / `ui` / `data` / `library` / `playback` / `script` / `organize` / `platform`；不建 `hostgw` 包 |
| SQLite | **sqlite-jdbc 3.46.1.3**（替代优先项 SQLDelight） | 见下方理由 |
| JVM PDFBox | **3.0.5** | 实现 `core.PdfTextExtractor` 注入 `ScriptParser`；DOCX 直接复用 `core.DocxText` |
| JNA / jna-platform | **5.17.0** | libvlc 薄封装、Win32 文件/卷/托盘/媒体键/回收站互操作 |
| 日志门面 | **slf4j-api 2.0.16 + slf4j-nop 2.0.16**（运行时 nop） | PDFBox/sqlite 内部日志不外泄到控制台洪泛；业务日志统一走自带滚动脱敏 `AppLogger` |
| 图片加载 | **JDK/Skia 内置解码（ImageIO / Skia Image.makeFromEncoded → toComposeImageBitmap）+ 有界 LRU** | 不引入 Coil：减少第三方依赖审计面、包体与离线磁盘缓存策略冲突；封面缓存按相对路径与更新时间作键，限制 96 张与单文件 40 MiB |

### 2. 为什么用 sqlite-jdbc 而不是 SQLDelight

- 桌面数据层需要精确掌控 **WAL 模式、`VACUUM INTO` 一致性快照、事务锁（`synchronized(db.lock)`）与自研版本化迁移链及迁移前快照**；直接使用 JDBC `PreparedStatement` 最透明，避免注解/SQL 代码生成与 KMP 插件耦合。
- 迁移失败或损坏恢复有完整的事务与快照回滚控制权（`MigrationAndBackupTest` 故障注入测试验证）。
- 代价是 SQL 字符串手写：以 `DomainModels` + `RecordMappers` 集中映射缓解字段漂移。

### 3. 打包链路决策（jpackage + 资源补丁 + WiX 3.14 直出 per-user MSI）

实测 JDK 17.0.20.1 的 jpackage 结论：

1. JDK 17 jpackage **没有 `--app-image` 复用参数**：先产出 MSI 再修改目录无法让原 MSI 正确包含新文件；若直接对原始 app-image 目录用 `jpackage --type msi` 内部封装，无法在 `jpackage` 的 WiX 调用之间插入 `libvlc/` 与 manifest 资源补丁。
2. 因此采用确定性三段式（脚本 `scripts/desktop_package.py`）：
   - **第一步**：`gradlew :desktopApp:createRuntimeImage :desktopApp:flattenJars :desktopApp:jar` 生成 jlink 内嵌运行时（`desktopApp/build/compose/tmp/main/runtime`，因 jlink `--strip-native-commands` 去掉了 `bin/java.exe`，就绪判据用 `lib/modules`）与合并后的单一 fat jar（`flattenJars/flattened.jar`）；随后在脚本中直接调用 JDK `jpackage.exe --type app-image --runtime-image ...` 产出 app-image（JVM `--add-opens` 参数通过 `--java-options` 与 `.cfg` 双重写入）。**注意：jpackage 对 `--type app-image` 拒绝 `--win-upgrade-uuid`（报「选项对于类型 [app-image] 无效」），固定 UpgradeCode 改由第三步 WiX `<Product UpgradeCode=...>` 落地，效果与 `--win-per-user-install` + `--win-upgrade-uuid` 等价。**
   - 实测补充：
     1. Compose 1.8.2 插件的 `createDistributable` 任务硬依赖 `downloadWix`/`unzipWix`，其固定下载 **WiX 3.11.2**（`wix311.zip`）而非计划书要求的 **WiX 3.14**，且本机 JVM HTTPS 访问 GitHub 抛 `certificate_unknown`（`PKIX path building failed`）；即使排除 `downloadWix`，`unzipWix` 也会因缺少 zip 失败。
     2. 插件默认 jlink 模块只含 `java.base/java.desktop/java.logging/jdk.crypto.ec`，**不含 `java.sql`**，会让 SQLite JDBC 在打包运行时报错；已在 `desktopApp/build.gradle.kts` 的 `nativeDistributions.modules(...)` 中显式加入 `java.sql`、`java.naming`、`java.management`、`jdk.unsupported`。
     因此打包脚本直接驱动 jpackage app-image，MSI 完全由固定 **WiX 3.14** 生成。
   - **第二步**：把许可审计后的 `bundled-libvlc` 放到安装根 `Kiite/libvlc/`（与 `LibVlcRuntimeLoader.locateLibVlcDir()` 的 `jpackage.app-path` 父目录定位一致）；复制 `THIRD_PARTY_LICENSES.txt` 与 `libvlc/COPYING.LIB`、`COPYING.txt`；jpackage 生成的 `Kiite.exe` 默认带**只读文件属性**，须先清除 `FILE_ATTRIBUTE_READONLY` 再用 Win32 `BeginUpdateResourceW` / `UpdateResourceW`（`bDeleteExistingResources=FALSE`）把仓库版本管理的 `desktopApp/packaging/Kiite.exe.manifest` 写入 `Kiite.exe` 的 `RT_MANIFEST #1`（写后恢复原属性并读回校验 `longPathAware`、`PerMonitorV2`、`asInvoker`）。压缩为 `Kiite-<version>-app-image.zip` 并生成 `.sha256`。
   - **第三步**：直接基于**已注入 manifest 与 libvlc 的最终 app-image 目录**生成 WiX 3.14 `.wxs`（`<Wix>` 根节点、`Product Codepage="936"`、`SummaryCodepage="936"`），调用 `candle.exe` / `light.exe` 输出 per-user MSI：
     - `Package InstallScope="perUser"`、`ALLUSERS=2`、`MSIINSTALLPERUSER=1`（与 jpackage `--win-per-user-install` 等价）；
     - 安装目录 `[LocalAppDataFolder]\Programs\Kiite`；
     - `UpgradeCode="5fabda9c-f464-436a-8e2d-e9bdff7cab65"`（固定不变）+ `<MajorUpgrade Schedule="afterInstallInitialize" />`；
     - 每个文件组件 `Guid` 由相对路径 SHA-256 确定性生成（RFC4122 布局），满足 `ICE38` 使用 HKCU `RegistryValue` 作 `KeyPath`（`File KeyPath="no"`），支持覆盖升级正确替换与卸载清理；
     - 目录树为通过 `ICE64` 配置 `<RemoveFolder On="uninstall">` 清理组件（只删空目录）；固定 per-user 包用 `-sice:ICE91 -sice:ICE90` 抑制仅针对可变 `ALLUSERS`/per-machine 场景的提示；
     - 开始菜单与桌面快捷方式（HKCU 注册表 KeyPath，Target 用 `[INSTALLFOLDER]Kiite.exe` 避免 ICE69）；
     - **不包含任何卸载删除用户数据的自定义 Action**，卸载保留 `%LOCALAPPDATA%\Kiite` 与用户曲库。
3. `--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED` 与 `--add-opens=java.desktop/java.awt=ALL-UNNAMED` 由 `desktopApp/build.gradle.kts` 的 `jvmArgs` 注入（并在打包脚本中校验 `.cfg` 包含），仅用于视频 `SwingPanel` 中 AWT Canvas 的原生 HWND 获取（传给 `libvlc_media_player_set_hwnd`）。不使用非法访问、不影响沙箱签名（Windows 无 Apple 沙箱 entitlements 约束）。

### 4. 基准机锁定与首版性能预算确认（计划书 7.4）

固定基准机：

- CPU：**Intel Core i5-14450HX**（10 物理核 / 16 逻辑线程，Raptor Lake）
- 内存：**15.6 GB 物理内存（约 16 GB 档位）**
- 存储：本机 SSD（NVMe/PCIe）
- GPU：NVIDIA GeForce RTX 5060 Laptop GPU + 核显双显卡
- 操作系统：**Windows 11 家庭中文版 / 家庭版（Windows 11 Home）Build 26300**，64-bit

实测结果与预算结论（详见 `docs/windows/m0-5000-scan-benchmark.json`）：

- 5,000 文件（100 作品 × 50 WAV）全量扫描**含元数据读取与全部 5,000 个 `FileAnchors` 锚点同步计算**仅 **2,122 ms**（2,356 文件/s），远低于 ≤60 s 预算（预算余量约 28 倍，因此无需把锚点拆出首扫事务以外的特殊模型；UI 扫描仍在后台线程执行并显示进度、可取消）。
- 干净增量 1,238 ms、跨重启快照增量 1,060 ms、100 文件改动增量 1,161 ms，均远低于 ≤5 s 增量预算。
- 锚点独立抽样补算速率约 **11,366 文件/s**。
- 冷启动到可交互 ≤3.0 s、热索引打开 ≤1.5 s、首音 ≤500 ms、seek ≤300 ms、空闲内存 ≤600 MB、CPU 占用、P95 帧耗时与 8h/24h 长稳预算**沿用计划书 7.4 首版上限**，在 M2–M4 继续在该固定基准机上测录，不在 M0 虚报未完成的 8h/24h 指标。
- 安装包预算：目标 ≤220 MB。M0 本机实测产出 MSI **125.07 MiB（131,147,285 字节，454 个组件）**、app-image.zip **138.4 MiB**，均显著低于预算；SHA-256 与安装/0.9.0→0.9.1 升级/卸载 13 项实测全过报告见 `docs/windows/m0-msi-verification.md`（per-user MSI 的 ARP 卸载项由 Windows Installer 服务按 per-user 上下文登记，卸载后零残留、用户数据保留）。

### 5. CI 与 Skiko 软件渲染结论

- `windows-latest` 无物理 GPU，桌面 `test` 任务默认设置 `skiko.renderApi=SOFTWARE`（可用环境变量 `SKIKO_RENDER_API` 覆盖）。Compose UI 壳测试 `DesktopUiSmokeTest` 在 `SOFTWARE` 下实测通过（首页/曲库/正在播放/设置四入口导航、空态、设置关于区滚动断言与截图全部通过）。
- GitHub Actions 工作流 `.github/workflows/desktop-ci.yml` 只在 PR 与 main push 触发（控制私有仓库 2 倍计费分钟），PR 不读取任何签名密钥；CI 产物为明确标注的未签名测试包，不自动发 Release。
- 若远端 `windows-latest` 非交互会话下 Compose UI 壳测试出现会话 0 窗口初始化异常，按 7.1 预案将 CI 的 `DesktopUiSmokeTest` 移到本机 Windows 流水线定期执行并归档报告，不伪造 CI 结果。

## 后果

- `:desktopApp` 编译与运行不需要 Android SDK；但 Gradle 根工程在配置 `:app` 时需要 `ANDROID_HOME`（本机设为 `D:\android-dev\sdk`）。GitHub `windows-latest` 预装 Android SDK 不阻塞 CI；纯桌面最小化 CI 环境后续可按条件配置隔离 `:app`。
- `ui-tooling-preview` 已从桌面运行时依赖移除，减小包体与依赖面。
