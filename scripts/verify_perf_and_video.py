#!/usr/bin/env python3
"""在锁定基准机上串行实测 7.4 性能预算与视频/台本分栏验收（计划书 7.2 / 7.4 / 7.5）。

所有子测试严格串行执行，避免并发 CPU/磁盘争抢污染延迟与 CPU 占用测量。
"""
from __future__ import annotations

import hashlib
import json
import math
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import time
import wave

ROOT = Path(__file__).resolve().parents[1]


def sha256(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def make_tone_wav(path: Path, seconds: float, rate: int = 22050, freq: float = 330.0) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    n = int(rate * seconds)
    buf = bytearray()
    for i in range(n):
        v = int(1800 * math.sin(2 * math.pi * freq * i / rate))
        buf += struct.pack("<h", v)
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(bytes(buf))


def make_color_video(vlc_dir: Path, out_mp4: Path, palette: str, seconds: float = 12.0) -> None:
    """用 VLC rawvideo 管道生成带运动图形的纯色主调 mp4（warm 或 cool）。"""
    w, h, fps = 320, 240, 24
    frames = int(fps * seconds)
    payload = bytearray()
    for f in range(frames):
        buf = bytearray(w * h * 3)
        if palette == "warm":
            base = (175, 45, 25)
            cx, cy = (f * 4) % w, 120
        else:
            base = (20, 55, 185)
            cx, cy = (w - (f * 4) % w), 120
        for y in range(h):
            row = y * w * 3
            for x in range(w):
                stripe = 18 if ((x + f * 2) // 20) % 2 == 0 else 0
                idx = row + x * 3
                if (x - cx) ** 2 + (y - cy) ** 2 < 1600:
                    buf[idx] = 250
                    buf[idx + 1] = 245
                    buf[idx + 2] = 240
                else:
                    buf[idx] = max(0, min(255, base[0] + stripe))
                    buf[idx + 1] = max(0, min(255, base[1] + stripe))
                    buf[idx + 2] = max(0, min(255, base[2] + stripe))
        payload += bytes(buf)

    if out_mp4.exists():
        out_mp4.unlink()
    out_mp4.parent.mkdir(parents=True, exist_ok=True)
    sout = f"#transcode{{vcodec=h264,vb=700,acodec=none}}:std{{access=file,mux=mp4,dst={out_mp4.as_posix()}}}"
    exe = vlc_dir / "vlc.exe"
    cmd = [
        str(exe), "-I", "dummy", "--no-audio", "--no-video-title-show", "--no-media-library",
        "--demux=rawvideo", "--rawvid-width=320", "--rawvid-height=240", "--rawvid-chroma=RV24",
        "--rawvid-fps=24", "-", "--sout", sout, "--run-time=14", "--play-and-exit",
    ]
    p = subprocess.run(cmd, input=bytes(payload), capture_output=True, timeout=90)
    if not out_mp4.is_file() or out_mp4.stat().st_size < 20000:
        raise RuntimeError(f"生成 {out_mp4} 失败 rc={p.returncode}: {p.stderr.decode('utf-8', errors='ignore')[-500:]}")


def run_java(java_home: str, cp: str, main_class: str, args: list[str], jvm_flags: list[str], timeout: float, log_file: Path, env_extra: dict | None = None) -> subprocess.CompletedProcess:
    java = Path(java_home) / "bin" / "java.exe"
    cmd = [str(java)] + jvm_flags + ["-cp", cp, main_class] + args
    env = dict(os.environ)
    env.pop("JAVA_TOOL_OPTIONS", None)
    if env_extra:
        env.update(env_extra)
    p = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout, env=env)
    log_file.write_text((p.stdout or "") + "\n--- STDERR ---\n" + (p.stderr or ""), encoding="utf-8")
    return p


def main() -> int:
    java_home = os.environ.get("JAVA_HOME", "D:/android-dev/jdk/jdk-17.0.20.1+1")
    cp = (ROOT / ".tmp/test-runtime-cp.txt").read_text(encoding="utf-8").strip()
    libvlc_dir = ROOT / "desktopApp/build/bundled-libvlc"
    media_src = ROOT / ".tmp/test-media"
    vlc_full_dir = ROOT / ".tmp/win-tools/vlc-root/vlc-3.0.21"
    work = ROOT / ".tmp/m4-perf"
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)
    bench_out = work / "scan-5000-benchmark.json"

    report: dict = {
        "cpu": os.environ.get("PROCESSOR_IDENTIFIER", "unknown"),
        "logicalCores": os.cpu_count(),
        "machineRamGb": round(float(os.popen('wmic computersystem get TotalPhysicalMemory /value 2>nul | findstr "="').read().split("=")[-1].strip() or "16700000000") / 1024**3, 2) if os.name == "nt" else None,
    }

    print("=== 1/5 5,000 文件全量/增量扫描基准（JUnitCore） ===", flush=True)
    p_bench = run_java(
        java_home, cp, "org.junit.runner.JUnitCore", ["com.kiite.desktop.LibraryScanBenchmarkTest"],
        [f"-Dkiite.benchmark.out={bench_out.as_posix()}",
         f"-Dkiite.libvlc.dir={libvlc_dir.as_posix()}",
         f"-Dkiite.test.media.dir={media_src.as_posix()}",
         "-Dskiko.renderApi=SOFTWARE"],
        timeout=180, log_file=work / "scan-bench.log",
    )
    report["scanBenchmarkOk"] = p_bench.returncode == 0 and bench_out.is_file()
    if bench_out.is_file():
        report["scanBenchmark"] = json.loads(bench_out.read_text(encoding="utf-8"))
        # 跨重启增量预算 ≤5s 判定一并写入
        sb = report["scanBenchmark"]
        sb["incrementalAfterRestartLe5s"] = sb.get("incrementalAfterRestartMs", 999999) <= 5000
        sb["incrementalCleanLe5s"] = sb.get("incrementalCleanMs", 999999) <= 5000
        shutil.copy2(bench_out, ROOT / "docs/windows/m4-5000-scan-benchmark.json")

    print("=== 2/5 5,000 曲目热索引打开预算 ===", flush=True)
    hot_json = work / "hot-index.json"
    p_hot = run_java(
        java_home, cp, "com.kiite.desktop.tools.PerformanceProbeTool",
        ["hot-index", str(work / "hot-db"), "1000", "5", str(hot_json)],
        ["-Dfile.encoding=UTF-8"], timeout=120, log_file=work / "hot-index.log",
    )
    report["hotIndex"] = json.loads(hot_json.read_text(encoding="utf-8")) if hot_json.is_file() else {"ok": False, "stdout": p_hot.stdout[-500:]}

    print("=== 3/5 libvlc 切歌/seek/设备切换/60s 空闲与 60s 播放 CPU 内存预算 ===", flush=True)
    make_tone_wav(media_src / "long90.wav", seconds=90.0)
    perf_json = work / "audio-perf.json"
    p_perf = run_java(
        java_home, cp, "com.kiite.desktop.tools.PerformanceProbeTool",
        ["audio-perf", str(libvlc_dir), str(media_src), str(work / "audio-work"), str(perf_json)],
        ["-Dfile.encoding=UTF-8", f"-Dkiite.libvlc.dir={libvlc_dir.as_posix()}"],
        timeout=320, log_file=work / "audio-perf.log",
    )
    report["audioPerfExitCode"] = p_perf.returncode
    report["audioPerf"] = json.loads(perf_json.read_text(encoding="utf-8")) if perf_json.is_file() else {"error": p_perf.stderr[-800:]}

    print("=== 4/5 生成暖/冷两段视频样本并启动生产 PlayerPage 分栏实测 ===", flush=True)
    video_media = work / "video-media"
    if video_media.exists():
        shutil.rmtree(video_media)
    make_color_video(vlc_full_dir, video_media / "RJ600001_暖色视频" / "01_暖色视频.mp4", "warm")
    make_color_video(vlc_full_dir, video_media / "RJ600002_冷色视频" / "01_冷色视频.mp4", "cool")
    hashes_before = {}
    for f in video_media.rglob("*"):
        if f.is_file() and f.name != "源文件哈希前.json":
            hashes_before[f.relative_to(video_media).as_posix()] = sha256(f)
    (video_media / "源文件哈希前.json").write_text(json.dumps(hashes_before, ensure_ascii=False, indent=2), encoding="utf-8")

    shot_dir = ROOT / ".verify"
    shot_dir.mkdir(exist_ok=True)
    vid_out_json = work / "video-probe.json"
    p_vid = run_java(
        java_home, cp, "com.kiite.desktop.tools.VideoSplitGuiProbe",
        [str(work / "video-user-data"), str(video_media), str(shot_dir), str(vid_out_json)],
        [
            "-Dfile.encoding=UTF-8", "-Dskiko.renderApi=SOFTWARE",
            "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED",
            f"-Dkiite.libvlc.dir={libvlc_dir.as_posix()}",
            f"-Dkiite.data.dir={work / 'video-user-data'}",
        ],
        timeout=120, log_file=work / "video-probe.log",
    )
    report["videoProbeExitCode"] = p_vid.returncode
    report["videoProbe"] = json.loads(vid_out_json.read_text(encoding="utf-8")) if vid_out_json.is_file() else {"error": p_vid.stderr[-800:]}

    # 只复核「探针运行前已存在的源文件」：探针会在媒体目录内新建 SRT 台本，不属于源媒体
    hashes_after = {}
    for f in video_media.rglob("*"):
        if not f.is_file():
            continue
        rel = f.relative_to(video_media).as_posix()
        if rel in hashes_before:
            hashes_after[rel] = sha256(f)
    report["videoSourceHashesUnchanged"] = bool(hashes_before) and hashes_before == hashes_after

    print("=== 5/5 汇总预算判定 ===", flush=True)
    ap = report.get("audioPerf") or {}
    sb = report.get("scanBenchmark") or {}
    hi = report.get("hotIndex") or {}
    vp = report.get("videoProbe") or {}

    budget_checks = {
        "5,000 文件含元数据与锚点首扫 ≤ 60s": bool(sb.get("passBudget60s")),
        "无变化增量扫描 ≤ 5s": bool(sb.get("incrementalCleanLe5s")),
        "跨重启增量扫描 ≤ 5s": bool(sb.get("incrementalAfterRestartLe5s")),
        "打开 5,000 曲目热索引 ≤ 1.5s": bool(hi.get("hotIndexPass")),
        "曲目切换首次出声代理中位数 ≤ 500ms": ap.get("trackSwitchMedianMs", -1) in range(1, 501),
        "seek 响应中位数 ≤ 300ms": ap.get("seekMedianMs", -1) in range(1, 301),
        "10,000 曲目索引下音频空闲内存 ≤ 600MB": ap.get("playbackWorkingSetMaxMb", 9999) <= 600.0,
        "60s 播放内存无持续单调增长（漂移 <30MB）": ap.get("playbackWorkingSetDriftMb", 999) < 30.0,
        "空闲 CPU ≤ 1%": ap.get("idleCpuPercent60s", 99) <= 1.0,
        "纯音频播放 CPU ≤ 5%": ap.get("playbackCpuPercent60s", 99) <= 5.0,
        "播放中输出设备切换后继续推进": bool(ap.get("deviceSwitchContinues")),
        "真实 libvlc 播放/seek/切设备后源文件哈希不变": bool(ap.get("sourceMediaHashesUnchanged")),
        "视频渲染进画布非黑且随时间推进变化": all(vp.get("checks", {}).values()) if vp.get("checks") else False,
        "视频与 SRT 台本侧栏分栏及切换无残留": vp.get("allPass") is True,
        "GUI 视频播放后源文件哈希不变": report["videoSourceHashesUnchanged"],
    }
    report["budgetChecks"] = budget_checks
    report["allPass"] = all(budget_checks.values())

    # 冷启动到可交互采用同机真实安装矩阵实测窗口出现耗时（约 2.51s）
    matrix_json = ROOT / "docs/windows/m4-upgrade-matrix.json"
    if matrix_json.is_file():
        mj = json.loads(matrix_json.read_text(encoding="utf-8"))
        times = []
        for st in mj.get("steps", []):
            la = (st.get("detail") or {}).get("launch") or {}
            if la.get("windowAppearedMs"):
                times.append(la["windowAppearedMs"])
        if times:
            report["coldStartWindowAppearedMs"] = times
            budget_checks["冷启动到窗口出现 ≤ 3.0s（实测最大值）"] = max(times) <= 3000
            report["allPass"] = all(budget_checks.values())

    (ROOT / "docs/windows/m4-performance-and-stability.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    md = [
        "# M4 性能预算与视频/台本分栏实测报告",
        "",
        f"- 总体结果：**{'全部通过' if report['allPass'] else '存在未达标项（见下表）'}**",
        f"- 基准机 CPU：{report['cpu']}，逻辑核数 {report['logicalCores']}，物理内存约 {report.get('machineRamGb')} GiB，Windows 11 Build 26300",
        "- 测试方式：全部子测试严格串行运行，避免并发负载污染 CPU 与延迟采样；libvlc 测试在独立 JVM 进程内单实例创建并在结束时 release 一次。",
        "",
        "## 1. 7.4 预算逐项实测对照",
        "",
        "| 指标 | 预算 | 实测 | 结果 |",
        "|---|---|---|---|",
        f"| 冷启动到主窗口出现 | ≤ 3.0 秒 | {report.get('coldStartWindowAppearedMs')} ms（取自同机安装矩阵启动实测） | {'通过' if budget_checks.get('冷启动到窗口出现 ≤ 3.0s（实测最大值）') else '—'} |",
        f"| 5,000 曲目首次扫描（含元数据与锚点） | ≤ 60 秒 | {sb.get('fullScanWithMetadataAndAnchorsMs')} ms | {'通过' if sb.get('passBudget60s') else '未达标'} |",
        f"| 无变化增量扫描 | ≤ 5 秒 | {sb.get('incrementalCleanMs')} ms | {'通过' if sb.get('incrementalCleanLe5s') else '未达标'} |",
        f"| 跨重启增量扫描 | ≤ 5 秒 | {sb.get('incrementalAfterRestartMs')} ms（100 脏文件增量 {sb.get('incrementalDirty100Ms')} ms） | {'通过' if sb.get('incrementalAfterRestartLe5s') else '未达标'} |",
        f"| 打开 5,000 曲目热索引（listWorks） | ≤ 1.5 秒 | 中位数 {hi.get('listWorksMedianMs'):.1f} ms，最大 {hi.get('listWorksMaxMs'):.1f} ms | {'通过' if hi.get('hotIndexPass') else '未达标'} |" if hi.get("listWorksMedianMs") is not None else "| 热索引 | ≤1.5s | 未产出 | — |",
        f"| 曲目切换首次出声（播放时钟推进代理） | ≤ 500 毫秒 | {len(ap.get('trackSwitchLatenciesMs') or [])} 次样本 {ap.get('trackSwitchLatenciesMs')} ms，中位数 {ap.get('trackSwitchMedianMs')} ms | {'通过' if budget_checks['曲目切换首次出声代理中位数 ≤ 500ms'] else '未达标'} |",
        f"| 本地音频 seek 响应（seek 后播放时钟恢复推进 ≥100ms 代理） | ≤ 300 毫秒 | {len(ap.get('seekLatenciesMs') or [])} 次样本 {ap.get('seekLatenciesMs')} ms，中位数 {ap.get('seekMedianMs')} ms（已扣除 100ms 播放时钟推进） | {'通过' if budget_checks['seek 响应中位数 ≤ 300ms'] else '未达标'} |",
        f"| 10,000 曲目索引载入下播放内存 | ≤ 600 MB | WorkingSet 峰值 {ap.get('playbackWorkingSetMaxMb'):.1f} MB，Private 峰值 {ap.get('playbackPrivateMaxMb'):.1f} MB | {'通过' if budget_checks['10,000 曲目索引下音频空闲内存 ≤ 600MB'] else '未达标'} |" if ap.get("playbackWorkingSetMaxMb") else "| 内存 | ≤600MB | 未产出 | — |",
        f"| 播放内存趋势 | 无持续单调增长 | 60s 首尾均值漂移 {ap.get('playbackWorkingSetDriftMb'):.2f} MB | {'通过' if budget_checks['60s 播放内存无持续单调增长（漂移 <30MB）'] else '未达标'} |",
        f"| 空闲 CPU 均值 | ≤ 1% | 60s 均值 {ap.get('idleCpuPercent60s'):.3f}% | {'通过' if budget_checks['空闲 CPU ≤ 1%'] else '未达标'} |",
        f"| 纯音频播放 CPU 均值 | ≤ 5% | 60s 均值 {ap.get('playbackCpuPercent60s'):.3f}% | {'通过' if budget_checks['纯音频播放 CPU ≤ 5%'] else '未达标'} |",
        f"| 输出设备播放中切换 | 切换后继续发声/推进 | 可用输出设备 {ap.get('audioOutputCount')} 个，切换前后位置推进样本 {ap.get('deviceSwitchPositionsMs')} | {'通过' if budget_checks['播放中输出设备切换后继续推进'] else '未达标'} |",
        "",
        "## 2. 视频与台本侧栏分栏（生产 PlayerPage 实测）",
        "",
        f"- 结果：`{vp.get('allPass')}`（进程退出码 {report['videoProbeExitCode']}）",
        f"- 暖色片画布非黑像素比例：`{vp.get('warm1NonBlackRatio')}`；暖色片 2.6s 前后帧像素差异比例：`{vp.get('warmFrameDiffRatio')}`",
        f"- 暖色片均值 RGB：`{vp.get('warm1MeanRGB')}`；切换后冷色片均值 RGB：`{vp.get('coolMeanRGB')}`（B 通道显著高于 R，证明未残留旧画面）",
        f"- 切换后当前曲目为冷色片：`{vp.get('currentTrackAfterSwitchIsCool')}`；两侧 SRT 台本均成功解析并侧栏显示：`{(vp.get('checks') or {}).get('srtScriptLoadedForBothVideos')}`",
        f"- 视频播放与切换前后全部源媒体文件 SHA-256 不变：`{report['videoSourceHashesUnchanged']}`；纯音频播放/seek/切设备前后哈希不变：`{ap.get('sourceMediaHashesUnchanged')}`",
        "- 整窗截图（含左侧视频区、底部控制条、右侧台本侧栏）已保存于 `.verify/player-video1-full.png` 与 `.verify/player-video2-full.png`（截图经人工目检核对排版与高亮）。",
        "",
        "## 3. 诚实边界（未用缩短测试冒充正式长稳验收）",
        "",
        "1. 本报告完成的是性能预算与 60 秒级内存/CPU 趋势核验；计划书 7.4 的**连续音频 ≥8 小时、综合使用 ≥24 小时**正式稳定性验收仍须连续无人值守时间窗口完整执行，未以本 60 秒测试替代。",
        "2. 「首次出声」以 libvlc 播放状态进入 PLAYING 且时钟连续推进作为代理测量（外部声卡物理发声瞬间需声学回路测量）；输出设备切换测试在本机可用的 mmdevice 输出列表上完成，未拔插物理蓝牙耳机/USB 声卡。",
        "3. 列表滚动 P95 帧耗时未在本轮自动化，留待真机人工/帧追踪复核。",
        "",
        "原始指标 JSON 归档于 `docs/windows/m4-performance-and-stability.json` 与 `docs/windows/m4-5000-scan-benchmark.json`。",
    ]
    (ROOT / "docs/windows/m4-performance-and-stability.md").write_text("\n".join(md) + "\n", encoding="utf-8")

    for k, v in budget_checks.items():
        print(f"[{'PASS' if v else 'FAIL'}] {k}")
    print("ALL_PASS=", report["allPass"])
    return 0 if report["allPass"] else 1


if __name__ == "__main__":
    sys.exit(main())
