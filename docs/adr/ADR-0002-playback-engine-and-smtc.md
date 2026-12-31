# ADR-0002：播放引擎选定方案 B（libvlc 3.0.21 + 薄 JNA）、SMTC 移入 V1.x 与软解码策略

- 状态：已接受（M0 Gate 锁定，回写计划书 v1.2）
- 日期：2026-12-31

## 1. 播放引擎二选一结论：选 B

**V1 播放引擎正式选定方案 B：libvlc 3.0.21 + 薄 JNA 直接绑定（`LibVlcNative`），严禁引入 GPL 的 `vlcj`。**

未选方案 A（MediaMP / libmpv）的原因：

- MediaMP 桌面后端处于 `pre-1.0`，与 Compose Multiplatform 版本耦合紧；
- 随包 mpv 默认构建为 **GPLv2+**，要满足动态链接 LGPL 需确认上游是否提供 `-Dgpl=false` 且 FFmpeg 亦未开启 `--enable-gpl` 的可复现构建，核查与自编译维护成本在 M0 不可控；
- 方案 B 的 libvlc 官方 3.0.21 win64 预编译核心库为 LGPL-2.1+，可在打包时逐插件审计源码许可，裁剪 GPL 与网络模块后分发。

### LGPL 合规与插件裁剪事实（`scripts/prepare_libvlc.py`）

- 上游 zip SHA-256：`a0b7ec02b50adf6417eed014fb8df50af39690505a4225b85b3dc2ed17d14843`；上游源码 `vlc-3.0.21.tar.xz` SHA-256：`24dbbe1d7dfaeea0994d5def0bbde200177347136dbfe573f5b6a4cee25afbb0`（由 `scripts/fetch_libvlc.py` 固定校验）。
- 许可判定基于源码 `modules/Makefile.am` 目标源文件集合 + 源码头许可证声明：仅保留全部源文件确认为 LGPL 且用途属于本地播放的插件；含 GPL、许可无法确认或 UNKNOWN 的插件一律剔除。
- 上游共 **365** 个插件 DLL，保留 **236** 个 LGPL 插件，剔除 **129** 个：
  - 策略排除：Lua、在线元数据/声纹、凭据库/插件商店、HTTP/HTTPS/FTP/SFTP/SMB/NFS 客户端、UPnP/mDNS/SSDP 等网络服务发现、网络流协议（live555/rist/rtp/satip/tcp/udp/mms/adaptive/chromecast）、DVB 直播、光盘（DVD/Blu-ray/VCD）与 UDF 光盘文件系统、摄像头/屏幕采集、串流输出/mux/录制/截图写盘/场景快照、zip/libarchive 解压、libusb/蓝牙网络、硬件解码插件（见下节）。
- 报告：`docs/windows/libvlc-license-audit.json`，`allRequiredPluginsPresent = true`（缺失任何 required 插件脚本以退出码 2 中止构建）。
- 官方 win64 包**没有** `libavformat_plugin.dll` / `libape_plugin.dll`：Avformat demuxer 与 AVIO 集成在 `libavcodec_plugin.dll` 内，APE 由 `libavcodec_plugin.dll` 解码。已核对真实 DLL 名称（`libmkv_plugin`、`libps_plugin`、`liblpcm_plugin`、`libaraw_plugin`、`libmad_plugin` 位于 `audio_filter/` 目录但确是 MPEG 音频解码器；GPL 的 `libmpc_plugin` 已排除）。
- 分发时附带 `libvlc/COPYING.LIB`（LGPL-2.1）、`libvlc/COPYING.txt` 与 `THIRD_PARTY_LICENSES.txt`，说明动态库替换权与上游源码地址，不改 libvlc 源码。

### 运行时初始化参数（实测通过）

- libvlc 3.0.21 自动加载 **`libvlc.dll` 同级 `plugins/`**（含 `plugins.dat` 缓存，由上游 `vlc-cache-gen.exe` 生成）；不支持 `--plugin-path`（会警告已移除）。
- 未打包 Qt/Lua 插件时传入 `--no-qt-privacy-ask`、`--no-sap`、`--no-sub` 等未加载模块专属选项会导致 `libvlc_new` 直接报 `unknown option` 失败。
- 最终 `buildOfflineArgs()` 实测合法参数集：
  `--no-lua`、`--no-metadata-network-access`、`--no-video-title-show`、`--no-sub-autodetect-file`、`--no-sub-autodetect`、`--no-spu`、`--no-media-library`、`--no-stats`。
  （`--no-spu` 关闭字幕轨解码显示，对齐 V1 只做台本侧栏、不渲染引擎内封字幕轨的范围决定。）

## 2. 纯软件解码策略（移除硬件解码插件）

`--avcodec-hw=none` 在 libvlc 3.0 中不是有效禁用开关：`avcodec-hw` 是硬件解码**模块名**参数，`none` 模块不存在时会回退到 `any`（实测日志仍显示 D3D11VA 被启用），在双显卡笔记本上触发 `get_buffer() failed` / D3D11 帧分配异常。

**决策：V1 采用纯软件解码（直接从白名单中移除 `libd3d11va_plugin.dll`、`libdxva2_plugin.dll`、`libmft_plugin.dll`），保留 `direct3d11` / `direct3d9` / `wgl` / `gl` 等视频输出模块用于画面呈现。**

- 优点：跨双显卡/远程桌面/集显兼容性可预期，杜绝 GPU 驱动差异导致的黑屏或崩溃；音轨与常规 1080p 视频软解在基准机（i5-14450HX）CPU 占用极低。
- 已知代价：超高分辨率 4K/8K 高码率视频 CPU 占用高于硬解；V1 不做 4K 硬解承诺。UI 上**不出现**解码器开关。

## 3. 生命周期与路径/设备边界实测结论

1. **单实例铁律（原生崩溃隔离）**：实测在同一进程内销毁一个 libvlc 实例并再次 `libvlc_new`（尤其在 `libvlc_release` 后）会触发 `0xC0000005` 原生访问冲突（Gradle 测试 worker 退出码 `-1073741819`）。因此：
   - `AppServices` 进程级只装配一个 `LazyPlaybackEngine` 包装器，底层最多创建一个 `LibVlcPlaybackEngine`；
   - 播放出错只 `stop()` 后复用同一实例 `open()` 新媒体，绝不释放后重建实例；
   - 仅在应用退出时调用一次 `player.release()`（内部按 stop → media_player_release → media_release → libvlc_release 顺序释放），实测退出码为 `0`。
2. **非 ASCII 路径**：使用 `libvlc_media_new_location` + `Path.toAbsolutePath().normalize().toUri().toASCIIString()`（百分号编码的 `file:///` URI），对中文、日文（耳かき）、空格、括号、emoji 混合路径全部实测打开成功。`\\?\` 长路径前缀只在 Win32 API 边界（>240 字符）添加，绝不传给 libvlc URI 或存入数据库。
3. **音频输出设备列表**：`libvlc_audio_output_device_list_get` 在 Windows 上传 `module = null` 返回空链表；传 `"mmdevice"`（及备选 `"wasapi"`、`"directsound"`）能返回真实输出设备（实测本机返回 `扬声器 (Senary Audio)`、`扬声器 (Steam Streaming Speakers)` 等）。链表节点按 `next @ 0`、`device @ POINTER_SIZE`、`description @ 2*POINTER_SIZE` 读取并用 `libvlc_audio_output_device_list_release` 释放；`selectAudioOutput` 显式传 `"mmdevice"`。
4. **JNA Unicode**：`user32` 等 Win32 窗口 API 通过 `Native.load("user32", ..., W32APIOptions.UNICODE_OPTIONS)` 加载，避免 `CreateWindowExW` 收到 ANSI 字符串导致 HWND 为 NULL。

## 4. 格式与行为实测矩阵（`LibVlcRealEngineTest` 全部通过）

样本由 `scripts/prepare_test_media.py` 固定生成或固定上游 SHA-256 参考样本生成，复制到「耳かき作品 RJ999999（测试）/第01话 track 测试.<ext>」非 ASCII 目录下播放：

| 格式 | 实测时长 | seek 到 60% | 1.5x 倍速 / 音量 40→25 / 暂停稳定 |
|---|---|---|---|
| wav（合成 12s 和弦） | 12000 ms | 7200 ms | 通过 |
| mp3（libvlc 转码） | 11938 ms | 7162 ms | 通过 |
| flac（参考 `51.flac`） | 20000 ms | 12000 ms | 通过 |
| m4a（libvlc 转码） | 11959 ms | 7175 ms | 通过 |
| ogg（参考 `01_-_dungeon.ogg`） | 84600 ms | 50760 ms | 通过 |
| opus（libvlc 转码） | 11860 ms | 7116 ms | 通过 |
| ape（参考 `sh3.ape`） | 15665 ms | 9399 ms（APE 容差内） | 通过 |
| mp4 / mkv / webm（12s 动态视频） | ~11.9–12.0 s | 71xx–72xx ms | 通过，真实 Win32 HWND `setHwnd` 下持续播放推进 |
| 非零进度续播 | mp3 `startPositionMs=4000` 打开 | 起始位置恢复到 ~4833 ms（含播放推进） | 通过 |

- 注：自转码 FLAC 若使用 VLC 的 `flac` muxer 会漏写 STREAMINFO `total_samples`，因此固定上游带完整 STREAMINFO 的参考 FLAC；自转码 OGG 使用 VLC 内置 Ogg muxer 索引异常，固定参考 OGG。脚本记录全部固定样本 SHA-256。
- 输出设备列表非空且切换成功。
- 全程 `netstat -ano` 核对：Kiite 测试进程无 `LISTENING` TCP，无新增 TCP/UDP socket（零网络基线达标）。
- 长音频 >1 小时矩阵、截断/损坏媒体可读提示由引擎 `open` 失败路径与 M3/M4 扩展语料继续覆盖（当前样本矩阵为 20–84.6 秒）。

## 5. 全局媒体键保留（V1 必交，达标）

- 使用 Win32 `RegisterHotKey(NULL, id, 0, VK_MEDIA_*)` 注册四个键：`0xB3`（播放/暂停）、`0xB0`（下一首）、`0xB1`（上一首）、`0xB2`（停止），本机四个全部注册成功。
- **读码与测试抓出的关键 bug**：`WM_HOTKEY` 消息的 `wParam` 是注册时的热键 ID（1..4），不是虚拟键码 `0xB3`；原 `GlobalMediaKeys` 误拿 `wParam` 去比对 VK 导致按键永不触发。已改为按 `hotkeyIds[wParamId]` 分发，并有 `GlobalMediaKeysTest` 单测覆盖，与 `PlayerController` 的 `MediaKeyGate` 去抖串联。

## 6. SMTC 结论：正式移入 V1.x，V1 仅保留全局媒体键

按 3.2 节 M0 硬门禁执行，Spike 实测记录如下：

1. **接口与 IID 精确核实**（直接解析 mingw-w64 官方原始头文件 `windows.media.h` 的 IDL/vtable 顺序）：
   - `ISystemMediaTransportControlsInterop` IID `ddb0472d-c911-4a1f-86d9-dc3d71a95f5a`（`GetForWindow` 接受本进程普通顶层 HWND）；
   - `ISystemMediaTransportControls` IID `99fa3ff4-1742-42a6-902e-087d41f965ec`；槽位 `put_PlaybackStatus` 7、`get_DisplayUpdater` 8、`put_IsEnabled` 11、`add_ButtonPressed` 32；
   - `DisplayUpdater` `put_Type` 7、`get_MusicProperties` 12、`Update` 17；`MusicProperties` `put_Title` 7、`put_Artist` 11（单 HSTRING 参数）；`TypedEventHandler` IID `0557e996-7b23-5bae-aa81-ea0d671143a4`。
2. **纯 JNA/COM 互操作下成功跑通的步骤**（`RoInitialize(MTA)` + `RoGetActivationFactory` + vtable 直调）：
   `GetForWindow` → `put_IsEnabled` → `put_PlaybackStatus` → `get_DisplayUpdater` → `put_Type` → `get_MusicProperties` → `put_Title` → `put_Artist` → `DisplayUpdater.Update` **全部返回 `hr = 0 (S_OK)`**。
   也就是说，SMTC 元数据与播放状态的静态写入在 JVM 中可用。
3. **未通过硬门禁的环节（ButtonPressed 事件回调闭环）**：
   - WinRT 对传入回调对象会进行多接口 `QueryInterface`（含 `IAgileObject`、内部聚合接口）；错误的 QI 处理（或 vtable 槽位顺序/指针间接层级错误）会触发 `0xC0000005` 访问冲突直接崩溃。
   - 修复 `obj_cell` 双层指针间接、回调槽位顺序与 QI 处理（非匹配 IID 返回 `E_NOINTERFACE` 且对 `IAgileObject` 返回自身）后，`add_ButtonPressed` 返回 `hr=0x0` 成功订阅，WinRT 也成功 QI 到 `IAgileObject`。
   - 但模拟 `keybd_event(VK_MEDIA_PLAY_PAUSE)` 后，进程在 **>78 秒（最终 1m26s）内未完成事件闭环并挂起**，只能外部强杀。
   - 根因与客观门槛：WinRT 事件回调托管到外部调用方闭包的生命周期/线程封送（apartment 跨上下文调用 `IAgileObject` 事件源）在纯 JNA 闭包中没有稳定的 STA 消息泵与原生 ABI thunk 保障；本机未安装 Windows SDK / MSVC C++ 工具链（`C:\Program Files (x86)\Windows Kits\10\Include` 不存在），无法在 M0 内快速产出经过 MSVC/CMake 验证的原生 C++ 桥接 DLL。

**Gate 裁决**：依据 3.2「若 Spike 在 2 周内未跑通稳定闭环，M0 Gate 正式将 SMTC 移入 V1.x，V1 仅保留全局媒体键」：

- **V1 包含**：全局媒体键（`RegisterHotKey`）+ 托盘菜单播放控制（显示主窗口、播放/暂停、上一首、下一首、退出）+ 应用内快捷键。
- **V1 不包含**：SMTC 系统媒体控制卡片，界面与代码中均无 SMTC 开关、无 SMTC 注册残留。
- 未来若需恢复 SMTC，须以预编译的原生 C++ WinRT/COM 桥接小 DLL（显式管理 STA、HSTRING、TypedEventHandler 引用计数与事件反订阅）重新立项评估，严禁重新使用未验证的纯闭包 COM 回调进入发布包。
