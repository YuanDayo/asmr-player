# Kiite Windows 端第三方许可与组件来源清单

适用对象：Kiite Windows 桌面安装包（per-user MSI）与 `app-image.zip`。
Kiite 项目本体代码采用 **MIT License**；下列第三方组件按各自许可证随包分发。
随包自动生成的安装根目录文本为 `THIRD_PARTY_LICENSES.txt`（由 `scripts/desktop_package.py` 写入）；内嵌 JDK 运行时的各模块许可证全文位于安装目录 `runtime\legal\` 下；libvlc 的许可证文本位于安装目录 `libvlc\COPYING.LIB`（LGPL-2.1）与 `libvlc\COPYING.txt`。

## 1. 语言、运行时与 UI 框架

| 组件 | 版本 / 形态 | 许可证 | 随包位置与说明 |
|---|---|---|---|
| Eclipse Temurin / Microsoft OpenJDK 运行时 | JDK **17**（本机锁定 `17.0.20.1+1`） | **GPLv2 with Classpath Exception** | 经 `jlink` 裁剪内嵌于 `runtime\`，含 `java.sql` 等桌面模块；`runtime/legal/` 附各模块许可证全文；`jpackage` 启动器 `Kiite.exe` |
| Kotlin 标准库与 Kotlin/JVM 编译产物 | Kotlin **2.2.21** | Apache-2.0 | 扁平化打包于 `app\Kiite.jar` |
| kotlinx.serialization（core / json） | 随仓库版本目录锁定 | Apache-2.0 | 打包于 `app\Kiite.jar` |
| kotlinx.coroutines | 随仓库版本目录锁定 | Apache-2.0 | 打包于 `app\Kiite.jar` |
| JetBrains Compose Multiplatform / AndroidX Jetpack Compose（material3、material-icons-extended、desktop runtime 等） | Compose Multiplatform **1.8.2** | Apache-2.0 | 打包于 `app\Kiite.jar`（含 Skiko 桌面后端） |
| Skiko / Skia（含原生 `skiko-windows-x64.dll`） | 随 CMP 1.8.2 配套 | **MIT**（Skiko）；Skia 部分为 **BSD-3-Clause** | `skiko-windows-x64.dll` 打包于 `app\Kiite.jar` 内，运行时释放加载 |

## 2. 数据、文档、原生互操作与日志接口

以下组件的版本与 Maven 坐标均经扁平 jar 实测核对：

| 组件 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| `org.xerial:sqlite-jdbc`（含内嵌 `sqlitejdbc.dll` 原生库与 SQLite 引擎） | **3.46.1.3** | **Apache-2.0**（JDBC 驱动）；内嵌 **SQLite 为 Public Domain** | 桌面 SQLite 数据库驱动；原生 `sqlitejdbc.dll` 运行时自 jar 释放到临时目录加载。未使用 SQLDelight（选型理由见 ADR-0001） |
| `org.apache.pdfbox:pdfbox` / `pdfbox-io` / `fontbox` | **3.0.5** | Apache-2.0 | PDF 台本文本提取（`PdfTextExtractor`） |
| `commons-logging:commons-logging` | 随 PDFBox 3.0.5 传递 | Apache-2.0 | PDFBox 传递依赖，已随扁平 jar 分发 |
| `net.java.dev.jna:jna`（含 `win32-x86-64\jnidispatch.dll`） | **5.17.0** | **Apache-2.0 OR LGPL-2.1**（双许可，本项目按 LGPL-2.1 条款使用） | 薄 JNA 直接绑定 `libvlc`、Win32（`RegisterHotKey`、回收站 `IFileOperation` COM、命名管道等）。未使用 `jna-platform` 以外的第三方封装库；`jna-platform` 同样为 Apache-2.0 OR LGPL-2.1 |
| `net.java.dev.jna:jna-platform` | **5.17.0** | Apache-2.0 OR LGPL-2.1 | 同上 |
| `org.slf4j:slf4j-api` 与 `slf4j-nop` | **2.0.16** | MIT | 日志门面；绑定 `slf4j-nop` 禁止第三方库默认向控制台/网络输出未脱敏日志（Kiite 自身使用 `AppLogger` 落脱敏日志） |

> 注：JNA 与 sqlite-jdbc 上游 jar 自带多平台原生存根（Linux/macOS/其他 CPU 架构的 `.so`/`.dll`）。在 Windows x64 安装包中它们只是 jar 内未加载的资源字节，运行时只会加载 Windows x64 对应原生库。

## 3. 媒体播放引擎：VideoLAN libvlc 3.0.21（方案 B，LGPL-2.1+）

### 选型与禁用项

- **选定方案 B**：官方 VideoLAN `libvlc` **3.0.21 win64** 预编译二进制，核心 `libvlc.dll` 与 `libvlccore.dll` 为 **LGPL-2.1+**，通过自维护的薄 JNA 接口（`LibVlcNative`）动态链接，**不修改 libvlc 源码**。
- **严禁 GPL 的 `vlcj`**：全仓库与依赖树不包含 `vlcj`，静态门禁 `scripts/check_desktop.py` 与 `build.gradle.kts` 双重约束。
- **不启用方案 A / libmpv**：避免 mpv 默认 GPLv2+ 构建及 FFmpeg GPL 子库的合规不可控风险（见 `docs/adr/ADR-0002-playback-engine-and-smtc.md`）。

### 固定上游哈希与逐插件许可审计

- 上游二进制包：`vlc-3.0.21-win64.zip`，SHA-256 = `a0b7ec02b50adf6417eed014fb8df50af39690505a4225b85b3dc2ed17d14843`（`scripts/fetch_libvlc.py` 下载后强制核对，不符即中止）。
- 上游源码包：`vlc-3.0.21.tar.xz`，SHA-256 = `24dbbe1d7dfaeea0994d5def0bbde200177347136dbfe573f5b6a4cee25afbb0`。
- 逐插件许可审计脚本：`scripts/prepare_libvlc.py`。依据上游源码 `modules/Makefile.am` 目标源文件集合与各源文件头部许可证声明，**只保留全部源文件确认为 LGPL 且属于本地播放用途的插件**；含 GPL、许可不明或 UNKNOWN 的插件一律剔除。
- 审计结果（完整逐文件清单见仓库 `docs/windows/libvlc-license-audit.json`）：

| 指标 | 数量 / 结论 |
|---|---|
| 上游插件总数 | **365** |
| 随包保留的 LGPL 插件 | **236** |
| 剔除的插件 | **129**（GPL/许可不明，以及 Lua 脚本、在线元数据/声纹、凭据库、网络客户端 HTTP/SMB/NFS 等、UPnP/mDNS 发现、RTP/RTSP/live555 网络流、DVB、DVD/Blu-ray 光盘与 UDF、采集设备、串流录制/写盘、zip/libarchive 解压、蓝牙/libusb 与硬件解码插件） |
| 必需格式解码/解封装插件完整性 | `allRequiredPluginsPresent = true`（脚本断言，缺失即退出码 2 中止构建） |
| `allRequiredPluginsPresent` 实测注意 | 官方 win64 包的 Avformat demuxer 与 APE 解码内置在 `libavcodec_plugin.dll`（不存在 `libavformat_plugin.dll` / `libape_plugin.dll`）；matroska 为 `libmkv_plugin.dll`；GPL 的 `libmpc_plugin` 已剔除 |

- FFmpeg 相关组件说明：libvlc 官方 win64 构建所用 contrib FFmpeg 依上游 `contrib/src/ffmpeg/rules.mak` 默认不启用 `--enable-gpl`（见审计 JSON 中 `ffmpegContribFlagsNote`），相关解码/解封装代码随 `libavcodec_plugin.dll` 等以 LGPL 兼容形态链接在 `libvlc.dll` 模块体系内；129 个非 LGPL/非本地播放插件已物理移除，未随包分发。
- **纯软件解码策略**：为规避双显卡笔记本硬件解码（D3D11VA/DXVA2/MFT）帧分配崩溃，安装包**剔除了硬件解码插件**（`libd3d11va_plugin.dll` 等），保留软件解码器与 Direct3D 11/9 等画面呈现输出插件。

### 运行时关闭网络与在线模块

- libvlc 自动加载 `libvlc.dll` 同级 `libvlc\plugins\` 目录（含上游生成的 `plugins.dat` 插件缓存），自包含、不从系统 VLC 安装目录加载。
- `LibVlcPlaybackEngine` 初始化时固定传入 8 个合法离线参数：
  `--no-lua`、`--no-metadata-network-access`、`--no-video-title-show`、`--no-sub-autodetect-file`、`--no-sub-autodetect`、`--no-spu`、`--no-media-library`、`--no-stats`。
- 关闭 Lua 脚本、在线元数据访问、字幕文件自动联网探测与统计；V1 也不渲染引擎内封字幕轨（台本由侧栏独立展示）。
- 本机 MSI 运行实测（`docs/windows/m0-msi-verification.md`）：Kiite 进程 **0 LISTENING、0 UDP 端点、0 ESTABLISHED 出站 TCP 连接**。

### LGPL-2.1+ 义务履行与用户替换权

1. 随包 `libvlc\` 目录中附带 LGPL-2.1 许可证正文 `COPYING.LIB`（以及上游参考用 `COPYING.txt`）。
2. Kiite 主体源码以 MIT 开源；libvlc 作为独立的动态链接库（DLL）分发，未与 Kiite 静态链接或合并为单一二进制。
3. **用户替换权**：用户可自行将 `<安装目录>\libvlc\libvlc.dll`、`libvlccore.dll` 替换为 ABI 兼容的 LGPL libvlc 3.0.x 构建。若同时更换 `plugins\` 内插件，建议同步删除或重新生成 `plugins\plugins.dat` 缓存，以免旧插件缓存索引与实际 DLL 不一致。
4. libvlc 上游源码获取：`https://www.videolan.org/vlc/download-sources.html`（版本 **3.0.21**，源码包 SHA-256 见上节）。

## 4. 审计时点与复核机制

- **M0 首次审计**：已归档 `docs/windows/libvlc-license-audit.json`（含全部 365 个插件的保留/剔除判定与原因），并核对扁平 jar 实际打包的第三方组件与原生 DLL。
- **M4 发布前复核**：在 RC 打包前重跑 `scripts/fetch_libvlc.py` / `scripts/prepare_libvlc.py` 与 `scripts/desktop_package.py`，重新核对 JDK `legal/`、插件数量、GPL 排除与随包许可证文本，确保清单与实际二进制一致。
