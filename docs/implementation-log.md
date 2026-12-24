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
