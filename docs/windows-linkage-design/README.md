# Kiite 安卓—Windows 联动预留设计（纯文档，V1 不实现）

> 本目录对应《Kiite Windows 端开发计划书》（v1.2 范围锁定版）第 5 章与 4.4 节，以及 `docs/adr/ADR-0004-linkage-contract-and-zero-exposure.md`。
> **V1 仅冻结基础契约类型与边界文档**：不创建 `hostgw` 代码包或 Gradle 模块，不实现配对、监听、发现、流媒体或远端管理，不提供任何联动 UI、隐藏开关或防火墙规则。

## 文档清单

| 文档 | 内容 | 对应计划书章节 |
|---|---|---|
| [threat-model.md](threat-model.md) | 资产、信任边界、威胁与控制措施、非防护范围 | 5.8、7.6 |
| [permissions-matrix.md](permissions-matrix.md) | Capability、PermissionScope、配对默认授权、接口×权限矩阵、凭据白名单 | 5.1、5.4、5.5、5.8 |
| [data-boundary.md](data-boundary.md) | 真相源、进出联动接口的数据白/黑名单、路径与 ID 防腐、备份与缓存边界 | 3.4、5.6、5.7 |
| [gateway-design.md](gateway-design.md) | 未来 `:hostgw` 模块边界、`HostPort` 窄接口、L0–L5 分层、接口草案与准入门禁 | 4.4、5.1–5.3、5.5、5.9、5.10 |

## V1 已落地的代码级事实

1. 唯一与联动相关的代码模块是纯 JVM、纯数据的 `shared:contract`，源文件为
   `shared/contract/src/main/kotlin/com/kiite/player/contract/ContractBasics.kt`。
2. `shared:contract` 只含：`ContractVersions`（`MAJOR=0`、`MINOR=1`、`minClientMajor=0`、`minClientMinor=1`）、
   5 个 `Capability`、5 个 `PermissionScope`、10 个 `ErrorCategory`、4 个 ID 值类（`WorkIdValue`、`InstanceIdValue`、`TrackIdValue`、`AssetIdValue`）与游标分页类型（`PageCursor`、`PageWindow`）。
3. 由 `ContractPurityTest` 与 `scripts/check_desktop.py` 双重保证：
   - 字段名黑名单（含 `path` / `drive` / `unc` / `cookie` / `apikey` / `password` / `privatekey` 等子串）命中数为 0；
   - 序列化样本值不含盘符（`^[A-Za-z]:[\\/]`）、UNC（`^\\\\`）或 POSIX 绝对路径（`/storage`、`/home/`、`/Users/`）；
   - M1 阶段不存在 `deviceToken` / `ticket` 或任何 `token` 字段，也不存在接口响应 DTO（`*Result` 类名仅放行 `PageResult`）；
   - class 字节码常量池不含 `java/net/Socket`、`ServerSocket`、`DatagramSocket`、`java/sql/`、`java/io/File`；
   - 仓库中不存在 `hostgw` 包或模块，`desktopApp` 不依赖 `:app`。
4. V1 单实例只使用 **Windows 命名管道**（`NamedPipeSingleInstance`，管道名由数据目录规范路径哈希派生），不监听任何 TCP（含 `127.0.0.1`）或 UDP 端口。
   本机实测证据见 `docs/windows/m0-msi-verification.md`：运行期间 `LISTENING = 0`、UDP 端点 `= 0`、出站 `ESTABLISHED = 0`、防火墙规则零新增。

## 未来变更纪律

- 联动必须等 Windows V1 稳定后**单独立项、独立安全评审**。
- 立项时新建独立 `:hostgw` Gradle 模块（**不得**塞进 `desktopApp` 源码集再靠开关排除），通过窄 `HostPort` 调用业务用例；模块装配是否进入某个 Windows 构建变体须单独评审。
- 契约基础类型只向后兼容地追加可选字段/能力；破坏性变更升 `ContractVersions.MAJOR`。
