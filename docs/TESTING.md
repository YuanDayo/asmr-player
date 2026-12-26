# 测试体系与门禁（批次 8 / F）

> 目标：把「哪些东西已经被自动验证、哪些只能靠设备、出了问题怎么复现」写清楚，避免用单测数量代替真实验证，也避免后续改动把已有规则改坏。

## 1. 分层

| 层 | 位置 | 跑法 | 覆盖什么 |
| --- | --- | --- | --- |
| 纯 JVM 单测 | `app/src/test/java/com/kiite/player/{core,data,domain,playback,transfer,update}` | `./gradlew :app:testDebugUnitTest --offline` | 扫描/分组/去重、台本匹配与校准、阅读状态、关系重定位、备份清单与恢复回滚、下载状态机、睡眠定时、A-B、音效、传输协议、DLsite/asmr 解析、版本比较等 |
| 文件/网络边界测试（仍跑在 JVM） | 同上（`TemporaryFolder` + 自写 `ServerSocket` 迷你 HTTP / TCP） | 同上 | JSON 原子写、`.corrupt` 隔离、备份快照/journal 回滚、传输分帧与 SHA-256 校验、下载落盘与空间/重名/解压 |
| 静态门禁 | `scripts/check_ui_tokens.py`、`scripts/check_a11y.py`、`scripts/check_version.py`、`scripts/sync_changelog.py --check`、`scripts/test_semver.py` | 本地 + CI（`release.yml` / `validate-version.yml`）；其中 `check_a11y.py` 目前只在本地/发布前执行，CI 接入待补 | 页面层禁裸 dp/硬编码颜色/裸动效；图标按钮必须可读、点击图片必须有描述；版本号与更新日志一致 |
| 性能基线（JVM） | `core/PerformanceBaselineTest` | 单测的一部分 | 600 首扫描/重扫、19 文件备份校验与编解码、500 首×50 台本匹配的数量级 |
| 设备验收 | `scripts/ui_verify.sh`、`scripts/perf_probe.sh`、`docs/regression-checklist.md` | 有设备时人工执行 | 曲库→播放→台本/图片→返回→横竖屏、各皮肤与弹层、内存/帧统计 |

> 现状（2026-12-26）：**101 个测试文件 / 850 个用例**（debug 与 release 一致）；没有 instrumented test，UI 行为仍需真机/模拟器。

## 2. 关键规则对应的测试（改前先看这里）

| 规则 | 主要测试 |
| --- | --- |
| 台本匹配确定、歧义标注、跨作品不匹配 | `ScriptMatcherTest`、`ScriptWizardTest`、`ScriptReportPlanTest` |
| 台本校准/批量/复制/对齐 | `ScriptCalibrationTest`、`BatchCalibrationTest`、`CalibrationCopyTest`、`ReadingStateTest` |
| 扫描去重、增量复用、大目录可取消 | `ArchiveScanTest`、`IncrementalScanTest`、`LargeLibraryScanTest`、`ProjectGrouperTest` |
| 文件移动/重命名后不丢关系与播放记录 | `RelationRelocatorTest`、`TrackPathRelocatorTest`、`FileAnchorsTest` |
| 数据安全（原子写/损坏隔离） | `AtomicFilesTest`、各 `*Store*` 相关用例 |
| 备份清单 v2、Cookie 默认不含、v1 兼容 | `BackupRestoreTest` |
| 恢复预览、默认不覆盖、快照回滚、幂等 | `BackupRestoreTest` |
| 下载任务生命周期、暂停续传、重启恢复、失败分类 | `DownloadTaskTest`、`DownloadTaskBoardTest`、`DlsiteDownloadFlowTest`、`DlsiteDownloadTest`、`DownloadFilesTest`、`ZipImportTest` |
| 睡眠定时/渐停/代际不串扰 | `SleepTimerTest`、`SleepRuleTest`、`SleepMath` 相关用例 |
| 换机清单校验、旧清单兼容、损坏拒绝 | `TransferProtocolTest` |
| 展示文案与时间格式口径 | `TimeFormatTest`、`ProjectTextsTest`、`SizeFormatTest` |

## 3. 静态门禁怎么用

```bash
python scripts/check_ui_tokens.py      # 新增硬编码颜色 / 裸 dp / 裸 tween/spring
python scripts/check_a11y.py           # IconButton 无名称、SubcomposeAsyncImage 无描述
python scripts/check_version.py        # 版本号/version.json/CHANGELOG 一致性
python scripts/sync_changelog.py --check
python scripts/test_semver.py
```

- 注意：`check_a11y.py` 已在 `docs/TESTING.md` 纳入本地/发布前门禁，但 `.github/workflows/release.yml` 的接入步骤因推送令牌权限（`workflow` scope）暂未入库，补上后 CI 才会自动拦截。规则见脚本头部注释：图标按钮必须有 `Icon` 的非空 `contentDescription`、`Text` 或 `Modifier.semantics { contentDescription = ... }`；`SubcomposeAsyncImage` 不允许 `contentDescription = null`。已知自带描述的组件集中在 `LABELED_COMPONENTS`，新增同类组件时在这里登记并保持内部有描述。
- 两个门禁都是**零基线**（有违例即失败），不走「先入库再慢慢修」。

## 4. 设备验收

```bash
# 全量主链路：曲库 → 播放 → 台本/图片切换 → 返回 → 横竖屏（含 PASS/FAIL 断言）
scripts/ui_verify.sh <apk> <输出目录> acceptance

# 性能采样（冷启动、内存、列表滚动与横竖屏帧统计）
scripts/perf_probe.sh .verify/perf-2026xx
```

- `ui_verify.sh` 自带模拟器启动与 `adb` 连接（同一命令内完成）；`setup` 模式用于首次建测试曲库。
- 各模式与截图清单见 `docs/regression-checklist.md`。
- 设备侧结果（帧率、内存、真机字体缩放/横竖屏/挖孔）**不能**用 JVM 单测代替，未执行前在报告与审计里保持「待验证」。

## 5. 新增测试的约定

1. 纯规则先放 `core/`，用 JUnit4 + `TemporaryFolder`，不依赖 Android 框架；时间/随机/网络要可注入或使用固定值。
2. 涉及写盘的测试建在临时目录，不触碰真实用户目录；异常场景（截断、篡改、目录占位、空间不足）优先用文件系统构造，不 mock 内部实现。
3. 性能相关只钉数量级（见 `PerformanceBaselineTest` 的宽松阈值），输出 `PERF ...` 行到测试 XML，便于对比报告；不要在单测里做严格 benchmark 断言。
4. 新增 UI 图标按钮/可点击图片时同时补 `@Preview`（浅色/深色，必要时 1.3x 大字体），并保证 `check_a11y.py` 通过。
5. 相关文档：`docs/ARCHITECTURE.md`（结构）、`docs/UI-SPEC.md`（视觉与无障碍规则）、`docs/regression-checklist.md`（人工回归）、`docs/performance-report.md`（性能基线）。
