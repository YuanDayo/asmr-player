# ADR-0004：联动契约预留边界与 V1 零监听、零暴露原则

- 状态：已接受（M0/M1 锁定）
- 日期：2026-12-31

## 决策

1. **V1 是独立的 Windows 单机客户端，不运行任何局域网/跨设备主机服务。** 仓库内不创建 `hostgw` 代码包、目录或 `:hostgw` Gradle 模块；不添加 TCP/UDP 监听 socket（**包括 `127.0.0.1` loopback**）、不添加防火墙规则、不展示任何联动/配对/跨设备入口或隐藏开关。
2. `shared:contract` 作为纯数据模块（契约版本 v0.1）存在，只包含：
   - 枚举：契约/能力类别、权限 scope（L0–L3 对应的只读浏览、播放、受限元数据整理、显式开启的回收站删除预留枚举）、错误类别；
   - 基础值类型：ID 包装与游标分页参数；
   - 纯净性测试：字段命名黑名单（禁绝对路径/盘符/UNC 字段名）、序列化样本值的绝对路径正则扫描、M1 无凭据字段断言（`deviceToken`、`ticket` 等凭据字段在 M1 禁止出现；未来仅允许登记白名单 `PairCompleteResult.deviceToken` 与 `PrepareResult.ticket` 出现，且永不出现在 `ErrorDetail` 中）。
3. `desktopApp` 允许引用 `shared:contract` 的基础类型做独立编译与契约测试，但**不生成任何 socket、HTTP server、序列化网络端点或发现协议**。
4. 单实例聚焦只允许使用 Windows 命名管道（`\\.\pipe\Kiite.SingleInstance.<sha256前20位>`），不使用 loopback TCP `ServerSocket`。本实现采用 `CreateNamedPipeW` 独占管道实例 + 第二实例 `WaitNamedPipeW`/`CreateFileW` 发送聚焦字节请求后立即退出。
5. 运行时与静态双重验证：
   - `scripts/check_desktop.py` 检查源码无 `ServerSocket`/`ServerSocketChannel`/`DatagramSocket`/`MulticastSocket`、无 `hostgw` 目录与模块声明、UI 无超范围文案；
   - `scripts/verify_msi_install.py` 在真实安装后启动进程中用 `netstat -ano -p tcp/udp` 按 PID 断言零 `LISTENING`（含 loopback）、零 UDP 端点、零出站 `ESTABLISHED` TCP，并在启动第二实例后核对防火墙规则无新增 Kiite 规则。
6. 未来联动必须单独立项评审，新建独立 `:hostgw` Gradle 模块且只通过窄的 `HostPort` 用例接口访问业务层（拿不到任意 SQL、任意绝对路径或任意文件句柄），其安全与准入门禁见 `docs/windows-linkage-design/`。详细威胁模型、权限矩阵与数据边界不在 V1 代码中提前实现。
