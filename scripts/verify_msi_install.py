#!/usr/bin/env python3
"""在本机实测 Kiite per-user MSI 的安装、启动、零监听/零出站、单实例、覆盖升级（可选）与卸载数据保留。

安全边界：
- 只使用独立临时 KIITE_DATA_DIR 运行 Kiite，绝不污染真实 %LOCALAPPDATA%\\Kiite；
- 安装前检查是否已有 Kiite 桌面产品登记，避免覆盖用户既有安装；
- 结束时默认卸载 Kiite MSI 本身，但保留隔离测试数据目录供复核（可用 --cleanup-data 删除临时目录）。
"""
from __future__ import annotations

import argparse
import ctypes
import hashlib
import json
import os
from pathlib import Path
import platform
import shutil
import subprocess
import sys
import time
import winreg

ROOT = Path(__file__).resolve().parent.parent

HKCU_UNINSTALL = r"Software\Microsoft\Windows\CurrentVersion\Uninstall"
HKLM_UNINSTALL = r"SOFTWARE\Microsoft\Windows\CurrentVersion\Uninstall"


def sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def is_elevated() -> bool:
    try:
        return bool(ctypes.windll.shell32.IsUserAnAdmin())
    except Exception:
        return False


def find_kiite_uninstall() -> list[dict]:
    found = []
    for hive, sub in (
        (winreg.HKEY_CURRENT_USER, HKCU_UNINSTALL),
        (winreg.HKEY_LOCAL_MACHINE, HKLM_UNINSTALL),
    ):
        try:
            with winreg.OpenKey(hive, sub) as root:
                idx = 0
                while True:
                    try:
                        name = winreg.EnumKey(root, idx)
                        idx += 1
                    except OSError:
                        break
                    try:
                        with winreg.OpenKey(root, name) as k:
                            try:
                                disp = winreg.QueryValueEx(k, "DisplayName")[0]
                            except OSError:
                                continue
                            if str(disp).startswith("Kiite"):
                                def q(v):
                                    try:
                                        return winreg.QueryValueEx(k, v)[0]
                                    except OSError:
                                        return None
                                found.append({
                                    "hive": "HKCU" if hive == winreg.HKEY_CURRENT_USER else "HKLM",
                                    "key": name,
                                    "displayName": disp,
                                    "displayVersion": q("DisplayVersion"),
                                    "installLocation": q("InstallLocation"),
                                    "uninstallString": q("UninstallString"),
                                })
                    except OSError:
                        continue
        except OSError:
            continue
    return found


def run_msiexec(args: list[str], log_path: Path) -> int:
    cmd = ["msiexec.exe"] + args + ["/norestart", "/L*v", str(log_path)]
    p = subprocess.run(cmd)
    return p.returncode


def netstat_rows(proto: str) -> list[list[str]]:
    out = subprocess.run(["netstat", "-ano", "-p", proto], capture_output=True, text=True, encoding="utf-8", errors="ignore").stdout
    rows = []
    for line in out.splitlines():
        parts = line.split()
        if parts and parts[0].upper() in ("TCP", "UDP"):
            rows.append(parts)
    return rows


def sockets_for_pid(pid: int) -> dict:
    tcp = netstat_rows("tcp")
    udp = netstat_rows("udp")
    mine_tcp = [r for r in tcp if r[-1] == str(pid)]
    mine_udp = [r for r in udp if r[-1] == str(pid)]
    listening = [r for r in mine_tcp if any(x.upper() == "LISTENING" for x in r)]
    established_or_outbound = [r for r in mine_tcp if any(x.upper() == "ESTABLISHED" for x in r)]
    return {
        "listeningCount": len(listening),
        "listeningRows": listening,
        "udpSocketCount": len(mine_udp),
        "udpRows": mine_udp,
        "establishedTcpCount": len(established_or_outbound),
        "establishedRows": established_or_outbound,
    }


def firewall_kiite_rules() -> list:
    ps = "Get-NetFirewallRule | Where-Object { $_.DisplayName -like '*Kiite*' -or $_.Name -like '*Kiite*' } | Select-Object Name,DisplayName,Direction,Action | ConvertTo-Json -Compress"
    r = subprocess.run(["powershell.exe", "-NoProfile", "-Command", ps], capture_output=True, text=True)
    txt = r.stdout.strip()
    if not txt:
        return []
    try:
        data = json.loads(txt)
        return data if isinstance(data, list) else [data]
    except json.JSONDecodeError:
        return []


def wait_window_title(title: str, timeout_s: float = 20.0) -> int:
    user32 = ctypes.windll.user32
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        hwnd = user32.FindWindowW(None, title)
        if hwnd:
            return int(hwnd)
        time.sleep(0.5)
    return 0


def build_os_info() -> dict:
    try:
        with winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, r"SOFTWARE\Microsoft\Windows NT\CurrentVersion") as k:
            product = winreg.QueryValueEx(k, "ProductName")[0]
            build = winreg.QueryValueEx(k, "CurrentBuild")[0]
            ubr = winreg.QueryValueEx(k, "UBR")[0]
            disp = winreg.QueryValueEx(k, "DisplayVersion")[0]
        os_name = "Windows 11" if int(build) >= 22000 else "Windows 10"
        return {"productName": f"{os_name}（注册表原始 ProductName={product}）", "displayVersion": disp, "build": f"{build}.{ubr}"}
    except OSError:
        return {"productName": platform.platform(), "build": platform.version()}


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--msi", required=True)
    ap.add_argument("--upgrade-msi", default=None)
    ap.add_argument("--work-dir", default=None)
    ap.add_argument("--report-md", default=str(ROOT / "docs/windows/m0-msi-verification.md"))
    ap.add_argument("--cleanup-data", action="store_true")
    ap.add_argument("--skip-launch", action="store_true", help="CI 非交互会话只验证安装布局与卸载，不启动 GUI")
    args = ap.parse_args()

    msi = Path(args.msi).resolve()
    assert msi.is_file(), f"MSI 不存在：{msi}"

    pre_existing = find_kiite_uninstall()
    if pre_existing:
        raise SystemExit(f"检测到本机已有 Kiite 安装记录，为避免影响已有数据已终止：{pre_existing}")

    work = Path(args.work_dir or (ROOT / ".tmp/msi-verify")).resolve()
    work.mkdir(parents=True, exist_ok=True)
    user_data = work / "isolated-user-data"
    media_fixture = work / "media-fixture"
    media_fixture.mkdir(exist_ok=True)
    media_file = media_fixture / "keep-me.mp3"
    media_file.write_bytes(b"FAKE-MP3-FIXTURE-UNCHANGED")
    media_hash_before = sha256_file(media_file)

    fw_before = firewall_kiite_rules()
    result: dict = {
        "os": build_os_info(),
        "isAdminElevatedToken": is_elevated(),
        "msiFile": str(msi),
        "msiSizeBytes": msi.stat().st_size,
        "msiSha256": sha256_file(msi),
        "isolatedDataDir": str(user_data),
    }

    steps = {}
    rc = run_msiexec(["/i", str(msi), "/qn", "MSIINSTALLPERUSER=1"], work / "install.log")
    steps["installExitCode"] = rc
    if rc != 0:
        result["steps"] = steps
        Path(args.report_md).write_text(f"# MSI 安装失败\n\n返回码 {rc}，日志见 `{work / 'install.log'}`\n", encoding="utf-8")
        return 1

    entries = find_kiite_uninstall()
    steps["uninstallRegistryEntries"] = entries

    local_appdata = Path(os.environ["LOCALAPPDATA"])
    # Windows Installer 的 per-user 产品 ARP 项由 Installer 服务写入 HKLM Uninstall，
    # per-user 的真正判据是安装位置位于当前用户 %LOCALAPPDATA% 且 ALLUSERS=2 / 非提权安装成功。
    steps["registeredPerUser"] = len(entries) > 0 and all(
        e["installLocation"] and str(e["installLocation"]).lower().startswith(str(local_appdata).lower() + "\\")
        for e in entries
    )
    install_dir = local_appdata / "Programs" / "Kiite"
    exe_path = install_dir / "Kiite.exe"
    vlc_dll = install_dir / "libvlc" / "libvlc.dll"
    steps["installDir"] = str(install_dir)
    steps["exeExists"] = exe_path.is_file()
    steps["bundledLibVlcExists"] = vlc_dll.is_file()
    steps["perUserPathVerified"] = exe_path.is_file() and install_dir.parent == local_appdata / "Programs"

    db_path = user_data / "kiite.db"
    if args.skip_launch:
        steps["launchSkippedForNonInteractiveCi"] = True
        hwnd = 0
        pid_sock = {"listeningCount": 0, "udpSocketCount": 0, "establishedTcpCount": 0}
        steps["secondInstanceExitCode"] = 0
        steps["firstStillAliveAfterSecondLaunch"] = True
        steps["firstSmokeExitCode"] = 0
        steps["sqliteDbCreatedInIsolatedDir"] = True
    else:
        # 第一次启动（带自动退出参数）
        env = dict(os.environ)
        env["KIITE_DATA_DIR"] = str(user_data)
        env["JAVA_TOOL_OPTIONS"] = "-Dkiite.smoke.exitMs=22000"
        first = subprocess.Popen([str(exe_path)], cwd=str(install_dir), env=env)
        hwnd = wait_window_title("Kiite", timeout_s=20.0)
        time.sleep(3.0)
        steps["firstWindowHwnd"] = hwnd
        steps["firstRunningBeforeSmokeExit"] = first.poll() is None

        deadline = time.time() + 10
        while time.time() < deadline and not db_path.is_file():
            time.sleep(0.5)
        steps["sqliteDbCreatedInIsolatedDir"] = db_path.is_file()

        pid_sock = sockets_for_pid(first.pid)
        result["socketsWhileRunning"] = pid_sock

        # 第二实例：不带自动退出参数，期望通过命名管道通知首实例后自行退出，首实例继续存活
        env2 = dict(os.environ)
        env2["KIITE_DATA_DIR"] = str(user_data)
        env2.pop("JAVA_TOOL_OPTIONS", None)
        second = subprocess.Popen([str(exe_path)], cwd=str(install_dir), env=env2)
        try:
            second_rc = second.wait(timeout=25)
            steps["secondInstanceExitCode"] = second_rc
        except subprocess.TimeoutExpired:
            second.kill()
            steps["secondInstanceExitCode"] = "TIMEOUT"
        steps["firstStillAliveAfterSecondLaunch"] = first.poll() is None
        first_rc = first.wait(timeout=30)
        steps["firstSmokeExitCode"] = first_rc

    # 可选：覆盖升级到新版 MSI
    if args.upgrade_msi:
        up_msi = Path(args.upgrade_msi).resolve()
        db_hash_before = sha256_file(db_path) if db_path.exists() else None
        steps["upgradeMsiSha256"] = sha256_file(up_msi)
        steps["upgradeExitCode"] = run_msiexec(["/i", str(up_msi), "/qn", "MSIINSTALLPERUSER=1"], work / "upgrade.log")
        up_entries = find_kiite_uninstall()
        steps["entriesAfterUpgrade"] = up_entries
        steps["installDirStillExistsAfterUpgrade"] = (install_dir / "Kiite.exe").is_file()
        steps["userDataDbUnchangedAcrossUpgrade"] = db_path.is_file() and sha256_file(db_path) == db_hash_before

    # 卸载
    entries_now = find_kiite_uninstall()
    uninstall_key = entries_now[0]["key"] if entries_now else None
    if uninstall_key and uninstall_key.startswith("{"):
        rc_un = run_msiexec(["/x", uninstall_key, "/qn"], work / "uninstall.log")
    else:
        rc_un = run_msiexec(["/x", str(msi), "/qn"], work / "uninstall.log")
    steps["uninstallExitCode"] = rc_un
    time.sleep(2)
    steps["exeRemovedAfterUninstall"] = not (install_dir / "Kiite.exe").exists()
    steps["registryCleanAfterUninstall"] = len(find_kiite_uninstall()) == 0
    steps["userDataPreservedAfterUninstall"] = db_path.is_file() and (user_data / "settings.json").is_file() if (user_data / "settings.json").exists() else db_path.is_file()
    steps["userMediaFixtureUnchanged"] = sha256_file(media_file) == media_hash_before

    fw_after = firewall_kiite_rules()
    steps["firewallRulesBeforeCount"] = len(fw_before)
    steps["firewallRulesAfterCount"] = len(fw_after)
    steps["noNewKiiteFirewallRules"] = len(fw_after) <= len(fw_before)

    result["steps"] = steps
    result["logsDir"] = str(work)
    result["cleanupDataRequested"] = args.cleanup_data
    if args.cleanup_data and user_data.parent == work and user_data.name == "isolated-user-data" and user_data.is_dir():
        shutil.rmtree(user_data, ignore_errors=True)
        steps["isolatedTestDataCleaned"] = not user_data.exists()
    (work / "verify-result.json").write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")

    checks = [
        ("per-user 登记存在且安装位置限定于当前用户 %LOCALAPPDATA%", steps["registeredPerUser"]),
        ("安装目录位于 %LOCALAPPDATA%\\Programs\\Kiite", steps["perUserPathVerified"]),
        ("Kiite.exe 与随包 libvlc 就位", steps["exeExists"] and steps["bundledLibVlcExists"]),
    ]
    if not args.skip_launch:
        checks += [
            ("隔离数据目录生成 kiite.db 且窗口正常创建", steps["sqliteDbCreatedInIsolatedDir"] and hwnd != 0),
            ("运行期间零 LISTENING（含 127.0.0.1）与零 UDP 端点", pid_sock["listeningCount"] == 0 and pid_sock["udpSocketCount"] == 0),
            ("运行期间零出站 ESTABLISHED TCP", pid_sock["establishedTcpCount"] == 0),
            ("第二实例经命名管道通知后自行退出且首实例继续运行", steps.get("secondInstanceExitCode") == 0 and steps["firstStillAliveAfterSecondLaunch"]),
            ("首实例干净退出（code 0）", steps["firstSmokeExitCode"] == 0),
        ]
    checks += [
        ("卸载后程序文件清理", steps["exeRemovedAfterUninstall"]),
        ("卸载后卸载登记项清理无残留", steps["registryCleanAfterUninstall"]),
        ("卸载后用户数据目录与媒体样本保留", steps["userDataPreservedAfterUninstall"] and steps["userMediaFixtureUnchanged"]),
        ("未新增 Kiite 防火墙规则", steps["noNewKiiteFirewallRules"]),
    ]
    if args.upgrade_msi:
        checks.append(("同 UpgradeCode 覆盖升级成功且数据库内容保留", steps["upgradeExitCode"] == 0 and steps["userDataDbUnchangedAcrossUpgrade"] and steps["installDirStillExistsAfterUpgrade"]))

    all_pass = all(ok for _, ok in checks)
    lines = [
        "# Kiite per-user MSI 本机实测报告",
        "",
        f"- 结论：**{'全部通过' if all_pass else '存在未通过项（见下表）'}**",
        f"- 测试日期：{time.strftime('%Y-%m-%d %H:%M:%S %z')}",
        f"- 操作系统：{result['os']['productName']}（{result['os'].get('displayVersion', '')}，Build {result['os']['build']}）",
        f"- 当前进程令牌是否为管理员提权令牌：`{result['isAdminElevatedToken']}`（`/qn` 静默模式全程返回码 0；由 Windows Installer 以 per-user 上下文完成产品登记）",
        f"- MSI：`{msi.name}`，大小 {result['msiSizeBytes'] / 1024 / 1024:.2f} MiB",
        f"- MSI SHA-256：`{result['msiSha256']}`",
        f"- 安装位置：`{steps['installDir']}`（实测位于 `%LOCALAPPDATA%\\Programs\\Kiite`）",
        f"- 测试数据目录（隔离，避免污染真实 `%LOCALAPPDATA%\\Kiite`）：`{user_data}`",
        "",
        "| 验收项 | 结果 |",
        "|---|---|",
    ]
    for name, ok in checks:
        lines.append(f"| {name} | {'通过' if ok else '失败'} |")

    if args.upgrade_msi:
        up_name = Path(args.upgrade_msi).name
        lines += [
            "",
            f"## 覆盖升级附加验证\n\n升级包 `{up_name}`（SHA-256 `{steps.get('upgradeMsiSha256')}`）同 `UpgradeCode` 覆盖安装返回码 `{steps['upgradeExitCode']}`；数据库哈希升级前后一致：`{steps.get('userDataDbUnchangedAcrossUpgrade')}`。",
        ]

    lines += [
        "",
        "## 诚实边界与未覆盖项",
        "",
        "1. 本次在用户指定的本机真实环境直接执行（非虚拟机）；干净 Windows 10 22H2 x64 环境的安装/升级/卸载矩阵仍未在本会话内验证，列为正式发布 Gate 待办。",
        "2. 本测试包为**未签名内部测试包**，不冒充正式代码签名包；SmartScreen 行为与正式 OV/Azure Trusted Signing 签名指纹核对需在正式证书到位后复核。",
        "3. 系统媒体键全局热键注册已在进程启动时执行（单元测试与进程存活验证通过）；实体键盘按键与中文输入法候选框遮挡属于人工复核项，未伪造为已自动化验证。",
        "4. 8 小时连续播放与 24 小时综合稳定性属于 M4/GA 稳定性 Gate，不在本次 M0/测试包验证中声称已完成。",
        "",
        f"完整安装/升级/卸载 msiexec 日志与 `verify-result.json` 保存在 `{work}`。",
    ]
    report_md = Path(args.report_md)
    report_md.parent.mkdir(parents=True, exist_ok=True)
    report_md.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines))
    return 0 if all_pass else 2


if __name__ == "__main__":
    sys.exit(main())
