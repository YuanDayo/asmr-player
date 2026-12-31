# ADR-0003：稳定身份、路径边界、`core` 防腐层与 SQLite 数据安全

- 状态：已接受（M0 锁定）
- 日期：2026-12-31

## 1. 核心不变量

1. `shared:core` 内模型字段、`path` 计算键、`ReadingState.key` 拼接格式与 JSON 序列化格式**一律不改**；58 个 `core` 文件通过 `git mv` 原样迁移并配套 `b63c24e` 旧 JSON 回放测试（`LegacyJsonReplayTest`）保护 Android 存量用户数据。
2. Windows 持久化业务表主键使用 `RootId / WorkId / instanceId / TrackId / ScriptId / BookmarkId`，绝不把绝对路径当业务主键或跨模块身份。
3. **UI 对外模型（`WorkSummary` / `TrackSummary` / `BookmarkItem` / `ScriptContentView` / `PlayerSnapshot` 等）只含稳定 ID 与相对路径（`/` 分隔），不含盘符、UNC 或 `\\?\` 前缀。** 绝对路径仅存在于：
   - 本机 `path_map` 表与 `PathMappingStore` 内部；
   - `AppServices` 向 Library / Script / Player / 播放引擎回调传入绝对路径的适配边界；
   - 用户通过原生文件/目录选择器显式选中路径后，立即转相对路径或交给适配回调。

## 2. 身份生成与多副本隔离

| 标识 | 规则与实现 |
|---|---|
| `RootId` | 每次登记曲库根生成 UUID；V1 单根生效（登记新根会清理其他根登记并更新设置中的 `rootId`） |
| `WorkId` | 有规范编号（RJ/VJ/BJ 等）时 `w:code:<规范化编号>`；无编号时基于主音频文件锚点摘要与相对结构指纹（不含可变目录名） |
| `instanceId` | 每个本机物理作品目录一个本地 UUID（非路径摘要），一对一绑定作品目录；同一 `WorkId` 多副本各有独立 `instanceId` |
| `TrackId` | 含 `instanceId` 作用域的相对路径摘要：`t:<instanceId 短摘要>:<作品内规范相对路径摘要>`；文件在作品内移动/改名经 `FileAnchors` 匹配并写 `entity_aliases` 别名表 |
| `ScriptId` | `s:<instanceId 短摘要>:<台本内容 SHA-256>`；内容变即新 `ScriptId` |
| `BookmarkId` | UUID；书签绑定 `TrackId + ScriptId + lineIndex + positionMs + 摘录`；当前 `ScriptId` 与书签的 `ScriptId` 不一致时标记 `historicalScript=true`，UI 只显示摘录并禁止直接跳行 |

本机进度、历史、书签、阅读位置、时间轴校准全部按 `TrackId`（或 `TrackId + ScriptId`）存储，**多副本绝不互相覆盖进度**；扫描 UPSERT 不覆盖用户自定义标题、简介、评分、标签、隐藏、移出、进度与书签。

## 3. 路径规范化与 Windows 边界

`platform/WinPath.kt` 统一负责：

- **规范化**：`\` 分隔的 Win32 路径（`C:\...` 或 `\\server\share\...`），Unicode NFC；大小写比较使用 `caseFoldKey`（小写折叠键）配合原大小写显示名。相对路径在数据库与模型中统一 `/` 分隔，经 `validateRelPath` 拒绝 NUL、`..`、盘符、UNC、ADS 冒号。
- **拒绝非法 Windows 实体**：保留设备名（`CON`、`PRN`、`AUX`、`NUL`、`COM1–9`、`LPT1–9` 及带扩展名形式）、尾随空格或尾随点、控制字符、ADS `:`（盘符根除外）。
- **大小写冲突**：同目录出现仅大小写不同的实体时写入路径冲突记录 `path_conflicts`，不合并为一条，在曲库诊断中提示用户处理。
- **`\\?\` 前缀边界**：`WinPath.forNativeApiBoundary` 仅在 Win32 文件 API 边界且路径长度 >240 字符时加 `\\?\`（UNC 转 `\\?\UNC\...`）；`fromNativeApiBoundary` 立即剥离。`\\?\` 绝不进入 `core` 调用字符串、路径比较键或 SQLite。实测创建 >260 字符真实文件路径通过（`WinPathAndPlatformTest`）。
- **重解析点**：`isReparsePoint` / `hasReparseInChain` / `isSafelyInsideRoot` 在扫描、写入回调和回收站删除前拒绝指向根外或链含重解析点的路径；Junction 逃逸测试覆盖。
- **长路径 manifest**：`Kiite.exe` 注入 `longPathAware=true`（见 ADR-0001），配合 Win32 API 边界前缀双保险。

## 4. 根目录离线保护状态机

`LibraryService.activeRootStatus()` 通过卷探测（`JnaVolumeProbe`）与持久化卷序列号判断 `RootHealth`：`ONLINE / OFFLINE / VOLUME_MISMATCH / UNREGISTERED`。

- 根离线（移动盘拔出、UNC 断连、权限暂不可用）或 `VOLUME_MISMATCH` 时：
  - UI 顶部显示醒目离线横幅，允许只读浏览已有索引与元数据；
  - 扫描直接拒绝写入并返回 `offlineSkipped=true`；
  - 冻结批量文件失效标记、自动清理、自动重定位与回收站文件删除（`canModifyFiles` 拒绝）；
  - 不动用户进度、标签、书签。
- 卷标识变化由用户在界面显式点击「确认卷变更」后调用 `confirmVolumeDrift()`，不静默把同名新盘当原曲库。
- 压缩包只进入跨重启增量文件快照供 diff 比对，绝不写入 `works`/`tracks`，也不调用 `ZipImporter`。

## 5. SQLite、备份与恢复

- WAL 模式 + `defaultMigrations()` 版本化迁移链；自 Beta 起 schema 迁移前自动快照。事务统一走 `Database.inTransaction`。
- 文件快照持久化在 SQLite（相对路径、mtime、size），跨重启重建 `LibraryScanner` 的 `previous` 基线实现增量扫描。
- 备份格式：单文件 `.zip`（`manifest.json` 含格式版本、schema 版本、appVersion、deviceId、`unencrypted=true`、`containsLocalPaths=true`、逐文件大小与 SHA-256；`snapshot.db`；`settings.json` 仅白名单 6 个字段：`themeMode/fontScale/playbackSpeed/volume/queuePlayMode/gridView`）。
- `snapshot.db` 通过 **`VACUUM INTO`** 在写暂停标志保护下生成，绝不直接复制 WAL 运行中的 `.db`。
- 恢复：先解包到隔离暂存目录并逐文件核对大小与 SHA-256（截断/篡改/多余文件拒绝）→ 显示覆盖预览（非合并）→ 用户确认后 `writePaused=true` → 用 `VACUUM INTO` 生成恢复前快照 → 替换数据库并校验 → 失败自动回滚到恢复前快照 → 恢复后设置白名单校验（窗口位置/托盘偏好绝不覆盖）。幂等性（同一备份重复恢复逻辑内容一致）由 `MigrationAndBackupTest` 覆盖。

## 6. 源文件只读与回收站唯一删除通道

- `TagIO.readLyrics` 仅由扫描期元数据读取器调用（支持 MP3 ID3、FLAC Vorbis、M4A ©lyr）；`TagIO.writeLyrics` 在 `scripts/check_desktop.py` 静态门禁中禁止出现。
- 除「单作品删除到 Windows 回收站」外，任何整理（标签、评分、标题/简介、隐藏、移出、智能集合、批量白名单）只写 SQLite。
- 单作品回收站删除：两次确认 + 非白名单文件额外知情勾选（存在非媒体白名单文件时 `requiresExtraConfirmation=true`）+ 实时重检 `revision` 乐观锁与删除计划。拒绝删除根目录自身、根外目录、嵌套包含其他 `instanceId` 的作品目录、重解析点目录或正在播放/扫描中的目录。执行使用 Windows Shell 回收站 API（`SHFileOperationW` 带 `FOF_ALLOWUNDO`，本机真实移入回收站测试通过）；回收站不可用（如 UNC）一律拒绝，**不存在永久删除回退**。确认回收站成功且目录已移走后才清理对应索引，失败保持索引不变。
