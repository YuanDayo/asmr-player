# M4 升级矩阵与安装版崩溃恢复实测报告

- 总体结果：**全部通过**（15 / 15）
- 操作系统：Windows 11（注册表原始 ProductName=Windows 10 Home China）（Build 26300.10251，DisplayVersion 26H2）
- 当前进程管理员提权令牌：`False`（MSI 安装/升级/卸载均以 `/qn` 静默非提权执行）
- 测试数据目录（隔离 `KIITE_DATA_DIR`，未触碰真实用户库）：`D:\lipal\workbuddy\spaces\2026_12_12_00-34-51\kiite\asmr-player\.tmp\upgrade-matrix\user-data`
- Beta 包复用先前构建的真实 `0.9.0` MSI（`BuildInfo=0.9.0-beta`）；RC 为本次构建 `1.0.0-rc.1`（MSI `ProductVersion=0.9.10`）；GA 为 `1.0.0`（MSI `1.0.0`）。

## 1. 步骤明细

| # | 验收步骤 | 结果 | 关键证据 |
|---|---|---|---|
| 1 | Beta 0.9.0 per-user MSI 安装成功 | 通过 | `{"rc": 0, "entries": [["HKLM", "0.9.0"]]}` |
| 2 | 生产装配预置业务数据种子成功（书签/标签/评分/集合/校准/进度/手动台本/路径映射） | 通过 | `{"rc": 0}` |
| 3 | Beta 应用首次打开预置数据库并正常退出（exit 0），业务表逐表内容不变 | 通过 | `{"exitCode": 0, "exitedCleanly": true, "windowFound": true, "windowHwnd": 68500, "windowAppearedMs": 1509}` |
| 4 | 覆盖升级到 RC（MSI 0.9.10）免提权成功、DisplayVersion=0.9.10、程序 jar 已替换 | 通过 | `{"rc": 0, "displayVersions": ["0.9.10"], "jarChanged": true}` |
| 5 | Beta→RC MSI 替换后（启动前）全业务表逐行逐列与 Beta 完全一致 | 通过 | `{"tableCounts": {"roots": 1, "path_map": 1, "works": 2, "tracks": 3, "track_scripts": 3, "track_manual_script": 1, "reading_positions": 1, "calibration": 1, "bookmarks": 1, "progress": 2, "history": 1, "listening_daily":…` |
| 6 | RC（1.0.0-rc.1）启动后 21 项业务与设置保留断言全通过 | 通过 | `{"launch": {"exitCode": 0, "exitedCleanly": true, "windowFound": true, "windowHwnd": 852916, "windowAppearedMs": 1939}, "failures": []}` |
| 7 | 覆盖升级到 1.0.0 GA（MSI 1.0.0）免提权成功、DisplayVersion=1.0.0、单条产品登记 | 通过 | `{"rc": 0, "displayVersions": ["1.0.0"], "jarChanged": true}` |
| 8 | RC→1.0.0 MSI 替换后（启动前）全业务表逐行逐列与 Beta 基线完全一致 | 通过 | `{}` |
| 9 | 1.0.0 GA 启动后全部业务与设置保留断言通过 | 通过 | `{"launch": {"exitCode": 0, "exitedCleanly": true, "windowFound": true, "windowHwnd": 265208, "windowAppearedMs": 1506}, "failures": []}` |
| 10 | 运行中 taskkill /F 强杀进程后重启恢复（窗口正常、WAL 完整、书签/进度/标签/校准全保留） | 通过 | `{"killedPid": 15848, "taskkillRc": 0, "relaunch": {"exitCode": 0, "exitedCleanly": true, "windowFound": true, "windowHwnd": 396284, "windowAppearedMs": 1507}, "verifyFailures": []}` |
| 11 | 卸载 GA 后程序清理、用户数据目录与数据库字节级保留 | 通过 | `{"uninstallRc": 0, "dbShaUnchanged": true}` |
| 12 | 卸载后重新安装 GA 能直接识别保留的数据库且全部记录完整 | 通过 | `{"reinstallRc": 0, "verifyFailures": []}` |
| 13 | 最终卸载完成，注册表与安装目录零残留、源媒体库 SHA-256 全程未变 | 通过 | `{"entriesLeft": [], "mediaUnchanged": true}` |
| 14 | 用户默认数据目录保护（全程隔离 KIITE_DATA_DIR 与 kiite.data.dir） | 通过 | `{"guardedFiles": ["kiite.db", "settings.json"], "unchanged": true}` |
| 15 | 恢复原 0.9.0 per-user 安装 | 通过 | `{"entries": [["HKLM", "0.9.0"]]}` |

## 2. 关键结论与版本号规则发现

1. **覆盖安装阶段零写入**：Beta→RC→1.0.0 两次 MSI 替换后（应用启动前），全部 16 张业务表的行与列值与 Beta 基线逐行一致；启动升级后应用后，进度、历史、书签、标签、评分、简介、自定义标题、智能集合规则、时间轴校准偏移、阅读位置、手动台本与路径映射全部保留。
2. **RC 的 MSI `ProductVersion` 必须严格递增且小于 GA `1.0.0`**：Windows Installer `MajorUpgrade` 按 `ProductVersion` 前三段数值比较，若 RC 直接使用 `1.0.0` 而 GA 也是 `1.0.0`，同版本号覆盖不会触发旧版移除链。本测试将 RC 映射为 `0.9.10`（显示名/`BuildInfo` 仍为标准 SemVer `1.0.0-rc.1`），实测可顺畅升级到 `1.0.0`。正式发布流水线应固定这一映射规则（或 RC 用 `0.9.9x` / `0.99.x` 递增序列）。
3. **强杀恢复**：安装版在打开窗口并运行中对 PID 执行 `taskkill /F` 后，热 WAL 由 SQLite 在下次打开时恢复；重启窗口正常出现、业务数据完整。
4. **卸载与重装**：per-user 卸载不删除隔离数据目录，`kiite.db` 卸载前后 SHA-256 完全一致；重装后直接识别既有数据库。最终卸载后 HKLM/HKCU 卸载项与程序安装目录均已清理，测试媒体库全部源文件哈希不变。

## 3. 未覆盖项（诚实边界）

- 本机系统为 Windows 11（Build 26300.10251），干净 Windows 10 22H2 机器上的同款矩阵仍需在 GA 发布前用独立环境跑一遍。
- 当前包未接入正式 OV 代码签名（外部硬门槛未到位）。

原始 JSON 与 MSI SHA-256 已归档至 `docs/windows/m4-upgrade-matrix.json`；详细日志保留于 `D:\lipal\workbuddy\spaces\2026_12_12_00-34-51\kiite\asmr-player\.tmp\upgrade-matrix`。
