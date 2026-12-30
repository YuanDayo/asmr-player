# P0 技术验证与真机基线（字幕识别与自动翻译）

> 依据：《Kiite-字幕识别与自动翻译计划书》v1.3 §11 P0 / §12 验收标准。
> 本文件记录 P0 的实测事实与进度；未完成的项明确标注「待做」，不把目标值写成结论。
> 最近更新：2026-12-30。

## 1. 进度总览

| 编号 | 状态 | 说明 |
| --- | --- | --- |
| P0-1 依赖准备脚本 / 工具链 | **已完成（不依赖真机部分）** | `scripts/prepare_ai_deps.py` 已落地并跑通；本机 NDK/CMake 已安装并与 CI 对齐；AAR 结构已核对；已用 NDK 交叉编出 arm64 `libllama.a` |
| P0-2 sherpa + SenseVoice + VAD / llama.cpp JNI | **基本完成（真机实测通过）** | 纯 JVM：模板 golden、`CloudHttpGate` 单测 17 个通过；真机探针（debug 源集 `P0ProbeActivity`）跑通 SenseVoiceSmall + Silero VAD（ASR 正确、35 token 带 35 时间戳）与 Hy-MT3 Q4_K_M 批翻 / 取消 / 释放 / token 化 golden，详见 §6.3–§6.4。余项：50 次 load/close 稳定性插桩、把 VAD 分窗结论落成 P1 代码 |
| P0-3 真机基准（APK 增量 / RSS / RTF / 温升） | **部分完成** | 已测：APK 62,120,393 B（无 AI 原生库为 28,111,494 B，+32.4 MiB）、ASR/MT 峰值 RSS 与 RTF/耗时、取消与释放（§6.3–§6.5）；待测：机身温升、边播边生成 underrun、Android 15+ dataSync 6 小时行为（本机 API 31 无法复现） |
| P0-4 ASMR 测试集与 CER / 幻觉 / 拒译评估 | **部分完成** | 已用 HF 官方 `test_wavs`（ja/zh 普通语音）验证识别文本与时间戳正确；ASMR 专项样本（耳语/喘息/BGM/左右声道/长静音/暗示与露骨台词）缺素材，待补 |
| P0-5 下载源 / 断点续传 / `exportRuntimeDeps` | **部分完成** | ModelScope 302→CDN Range 206、HF 固定 commit 206、VAD 直链与哈希均已实测；下载原型与 `exportRuntimeDeps` 行为待做（并入 P1-WP1 落地） |

## 2. 华为真机基线（2026-12-30 通过 adb 采集）

| 项 | 实测值 |
| --- | --- |
| 设备序列号 | `HBX4C19B28008294`（`adb devices -l` 状态 `device`，已授权） |
| 型号 | `WLZ-AN00`（HUAWEI） |
| 系统 | HarmonyOS 4.2.0（`EmotionUI_14.2.0`，版本号 `WLZ-AN00 4.2.0.121(C00E121R5P3)`） |
| Android 版本 / API | Android 12 / API 31 |
| SoC | Kirin 990（`ro.board.platform=kirin990`） |
| 内存 | MemTotal 7,977,020 kB（约 7.6 GiB）；SwapTotal 4,194,300 kB；采样时 MemAvailable 约 3.5 GiB |
| ABI | `arm64-v8a`（abilist 另含 armeabi-v7a / armeabi） |
| 屏幕 | 1080 × 2400，density 480 |
| `/data` 可用空间 | 约 40 GB（已用 189 GB / 228 GB） |
| 构建属性 | `ro.debuggable=0`（user 版本），`ro.boot.verifiedbootstate=green` |

对 P0 的含义：
- 8 GB RAM 设备，Hy-MT3 Q4_K_M + `n_ctx=4096` 的峰值内存门槛（计划目标 < 2.2 GB）需要在本机实测校准。
- API 31 没有 Android 15+ `dataSync` 前台服务 6 小时超时限制；该限制仍需在代码中按新系统实现，但本机无法复现。
- `ro.debuggable=0` 不影响 `adb install` 已签名 release 包与 `run-as` 不可用（基准采集用 `dumpsys meminfo` / `proc` 可读字段）。

## 3. 工具链（P0-1）

| 项 | 本机 | CI `ubuntu-latest`（runner image 文档核对） |
| --- | --- | --- |
| NDK | 27.3.13750724（r27d），`D:/android-dev/sdk/ndk/27.3.13750724` | 27.3.13750724（default，`ANDROID_NDK_ROOT` 指向它） |
| CMake | 3.31.5，`D:/android-dev/sdk/cmake/3.31.5` | 3.31.5 / 4.1.2 |
| 安装方式 | `sdkmanager "ndk;27.3.13750724" "cmake;3.31.5"` | 镜像预装，不改 `release.yml` |

结论：本机与 CI 的 NDK 主版本一致（27.3），CMake 选择 3.31.5 与镜像其一一致；AGP 8.7.3 支持 NDK 27。

## 4. 原生依赖锁定（P0-1）

脚本：`scripts/prepare_ai_deps.py`（默认目录 `.tmp/ai-deps/`，已在 `.gitignore`；`--check` 离线校验）。
Gradle 侧由 `app/build.gradle.kts` 的 `prepareAiDeps` 任务自动调用该脚本（挂在 `preBuild`、`configureCMake*`、`buildCMake*`、`*AarMetadata`、`merge*JniLibFolders` 之前，已就绪时 UP-TO-DATE 跳过），首次构建/CI 无需手工先跑脚本（2026-12-30 验证：缺失依赖时 `--dry-run` 配置通过、任务图含 `:app:prepareAiDeps`，移走已解压源码后任务自动重新解压校验）。
硬编码信任根：

| 依赖 | 文件 | 大小（B） | SHA-256 |
| --- | --- | --- | --- |
| sherpa-onnx `v2.0.4` 静态链接 onnxruntime AAR | `sherpa-onnx-static-link-onnxruntime-2.0.4.aar` | 42,076,452 | `0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087`（与 GitHub Release asset digest 一致） |
| llama.cpp 源码包（commit `2bbde6cd123cb9e344cb7fe4f58746c7f28a204d`，2026-12-29 master） | `llama.cpp-2bbde6cd12.tar.gz`（codeload） | 43,486,006 | `67155d7dd33fa9fa7869b7205a89fb3935d10a3497d2a996890dbd1a9eb7a773` |

AAR 实测结构（解压检查）：
- `jni/arm64-v8a/libsherpa-onnx-jni.so`：解压后 **26,528,000 B**（约 25.3 MiB），AAR 内压缩后 9,816,132 B；
- `NEEDED` 仅 `libandroid.so` / `liblog.so` / `libm.so` / `libdl.so` / `libc.so`，**不依赖 `libonnxruntime.so`**（静态链接已确认）；
- AAR 含 `arm64-v8a / armeabi-v7a / x86 / x86_64` 四套 so，Gradle 侧必须用 `abiFilters += "arm64-v8a"` 只打 arm64；
- `aar-metadata.properties`：`minCompileSdk=1`；`AndroidManifest.xml`：`minSdkVersion=21`；
- `classes.jar` 含 134 个类，确认存在 `OfflineQwen3AsrModelConfig`、`OfflineSenseVoiceModelConfig`、`SileroVadModelConfig`、`OfflineRecognizer`、`OfflineStream`。

llama.cpp 源码核对：`src/llama-arch.cpp` 含 `LLM_ARCH_HUNYUAN_DENSE` → `"hunyuan-dense"`，与计划一致。

交叉编译验证（仅验证工具链能编出 arm64 静态库，JNI 桥与最终 `.so` 属 P0-2）：
- 配置：`cmake -G Ninja -DCMAKE_TOOLCHAIN_FILE=<ndk>/build/cmake/android.toolchain.cmake -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release -DLLAMA_BUILD_TESTS=OFF -DLLAMA_BUILD_EXAMPLES=OFF -DLLAMA_BUILD_TOOLS=OFF -DLLAMA_BUILD_SERVER=OFF -DBUILD_SHARED_LIBS=OFF -DGGML_OPENMP=OFF -DLLAMA_CURL=OFF -DLLAMA_NATIVE=OFF`，6.0 秒完成；
- 构建：`--target llama` 79 个编译单元，50 秒完成，产出 `libllama.a` **109,642,284 B**（未 strip 的静态库，`elf64-littleaarch64`）。

## 5. 模型文件信任根与下载源实测（P0-5 部分）

### 5.1 已核实的精确大小与 SHA-256

| 模型 / 文件 | 大小（B） | SHA-256 | 来源 |
| --- | --- | --- | --- |
| Silero VAD `silero_vad.onnx` | 643,854 | `9e2449e1087496d8d4caba907f23e0bd3f78d91fa552479bb9c23ac09cbb1fd6` | 实际下载计算，与计划/官方 digest 一致 |
| SenseVoiceSmall `2024-07-17` @ `2365bae…` `model.int8.onnx` | 239,233,841 | `c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51` | HF LFS metadata（oid） |
| SenseVoiceSmall `tokens.txt` | 315,894 | `f449eb28dc567533d7fa59be34e2abca8784f771850c78a47fb731a31429a1dc` | 实际下载计算 |
| Hy-MT3-1.8B `Hy-MT3-1.8B-Q4_K_M.gguf` | 1,348,432,160 | `bae6e591103654ff43ef0de7d1492f6e6df1f955505f6bb2cc52e86fc399a942` | HF LFS metadata（oid） |
| Hy-MT3-1.8B `Hy-MT3-1.8B-Q8_0.gguf`（可选高内存包） | 1,908,528,448 | `03e246991a57d31fe01ac203331e032eabd327ffd0098e570411b811f6119af8` | HF LFS metadata（oid） |
| Hy-MT3-1.8B `LICENSE.txt` | 9,673 | 待入目录时计算 | HF 文件 |

已采集（2026-12-30，写入 `assets/ai_models_catalog.json`）：Qwen3-ASR-0.6B INT8 六个文件（HF `csukuangfj2/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25` @ `68818b23…`）——`conv_frontend.onnx` 44,148,281 B / `encoder.int8.onnx` 182,491,662 B / `decoder.int8.onnx` 755,914,231 B / `tokenizer/vocab.json` 2,776,833 B / `tokenizer/merges.txt` 1,671,853 B / `tokenizer/tokenizer_config.json` 12,487 B，合计 987,015,347 B，SHA-256 见目录 JSON；进入 P2 可选高精度包。

### 5.2 下载源实测结果

| 源 | 结果 |
| --- | --- |
| ModelScope `Tencent-Hunyuan/Hy-MT3-1.8B-GGUF` Q4_K_M | `302` 跳 `cdn-lfs-cn-1.modelscope.cn`（带 `auth_key` 签名）；带 `Range: bytes=0-63` 返回 `206`，`Content-Range: bytes 0-63/1348432160` |
| HF `tencent/Hy-MT3-1.8B-GGUF` 固定 commit `0296962…` | 带 `Range` 直接 `206`（64 B） |
| HF `csukuangfj/sherpa-onnx-sense-voice-…-2024-07-17` 固定 commit `2365bae…` | 带 `Range` 直接 `206`（64 B） |
| GitHub Release `asr-models/silero_vad.onnx` | `302` → `release-assets.githubusercontent.com`，`200`，`Content-Length: 643854` |

### 5.3 对计划书的一处勘误（实现时必须按此处理）

- **`chat_template.jinja` 不在 GGUF 仓库**：`tencent/Hy-MT3-1.8B-GGUF`（commit `0296962…`）只有 GGUF、README、LICENSE 与图片，没有 `chat_template.jinja`。模板位于基础模型仓库 **`tencent/Hy-MT3-1.8B` @ `3e6f986e50bc409f31168973183bf653b236174d`**：
  - `chat_template.jinja`：654 B，SHA-256 `b7491ec0e9c869dfce20f2176758099bf248d979dd05530ede99deb21698acee`，内容与计划 §3.2 所引全文逐字一致；
  - 因此模板不能假设「随 GGUF 文件下载得到」，需内置在 APK 或按上述 commit 单独拉取校验。
- `generation_config.json`（同 commit）实测：`temperature=0.7`、`top_k=20`、**`top_p=0.8`**（计划 §3.2 写 0.6，与官方生成配置不一致）、`repetition_penalty=1.05`、`bos=120000`、`eos=120020`、`pad=120002`。

## 6. 已落地代码、真机探针与实测结果（P0-2 / P0-3 部分）

### 6.1 纯 JVM 代码与单测

| 文件 | 说明 |
| --- | --- |
| `app/src/main/java/com/kiite/player/ai/translate/HyMt3ChatTemplate.kt` | Hy-MT3 官方模板的确定性字符串渲染；保留全角 `｜` 特殊 token 常量；行为与 Jinja 模板一致（仅首条 system 特殊处理、其余只输出 user/assistant、`addGenerationPrompt` 决定末尾 token） |
| `app/src/test/java/com/kiite/player/ai/translate/HyMt3ChatTemplateTest.kt` | 7 个 golden 用例（无 system、有 system、多轮 + `addGenerationPrompt=false`、system+assistant 历史、含分隔符/换行原样保留、非 user/assistant 角色忽略、空列表拒绝） |
| `app/src/main/java/com/kiite/player/data/ai/CloudHttpGate.kt` | 明文 HTTP 闸门：`CleartextMode.SECURE / LAN` + 自定义 `http://host:port` 白名单；严格 IPv4/IPv6 解析；拒绝 `127.1`、`2130706433`、`0x7f000001`、`0177.0.0.1`、userinfo、通配符；`normalizeOrigin` 规范化 |
| `app/src/test/java/com/kiite/player/data/ai/CloudHttpGateTest.kt` | 10 个用例覆盖判定矩阵：HTTPS 放行、安全模式仅回环、局域网模式私网字面 IP、混淆 IP 拒绝、非法 URL/协议拒绝、自定义 origin 精确匹配、`normalizeOrigin`、非法条目忽略、拒绝原因可读 |

执行结果：`./gradlew :app:testDebugUnitTest --tests "com.kiite.player.ai.translate.HyMt3ChatTemplateTest" --tests "com.kiite.player.data.ai.CloudHttpGateTest"` → **BUILD SUCCESSFUL（17 tests passed）**。

说明：计划提到的 llama token 化 golden 测试（`parse_special=true` 后的 token 序列）已在真机探针中采集，见 §6.4。

### 6.2 真机探针（仅 debug 源集）

- `app/src/debug/java/com/kiite/player/p0/P0ProbeActivity.kt`（debug 变体才有，不进 release）：
  `adb shell am start -n com.kiite.player/com.kiite.player.p0.P0ProbeActivity --es action asr|mt`，
  结果写到 `Android/data/com.kiite.player/files/p0/result_<action>.json`。
- 模型放在 `Android/data/com.kiite.player/files/ai-models/`：`silero_vad.onnx`、`sensevoice/{model.int8.onnx,tokens.txt}`、`hymt3/Hy-MT3-1.8B-Q4_K_M.gguf`；音频放 `.../p0/audio/*.wav`。
- 2026-12-30 在 `WLZ-AN00`（Android 12 / API 31，调试包 `com.kiite.player-2.6.5.apk` debug 变体）实测。

### 6.3 ASR 实测（SenseVoiceSmall INT8 2024-07-17 + Silero VAD，2 线程）

样本来自 HF 官方 `test_wavs`（`ja.wav` 7.2 s / `zh.wav` 5.59 s），VAD 阈值 0.35 / 0.4 / 0.5 三者结果一致：

| 样本 | VAD 段（ms） | 识别文本（原样） | tokens / timestamps | RTF（第 3 轮） | 解码耗时 | VAD 耗时 |
| --- | --- | --- | --- | --- | --- | --- |
| `ja.wav` | start 486 / dur 5674 | `うちの中学は弁当制で持っていけない場合は五十円の学校販売のパンを買う。` | 35 / 35 | 0.0435–0.0471 | 313–339 ms（7.2 s 音频） | 58–62 ms |
| `zh.wav` | start 742 / dur 4394 | `开饭时间早上9点至下午5点。` | 14 / 14 | 0.0429–0.0444 | 240–248 ms（5.59 s 音频） | 49–53 ms |

- 首段 token 时间戳样例：`0.06,0.18,0.24,0.42,0.60,0.84`（秒，相对段起点）；`lang=<|ja|>`、`event=<|Speech|>`。
- 内存：ASR 模型加载 1.47 s；加载后 RSS ~506 MB，峰值 524 MB；`recognizer.release()` 后 RSS 516 MB（native release 后 RSS 回落很小，不代表泄漏，但需在 P1 用插桩 50 次 load/close 复核）。

**关键坑（P1-WP2 必须遵守）**：Silero VAD 必须按 512 样本窗口分块喂入 `acceptWaveform`；整段一次性传入（115200 样本）时 sherpa-onnx 2.0.4 只检出尾部 314 ms 假片段（start 6886 ms），改为 512 分块后得到正确的 `486 ms + 5674 ms`。`VadSegmenter` 需按窗口流式喂入并加回归测试。

### 6.4 MT 实测（Hy-MT3-1.8B Q4_K_M via `libkiite_mt.so`，nCtx=4096，4 线程，topP=0.8，maxNew=512）

- 加载 781–1013 ms，释放 87 ms。RSS：进入 200 MB → 加载后 2122 MB → 峰值 2151 MB → `nativeFree` 后 847 MB（GC 后仍 847 MB；系统可用内存 3448 → 4082 MB 回升）。
- 12 句日语示例（`P0ProbeActivity.jaLines`）：
  - marker 协议（`␟k␟原文` → `␟k␟译文`）：1 句 6.57 s / 1.83 tok/s；8 句 22.97 s / 4.88 tok/s，indices `1..8` 对齐；12 句 41.48 s / 4.03 tok/s，indices `1..12` 对齐；全部 `finishReason=0`（EOS）。
  - 官方分隔符 prompt：8 句 21.43 s / 2.57 tok/s；12 句 31.74 s / 2.90 tok/s；非空行数与句数一致。
  - 输出样例：`␟1␟哥哥，晚安。`、`␟4␟在我耳边轻声呢喃。`。
- 取消：generate 启动 30 ms 后 `nativeCancel`，51 ms 内返回，`stats=[208,0,2,0]`（`finishReason=2` 取消），无卡死。
- token 化 golden（真机采集）：
  - `prompt1 = "<｜hy_begin▁of▁sentence｜><｜hy_User｜>你好<｜hy_Assistant｜>"` → `[120000, 120006, 17687, 120007]`
  - `prompt2 = "<｜hy_begin▁of▁sentence｜>系统<｜hy_place▁holder▁no▁3｜><｜hy_User｜>おはよう<｜hy_Assistant｜>"` → `[120000, 1887, 120021, 120006, 18949, 5827, 29450, 120007]`
  - `parseSpecial=false` 时 prompt1 被拆成 23 个普通片段（证明必须 `parseSpecial=true`）。
- 结论：P0-2 核心链路（ASR + VAD、Hy-MT3 批翻 / 取消 / 释放、模板渲染）真机通过。

### 6.5 APK 体积实测（P0-3 部分）

- 当前 release APK（含 AI 原生库、未改版本号）**62,120,393 B**；无 AI 原生库的 2.6.5 正式包为 28,111,494 B → 增量约 **+34.0 MB（+32.4 MiB）**。
- 其中 `lib/arm64-v8a/libsherpa-onnx-jni.so` **26,528,000 B**、`lib/arm64-v8a/libkiite_mt.so` **7,387,992 B**（均未压缩对齐存放）；AAR 其余 ABI 已被 `abiFilters` 裁掉。
- 未测：机身温升、边播放边生成时的音频 underrun、Android 15+ dataSync 6 小时限制。

## 7. 下一步（按顺序）

1. **P0-2 余项**：补 50 次 load/close 稳定性插桩与 token 化 golden 单元测试（真机 token 序列已记录在 §6.4，可直接写断言）。
2. **P0-3 余项**：边播放边生成 underrun、机身温升、Android 15+ dataSync 行为（本机 API 31 无法复现）。
3. **P0-4 余项**：ASMR 专项样本集（耳语 / 喘息 / BGM / 左右声道 / 长静音 / 暗示与露骨台词）缺素材，待用户提供或采集；现有普通语音样本已通过。
4. **P1 开工**：按计划 §11 顺序落地 WP1 模型目录与下载器（含断点续传 / SHA-256 校验的单测）、WP2 ASR 链路（VAD 必须 512 分窗）、WP3 本地翻译链路、WP4 云端翻译与凭据、WP5/6 接入与 UI。
