# 2.7 实施记录（批次索引）

> 每个批次的完整审计（现状/处理/验证/未验证/风险）在 `docs/baseline-audit.md` 对应章节；
> 本文件只做索引与提交对照，不重复细节。`docs/baseline-audit.md` 按约定保持未跟踪、不提交。
>
> 规模演进：批次 5 后 66 类 / 603 例 → 批次 6 后 74 类 / 663 例 → 批次 7 后 78 类 / 693 例 → 批次 8 后 81 类 / 703 例（debug 与 release 一致）。所有提交本地完成，未推送到远端时以各批审计为准。

| 批次 | 范围 | 代表提交 | 关键产物 | 验证结果 |
| --- | --- | --- | --- | --- |
| 0 | 基线审计 | （仅文档，不提交） | `docs/baseline-audit.md` §1–§9 | 人工确认审计结论 |
| 1 | A1–A3 导航/状态/队列 | 见 `docs/baseline-audit.md` §10 | 导航/队列/状态修正 | 单测 + 模拟器回归记录（§10） |
| 2 | A4–A6 更新/浮窗/反馈 | 见 §11 | 更新校验、浮窗、反馈收口 | 单测 + 校验失败保护（§11） |
| 3 | B1–B3 匹配/校准/持久化 | `cf3bfe9`、`45a2804`、`a0efc48` | 匹配依据/歧义、批量校准复用、关系锚点与路径重定位 | 单测（§12） |
| 4 | B4–B6 阅读/图片/诊断 | `05341b2`、`fca2f4a`、`6e3379a`、`99ca1c5` | 阅读位置、图文并行、只读诊断 | 单测（§13） |
| 5 | C1–C6 曲库与元数据 | `6c745e2`、`cf25189`、`40cbb4f`、`9ae505d`、`2175d13`、`10b0832`、`890388b` | 筛选可恢复、元数据优先级、DLsite 分项状态、批量撤销、体检报告 | 66 类 / 603 例（§14） |
| 6 | D1–D6 下载与播放服务 | `4029d0f`、`f628765`、`dc219b4`、`2dfe072`、`925d83f`、`7dbf012`、`fc5eaa7` | 下载任务看板/续传/原子导入、播放策略与音频设备、系统兼容页、睡眠渐停与音效释放 | 74 类 / 663 例（§17） |
| 7 | E1–E4 数据安全/备份/换机 | `4e725e6`、`ab67f9d`、`a16e425` | `AtomicFiles` 原子写；备份 v2 清单/预览/回滚；Cookie 默认不备份；路径重定位；换机 SHA-256 校验 | 78 类 / 693 例（§18） |
| 8 | F/G 工程、测试、无障碍 | `6902e33`、`7959c58`、`8b65ed1`、`3908134` | 纯函数抽取（`TimeFormat`/`ProjectTexts`）；`check_a11y.py` + CI；组件预览；性能基线；设备验收 `acceptance`/`perf_probe`；`TESTING/regression-checklist/performance-report` | 81 类 / 703 例；门禁全过（§19） |
| 9 | 发布候选验证 | 见本批提交（文档） | `docs/release-readiness.md`、本文件 | 本地签名 release 构建/指纹/版本/门禁/单测全过；发布动作 NO-GO 待版本 bump 与设备验收（§20） |

## 2026-12-26 整体审查计划（阶段 1–4 + 收尾）

按《Kiite 整体审查与改进计划书》推荐默认（Q1–Q8）实施，主提交 `a48452a`，收尾提交见本轮同步记录。

| 阶段 | 范围 | 关键产物 | 验证 |
| --- | --- | --- | --- |
| 1 WP-A | 备份合并语义、统一资产清单、下载目录口径 | 恢复设置/头像独立勾选与快照回滚；`UserDataAssets`（JSON 备份 v3 含自定义封面/背景/导入台本，换机含云端收藏与队列）；`UserDataPaths` 路径重写；`DownloadPaths` 与下载管理双来源保存位置 | 单测（`BackupRestoreTest`、`UserDataAssetsTest`、`DownloadPathsTest`） |
| 2 WP-B/C | 云端导航统一、下载任务看板统一 | `CloudNavHost`/`CloudRouteStack` 显式栈 + `SaveableStateHolder`；详情动作一致与缓存去重；`DownloadTaskUi` 映射；下载页/文件选择/已购/曲库改读 `downloadTasks`；通知栏暂停/取消同时更新看板 | 单测（`CloudNavTest`、`DownloadTaskUiTest`）+ 真机抽查 |
| 3 WP-D | 旧版详情移除、教程合并、术语与入口收敛、主题三态、权限降级、弹窗/子页头收口 | 统一来源名 asmr.one；「云端待下载」与来源标签；首页/设置入口去重；`ThemeCycle`；受限模式与去授权入口；全部页面 `AlertDialog` 改 `AppDialog`；`SubPageTopBar` | 单测（`ThemeCycleTest`）+ 真机抽查 |
| 4 WP-E | 死代码/未用依赖/文档清理，巨型文件拆分 | 删 `SearchSourceSegment`/`FilterMenu`/`DownloadTaskBlock`/`searchOpen` 链路与 navigation-compose/cupertino；Player/Library/Settings/Home 拆分；`MainViewModelAsmrDownloads` 扩展 | 编译 + 单测 + 门禁 |
| 收尾 | 残留旧状态收口、剩余弹窗、受限入口补全、真机验证 | 见上；`docs/ARCHITECTURE.md` / `docs/TESTING.md` / `docs/regression-checklist.md` §14 | 851 用例；签名 release 构建与 `apk_cert.py` 通过；真机 WLZ-AN00 非破坏性验证见 §14 |

未验证/遗留：真实下载的连续排队与通知栏暂停/取消未在真机触发（会写真实曲库）；备份导入/覆盖恢复未在真实数据上执行（JVM 单测覆盖）；未做 TalkBack 与全皮肤全屏适配；`MainViewModel`（约 4000 行）仍可按领域继续拆分；asmr.one 自定义下载目录、首页模块合并按 Q4/Q7 默认仍然延后。

## 交付物位置

| 文件 | 用途 |
| --- | --- |
| `docs/baseline-audit.md` | 基线、逐批审计与未验证项（本地未跟踪） |
| `docs/implementation-log.md` | 本索引 |
| `docs/TESTING.md` | 测试分层、门禁与加测约定 |
| `docs/regression-checklist.md` | 人工/设备回归勾选表 |
| `docs/performance-report.md` | JVM 性能基线实测 + 设备采样待测表 |
| `docs/release-readiness.md` | 发布候选就绪结论、证据与人工发布步骤 |
| `docs/UI-SPEC.md` | 视觉/无障碍规则与逐批落地状态 |
| `docs/ARCHITECTURE.md` | 分层与模块规模说明 |
| `CHANGELOG.md` | 用户更新日志（发布段落，CI 校验） |

## 发版状态提示（2026-12-24 更新）

- 已发布：`v2.6.3-beta7`（109，2026-12-23）与 `v2.6.3-beta8`（110，2026-12-24，Pre-release；含应用内下载更新修复、新功能教程、首启引导优化、捐赠二级页与弹窗布局修复）。
- 当前 `appVersionName/appVersionCode` 为 `2.6.3-beta8 / 110`；`version.json` 仍为 `2.6.2 / 102`（预发布期预期，正式版才更新并 purge）。
- 下一次发布需先升版本号与写 CHANGELOG，由人工审批后执行；不要覆盖已有 Release 资产。
- 设备验收记录见 `docs/regression-checklist.md` §13 与 `docs/performance-report.md` §2；批次 9 的 `docs/release-readiness.md` 为 beta6 基线历史审批材料，当前状态以本段与 Releases 为准。
