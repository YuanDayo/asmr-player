# Kiite Player 回归检查表（2.7）

> 用途：每次推测试版 / 正式候选前按表抽查；标「自动」的项有脚本或单测兜底，标「设备」的必须在真机或模拟器上做。
> 记录方式：把结果写在对应版本下的副本或 `docs/baseline-audit.md` 对应批次；**未执行就保留未勾选**，不要事后补勾。
>
> 自动化入口：
> - `scripts/ui_verify.sh <apk> <out> acceptance`：曲库 → 播放 → 台本/图片 → 返回 → 横竖屏（带 PASS/FAIL）
> - `scripts/ui_verify.sh <apk> <out> <mode>`：`setup` / `play` / `read` / `wide` / `pad` / `transition` / `home` / `home2` / `legal` / `skin` / `batch` / `player` / `sheet` / `ctrl` / `sleep` / `ux` / `biglist` / `zoom` / `bottom` / `style` / `onboarding` 等
> - `scripts/perf_probe.sh`：设备侧冷启动、内存、滚动与横竖屏帧统计
> - 静态门禁：`check_ui_tokens.py`、`check_a11y.py`、`check_version.py`、`sync_changelog.py --check`

## 1. 导航与返回

- [ ] 自动：`ui_verify.sh acceptance` 的「返回」步骤 `[PASS]`（两次返回仍在应用内）
- [ ] 设备：首页 ↔ 曲库 ↔ 设置底栏切换、左右滑动切页不与纵向滚动抢手势（`ux` 模式截图）
- [ ] 设备：曲库详情 → 返回落在原列表位置与筛选状态（`home2` 的 `62_back_from_detail`）
- [ ] 设备：二级页（历史/统计/设置子页/法律页）返回不误退应用（`home`、`legal` 模式）
- [ ] 设备：播放页折叠/展开/阅读模式/播放列表/大图各自的返回落点正确（`sheet` / `biglist` / `read` 模式）

## 2. 播放

- [ ] 设备：曲目点击起播、播放/暂停、上一首/下一首、进度拖动、倍率步进（`play` / `ctrl` 模式）
- [ ] 设备：播放页展开/折叠、共享封面转场无硬切（`transition` 模式，慢放连拍）
- [ ] 设备：后台播放、通知栏/锁屏控制、来电/其他音频抢占后按策略恢复或暂停（批次 6 真机清单复核）
- [ ] 设备：蓝牙/有线耳机断连重连、耳机按键去抖（无重复暂停/播放）
- [ ] 设备：睡眠定时（时长/本章末/本作品末/渐停）与 A-B 互不覆盖，停止后音效资源释放
- [ ] 自动：`PlaybackPolicyTest`、`SleepRuleTest`、`SleepTimerTest`、`AbLoopTest`、`AudioFxLifecycleTest`

## 3. 台本与校准

- [ ] 自动：`ui_verify.sh acceptance` 的「台本 ↔ 图片切换」步骤 `[PASS]`
- [ ] 设备：台本匹配报告打开不卡顿、歧义有提示、手动指定优先（`ScriptReportPlanTest` 兜底规则）
- [ ] 设备：时间轴台本逐句高亮、校准（单句微调/整体偏移/批量复制/撤销）、阅读位置恢复（`read` 模式）
- [ ] 自动：`ScriptMatcherTest`、`ScriptCalibrationTest`、`BatchCalibrationTest`、`ReadingStateTest`、`RelationRelocatorTest`

## 4. 图片与视觉面板

- [ ] 自动：`ui_verify.sh acceptance` 图片页 `[PASS]`（缩略图有可读描述「查看第 N 张图片」）
- [ ] 设备：图文并行分栏拖动、图片切换、点图全屏缩放、加载失败占位与重试
- [ ] 设备：大字体 1.3x/更大时台本/图片/走带不遮挡（见第 11 节）
- [ ] 自动：`ParallelLayoutTest`、`ProjectImagesTest`、`OverlayGeometryTest`

## 5. 曲库与元数据

- [ ] 设备：首次选目录 → 扫描 → 作品列表 / 筛选 / 搜索 / 排序 / 空态 / 扫描失败重试卡片
- [ ] 设备：作品详情、批量收藏/加队列/删除确认与部分失败报告、撤销 Snackbar
- [ ] 设备：文件移动/重命名/换根目录后 E4 重定位提示与历史/书签/进度仍可播
- [ ] 自动：`LargeLibraryScanTest`、`IncrementalScanTest`、`ArchiveScanTest`、`LibraryFilterTest`、`TrackPathRelocatorTest`、`PerformanceBaselineTest`

## 6. 下载与导入

- [ ] 设备：任务队列暂停/继续/取消/重试/重启恢复、失败分类提示、重名另存、zip 原子导入只导入一次（`DownloadTaskTest` 等兜底规则）
- [ ] 设备：DLsite 登录态过期 / 403 / 重定向提示可理解；asmr.one 搜索与选集下载
- [ ] 设备：磁盘空间不足 / 权限撤销有明确报错且不覆盖已有文件

## 7. 备份、恢复与换机

- [ ] 设备：导出确认默认不含登录状态；勾选后含 Cookie；备份 JSON 含 `manifest.entries` 与 `appData`
- [ ] 设备：导入先预览（来源/时间/版本/目标/逐文件计划），可取消不写入
- [ ] 设备：合并恢复不覆盖已有；覆盖恢复后提示重启；重复导入幂等；失败（如目标被目录占用）回滚并保留快照
- [ ] 设备：损坏备份被拒绝（徽标/列表不可继续）
- [ ] 设备：换机双机互传完成、重启后数据齐全；中断重试可完成；校验失败提示「文件校验不一致」并保留旧文件
- [ ] 自动：`BackupRestoreTest`、`AtomicFilesTest`、`TransferProtocolTest`、`TrackPathRelocatorTest`

## 8. 权限与系统兼容

- [ ] 设备：首次授权目录（MANAGE_EXTERNAL_STORAGE）流程、拒绝授权时说明与重试
- [ ] 设备：设置 → 系统兼容与权限：通知 / 省电白名单 / 悬浮窗 / 小米自启动（仅小米系）状态与跳转，失败回退应用详情
- [ ] 设备：悬浮窗/桌面歌词权限缺失时不崩溃、有入口（批次 2 复核）
- [ ] 设备：小米/HyperOS 后台限制下播放不被误杀（目标设备实测）

## 9. 更新与发布链路

- [ ] 自动：`check_version.py`、`sync_changelog.py --check`、`extract_changelog.py --check`、`test_semver.py`
- [ ] 设备：设置 → 检查更新能识别 beta/正式通道规则；应用内下载校验失败拒绝安装（`UpdateCoreTest` / `UpdateDownloaderTest`）
- [ ] 发布前人工：`docs/release-readiness.md` 清单逐项确认（不自动打 Tag/Release）

## 10. 无障碍（批次 8 / G）

- [ ] 自动：`python scripts/check_a11y.py` 通过（图标按钮必须有名称、可点击大图必须有描述）
- [ ] 设备 TalkBack：首页/曲库/播放页主操作（播放、上一首/下一首、收藏、更多、返回、底栏、主题切换）能读出名称；图片缩略图读出「查看第 N 张图片」
- [ ] 设备：所有可点击控件触控区域 ≥ 48dp（紧凑区 40/44/34dp 档位按 UI-SPEC 1.3 有让位说明）；相邻按钮不误触
- [ ] 设备：焦点顺序与视觉顺序一致；模态弹层打开后焦点进入弹层、关闭后回到触发点
- [ ] 设备：关键文字（正文/说明/按钮）在浅色/深色与各皮肤下对比度可读；不依赖颜色单独传达状态
- [ ] 设备：开启「移除动画 / 动画时长缩放 0」后页面切换、共享元素、磨砂降级不卡死、不丢内容
- [ ] 设备：重看引导/条款/备份预览/恢复结果弹窗的文字可滚动、不被截断

## 11. 视觉与大字体/屏幕适配（批次 8 / G）

- [ ] 自动：`python scripts/check_ui_tokens.py` 通过（无新增硬编码颜色/裸 dp/裸动效）
- [ ] 设备：系统字体 1.3x / 1.5x / 2.0x 下曲库列表、作品详情、播放页走带与台本卡、设置行、备份/恢复弹窗不截断、不重叠
- [ ] 设备：显示缩放（最小宽度变化）、窄屏（320dp 级）下按钮行/筛选 chip 可换行或可滚动
- [ ] 设备：横屏（手机双栏 `wide` 模式）与平板竖屏（`pad` 模式）布局不重叠、不露底
- [ ] 设备：挖孔/刘海/手势导航安全区（`wide` 模式输出 inset，检查顶栏与底栏不压内容）
- [ ] 设备：浅色/深色/各皮肤关键页面截图抽检（`skin` / `style` 模式）
- [ ] 设备：液态玻璃（真玻璃/关毛玻璃/减少透明/经典皮肤）逐档可读、可操作；性能与降级见 `docs/performance-report.md`

## 12. 本轮（批次 8）未完成 / 需真机补验

- 以上标「设备」的 G 类项（TalkBack 全流程、大字体 2.0x、横屏/平板/挖孔、液态玻璃真机帧率）本机无 AVD/真机，**全部待验证**。
- `ui_verify.sh acceptance` 模式与 `scripts/perf_probe.sh` 已通过 `bash -n` 语法检查，实际运行需连接设备后补记录。
- 记录位置：`docs/baseline-audit.md` §19 与推测试版后的回归记录；执行后把结果与设备/系统版本写回本节或对应版本记录。


## 13. 真机验证记录（2026-12-24，HUAWEI WLZ-AN00 / EMUI 14.2 / Android 12，1080×2400 480dpi）

> 设备为日常在用的真实曲库（83 项目 / 1151 音频 / 742 台本已匹配，根目录 `/storage/emulated/0/Download/互传/folder/asmr`），只做不改动真实数据的验证；测试文件与临时设置已清理/恢复。

| 项目 | 结果 | 证据/备注 |
| --- | --- | --- |
| 覆盖升级 beta5(107) → beta7(109) | 通过 | `adb install -r` 同证书；冷启动后弹出 v2.6.3-beta7 更新日志，首页 1151 首 / 742 已匹配不变 |
| 冷启动 / 内存 / 滚动与横竖屏帧统计 | 通过（数据见 `docs/performance-report.md` §2 设备 A） | 冷启动 567ms；PSS 146MB；滚动 241 帧 / 27 janky(11.2%)；旋转 21 帧 / 5 janky(23.8%) |
| 首页 / 曲库 / 作品详情 / 播放页（暂停态）界面与数据 | 通过 | 截图与界面树：曲库 83 项目、详情 14 集与嵌套 9 首、播放页台本行、4:56/5:26 进度书签；图标按钮均带可读名称（顺序播放/上一首/播放/下一首/定时停止/回到曲库等） |
| 横屏（user_rotation 1）→ 竖屏恢复 | 通过 | 横屏后曲库与播放层仍可用，转回后恢复 ROTATION_0 |
| 导出确认弹窗（默认不含登录状态） | 通过 | 默认未勾 Cookie、未勾「我了解…」时点「继续导出」无反应；勾选后进入系统保存选择器 |
| 导出备份 v2 清单与 Cookie 脱敏 | 通过 | 导出 104,137 B：format=2、manifest 7 项逐文件 size+sha256、`includesCredentials=false`、`dlsiteCookies` 为空、appData 7 文件（history/progress/reading_positions/ratings/work-meta/dlsite-works/dlsite-title-links）与清单逐项一致、作品清单 56 部 |
| 损坏备份拒绝 | 通过 | 同大小改 1 字符的副本：预览红字「不兼容，无法恢复」「数据文件校验值不匹配：history.json」，列表显示「已存在，保留」，开始恢复禁用且点击无效 |
| 导入预览 + 合并恢复幂等 | 通过 | 有效备份：显示来源/时间/版本/目标/逐文件计划，写入 0 跳过 7；结果弹窗「恢复完成…设置已恢复，登录状态未改动」，可关闭 |
| **缺陷（已修复）**：恢复预览弹窗 7 文件时底部按钮被挤出屏幕 | 修复并复验 | 真机弹窗窗口高 710dp，正文不可滚动导致「取消/开始恢复」只剩 9px 边缘、不可见；提交 `43aaf80` 正文可滚动 + 按钮固定底部后，1.0x 与 1.3x 字体下按钮均可见可点、正文可滚、禁用态不触发 |
| 1.3x 大字体：首页/设置/备份预览弹窗 | 通过（抽检） | 系统 `font_scale=1.3` 重启后检查：预览弹窗正文换行完整、底部按钮固定；测后已恢复 1.0 |
| 覆盖恢复实际写入与失败回滚、目标被目录占用 | 未验证 | 需改动真实应用数据/文件，未在用户机执行（JVM 单测覆盖） |
| E4 失效路径重定位（改作品目录名/换根目录） | 未验证 | 需重命名真实曲库目录，未获确认前不做 |
| 换机双机互传（含中断重试、校验不一致） | 未验证 | 需第二台设备 |
| TalkBack 全流程、1.5x/2.0x、窄屏/平板/挖孔/液态玻璃各皮肤 | 未验证 | 需专项人工/多设备，仍按 §10–§12 待验 |
