# 联动权限矩阵与凭据白名单（契约 v0.1）

本文与 `shared/contract/.../ContractBasics.kt` **逐项对齐**；修改枚举值或默认值时必须同步本文与 `ContractPurityTest`。

## 1. `Capability`（主机能力声明，5 个）

| 枚举常量 | `wireName` | 语义 | 对应未来 Scope |
|---|---|---|---|
| `CATALOG_READ` | `catalog.read` | 提供作品/曲目/台本/图片只读目录查询 | `CATALOG_READ` |
| `MEDIA_STREAM` | `media.stream` | 提供原文件 Range 直传与票据签发 | `MEDIA_STREAM` |
| `METADATA_WRITE` | `metadata.write` | 允许修改白名单内元数据字段 | `METADATA_WRITE` |
| `LIBRARY_RESCAN` | `library.rescan` | 允许触发只读异步重扫 | `LIBRARY_RESCAN` |
| `REMOTE_RECYCLE_DELETE` | `remote.recycle_delete` | 允许远端请求将作品移入回收站 | 授权时映射到 `LIBRARY_DELETE` scope 与主机删除开关 |

未知能力：客户端忽略；新增可选能力向后兼容，不升主版本。

## 2. `PermissionScope`（权限范围，5 个）

`PermissionScope.wire` 与 `grantedByDefault` 的精确代码事实：

| 枚举常量 | `wire` | `grantedByDefault` | 说明 |
|---|---|---|---|
| `CATALOG_READ` | `catalog.read` | `true` | 列出/查看作品、曲目、台本、封面/图片元数据 |
| `MEDIA_STREAM` | `media.stream` | `true` | 获取媒体票据并读取音视频流 |
| `METADATA_WRITE` | `metadata.write` | `false` | 修改标题/简介、标签、评分、隐藏/移出；需 Windows 配对确认时显式授予 |
| `LIBRARY_RESCAN` | `library.rescan` | `false` | 触发只读重扫；可选 |
| `LIBRARY_DELETE` | `library.delete` | `false` | 请求移入回收站；**绝不随配对默认授予**，需 Windows 单独开启「允许远端删除」并明确勾选 |

`PermissionScope.pilotDefaults` = `setOf(CATALOG_READ, MEDIA_STREAM)`（由 `ContractPurityTest.scope 默认授权仅含目录读取与媒体流` 断言锁定）。

注意：计划书 5.5 中 `Capability` 的 `remote.recycle_delete` 是能力位 wire 名，`PermissionScope.LIBRARY_DELETE.wire` 是权限范围 wire 名 `library.delete`（与 5.4 权限表一致），两者语义绑定但字符串不同，实现时不得混用。

`files.download`（离线缓存）与 `player.control`（跨端控制）**不在契约 v0.1 的枚举内**，未来须单独立项评审后才可追加。

## 3. 逻辑接口 × 权限矩阵（计划书 5.5 草案）

| 逻辑接口 | 所需 scope / 条件 | 方向 |
|---|---|---|
| `host.describe` | 配对前最小声明（不含曲库信息）或已认证设备 | 远端可调（最小信息） |
| `pair.complete` | 一次性配对材料 + Windows 用户确认；输出 `PairCompleteResult.deviceToken` | 配对窗口内可调 |
| `devices.list` / `devices.revoke` | **仅 Windows 本机 UI / 本机管理动作** | **不对远端开放** |
| `library.summary` / `works.list` / `works.get` / `works.script` / `works.asset` | `catalog.read` | 远端只读 |
| `playback.prepare` / `playback.end` | `media.stream`；输出 `PrepareResult.ticket` 与短期会话定位 | 远端会话内 |
| `media.stream` | 有效媒体票据（不直接接受长期令牌当流权限）；Range 单段校验 | 远端只读字节流（传输层语义，不进 `shared:contract` 字段） |
| `works.update` | `metadata.write` + 期望 `revision` + `Idempotency-Key`；字段白名单校验 | 远端受限写（改 SQLite 元数据，不写源文件标签） |
| `library.rescan` | `library.rescan` + 可选主机已知 `RootId`；根离线拒绝 | 远端触发异步只读任务 |
| `works.deletePreview` | `library.delete` + 主机「允许远端删除」开关开启 + `instanceId` 空闲 | 远端获取影响预览与短期确认凭据 |
| `works.delete` | 同上 + 预览确认凭据 + 幂等键；`instanceId` 目录唯一、根内、非重解析点、回收站可用 | 远端触发异步回收站任务（无永久删除） |
| `jobs.get` | 发起该任务的已认证设备（仅返回任务类型、状态、进度与 `ErrorCategory`） | 远端查询 |

## 4. 统一错误类别（`ErrorCategory`，10 个）

| 枚举常量 | `wire` | 典型触发 |
|---|---|---|
| `UNAUTHENTICATED` | `unauthenticated` | 未携带令牌、令牌无效或已吊销 |
| `FORBIDDEN` | `forbidden` | scope 不足、主机开关关闭、网络配置为公用或试图访问非白名单资源 |
| `NOT_FOUND` | `not_found` | `instanceId` / `trackId` / `assetId` 不存在或不属于指定副本 |
| `OFFLINE_OR_EXPIRED` | `offline_or_expired` | 根离线、媒体票据过期、电脑离线/休眠 |
| `REVISION_CONFLICT` | `revision_conflict` | `works.update` 期望 revision 与当前不符（返回最新状态，不覆盖） |
| `RANGE_NOT_SATISFIABLE` | `range_not_satisfiable` | Range 越界、多段或非法区间 |
| `FORMAT_UNSUPPORTED` | `format_unsupported` | 客户端无法直传且首版不支持转码 |
| `RATE_LIMITED` | `rate_limited` | 配对失败过频、请求超频或流连接超并发上限 |
| `HOST_BUSY` | `host_busy` | 扫描占用、作品正在播放/删除、并发名额已满 |
| `INTERNAL_ERROR` | `internal_error` | 未预期内部错误（响应只含稳定类别，不含路径与堆栈） |

## 5. 凭据字段规则与白名单

- **M1 当前状态（代码强制）**：`shared:contract` 禁止任何名称包含 `token` 或等于 `deviceToken` / `ticket` 的字段，并禁止 `*Result` 接口 DTO（`PageResult` 除外）。由 `ContractPurityTest` 反射扫描 class 字段断言。
- **未来联动立项放宽后的唯一凭据白名单**（计划书 5.8.3 / 7.6.3）：
  - `PairCompleteResult.deviceToken`（仅 `pair.complete` 响应 DTO）
  - `PrepareResult.ticket`（仅 `playback.prepare` 响应 DTO）
- **永禁携带凭据的类型**：`ErrorDetail`、审计/日志模型、目录/作品/台本/详情 DTO、分页通用结构。
- 凭据存储：Windows 侧只保存设备令牌哈希；未来私钥用 Windows DPAPI（当前用户）保护；安卓侧（另立项后）存 Android Keystore。二维码、令牌、票据、私钥永不写入普通日志或诊断导出。
