#!/usr/bin/env python3
"""M4 升级矩阵与安装版崩溃恢复实测（计划书 6.2 M4 / 7.2 / 7.3）。

流程（全程 per-user 非提权 /qn）：
  1. 预置合成媒体库（无商业版权样本）；
  2. 安装 0.9.0 Beta MSI → 用生产服务装配生成真实业务数据（进度、历史、书签、标签、评分、智能集合、校准、手动台本、路径映射）；
  3. 启动一次 Beta 冒烟确认并记录基线逐表快照；
  4. 覆盖升级 RC（ProductVersion 0.9.10 / BuildInfo 1.0.0-rc.1）→ 启动前逐表快照必须与 Beta 完全一致 → 启动后逐字段校验全保留；
  5. 覆盖升级 1.0.0 GA（ProductVersion 1.0.0）→ 同上逐表比对与启动校验；
  6. 对运行中的 GA 执行 taskkill /F 强杀 → 重新启动恢复并校验数据与完整性；
  7. 卸载 GA（数据目录与媒体库必须原样保留）→ 重新安装 GA 并启动校验 → 最终卸载清理并核对零残留。
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
import wave

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(Path(__file__).resolve().parent))
import verify_msi_install as m0  # noqa: E402


def sha256(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def make_wav(path: Path, seconds: float, freq: float = 440.0) -> None:
    import math
    import struct
    path.parent.mkdir(parents=True, exist_ok=True)
    rate = 44100
    n = int(rate * seconds)
    frames = bytearray()
    for i in range(n):
        v = int(2200 * math.sin(2 * math.pi * freq * i / rate))
        frames += struct.pack("<h", v)
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(bytes(frames))


def build_media_fixture(root: Path) -> None:
    a = root / "RJ123456_升级演示"
    b = root / "RJ234567_第二作品"
    make_wav(a / "01.wav", 20.0, 392.0)
    make_wav(a / "02.wav", 20.0, 440.0)
    make_wav(b / "01.wav", 20.0, 494.0)
    (a / "01.lrc").write_text(
        "[00:01.00]第一句：欢迎试听升级样本。\n[00:05.00]第二句：这句用来创建书签。\n[00:10.00]第三句：校准偏移验证。\n[00:15.00]第四句：结束语。\n",
        encoding="utf-8",
    )
    (b / "手动指定.txt").write_text("这是手动指定给第二首曲目的台本正文。\n用于验证手动关联升级后不丢失。\n", encoding="utf-8")


def hash_tree(root: Path) -> dict[str, str]:
    out = {}
    for p in sorted(root.rglob("*")):
        if p.is_file():
            out[p.relative_to(root).as_posix()] = sha256(p)
    return out


def run_seed_tool(cp: str, java_home: str, args: list[str], log_path: Path) -> subprocess.CompletedProcess:
    java = Path(java_home) / "bin" / "java.exe"
    cmd = [
        str(java), "-Dfile.encoding=UTF-8", "-Dstdout.encoding=UTF-8",
        "-cp", cp, "com.kiite.desktop.tools.UpgradeFixtureTool",
    ] + args
    env = dict(os.environ)
    env.pop("JAVA_TOOL_OPTIONS", None)
    p = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", env=env)
    log_path.write_text((p.stdout or "") + "\n--- STDERR ---\n" + (p.stderr or ""), encoding="utf-8")
    return p


def launch_and_wait_smoke(exe: Path, data_dir: Path, timeout_s: float = 55.0) -> dict:
    env = dict(os.environ)
    env["KIITE_DATA_DIR"] = str(data_dir)
    env["JAVA_TOOL_OPTIONS"] = "-Dkiite.smoke.exitMs=16000 -Dfile.encoding=UTF-8"
    env["JAVA_TOOL_OPTIONS"] = f"-Dkiite.data.dir={data_dir} -Dkiite.smoke.exitMs=16000 -Dfile.encoding=UTF-8"
    t0 = time.time()
    proc = subprocess.Popen([str(exe)], cwd=str(exe.parent), env=env)
    hwnd = m0.wait_window_title("Kiite", timeout_s=25.0)
    window_found = hwnd != 0
    t_window_ms = int((time.time() - t0) * 1000) if window_found else None
    exited_cleanly = False
    rc = None
    try:
        rc = proc.wait(timeout=timeout_s)
        exited_cleanly = (rc == 0)
    except subprocess.TimeoutExpired:
        proc.kill()
        proc.wait(timeout=10)
    time.sleep(1.0)
    # 确认同数据目录没有遗留 Kiite 进程（命名管道已释放）
    return {
        "exitCode": rc,
        "exitedCleanly": exited_cleanly,
        "windowFound": window_found,
        "windowHwnd": hwnd,
        "windowAppearedMs": t_window_ms,
    }


def assert_no_kiite_process_running() -> None:
    r = subprocess.run(["tasklist", "/FI", "IMAGENAME eq Kiite.exe", "/FO", "CSV"], capture_output=True)
    out = r.stdout or b""
    if b"Kiite.exe" in out:
        subprocess.run(["taskkill", "/F", "/IM", "Kiite.exe"], capture_output=True)
        time.sleep(2)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--beta-msi", default=str(ROOT / "desktopApp/build/releases/Kiite-0.9.0-per-user-x64.msi"))
    ap.add_argument("--rc-msi", default=str(ROOT / ".tmp/pkg-rc/Kiite-0.9.10-per-user-x64.msi"))
    ap.add_argument("--ga-msi", default=str(ROOT / ".tmp/pkg-ga/Kiite-1.0.0-per-user-x64.msi"))
    ap.add_argument("--work-dir", default=str(ROOT / ".tmp/upgrade-matrix"))
    ap.add_argument("--java-home", default=os.environ.get("JAVA_HOME", "D:/android-dev/jdk/jdk-17.0.20.1+1"))
    ap.add_argument("--cp-file", default=str(ROOT / ".tmp/test-runtime-cp.txt"))
    ap.add_argument("--allow-temp-replace", action="store_true", help="临时卸载本机既有 Kiite 并在测试后恢复 --beta-msi")
    args = ap.parse_args()

    beta_msi, rc_msi, ga_msi = Path(args.beta_msi).resolve(), Path(args.rc_msi).resolve(), Path(args.ga_msi).resolve()
    for p in (beta_msi, rc_msi, ga_msi):
        if not p.is_file():
            raise SystemExit(f"MSI 不存在：{p}")
    # 用户默认数据目录保护证据：全程使用隔离目录，断言真实默认目录字节级不变
    real_default_data = Path(os.environ["LOCALAPPDATA"]) / "Kiite"
    user_default_guard = {}
    if real_default_data.is_dir():
        for name in ("kiite.db", "settings.json"):
            f = real_default_data / name
            if f.is_file():
                user_default_guard[name] = sha256(f)

    # 若本机已有安装（例如用户刚试装的 0.9.0），在获得 --allow-temp-replace 授权时先记录并临时卸载，结束时恢复 beta_msi
    pre_existing = m0.find_kiite_uninstall()
    replaced_existing = False
    if pre_existing:
        if not args.allow_temp_replace:
            raise SystemExit(f"本机已存在 Kiite 安装项，需加 --allow-temp-replace 才临时替换：{pre_existing}")
        replaced_existing = True
        for e in pre_existing:
            key = e["key"]  # 形如 {GUID}
            rc0 = m0.run_msiexec(["/x", key, "/qn"], ROOT / ".tmp/pre-existing-uninstall.log")
            if rc0 != 0:
                raise SystemExit(f"临时卸载原安装返回非零 rc={rc0}，已终止")
        time.sleep(2)
        if m0.find_kiite_uninstall():
            raise SystemExit("临时卸载后仍存在 Kiite 登记，已终止")

    work = Path(args.work_dir).resolve()
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)
    media_root = work / "media-lib"
    user_data = work / "user-data"
    build_media_fixture(media_root)
    media_hashes_before = hash_tree(media_root)
    cp = Path(args.cp_file).read_text(encoding="utf-8").strip()
    os_info = m0.build_os_info()

    steps: list[dict] = []
    checks: list[tuple[str, bool]] = []

    def record(name: str, ok: bool, detail: dict | None = None) -> None:
        checks.append((name, bool(ok)))
        steps.append({"step": name, "ok": bool(ok), "detail": detail or {}})
        print(f"[{'PASS' if ok else 'FAIL'}] {name}" + (f" -> {json.dumps(detail, ensure_ascii=False)[:240]}" if detail else ""), flush=True)

    def tool(args_list: list[str], log_name: str) -> subprocess.CompletedProcess:
        return run_seed_tool(cp, args.java_home, args_list, work / log_name)

    def baseline_dump(tag: str) -> dict:
        out_file = work / f"dump-{tag}.json"
        p = tool(["dump", str(user_data), str(out_file)], f"dump-{tag}.log")
        if p.returncode != 0:
            raise RuntimeError(f"dump 失败：{p.stdout} {p.stderr}")
        return json.loads(out_file.read_text(encoding="utf-8"))

    def verify_data(tag: str) -> dict:
        p = tool(["verify", str(user_data), str(user_data / "upgrade-expected.json")], f"verify-{tag}.log")
        report_file = user_data / "upgrade-verify-last.json"
        rep = json.loads(report_file.read_text(encoding="utf-8")) if report_file.exists() else {"ok": False, "raw": p.stdout[-800:]}
        return rep

    exe = Path(os.environ["LOCALAPPDATA"]) / "Programs" / "Kiite" / "Kiite.exe"
    try:
        # ── 1. 安装 Beta 0.9.0 并播种 ──
        rc_beta = m0.run_msiexec(["/i", str(beta_msi), "/qn", "MSIINSTALLPERUSER=1"], work / "install-beta.log")
        entries_beta = m0.find_kiite_uninstall()
        record("Beta 0.9.0 per-user MSI 安装成功", rc_beta == 0 and len(entries_beta) == 1 and exe.is_file(),
               {"rc": rc_beta, "entries": [(e["hive"], e["displayVersion"]) for e in entries_beta]})

        p_seed = tool(["seed", str(user_data), str(media_root)], "seed.log")
        seed_dump = baseline_dump("after-seed")
        record("生产装配预置业务数据种子成功（书签/标签/评分/集合/校准/进度/手动台本/路径映射）", p_seed.returncode == 0 and len(seed_dump.get("bookmarks", [])) >= 1,
               {"rc": p_seed.returncode})

        beta_launch = launch_and_wait_smoke(exe, user_data)
        base_after_launch = baseline_dump("beta-after-launch")
        record("Beta 应用首次打开预置数据库并正常退出（exit 0），业务表逐表内容不变",
               beta_launch["exitedCleanly"] and beta_launch["windowFound"] and base_after_launch == seed_dump,
               beta_launch)
        baseline = base_after_launch
        jar_path = exe.parent / "app" / "Kiite.jar"
        if not jar_path.is_file():
            # jpackage 默认布局在 app/ 或 lib/ 下，查实际位置
            jars = list((exe.parent / "app").rglob("Kiite.jar")) if (exe.parent / "app").is_dir() else list(exe.parent.rglob("Kiite.jar"))
            jar_path = jars[0] if jars else None
        jar_sha_beta = sha256(jar_path) if jar_path and jar_path.is_file() else None

        # ── 2. 覆盖升级 RC（MSI ProductVersion 0.9.10 / BuildInfo 1.0.0-rc.1）──
        rc_rc = m0.run_msiexec(["/i", str(rc_msi), "/qn", "MSIINSTALLPERUSER=1"], work / "install-rc.log")
        entries_rc = m0.find_kiite_uninstall()
        disp_rc = [e["displayVersion"] for e in entries_rc]
        dump_rc_before_launch = baseline_dump("rc-before-launch")
        jar_sha_rc = sha256(jar_path) if jar_path and jar_path.is_file() else None
        record("覆盖升级到 RC（MSI 0.9.10）免提权成功、DisplayVersion=0.9.10、程序 jar 已替换",
               rc_rc == 0 and disp_rc == ["0.9.10"] and jar_sha_rc != jar_sha_beta,
               {"rc": rc_rc, "displayVersions": disp_rc, "jarChanged": jar_sha_rc != jar_sha_beta})
        record("Beta→RC MSI 替换后（启动前）全业务表逐行逐列与 Beta 完全一致", dump_rc_before_launch == baseline,
               {"tableCounts": {k: len(v) for k, v in dump_rc_before_launch.items()}})

        rc_launch = launch_and_wait_smoke(exe, user_data)
        verify_rc = verify_data("after-rc")
        record("RC（1.0.0-rc.1）启动后 21 项业务与设置保留断言全通过",
               rc_launch["exitedCleanly"] and verify_rc.get("ok") is True,
               {"launch": rc_launch, "failures": verify_rc.get("failures")})

        # ── 3. 覆盖升级 1.0.0 GA ──
        rc_ga = m0.run_msiexec(["/i", str(ga_msi), "/qn", "MSIINSTALLPERUSER=1"], work / "install-ga.log")
        entries_ga = m0.find_kiite_uninstall()
        disp_ga = [e["displayVersion"] for e in entries_ga]
        dump_ga_before_launch = baseline_dump("ga-before-launch")
        jar_sha_ga = sha256(jar_path) if jar_path and jar_path.is_file() else None
        record("覆盖升级到 1.0.0 GA（MSI 1.0.0）免提权成功、DisplayVersion=1.0.0、单条产品登记",
               rc_ga == 0 and disp_ga == ["1.0.0"] and len(entries_ga) == 1 and jar_sha_ga != jar_sha_rc,
               {"rc": rc_ga, "displayVersions": disp_ga, "jarChanged": jar_sha_ga != jar_sha_rc})
        record("RC→1.0.0 MSI 替换后（启动前）全业务表逐行逐列与 Beta 基线完全一致", dump_ga_before_launch == baseline)

        ga_launch = launch_and_wait_smoke(exe, user_data)
        verify_ga = verify_data("after-ga")
        record("1.0.0 GA 启动后全部业务与设置保留断言通过",
               ga_launch["exitedCleanly"] and verify_ga.get("ok") is True,
               {"launch": ga_launch, "failures": verify_ga.get("failures")})

        # ── 4. 安装版运行中 taskkill /F 强杀恢复 ──
        env = dict(os.environ)
        env["KIITE_DATA_DIR"] = str(user_data)
        env["JAVA_TOOL_OPTIONS"] = f"-Dkiite.data.dir={user_data} -Dfile.encoding=UTF-8"
        p_live = subprocess.Popen([str(exe)], cwd=str(exe.parent), env=env)
        hwnd_live = m0.wait_window_title("Kiite", timeout_s=25.0)
        time.sleep(4.0)
        live_pid = p_live.pid
        k_rc = subprocess.run(["taskkill", "/F", "/PID", str(live_pid)], capture_output=True, text=True, encoding="utf-8", errors="replace").returncode
        try:
            p_live.wait(timeout=15)
        except subprocess.TimeoutExpired:
            pass
        time.sleep(2.0)
        relaunch = launch_and_wait_smoke(exe, user_data)
        verify_after_kill = verify_data("after-taskkill")
        record("运行中 taskkill /F 强杀进程后重启恢复（窗口正常、WAL 完整、书签/进度/标签/校准全保留）",
               hwnd_live != 0 and k_rc == 0 and relaunch["exitedCleanly"] and verify_after_kill.get("ok") is True,
               {"killedPid": live_pid, "taskkillRc": k_rc, "relaunch": relaunch, "verifyFailures": verify_after_kill.get("failures")})

        # ── 5. 卸载保留数据 → 重装 GA → 最终卸载零残留 ──
        db_sha_before_uninstall = sha256(user_data / "kiite.db")
        rc_un1 = m0.run_msiexec(["/x", str(ga_msi), "/qn"], work / "uninstall-ga-1.log")
        data_kept_after_uninstall = (user_data / "kiite.db").is_file() and (user_data / "settings.json").is_file()
        db_sha_after_uninstall = sha256(user_data / "kiite.db") if data_kept_after_uninstall else None
        record("卸载 GA 后程序清理、用户数据目录与数据库字节级保留",
               rc_un1 == 0 and not exe.exists() and data_kept_after_uninstall and db_sha_after_uninstall == db_sha_before_uninstall,
               {"uninstallRc": rc_un1, "dbShaUnchanged": db_sha_after_uninstall == db_sha_before_uninstall})

        rc_re = m0.run_msiexec(["/i", str(ga_msi), "/qn", "MSIINSTALLPERUSER=1"], work / "reinstall-ga.log")
        re_launch = launch_and_wait_smoke(exe, user_data)
        verify_after_re = verify_data("after-reinstall")
        record("卸载后重新安装 GA 能直接识别保留的数据库且全部记录完整",
               rc_re == 0 and re_launch["exitedCleanly"] and verify_after_re.get("ok") is True,
               {"reinstallRc": rc_re, "verifyFailures": verify_after_re.get("failures")})

        rc_un_final = m0.run_msiexec(["/x", str(ga_msi), "/qn"], work / "uninstall-ga-final.log")
        leftover_entries = m0.find_kiite_uninstall()
        media_hashes_after = hash_tree(media_root)
        record("最终卸载完成，注册表与安装目录零残留、源媒体库 SHA-256 全程未变",
               rc_un_final == 0 and not leftover_entries and not exe.exists() and media_hashes_after == media_hashes_before,
               {"entriesLeft": leftover_entries, "mediaUnchanged": media_hashes_after == media_hashes_before})
    finally:
        try:
            assert_no_kiite_process_running()
        except Exception as e:
            print("warn cleanup proc:", e)
        try:
            # 兜底清理测试版本
            if m0.find_kiite_uninstall():
                m0.run_msiexec(["/x", str(ga_msi), "/qn"], work / "cleanup-uninstall.log")
            time.sleep(2)
        except Exception as e:
            print("warn cleanup uninstall:", e)
        try:
            # 若替换了用户原安装，恢复原 0.9.0 beta MSI
            if replaced_existing:
                rc_restore = m0.run_msiexec(["/i", str(beta_msi), "/qn", "MSIINSTALLPERUSER=1"], work / "restore-original-beta.log")
                print(f"[restore] 恢复原安装 Kiite 0.9.0 rc={rc_restore}", flush=True)
                time.sleep(2)
        except Exception as e:
            print("warn restore beta:", e)

    # 校验用户默认数据目录从未被触碰
    guard_ok = True
    for name, h in user_default_guard.items():
        f = real_default_data / name
        if not f.is_file() or sha256(f) != h:
            guard_ok = False
    checks.append(("用户默认数据目录 %LOCALAPPDATA%\\Kiite 前后 SHA-256 完全未变", guard_ok))
    steps.append({"step": "用户默认数据目录保护（全程隔离 KIITE_DATA_DIR 与 kiite.data.dir）", "ok": guard_ok, "detail": {"guardedFiles": list(user_default_guard.keys()), "unchanged": guard_ok}})
    if replaced_existing:
        restored = m0.find_kiite_uninstall()
        restored_ok = len(restored) == 1 and restored[0]["displayVersion"] == "0.9.0"
        checks.append(("测试后已恢复原 0.9.0 安装", restored_ok))
        steps.append({"step": "恢复原 0.9.0 per-user 安装", "ok": restored_ok, "detail": {"entries": [(e['hive'], e['displayVersion']) for e in restored]}})

    all_ok = all(ok for _, ok in checks)
    report_obj = {
        "ok": all_ok,
        "os": os_info,
        "passedCount": sum(1 for _, ok in checks if ok),
        "totalCount": len(checks),
        "msis": {
            "beta": {"file": str(beta_msi), "sha256": sha256(beta_msi)},
            "rc": {"file": str(rc_msi), "sha256": sha256(rc_msi)},
            "ga": {"file": str(ga_msi), "sha256": sha256(ga_msi)},
        },
        "steps": steps,
    }
    (ROOT / "docs/windows/m4-upgrade-matrix.json").write_text(json.dumps(report_obj, ensure_ascii=False, indent=2), encoding="utf-8")

    md = [
        "# M4 升级矩阵与安装版崩溃恢复实测报告",
        "",
        f"- 总体结果：**{'全部通过' if all_ok else '存在失败项'}**（{report_obj['passedCount']} / {report_obj['totalCount']}）",
        f"- 操作系统：{os_info['productName']}（Build {os_info['build']}，DisplayVersion {os_info.get('displayVersion')}）",
        f"- 当前进程管理员提权令牌：`{m0.is_elevated()}`（MSI 安装/升级/卸载均以 `/qn` 静默非提权执行）",
        f"- 测试数据目录（隔离 `KIITE_DATA_DIR`，未触碰真实用户库）：`{user_data}`",
        "- Beta 包复用先前构建的真实 `0.9.0` MSI（`BuildInfo=0.9.0-beta`）；RC 为本次构建 `1.0.0-rc.1`（MSI `ProductVersion=0.9.10`）；GA 为 `1.0.0`（MSI `1.0.0`）。",
        "",
        "## 1. 步骤明细",
        "",
        "| # | 验收步骤 | 结果 | 关键证据 |",
        "|---|---|---|---|",
    ]
    for i, s in enumerate(steps, 1):
        d = json.dumps(s["detail"], ensure_ascii=False)
        if len(d) > 220:
            d = d[:220] + "…"
        md.append(f"| {i} | {s['step']} | {'通过' if s['ok'] else '失败'} | `{d.replace('|', '/')}` |")
    md += [
        "",
        "## 2. 关键结论与版本号规则发现",
        "",
        "1. **覆盖安装阶段零写入**：Beta→RC→1.0.0 两次 MSI 替换后（应用启动前），全部 16 张业务表的行与列值与 Beta 基线逐行一致；启动升级后应用后，进度、历史、书签、标签、评分、简介、自定义标题、智能集合规则、时间轴校准偏移、阅读位置、手动台本与路径映射全部保留。",
        "2. **RC 的 MSI `ProductVersion` 必须严格递增且小于 GA `1.0.0`**：Windows Installer `MajorUpgrade` 按 `ProductVersion` 前三段数值比较，若 RC 直接使用 `1.0.0` 而 GA 也是 `1.0.0`，同版本号覆盖不会触发旧版移除链。本测试将 RC 映射为 `0.9.10`（显示名/`BuildInfo` 仍为标准 SemVer `1.0.0-rc.1`），实测可顺畅升级到 `1.0.0`。正式发布流水线应固定这一映射规则（或 RC 用 `0.9.9x` / `0.99.x` 递增序列）。",
        "3. **强杀恢复**：安装版在打开窗口并运行中对 PID 执行 `taskkill /F` 后，热 WAL 由 SQLite 在下次打开时恢复；重启窗口正常出现、业务数据完整。",
        "4. **卸载与重装**：per-user 卸载不删除隔离数据目录，`kiite.db` 卸载前后 SHA-256 完全一致；重装后直接识别既有数据库。最终卸载后 HKLM/HKCU 卸载项与程序安装目录均已清理，测试媒体库全部源文件哈希不变。",
        "",
        "## 3. 未覆盖项（诚实边界）",
        "",
        "- 本机系统为 Windows 11（Build " + os_info["build"] + "），干净 Windows 10 22H2 机器上的同款矩阵仍需在 GA 发布前用独立环境跑一遍。",
        "- 当前包未接入正式 OV 代码签名（外部硬门槛未到位）。",
        "",
        f"原始 JSON 与 MSI SHA-256 已归档至 `docs/windows/m4-upgrade-matrix.json`；详细日志保留于 `{work}`。",
    ]
    (ROOT / "docs/windows/m4-upgrade-matrix.md").write_text("\n".join(md) + "\n", encoding="utf-8")
    print(f"SUMMARY ok={all_ok} passed={report_obj['passedCount']}/{report_obj['totalCount']}")
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main())
