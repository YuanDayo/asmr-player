# 性能基线报告（2.7 批次 8 / F）

> 两部分：**纯 JVM 基线**（可重复、已在 2026-12-23 实测）与**设备端采样**（脚本已备好，本机无真机/模拟器，保持「待验证」）。
> 单测里的阈值故意放得很宽，只拦截「复杂度写坏」级别的回归；严格帧率/内存结论必须看设备端数据。

## 1. 纯 JVM 基线（已实测）

- 环境：Windows 开发机，JDK 17，Gradle `:app:testDebugUnitTest --offline`，测试类 `com.kiite.player.core.PerformanceBaselineTest`。
- 数据为测试内生成的临时文件/合成对象（非真实 SD 卡 IO），用于比较同一台机器不同提交之间的相对变化。
- 采集方式：运行该测试后读取 `app/build/test-results/testDebugUnitTest/TEST-com.kiite.player.core.PerformanceBaselineTest.xml` 的 `system-out`（里面是 `PERF ...` 行）。

| 指标 | 规模 | 实测 | 回归阈值 |
| --- | --- | --- | --- |
| 首次扫描 | 60 作品 / 600 曲目 + 60 台本 + 60 封面（临时目录，8 字节占位音频） | **272 ms** | < 15 s |
| 无变化重扫 | 同上，`previous = 上次结果`（增量复用） | **47 ms** | < 15 s |
| 备份清单校验 | 19 个白名单数据文件（约 1.65 MB 编码后）+ 16KB 头像 | **3 ms** | < 8 s |
| 备份编码 | 同上 | **43 ms** | < 8 s |
| 备份解码 | 同上 | **23 ms** | < 8 s |
| 台本匹配 | 500 首 × 50 份台本，单轮 `ScriptMatcher.associate` | **147 ms** | < 8 s |

> 复现：
> ```bash
> ./gradlew :app:testDebugUnitTest --offline --tests "com.kiite.player.core.PerformanceBaselineTest"
> python - <<'PY'
> import xml.etree.ElementTree as ET
> r = ET.parse("app/build/test-results/testDebugUnitTest/TEST-com.kiite.player.core.PerformanceBaselineTest.xml").getroot()
> for line in (r.findtext("system-out") or "").splitlines():
>     if line.startswith("PERF "): print(line)
> PY
> ```

## 2. 设备端采样（待验证，脚本已就绪）

- 脚本：`scripts/perf_probe.sh [输出目录]`（只读采集：冷启动 `am start -W`、`dumpsys meminfo`、`dumpsys gfxinfo` 列表滚动与横竖屏帧统计）。
- 前置：设备已装应用并停在可滚动列表页；脚本按 `wm size` 动态计算滑动坐标。
- **本机没有 AVD/真机，以下字段尚未有数据，不得填猜测值**：

| 字段 | 设备 A（真机型号 / 系统版本） | 备注 |
| --- | --- | --- |
| 冷启动 TotalTime (ms) | 待测 | 含 Application 初始化与首屏组合 |
| 空闲 PSS / RSS (MB) | 待测 | 曲库页静止 5 秒后 |
| 列表滚动：Total frames / Janky frames | 待测 | 6 次上下滑动，`gfxinfo` 统计 |
| 滚动 90th / 95th / 99th percentile (ms) | 待测 | 同上 |
| 横竖屏切换帧统计 | 待测 | `user_rotation 1 → 0` |
| 大目录扫描耗时（真机，SD 卡/内部存储） | 待测 | 建议 20–60 部作品；可用应用内扫描耗时提示或录屏人工计时 |
| 播放页切换（曲目→展开→台本→图片）主观卡顿 | 待测 | 与「批次 8」真机回归一起记录 |

## 3. 已知限制与结论

- 本机 JVM 数据只代表**逻辑复杂度**：临时目录 + 热缓存 IO 远快于真实存储与 Android 运行时，不能用来宣称真机扫描/滚动帧率达标。
- 备份编解码在 19 个文件共 1.65 MB 时约 70 ms 总量级；若后续把大体积数据（`custom-covers/`、`imported-scripts/`）纳入普通备份，需要重新测并考虑上限。
- 台本匹配 500×50 约 147 ms，说明算法是「候选规模可控」的；若出现「打开匹配报告卡死」类回归，先看是否又在主线程同步算（见 `ScriptReportPlan` 的既有修复）。
- 真机液态玻璃帧率、低端设备降级、图片内存需在目标设备用 `perf_probe.sh` 补测后，把本节表格填完整并更新审计记录；在此之前保持「待验证」。
