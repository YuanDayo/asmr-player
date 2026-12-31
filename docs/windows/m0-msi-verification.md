# Kiite per-user MSI 本机实测报告

- 结论：**全部通过**
- 测试日期：2026-12-31 16:29:33 +0800
- 操作系统：Windows 11（注册表原始 ProductName=Windows 10 Home China）（26H2，Build 26300.10251）
- 当前进程令牌是否为管理员提权令牌：`False`（`/qn` 静默模式全程返回码 0；由 Windows Installer 以 per-user 上下文完成产品登记）
- MSI：`Kiite-0.9.0-per-user-x64.msi`，大小 125.07 MiB
- MSI SHA-256：`541fb1c645dd79414ee074b71c4d8ebead2b20e33fb42aae3302a9e6b76c390b`
- 安装位置：`C:\Users\lipal\AppData\Local\Programs\Kiite`（实测位于 `%LOCALAPPDATA%\Programs\Kiite`）
- 测试数据目录（隔离，避免污染真实 `%LOCALAPPDATA%\Kiite`）：`D:\lipal\workbuddy\spaces\2026_12_12_00-34-51\kiite\asmr-player\.tmp\msi-verify-final\isolated-user-data`

| 验收项 | 结果 |
|---|---|
| per-user 登记存在且安装位置限定于当前用户 %LOCALAPPDATA% | 通过 |
| 安装目录位于 %LOCALAPPDATA%\Programs\Kiite | 通过 |
| Kiite.exe 与随包 libvlc 就位 | 通过 |
| 隔离数据目录生成 kiite.db 且窗口正常创建 | 通过 |
| 运行期间零 LISTENING（含 127.0.0.1）与零 UDP 端点 | 通过 |
| 运行期间零出站 ESTABLISHED TCP | 通过 |
| 第二实例经命名管道通知后自行退出且首实例继续运行 | 通过 |
| 首实例干净退出（code 0） | 通过 |
| 卸载后程序文件清理 | 通过 |
| 卸载后卸载登记项清理无残留 | 通过 |
| 卸载后用户数据目录与媒体样本保留 | 通过 |
| 未新增 Kiite 防火墙规则 | 通过 |
| 同 UpgradeCode 覆盖升级成功且数据库内容保留 | 通过 |

## 覆盖升级附加验证

升级包 `Kiite-0.9.1-per-user-x64.msi`（SHA-256 `40ec3743a86c6b11dde89bdf2663ecb52a0cfd48cfaf1da42b552ca6f38a7c0e`）同 `UpgradeCode` 覆盖安装返回码 `0`；数据库哈希升级前后一致：`True`。

## 打包链路与产物哈希补充

- 打包方式：`gradlew :desktopApp:createRuntimeImage :desktopApp:flattenJars :desktopApp:jar` → 直接调用 JDK 17 `jpackage --type app-image`（app-image 类型不支持 `--win-upgrade-uuid`，固定 `UpgradeCode` 由 WiX `<Product>` 承担）→ 注入精简 libvlc 236 个 LGPL 插件（剔除 129 个非 LGPL/网络/解压等插件）与 `THIRD_PARTY_LICENSES.txt` → 清除只读属性后写入 `RT_MANIFEST` 并读回校验（`longPathAware` + `PerMonitorV2` + `asInvoker`）→ WiX **3.14** `candle.exe` / `light.exe` 直出 `InstallScope="perUser"` MSI。
- WiX 编译结果：**0 error、0 warning**（针对固定 `ALLUSERS=2` 的 per-user 包以 `-sice:ICE90 -sice:ICE91` 关闭不适用提示；所有文件组件使用 HKCU RegistryValue KeyPath 满足 ICE38，目录树配置 RemoveFolder 满足 ICE64）。
- `Kiite-0.9.0-beta-app-image.zip`：大小 **138.4 MiB**，SHA-256 = `32dc386612299739a82b9326970223f42a52c0eb27964fa90dbdbb515f1ce444`。
- `Kiite-0.9.0-per-user-x64.msi`：大小 **125.07 MiB**（131,147,285 字节，454 个组件，低于 220 MB 预算），SHA-256 = `541fb1c645dd79414ee074b71c4d8ebead2b20e33fb42aae3302a9e6b76c390b`。
- 关于「per-user 卸载登记位置」的说明：Windows Installer 的 per-user 产品卸载项（ARP）由 Installer 服务登记在系统卸载表中，因此脚本的 per-user 判据采用「非提权令牌安装返回码 0 + 安装位置在 `%LOCALAPPDATA%` + 卸载后零残留 + 用户数据保留」，而非误判为必须写在 HKCU。
- 卸载后人工复查确认：`%LOCALAPPDATA%\Programs\Kiite` 目录、桌面 `Kiite.lnk`、开始菜单 `Kiite` 文件夹与 `HKCU\Software\Kiite` 均**无残留**；隔离数据目录（`kiite.db`、`settings.json`、日志与快照）完整保留。

## 诚实边界与未覆盖项

1. 本次在用户指定的本机真实环境直接执行（非虚拟机）；干净 Windows 10 22H2 x64 环境的安装/升级/卸载矩阵仍未在本会话内验证，列为正式发布 Gate 待办。
2. 本测试包为**未签名内部测试包**，不冒充正式代码签名包；SmartScreen 行为与正式 OV/Azure Trusted Signing 签名指纹核对需在正式证书到位后复核。
3. 系统媒体键全局热键注册已在进程启动时执行（单元测试与进程存活验证通过）；实体键盘按键与中文输入法候选框遮挡属于人工复核项，未伪造为已自动化验证。
4. 8 小时连续播放与 24 小时综合稳定性属于 M4/GA 稳定性 Gate，不在本次 M0/测试包验证中声称已完成。

完整安装/升级/卸载 msiexec 日志与 `verify-result.json` 保存在 `D:\lipal\workbuddy\spaces\2026_12_12_00-34-51\kiite\asmr-player\.tmp\msi-verify-final`。
