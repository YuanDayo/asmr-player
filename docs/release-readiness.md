# 发布候选就绪报告（2.7 批次 9）

> **历史文档提示**：本文评估对象为 `2.6.3-beta6` 基线（批次 9）。此后已完成真机首验、修复恢复预览弹窗布局、新增新功能教程与捐赠页、修复应用内更新多来源选版，并已发布 `v2.6.3-beta7` 与 `v2.6.3-beta8`；当前版本与发布状态见 `README.md`、`CHANGELOG.md` 与 GitHub Releases。

> 评估对象：本地 `main` / `3908134`（2026-12-23，领先 `origin/main` 7 个提交，未推送）
> 评估时间：2026-12-23 22:45 +0800
> 性质：**只做验证与人工审批材料**；本批次未改版本号、未改 CHANGELOG、未打 Tag、未推送、未创建/修改 Release、未更新 `version.json`。
>
> 结论分两层：
> - **代码 / 构建 / 门禁：就绪（绿灯）** —— release 单测 703 全过、签名 release APK 本机产出成功、证书指纹与历史一致、静态门禁全过。
> - **发布动作：暂不可执行（NO-GO，等人工确认与阻塞项消除）** —— 当前 HEAD 仍是已发布版本 `2.6.3-beta6 / 108` 的版本号（同版本号无法再次 Tags/发布、会覆盖安装链路与资产规则冲突），且批次 7–8 的设备验收尚未在真机执行。

---

## 1. 版本与标签现状

| 项 | 当前值 | 说明 |
| --- | --- | --- |
| `appVersionName` / `appVersionCode` | `2.6.3-beta6` / `108` | 唯一权威源 `app/build.gradle.kts` |
| `version.json`（正式更新通道） | `2.6.2` / `102` | 保持不动（预发布规则：beta 不改正式通道） |
| 已存在 Tag | `v2.6.3-beta6` → `a90346b` | 该版本此前已构建/发布；当前 HEAD 在其后有 **7 个提交**（`4e725e6`、`ab67f9d`、`a16e425`、`6902e33`、`7959c58`、`8b65ed1`、`3908134`） |
| `CHANGELOG.md` 最新段 | `## [2.6.3-beta6] - 2026-12-23` | 77 字符，`extract_changelog.py --check` 通过，但只覆盖卡死修复，不含批次 7–8 改动 |
| 远端状态 | `main` 领先 `origin/main` 7 个提交 | 未 push；Tag/Release 状态未在本次远端查询 |
| 工作区 | 仅未跟踪的 `docs/baseline-audit.md` | 按约定不提交 |

**结论与建议（待用户确认后再实施）**

1. 当前 HEAD 不能直接打 `v2.6.3-beta6`：该 Tag 与 Release 已存在，且同 `versionCode=108` 无法让已安装用户升级；本地构建出的同名 APK 只能作为验证产物，**禁止上传或覆盖已有 Release 资产**（`docs/SECURITY.md` §6）。
2. 下一步预发布（默认通道，推荐）：把 `appVersionName` 升为 `2.6.3-beta7`、`appVersionCode` 升为 `109`（按 `docs/RELEASE-SPEC.md` 规则 7，仍留在 `2.6.3` 基线，不改 x.y.z），新增 `## [2.6.3-beta7] - <日期>` 的 `**[测试版]**` 段落（汇总批次 7–8 的用户可见变化），运行 `sync_changelog.py` 同步 assets，提交后打 `v2.6.3-beta7`；`version.json` 不动。
3. 若用户明确要求正式版 `2.6.3`：版本号去后缀、CHANGELOG 另写正式段落（不得出现「测试版 / beta / 预发布」或转载 beta 正文），并更新 `version.json`（version/versionCode/notes/apkUrl/sha256）及人工 purge jsDelivr；版本基线与更新元数据需单独复核。

---

## 2. 本地构建与签名验证（已实测，绿灯）

执行命令（2026-12-23，JDK 17，离线）：

```bash
./gradlew :app:testReleaseUnitTest :app:assembleRelease --offline \
  -PrequireReleaseSigning=true --console=plain
```

- 结果：`BUILD SUCCESSFUL in 1m 6s`；本机 `keystore.properties` 存在（已 gitignore，内容未读取/记录）。
- 产物：`app/build/outputs/apk/release/com.kiite.player-2.6.3-beta6.apk`（27 MB）
- APK 文件 SHA-256：`66f32f450d3c3b049271b51310a20d417dff823cd5957745b09025cb7e168a7a`（仅本次验证产物摘要，不是签名指纹）
- 版本元数据（`aapt2 dump badging`）：`package='com.kiite.player' versionCode='108' versionName='2.6.3-beta6'`，`targetSdkVersion=35`、`compileSdkVersion=35`
- 证书校验：
  - `python scripts/apk_cert.py <apk>` → `cert SHA-256 = 02:61:C2:EE:F3:80:03:90:88:7B:99:03:52:28:86:4D:50:BE:D0:F7:5E:96:78:24:71:DB:7D:2C:C7:CD:55:00`
  - `apksigner verify --verbose --print-certs` → `Verifies`；`Verified using v2 scheme: true`（v1/v3 未启用，minSdk 26 可正常安装）；证书 SHA-256 `0261c2ee…5500`、SHA-1 `28996432…4c79`、RSA 2048、DN `C=US, O=Android, CN=Android Debug`（与 `docs/SECURITY.md` §1、`docs/RELEASE-SPEC.md` §4.5 完全一致）
- 局限：这是本机签名链路验证，不代表 CI 的四个 `SIGNING_*` Secret 存在或期望环境正确。

---

## 3. 测试与静态门禁（已实测，绿灯）

| 检查 | 结果 |
| --- | --- |
| `:app:testDebugUnitTest --offline` | 81 suites / 703 tests / 0 failures / 0 errors / 0 skipped（批次 8 记录，同代码） |
| `:app:testReleaseUnitTest --offline`（与 `assembleRelease` 同次执行） | **81 suites / 703 tests / 0 failures / 0 errors / 0 skipped** |
| `python scripts/check_ui_tokens.py` | 通过（0 新增） |
| `python scripts/check_a11y.py` | 通过（扫描 159 文件，0 违例） |
| `python scripts/check_version.py` | 通过（2.6.3-beta6 / 108；version.json 2.6.2/102 未动） |
| `python scripts/check_version.py v2.6.3-beta6 --release` | 通过（对应已有 Tag 的历史状态） |
| `python scripts/test_semver.py` | 19 tests OK |
| `python scripts/sync_changelog.py --check` | OK（assets 与根 CHANGELOG 一致） |
| `python scripts/extract_changelog.py v2.6.3-beta6 --check` | 通过（77 字符，`**[测试版]**` 开头，结构合规） |
| `bash -n scripts/ui_verify.sh` / `bash -n scripts/perf_probe.sh` | 语法通过（未运行） |

已知测试覆盖边界：无 instrumented / Compose UI 自动化测试；UI、蓝牙/焦点、权限跳转、大字体、换机双机与性能只能设备验证（见 `docs/TESTING.md`、`docs/performance-report.md`）。

---

## 4. CI 与密钥（本地无法验证，需人工确认）

审阅 `.github/workflows/release.yml`（当前提交）确认具备：

- 版本自测（`test_semver.py`）、`check_ui_tokens.py`、`check_a11y.py`、Tag 相关 `check_version.py --release` 与 `extract_changelog.py --check`；
- 四个 Secret 缺失即失败，密钥库还原到临时目录；
- 一次 Gradle 调用执行 `:app:testReleaseUnitTest :app:assembleRelease -PrequireReleaseSigning=true`；
- 构建后校验：恰好 1 个 APK、`apk_cert.py` + `apksigner` 双重证书指纹相等、`aapt2 dump badging` 的 versionName/versionCode 与 Gradle 一致、输出 SHA-256；
- 仅 Tag 触发 `publish`：描述取自 CHANGELOG，`prerelease` 由 Tag 是否含 `-` 决定，已存在同名 Release 只跳过不覆盖。

**未验证项（需人工）**：

- 仓库 Secrets `SIGNING_STORE_BASE64 / SIGNING_STORE_PASSWORD / SIGNING_KEY_ALIAS / SIGNING_KEY_PASSWORD` 是否存在且内容正确（本地不可见）。
- `main` 推送后的 CI 状态与最近一次 `v2.6.3-beta6` 的运行结果（本次未联网查询）。
- 建议版本号 bump 并推送 `main` 后，先手工触发 `Release APK` 的 `workflow_dispatch`（只构建+校验，不建 Release），确认绿后再推新 Tag。

---

## 5. 设备验收状态（发布阻塞项）

本机无 AVD / 真机，以下来自批次 1–8 的未验证项**全部保持待验证**，明细与勾选位见 `docs/regression-checklist.md`：

- 批次 7：SAF 备份导出/导入、恢复预览与覆盖/回滚、损坏备份拒绝、双机换机/传输中断重试/校验失败保留旧文件。
- 批次 6：下载队列与暂停续传、解压入库、后台播放/音频焦点/蓝牙/耳机按键、系统兼容与权限跳转、睡眠渐停听感与音效重建。
- 批次 8：`ui_verify.sh acceptance` 主链路、`perf_probe.sh` 设备性能数据、TalkBack 实读、1.3x/1.5x/2.0x 大字体、窄屏/横屏/平板/挖孔安全区、液态玻璃真机帧率与降级、对比度与焦点顺序。
- 批次 1–5：导航返回、筛选/批量、元数据抓取真机路径、台本/图片面板交互、诊断弹窗等（见各批审计 §10–§15 与回归表）。

建议：至少在推测试版后由一台目标小米/HyperOS 设备 + 一台其它 Android 设备走一遍 `docs/regression-checklist.md` 第 1–11 节；正式版前必须完成。

---

## 6. 已知问题 / 风险摘要（详见 `docs/baseline-audit.md`）

| 风险 | 影响 | 说明 |
| --- | --- | --- |
| 设备端验证空白 | 中高 | 上述 UI/性能/系统兼容项均无真机证据；JVM 性能基线不能代表真机 |
| 备份范围限制 | 中 | 普通备份只含白名单 19 个文本数据文件，`custom-covers/`、`imported-scripts/` 不在内（换机通道另传）；单文件 >8MB 跳过且不提示 |
| 恢复中断 | 中 | `applyAppData` 写入途中进程被杀时快照与 journal 会保留但不会自动回滚，需按 journal 人工恢复 |
| 换机接收 | 中 | 应用数据文件（书签/历史等）直接落盘覆盖、无逐文件快照回滚；中断后只能整体重新接收（已一致文件跳过）；接收后需重启由启动扫描触发路径重定位 |
| 下载重试 | 中 | DLsite 已购任务继续/重试需仍登录并重新解析直链；网页捕获直链任务不持久化 Cookie，令牌过期需回下载页重新捕获 |
| 结构/测试 | 中 | 无 instrumented UI 测试；`MainViewModel` 与三大页面未拆分，后续功能仍可能堆叠耦合 |
| 系统 ROM 差异 | 低中 | 小米自启动/电池优化/悬浮窗入口随 ROM 版本变化，失败已回退应用详情，但需目标机型确认 |
| 正式更新通道 | 低（受控） | `version.json` 仍为 2.6.2/102 是预发布期的预期状态；正式版必须同步并手动 purge jsDelivr（D-11） |

---

## 7. 人工发布步骤清单（审批后执行，本批未做）

- [ ] 确认通道：未点明「正式版」走 `-beta7`（预发布）；只有用户明确要求才走 `2.6.3` 正式版
- [ ] 修改 `app/build.gradle.kts`：`appVersionName` / `appVersionCode` 按确认通道 bump（建议 `2.6.3-beta7` / `109`）
- [ ] 在 `CHANGELOG.md` 顶部新增对应段落（预发布首行 `**[测试版]**：…`，一条 ≤60 字、≤10 条；正式版不得含测试版字样）
- [ ] `python scripts/sync_changelog.py` 同步 assets；`python scripts/sync_changelog.py --check` 通过
- [ ] 单独提交版本号、CHANGELOG、其它文档（不混业务代码；本批无业务改动）
- [ ] 本地复查：`check_version.py`、`test_semver.py`、`check_ui_tokens.py`、`check_a11y.py`、`:app:testReleaseUnitTest`
- [ ] 推送 `main`，等 CI 绿；手工触发一次 `Release APK`（`workflow_dispatch`）确认构建+指纹校验通过
- [ ] 打新 Tag 并推送（`v2.6.3-beta7`），确认 CI 的 build/publish 全绿
- [ ] 检查 Release：预发布标记正确、正文由 CHANGELOG 提取、资产 `com.kiite.player-<版本>.apk` 唯一且 `sha256` 记录；不复用/不覆盖已有 Release 资产
- [ ] 安装新包覆盖旧 beta6 验证可覆盖安装、版本显示正确；执行回归清单与设备验收
- [ ] 若为正式版：更新 `version.json`（version/versionCode/notes/apkUrl/sha256），人工 purge jsDelivr，并再次确认正式版 Release 标为 Latest
- [ ] 记录结果到 `docs/baseline-audit.md` 对应章节与发布记录

---

## 8. 本批验证命令汇总（2026-12-23）

```bash
./gradlew :app:testReleaseUnitTest :app:assembleRelease --offline -PrequireReleaseSigning=true --console=plain
python scripts/apk_cert.py app/build/outputs/apk/release/com.kiite.player-2.6.3-beta6.apk
$ANDROID_HOME/build-tools/36.0.0/apksigner.bat verify --verbose --print-certs app/build/outputs/apk/release/com.kiite.player-2.6.3-beta6.apk
$ANDROID_HOME/build-tools/36.0.0/aapt2.exe dump badging app/build/outputs/apk/release/com.kiite.player-2.6.3-beta6.apk
python scripts/check_ui_tokens.py
python scripts/check_a11y.py
python scripts/check_version.py
python scripts/check_version.py v2.6.3-beta6 --release
python scripts/test_semver.py
python scripts/sync_changelog.py --check
python scripts/extract_changelog.py v2.6.3-beta6 --check
```

（`apksigner.bat` 运行时需要设置 `JAVA_HOME`；否则报找不到 java。）
