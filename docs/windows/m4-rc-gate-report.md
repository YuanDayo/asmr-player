# M4 加固与发布候选（RC）门禁验收报告

- 基线分支：`feat/windows-v1`（基于 `b63c24e` / Android `2.6.6-beta5`，未改 `version.json`）
- 验证环境：Windows 11 Build 26300.10251（注册表原始 ProductName=Windows 10 Home China），Intel 16 逻辑核，约 16 GB 内存，144 Hz / 150% 缩放，本机非管理员提权（per-user 安装全程无 UAC）
- 总体结论：**开发机可完成的门禁项全部通过**；Win10 22H2 干净环境矩阵、正式代码签名、8 小时/24 小时连续长稳 3 项未在本轮关闭（见 §4 诚实边界），不得视为已发布正式版

## 1. RC / GA 候选产物（全部用含本轮修复的最新代码重新构建）

| 产物 | 文件 | 大小 | SHA-256 |
|---|---|---|---|
| Beta 基线 | `desktopApp/build/releases/Kiite-0.9.0-per-user-x64.msi` | 125.1 MB | `541fb1c645dd79414ee074b71c4d8ebead2b20e33fb42aae3302a9e6b76c390b` |
| RC（1.0.0-rc.1，MSI ProductVersion 0.9.10） | `.tmp/pkg-rc/Kiite-0.9.10-per-user-x64.msi` | 125.1 MB | `94ac009565d0b15d21d0cfa7bde0f5d09fefcab48bbc460e1ce77219d0f7729b` |
| RC app-image | `.tmp/pkg-rc/Kiite-1.0.0-rc.1-app-image.zip` | 138.4 MB | `93942a98e280fa49197af2e583a16751fc097d2fb82116cc7a7086eaa7fe50ca` |
| GA（1.0.0） | `.tmp/pkg-ga/Kiite-1.0.0-per-user-x64.msi` | 125.1 MB | `4ae8a63a35797ec82472cbd4adde7406b27d79b2419a3d26ffdcf25f69161626` |
| GA app-image | `.tmp/pkg-ga/Kiite-1.0.0-app-image.zip` | 138.4 MB | `8bdc906e0705bead22eec576139dfedd179f431b506bf2aeca4d2d62c9dd1cba` |

- 每个 MSI / zip 同目录均有对应 `.sha256` 文件。
- `UpgradeCode` 固定 `5fabda9c-f464-436a-8e2d-e9bdff7cab65`；`longPathAware + PerMonitorV2 + asInvoker` manifest 已注入并读回验证；WiX 3.14 直出 per-user MSI（454 组件，HKCU KeyPath + RemoveFolder）。
- 上述包为**未签名测试包**（正式证书未到位），不得冒充正式发布包。

## 2. M4 Gate 逐项对照

| 门禁项 | 状态 | 证据 |
|---|---|---|
| Win11 per-user 安装 / Beta→RC→1.0.0 覆盖升级 / 卸载 / 重装 | 通过（15/15） | `docs/windows/m4-upgrade-matrix.md`（本轮针对新构建 RC/GA 重新执行）；16 张业务表两次 MSI 替换后逐行逐列与 Beta 基线一致，升级启动后 21 项业务与设置断言全通过 |
| 强杀崩溃恢复（热 WAL） | 通过 | ① 安装版运行中 `taskkill /F` 后重启，书签/进度/标签/校准全保留（升级矩阵步骤 10）；② `M4BoundaryAndDurabilityTest.crashHalt_processKilledWithHotWal_recoversCommittedAndRollsBackUncommitted`：子进程提交 40 条 + 另一连接持未提交写事务后 `Runtime.halt`，重启后已提交全在、未提交零进入 |
| 大曲库性能预算（7.4） | 通过（16/16 预算项） | `docs/windows/m4-performance-and-stability.md` / `.json`、`docs/windows/m4-5000-scan-benchmark.json`：5,000 文件首扫 4.0 s（≤60 s）、无变化增量 3.0 s / 跨重启增量 2.8 s（≤5 s）、热索引中位 9.6 ms（≤1.5 s）、切歌中位 322 ms（≤500 ms）、seek 恢复代理中位 163 ms（≤300 ms）、10,000 曲目常驻下播放 WorkingSet 峰值 181 MB（≤600 MB）、60 s 漂移 +1.9 MB、空闲 CPU 0.003%、播放 CPU 0.065%、设备切换后位置继续推进、冷启动窗口出现最大 1939 ms（≤3.0 s） |
| 视频 + 台本侧栏分栏 / 切换无残留 | 通过（7/7 检查） | 生产 `PlayerPage` + 真实 libvlc 两段冷暖主色视频：视频渲染进画布非黑（0.74）、帧间随时间变化（差异比例 0.116）、位置推进、切歌后主色翻转为冷色（B 164 > R 126，无暖色残留）且当前曲目切换正确、两侧 SRT 均侧栏解析、源文件哈希不变；截图 `.verify/player-video1-full.png` / `player-video2-full.png` 已人工目检 |
| 边界与耐久（路径逃逸/夹具/台本边界/备份） | 通过 | `M4BoundaryAndDurabilityTest`：根内 junction 指向根外时扫描剔除越界曲目且不触碰根外文件（回环 junction 不挂死）；编号/章节/变体/损坏压缩包金标准夹具；损坏 DOCX、GBK/UTF-8 混合、空/超大文本、歧义台本；备份白名单、重复恢复幂等、运行中并发写一致性；全链路只读（源媒体/封面/台本 SHA-256 不变） |
| 单测回归 | 通过 | `:desktopApp:test` 35 项（34 通过，1 项 5,000 文件基准按设计单独由性能脚本运行而 skipped）；`:shared:core:test` 615 项、`:shared:contract:test` 5 项全通过；Android 侧本轮未改动、未触碰 `version.json` |
| 诊断日志导出与脱敏复核 | 通过 | `LogSanitizer`（盘符/UNC/家目录路径、Cookie/Token/API Key、JWT、NUL 与 500 字单行限长）+ 滚动限体积 `AppLogger.readSanitizedLogs` 二次逐行脱敏；设置页「预览脱敏日志 / 导出」入口；`WinPathAndPlatformTest` 脱敏断言通过 |
| 联动禁用验证（无监听/无入口/无防火墙规则/无 hostgw） | 通过 | `scripts/check_desktop.py` 全通过（主源码无 `ServerSocket/DatagramSocket/SocketChannel` 等网络端点、无 `hostgw` 目录或模块、无联动/跨设备/配对等 UI 字样）；`verify_msi_install.py` 在真实安装进程按 PID 断言 TCP LISTENING=0、UDP=0、出站 ESTABLISHED=0 且防火墙 Kiite 规则零新增（M0 已存档，本轮架构未引入任何网络代码）；契约与边界文档归档于 `docs/windows-linkage-design/` 与 `docs/adr/ADR-0004-*.md` |
| 许可清单与 LGPL/GPL 复核 | 通过 | `docs/windows/libvlc-license-audit.json`（保留 236 个 LGPL/兼容插件、剔除 129 个 GPL/Lua/在线/网络插件）与随包 `THIRD_PARTY_LICENSES.txt`、`docs/windows/third-party-licenses.md` 一致；未引入 vlcj；本轮无新增第三方依赖 |
| MSI 与 app-image.zip 的 SHA-256 | 通过 | 见 §1 表；另 `package-report-*.json` 记录 |
| 《安装与卸载说明》定稿 | 已完成 | `docs/windows/install-and-uninstall.md`（含卸载保留数据位置、per-user 覆盖升级、单实例命名管道不监听端口说明） |

## 3. 本轮发现并修复的缺陷

1. **[P1，已修复] 视频未嵌入播放页画布**：真实 libvlc 把视频渲染到自建的独立 `VLC (Direct3D11 output)` 顶层窗口并带标题栏浮在界面上，播放页视频区为空白；首段视频尤其必现。
   - 根因一：JDK 17 中 `java.awt.Component.getPeer()` 已不可反射访问，旧 `findHwnd` 恒返回 `null`，`libvlc_media_player_set_hwnd` 从未拿到有效句柄。
   - 根因二：视频起播发生在 `PlayerPage` 组合出 `SwingPanel(Canvas)` 之前，且页面切换会销毁重建画布，句柄既拿不到也不稳定。
   - 修复：新增 `AwtHwndLocator`（枚举当前进程 `SunAwtCanvas` 子窗口，用 AWT 用户坐标 × DPI 缩放与 `GetWindowRect` 匹配）；新增窗口根层常驻视频宿主 `VideoHostOverlay` + 播放页占位 `VideoPanePlaceholder`（整个窗口生命周期只有一个 AWT Canvas，跨页/切歌句柄不变）；引擎对视频曲目在无句柄时挂起起播，句柄到达即播（`--vout=dummy`/`--no-video` 无头测试场景不挂起）。
   - 验证：视频探针 7/7 通过，源媒体哈希不变；`LibVlcRealEngineTest` 等既有测试全通过。
2. **[测量口径，已修正]** 性能探针三处不严谨：seek 延迟原先把 libvlc `get_time` 立即跳到目标值当作 0 ms；内存「漂移」取绝对值把释放内存误判为增长；视频探针把自身写入的 `源文件哈希前.json` 与新生成的 SRT 计入哈希对比导致误报。已分别改为「seek 后播放时钟从目标基线恢复推进 ≥100 ms 再扣除推进量」、仅正向增长判定、仅复核运行前已存在的源文件。
3. **[安全加固，已补]** 曲库扫描出口与图片/封面读取统一剔除路径链含重解析点（junction/符号链接）或真实路径越出根目录的条目，防止根内链接把根外文件索引进库或读取；未命中剔除时保持原扫描结果引用不动（增量复用快路径不变）。
4. **[脚本健壮性]** 升级矩阵 `taskkill` 输出按 UTF-8 解码中文 Windows 文本会抛 `UnicodeDecodeError`（无功能影响），已改为 `errors="replace"`。

## 4. 未关闭项（GA 前必办，不得视为已通过）

1. **Win10 22H2 干净环境矩阵**：本轮与上次矩阵均在 Windows 11（Build 26300）本机执行；干净 Win10 22H2 x64 虚拟机上的安装/升级/卸载与 DPI/输入法人工复核未执行，需在 GA 前用独立环境补跑并留存记录。
2. **正式代码签名**：OV 证书 / Azure Trusted Signing 未到位；当前 RC/GA 产物为未签名测试包，按计划书硬门禁 **GA 顺延不发布未签名正式包**。
3. **8 小时连续音频 / 24 小时综合稳定性**：本报告仅完成 60 秒级内存/CPU 趋势与 5,000 文件/10,000 曲目性能预算，**未用缩短测试冒充正式长稳**；需在连续无人值守窗口执行并在缓冲期完整重跑（若首轮失败）。
4. **列表滚动 P95 帧耗时**：未自动化，留待真机人工/帧追踪复核；输出设备切换仅在本机 2 个 mmdevice 输出间验证，物理蓝牙耳机/USB 声卡拔插未测。
5. 已知无未关闭的 P0/P1 功能缺陷（除上述环境/签名边界）；正式的全量缺陷台账与 Beta 用户反馈清单需在发布评审时汇总。

## 5. 复现命令

```powershell
# 升级矩阵（需本机非提权；会临时替换既有安装并在结束时恢复）
python scripts/verify_upgrade_matrix.py --allow-temp-replace

# 性能预算 + 视频/台本分栏（严格串行，约 3 分钟）
python scripts/verify_perf_and_video.py

# 静态门禁
python scripts/check_desktop.py

# 发布包（RC / GA）
python scripts/desktop_package.py --version-name 1.0.0-rc.1 --msi-version 0.9.10 --out-dir .tmp/pkg-rc
python scripts/desktop_package.py --version-name 1.0.0 --msi-version 1.0.0 --out-dir .tmp/pkg-ga
```
