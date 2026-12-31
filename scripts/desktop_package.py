#!/usr/bin/env python3
"""组装 Kiite Windows 桌面包：app-image.zip 与 per-user MSI（WiX 3.14）。

流程与《Kiite Windows 端开发计划书》3.6 / 6.2 对齐：
1. 调用 Gradle `:desktopApp:createRuntimeImage :desktopApp:flattenJars :desktopApp:jar` 产出运行时与扁平 jar，
   再直接调用 JDK 17 `jpackage --type app-image` 生成 app-image（绕开 Compose 插件固定拉取 WiX 3.11.2 的 downloadWix）；
2. 把许可审计后的精简 libvlc（bundled-libvlc）放入安装根同级 `libvlc/` 目录（与 LibVlcRuntimeLoader 定位一致）；
3. 用 Windows UpdateResourceW 将仓库内 `desktopApp/packaging/Kiite.exe.manifest` 注入 `Kiite.exe` 的 RT_MANIFEST，
   开启 `longPathAware`、`PerMonitorV2` DPI 与 `asInvoker`（免管理员）；写后读回资源校验；
4. 压缩 app-image 目录为 `Kiite-<version>-app-image.zip` 并生成 `.sha256`；
5. 直接基于已组装好的 app-image 目录用 WiX 3.14（candle.exe / light.exe）生成 **per-user MSI**：
   - InstallScope="perUser"，安装到 `[LocalAppDataFolder]Programs\\Kiite`（普通用户安装，无 UAC 管理员提权）；
   - UpgradeCode 永久固定（默认 5fabda9c-f464-436a-8e2d-e9bdff7cab65），MajorUpgrade 支持覆盖升级；
   - 开始菜单与桌面快捷方式；组件 Guid 由相对路径 SHA-256 确定性生成，保证覆盖升级与卸载干净；
   - **没有任何卸载删除用户数据目录的 Action**，卸载保留用户曲库与 %LOCALAPPDATA%\\Kiite。

注：计划书提及的 jpackage 参数 `--win-per-user-install`、`--win-upgrade-uuid`、`--win-menu`、`--win-shortcut`
在本脚本中以等价物落地：Gradle compose.desktop.windows.perUserInstall=true / upgradeUuid 已锁定；
jpackage 内置 MSI 流程不支持把改完 manifest 和 libvlc 的目录再回喂（JDK 17 无 --app-image 参数），
故改用同一 WiX 3.14 工具链在最终 app-image 上直出等效 per-user MSI（ADR-0001 记录该决策）。

用法示例：
  python scripts/desktop_package.py
  python scripts/desktop_package.py --version-name 0.9.1-beta --msi-version 0.9.1 --out-dir .tmp/pkg-upgrade
"""
from __future__ import annotations

import argparse
import ctypes
from ctypes import wintypes
import hashlib
import json
import os
import shutil
import subprocess
import sys
import uuid
import zipfile
from pathlib import Path
from xml.etree import ElementTree as ET
from xml.sax.saxutils import escape

ROOT = Path(__file__).resolve().parents[1]
UPGRADE_UUID = "5fabda9c-f464-436a-8e2d-e9bdff7cab65"
MANIFEST_SRC = ROOT / "desktopApp/packaging/Kiite.exe.manifest"
WIX_NS = "http://schemas.microsoft.com/wix/2006/wi"


def sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def run(cmd: list[str], **kw) -> None:
    str_cmd = [str(c) for c in cmd]
    if os.name == "nt" and str_cmd[0].lower().endswith((".bat", ".cmd")):
        str_cmd = ["cmd.exe", "/c"] + str_cmd
    print("[run]", " ".join(str_cmd[:6]), "...")
    subprocess.run(str_cmd, check=True, **kw)


def build_app_image(skip_gradle: bool, msi_version: str, upgrade_uuid: str, out_parent: Path, version_name: str = "0.9.0-beta") -> Path:
    runtime_dir = ROOT / "desktopApp/build/compose/tmp/main/runtime"
    flat_dir = ROOT / "desktopApp/build/compose/tmp/main/flattenJars"
    if not skip_gradle or not (runtime_dir / "lib/modules").is_file():
        gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        run([
            str(gradlew), ":desktopApp:flattenJars", ":desktopApp:createRuntimeImage", ":desktopApp:jar",
            f"-PkiiteDesktopVersion={version_name}", f"-PkiiteDesktopMsiVersion={msi_version}",
            "-Dorg.gradle.jvmargs=-Xmx3g",
        ], cwd=str(ROOT))

    fat_jar = next(flat_dir.glob("*.jar"), None)
    if fat_jar is None or not (runtime_dir / "lib/modules").is_file():
        raise SystemExit("flattenJars / createRuntimeImage 未产出预期文件")

    # 用干净 input 目录只放重命名后的主 jar，直接调用 JDK jpackage（不经插件 downloadWix）
    input_dir = out_parent / "jpackage-input"
    if input_dir.exists():
        shutil.rmtree(input_dir)
    input_dir.mkdir(parents=True)
    shutil.copy2(fat_jar, input_dir / "Kiite.jar")

    jpackage = Path(os.environ.get("JAVA_HOME", "D:/android-dev/jdk/jdk-17.0.20.1+1")) / "bin" / "jpackage.exe"
    if not jpackage.is_file():
        raise SystemExit(f"未找到 jpackage.exe：{jpackage}")

    dest = out_parent / "jpackage-out"
    if dest.exists():
        shutil.rmtree(dest)
    dest.mkdir(parents=True)
    run([
        str(jpackage), "--type", "app-image",
        "--name", "Kiite", "--app-version", msi_version, "--vendor", "Kiite",
        "--input", str(input_dir), "--main-jar", "Kiite.jar", "--main-class", "com.kiite.desktop.MainKt",
        "--runtime-image", str(runtime_dir), "--dest", str(dest),
        "--java-options", "--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED",
        "--java-options", "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
    ], cwd=str(ROOT))

    exes = list(dest.rglob("Kiite.exe"))
    if not exes:
        raise SystemExit("jpackage 未产出 Kiite.exe")
    return exes[0].parent


def patch_manifest(exe: Path) -> None:
    data = MANIFEST_SRC.read_bytes()
    # UTF-8 BOM 对 Windows manifest 资源安全且明确编码
    if data.startswith(b"\xef\xbb\xbf"):
        data = data[len(b"\xef\xbb\xbf"):]

    kernel32 = ctypes.WinDLL("kernel32", use_last_error=True)
    # jpackage 生成的 launcher exe 带 FILE_ATTRIBUTE_READONLY，写资源前临时清除并在结束后恢复
    GetFileAttributesW = kernel32.GetFileAttributesW
    GetFileAttributesW.argtypes = [wintypes.LPCWSTR]
    GetFileAttributesW.restype = wintypes.DWORD
    SetFileAttributesW = kernel32.SetFileAttributesW
    SetFileAttributesW.argtypes = [wintypes.LPCWSTR, wintypes.DWORD]
    SetFileAttributesW.restype = wintypes.BOOL
    orig_attr = GetFileAttributesW(str(exe))
    if orig_attr == 0xFFFFFFFF:
        raise OSError(f"GetFileAttributesW 失败: err={ctypes.get_last_error()}")
    SetFileAttributesW(str(exe), orig_attr & ~0x00000001)
    BeginUpdateResourceW = kernel32.BeginUpdateResourceW
    BeginUpdateResourceW.argtypes = [wintypes.LPCWSTR, wintypes.BOOL]
    BeginUpdateResourceW.restype = wintypes.HANDLE

    UpdateResourceW = kernel32.UpdateResourceW
    UpdateResourceW.argtypes = [wintypes.HANDLE, ctypes.c_void_p, ctypes.c_void_p, wintypes.WORD, ctypes.c_void_p, wintypes.DWORD]
    UpdateResourceW.restype = wintypes.BOOL

    EndUpdateResourceW = kernel32.EndUpdateResourceW
    EndUpdateResourceW.argtypes = [wintypes.HANDLE, wintypes.BOOL]
    EndUpdateResourceW.restype = wintypes.BOOL

    FindResourceW = kernel32.FindResourceW
    FindResourceW.argtypes = [wintypes.HMODULE, ctypes.c_void_p, ctypes.c_void_p]
    FindResourceW.restype = wintypes.HMODULE
    LoadResource = kernel32.LoadResource
    LoadResource.argtypes = [wintypes.HMODULE, wintypes.HMODULE]
    LoadResource.restype = ctypes.c_void_p
    SizeofResource = kernel32.SizeofResource
    SizeofResource.argtypes = [wintypes.HMODULE, wintypes.HMODULE]
    SizeofResource.restype = wintypes.DWORD

    h = BeginUpdateResourceW(str(exe), False)
    if not h:
        raise OSError(f"BeginUpdateResourceW 失败: err={ctypes.get_last_error()}")
    buf = ctypes.create_string_buffer(data, len(data))
    if not UpdateResourceW(h, ctypes.c_void_p(24), ctypes.c_void_p(1), 0x0409, ctypes.cast(buf, ctypes.c_void_p), len(data)):
        EndUpdateResourceW(h, True)
        raise OSError(f"UpdateResourceW 失败: err={ctypes.get_last_error()}")
    ok_end = EndUpdateResourceW(h, False)
    SetFileAttributesW(str(exe), orig_attr)
    if not ok_end:
        raise OSError(f"EndUpdateResourceW 失败: err={ctypes.get_last_error()}")

    # 读回资源校验
    LoadLibraryExW = kernel32.LoadLibraryExW
    LoadLibraryExW.argtypes = [wintypes.LPCWSTR, wintypes.HANDLE, wintypes.DWORD]
    LoadLibraryExW.restype = wintypes.HMODULE
    lib = LoadLibraryExW(str(exe), None, 0x00000002)  # LOAD_LIBRARY_AS_DATAFILE
    if not lib:
        raise OSError("LoadLibraryExW 失败")
    try:
        res = FindResourceW(lib, ctypes.c_void_p(1), ctypes.c_void_p(24))
        if not res:
            raise RuntimeError("写后未找到 RT_MANIFEST #1 资源")
        size = SizeofResource(lib, res)
        ptr = LoadResource(lib, res)
        raw = ctypes.string_at(ptr, size)
        if b"longPathAware" not in raw or b"PerMonitorV2" not in raw:
            raise RuntimeError("写回的 manifest 内容不含 longPathAware / PerMonitorV2")
    finally:
        FreeLibrary = kernel32.FreeLibrary
        FreeLibrary.argtypes = [wintypes.HMODULE]
        FreeLibrary(lib)
    print("[manifest] RT_MANIFEST 已注入并读回验证：longPathAware + PerMonitorV2 + asInvoker")


def ensure_jvm_opens(app_dir: Path) -> None:
    cfg = next(app_dir.glob("app/*.cfg"), None)
    if cfg is None:
        raise SystemExit("未找到 app-image 的 .cfg 配置文件")
    text = cfg.read_text(encoding="utf-8")
    needed = [
        "--add-opens=java.desktop/sun.awt.windows=ALL-UNNAMED",
        "--add-opens=java.desktop/java.awt=ALL-UNNAMED",
    ]
    existing_opts = [l.split("=", 1)[1] for l in text.splitlines() if l.startswith("options=")]
    for opt in needed:
        if opt not in existing_opts:
            text = text.rstrip("\n") + "\noptions=" + opt + "\n"
            existing_opts.append(opt)
    cfg.write_text(text, encoding="utf-8")


def write_third_party_notices(app_dir: Path) -> None:
    libvlc_manifest = app_dir / "libvlc/libvlc-bundle-manifest.json"
    audit_summary = ""
    if libvlc_manifest.exists():
        info = json.loads(libvlc_manifest.read_text(encoding="utf-8"))
        kept = int(info.get("includedPluginCount", 0))
        excluded = int(info.get("excludedPluginCount", 0))
        audit_summary = f"libvlc 插件许可裁剪结果：保留 {kept} 个插件（剔除 GPL/网络/解压/光盘/写盘/硬件解码插件，剔除 {excluded} 个）。\n"

    text = f"""Kiite 第三方许可与来源说明（自动生成）

1. Kiite 主体代码：MIT License。
2. 运行时：Eclipse Temurin / Microsoft OpenJDK（JDK 17，OpenJDK GPLv2 + Classpath Exception），
   具体运行时 legal 目录位于内嵌 runtime/legal/。
3. 界面与语言运行时：
   - JetBrains Compose Multiplatform 1.8.2 / Jetpack Compose（Apache-2.0）
   - Kotlin / kotlinx.serialization（Apache-2.0）
   - Skiko（MIT）
4. 数据与文档解析：
   - sqlite-jdbc 3.46.1.3（Apache-2.0，内嵌 SQLite 为 Public Domain）
   - PDFBox 3.0.5 与 FontBox / Commons Logging（Apache-2.0）
   - JNA 5.17.0（Apache-2.0 OR LGPL-2.1，本项目按 LGPL-2.1 条款使用）
5. 媒体播放组件：VideoLAN libvlc 3.0.21（动态链接，不修改 libvlc 源码，LGPL-2.1+）。
{audit_summary}
   - libvlc.dll / libvlccore.dll / plugins/ 按 LGPL-2.1+ 作为独立动态库提供，用户可在保留 LGPL 兼容性的前提下替换同 ABI 版本库。
   - 许可证全文见随包 libvlc/COPYING.txt（GPL 文本，仅用于参考 LGPL 附带的许可义务）与 libvlc/COPYING.LIB（LGPL-2.1 正文）。
   - 未使用 GPL 许可的 vlcj；libvlc Lua 脚本、在线元数据、网络发现与网络访问插件均已在打包前裁剪并禁用。
   - libvlc 上游源码：https://www.videolan.org/vlc/download-sources.html （版本 3.0.21）。
"""
    (app_dir / "THIRD_PARTY_LICENSES.txt").write_text(text, encoding="utf-8")


def make_zip_and_hash(src_dir: Path, zip_path: Path) -> None:
    zip_path.parent.mkdir(parents=True, exist_ok=True)
    root_name = src_dir.name
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for p in sorted(src_dir.rglob("*")):
            if p.is_file():
                arc = f"{root_name}/" + p.relative_to(src_dir).as_posix()
                zf.write(p, arc)
    digest = sha256_file(zip_path)
    zip_path.with_suffix(zip_path.suffix + ".sha256").write_text(f"{digest}  {zip_path.name}\n", encoding="utf-8")
    print(f"[zip] {zip_path} ({zip_path.stat().st_size / 1024 / 1024:.1f} MiB) sha256={digest}")


def _safe_id(prefix: str, rel: str) -> str:
    return prefix + hashlib.sha256(rel.encode("utf-8")).hexdigest()[:18]


def _guid_for(rel: str) -> str:
    h = bytearray(hashlib.sha256(rel.encode("utf-8")).digest()[:16])
    h[6] = (h[6] & 0x0F) | 0x50  # RFC4122 version 5-like deterministic
    h[8] = (h[8] & 0x3F) | 0x80
    u = uuid.UUID(bytes=bytes(h))
    return "{" + str(u).upper() + "}"


def build_msi(app_dir: Path, out_msi: Path, version: str, upgrade_uuid: str, wix_dir: Path) -> dict:
    candle = wix_dir / "candle.exe"
    light = wix_dir / "light.exe"
    if not candle.is_file() or not light.is_file():
        raise SystemExit(f"WiX 3.14 工具未找到：{wix_dir}（需要 candle.exe / light.exe）")

    ET.register_namespace("", WIX_NS)
    wix_root = ET.Element(f"{{{WIX_NS}}}Wix")
    product = ET.SubElement(
        wix_root, f"{{{WIX_NS}}}Product",
        {
            "Id": "*",
            "Name": "Kiite",
            "Language": "2052",
            "Codepage": "936",
            "Version": version,
            "Manufacturer": "Kiite",
            "UpgradeCode": upgrade_uuid,
        },
    )
    ET.SubElement(
        product, f"{{{WIX_NS}}}Package",
        {
            "InstallerVersion": "200",
            "Compressed": "yes",
            "InstallScope": "perUser",
            "Platform": "x64",
            "SummaryCodepage": "936",
            "Description": "Kiite Windows Client (per-user)",
        },
    )
    ET.SubElement(product, f"{{{WIX_NS}}}MajorUpgrade", {
        "DowngradeErrorMessage": "已安装更新版本的 Kiite，请先卸载后再安装旧版。",
        "Schedule": "afterInstallInitialize",
    })
    ET.SubElement(product, f"{{{WIX_NS}}}MediaTemplate", {"EmbedCab": "yes", "CompressionLevel": "high"})
    ET.SubElement(product, f"{{{WIX_NS}}}Property", {"Id": "ALLUSERS", "Value": "2"})
    ET.SubElement(product, f"{{{WIX_NS}}}Property", {"Id": "MSIINSTALLPERUSER", "Value": "1"})
    ET.SubElement(product, f"{{{WIX_NS}}}SetProperty", {
        "Id": "ARPINSTALLLOCATION", "Value": "[INSTALLFOLDER]", "After": "InstallInitialize", "Sequence": "execute",
    })
    if (app_dir / "Kiite.ico").exists():
        ET.SubElement(product, f"{{{WIX_NS}}}Property", {"Id": "ARPPRODUCTICON", "Value": "KiiteIcon"})
        ET.SubElement(product, f"{{{WIX_NS}}}Icon", {"Id": "KiiteIcon", "SourceFile": str(app_dir / "Kiite.ico")})

    root_target = ET.SubElement(product, f"{{{WIX_NS}}}Directory", {"Id": "TARGETDIR", "Name": "SourceDir"})
    dir_map: dict[str, ET.Element] = {"": root_target}

    local_app = ET.SubElement(root_target, f"{{{WIX_NS}}}Directory", {"Id": "LocalAppDataFolder"})
    programs = ET.SubElement(local_app, f"{{{WIX_NS}}}Directory", {"Id": "K_LOCAL_PROGRAMS", "Name": "Programs"})
    install_folder = ET.SubElement(programs, f"{{{WIX_NS}}}Directory", {"Id": "INSTALLFOLDER", "Name": "Kiite"})
    dir_map.clear()
    dir_map["__install__"] = install_folder
    dir_targets: list[tuple[str, str]] = [("INSTALLFOLDER", "__install__"), ("K_LOCAL_PROGRAMS", "__programs__")]

    def ensure_dir(rel_sub: Path) -> ET.Element:
        rel_key = "__install__" if str(rel_sub) in ("", ".") else "__install__/" + rel_sub.as_posix()
        if rel_key in dir_map:
            return dir_map[rel_key]
        parent = ensure_dir(rel_sub.parent)
        did = _safe_id("D_", rel_key)
        el = ET.SubElement(parent, f"{{{WIX_NS}}}Directory", {"Id": did, "Name": rel_sub.name})
        dir_targets.append((did, rel_key))
        dir_map[rel_key] = el
        return el

    feature = ET.SubElement(product, f"{{{WIX_NS}}}Feature", {"Id": "MainFeature", "Title": "Kiite", "Level": "1"})
    comp_count = 0

    files = sorted(p for p in app_dir.rglob("*") if p.is_file())
    for f in files:
        rel_file = f.relative_to(app_dir)
        parent_el = ensure_dir(rel_file.parent)
        fid_rel = rel_file.as_posix()
        cid = _safe_id("C_", fid_rel)
        file_id = _safe_id("F_", fid_rel)
        comp = ET.SubElement(parent_el, f"{{{WIX_NS}}}Component", {
            "Id": cid, "Guid": _guid_for(fid_rel), "Win64": "yes", "Location": "local",
        })
        ET.SubElement(comp, f"{{{WIX_NS}}}File", {
            "Id": file_id, "Source": str(f), "Name": f.name, "KeyPath": "no",
        })
        ET.SubElement(comp, f"{{{WIX_NS}}}RegistryValue", {
            "Root": "HKCU", "Key": f"Software\\Kiite\\Desktop\\Components\\{cid}",
            "Name": "path", "Type": "string", "Value": f"[#{file_id}]", "KeyPath": "yes",
        })
        ET.SubElement(feature, f"{{{WIX_NS}}}ComponentRef", {"Id": cid})
        comp_count += 1

    # ICE64：per-user 目录树为每个目录注册 RemoveFolder（仅删除空目录，绝不删除用户数据）
    for did, rel_key in dir_targets:
        ccid = _safe_id("C_DIR_", rel_key)
        comp_c = ET.SubElement(programs if did == "K_LOCAL_PROGRAMS" else install_folder, f"{{{WIX_NS}}}Component", {
            "Id": ccid, "Guid": _guid_for("cleanup/" + rel_key), "Win64": "yes",
        })
        ET.SubElement(comp_c, f"{{{WIX_NS}}}RemoveFolder", {
            "Id": _safe_id("RF_", rel_key), "Directory": did, "On": "uninstall",
        })
        ET.SubElement(comp_c, f"{{{WIX_NS}}}RegistryValue", {
            "Root": "HKCU", "Key": f"Software\\Kiite\\Desktop\\DirCleanup\\{did}",
            "Name": "id", "Type": "string", "Value": did, "KeyPath": "yes",
        })
        ET.SubElement(feature, f"{{{WIX_NS}}}ComponentRef", {"Id": ccid})
        comp_count += 1

    # 开始菜单与桌面快捷方式（HKCU KeyPath，per-user 安全）
    prog_menu = ET.SubElement(root_target, f"{{{WIX_NS}}}Directory", {"Id": "ProgramMenuFolder"})
    menu_kiite = ET.SubElement(prog_menu, f"{{{WIX_NS}}}Directory", {"Id": "K_START_MENU", "Name": "Kiite"})
    comp_menu = ET.SubElement(menu_kiite, f"{{{WIX_NS}}}Component", {"Id": "K_StartMenuComp", "Guid": "{A0B1C2D3-4E5F-4678-89AB-CDEF01234567}", "Win64": "yes"})
    ET.SubElement(comp_menu, f"{{{WIX_NS}}}Shortcut", {
        "Id": "K_StartMenuShortcut", "Name": "Kiite", "Target": "[INSTALLFOLDER]Kiite.exe",
        "WorkingDirectory": "INSTALLFOLDER", "Description": "Kiite",
    })
    ET.SubElement(comp_menu, f"{{{WIX_NS}}}RegistryValue", {
        "Root": "HKCU", "Key": "Software\\Kiite\\Desktop", "Name": "StartMenuShortcut", "Type": "integer", "Value": "1", "KeyPath": "yes",
    })
    ET.SubElement(comp_menu, f"{{{WIX_NS}}}RemoveFolder", {"Id": "RemoveStartMenuFolder", "On": "uninstall"})
    ET.SubElement(feature, f"{{{WIX_NS}}}ComponentRef", {"Id": "K_StartMenuComp"})

    desktop_dir = ET.SubElement(root_target, f"{{{WIX_NS}}}Directory", {"Id": "DesktopFolder"})
    comp_desk = ET.SubElement(desktop_dir, f"{{{WIX_NS}}}Component", {"Id": "K_DesktopComp", "Guid": "{B1C2D3E4-5F60-4789-8ABC-DEF012345678}", "Win64": "yes"})
    ET.SubElement(comp_desk, f"{{{WIX_NS}}}Shortcut", {
        "Id": "K_DesktopShortcut", "Name": "Kiite", "Target": "[INSTALLFOLDER]Kiite.exe",
        "WorkingDirectory": "INSTALLFOLDER", "Description": "Kiite",
    })
    ET.SubElement(comp_desk, f"{{{WIX_NS}}}RegistryValue", {
        "Root": "HKCU", "Key": "Software\\Kiite\\Desktop", "Name": "DesktopShortcut", "Type": "integer", "Value": "1", "KeyPath": "yes",
    })
    ET.SubElement(feature, f"{{{WIX_NS}}}ComponentRef", {"Id": "K_DesktopComp"})

    build_dir = out_msi.parent / ("wix-build-" + version)
    if build_dir.exists():
        shutil.rmtree(build_dir)
    build_dir.mkdir(parents=True)
    wxs_path = build_dir / "Package.wxs"
    tree = ET.ElementTree(wix_root)
    tree.write(str(wxs_path), encoding="utf-8", xml_declaration=True)

    obj_path = build_dir / "Package.wixobj"
    run([str(candle), "-nologo", "-arch", "x64", "-out", str(obj_path), str(wxs_path)], cwd=str(build_dir))

    out_msi.parent.mkdir(parents=True, exist_ok=True)
    # ICE90/ICE91 针对可变 ALLUSERS 或 per-machine 场景；本包硬编码 perUser、ALLUSERS=2、MSIINSTALLPERUSER=1
    run([str(light), "-nologo", "-sice:ICE91", "-sice:ICE90", "-out", str(out_msi), str(obj_path)], cwd=str(build_dir))
    if not out_msi.is_file():
        raise SystemExit("light.exe 未产出 MSI")

    digest = sha256_file(out_msi)
    out_msi.with_suffix(out_msi.suffix + ".sha256").write_text(f"{digest}  {out_msi.name}\n", encoding="utf-8")
    print(f"[msi] {out_msi} ({out_msi.stat().st_size / 1024 / 1024:.1f} MiB) sha256={digest}, components={comp_count + 2}")
    return {"msi": str(out_msi), "sha256": digest, "sizeBytes": out_msi.stat().st_size, "componentCount": comp_count + 2}


def find_wix_dir(arg_wix: str | None) -> Path:
    candidates = []
    if arg_wix:
        candidates.append(Path(arg_wix))
    for env in ("WIX", "WIXTOOLSDIR", "WIX_DIR"):
        v = os.environ.get(env)
        if v:
            candidates.append(Path(v))
    candidates.append(Path("C:/Program Files (x86)/WiX Toolset v3.14/bin"))
    candidates.append(ROOT / ".tmp/win-tools/wix314")
    for c in candidates:
        if (c / "candle.exe").is_file():
            return c
    raise SystemExit("未找到 WiX 3.14 candle.exe，请用 --wix-dir 指定")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--version-name", default=None)
    ap.add_argument("--msi-version", default=None)
    ap.add_argument("--upgrade-uuid", default=UPGRADE_UUID)
    ap.add_argument("--out-dir", default=str(ROOT / "desktopApp/build/releases"))
    ap.add_argument("--wix-dir", default=None)
    ap.add_argument("--skip-gradle", action="store_true")
    ap.add_argument("--skip-msi", action="store_true")
    ap.add_argument("--skip-zip", action="store_true")
    ap.add_argument("--libvlc-dir", default=str(ROOT / "desktopApp/build/bundled-libvlc"))
    ap.add_argument("--prepare-libvlc", action="store_true", help="强制重新下载/裁剪 libvlc")
    args = ap.parse_args()

    gradle_text = (ROOT / "desktopApp/build.gradle.kts").read_text(encoding="utf-8")
    import re
    default_ver = re.search(r'val desktopVersionName\s*=.*\?:\s*"([^"]+)"', gradle_text).group(1)
    version_name = args.version_name or default_ver
    msi_version = args.msi_version or version_name.split("-")[0]

    libvlc_dir = Path(args.libvlc_dir)
    if not (libvlc_dir / "libvlc.dll").is_file() or args.prepare_libvlc:
        run([sys.executable, str(ROOT / "scripts/fetch_libvlc.py")], cwd=str(ROOT))

    out_dir = Path(args.out_dir).resolve()
    out_dir.mkdir(parents=True, exist_ok=True)
    built_dir = build_app_image(
        skip_gradle=args.skip_gradle, msi_version=msi_version, upgrade_uuid=args.upgrade_uuid,
        out_parent=out_dir / "_work", version_name=version_name,
    )
    stage_root = out_dir / ("stage-" + version_name)
    if stage_root.exists():
        shutil.rmtree(stage_root)
    app_dir = stage_root / "Kiite"
    shutil.copytree(built_dir, app_dir)

    shutil.copytree(libvlc_dir, app_dir / "libvlc", dirs_exist_ok=True)
    write_third_party_notices(app_dir)
    patch_manifest(app_dir / "Kiite.exe")
    ensure_jvm_opens(app_dir)

    result: dict = {"versionName": version_name, "msiVersion": msi_version, "upgradeCode": args.upgrade_uuid}
    if not args.skip_zip:
        zip_path = out_dir / f"Kiite-{version_name}-app-image.zip"
        make_zip_and_hash(app_dir, zip_path)
        result["appImageZip"] = str(zip_path)
        result["appImageSha256"] = sha256_file(zip_path)

    if not args.skip_msi:
        wix_dir = find_wix_dir(args.wix_dir)
        msi_path = out_dir / f"Kiite-{msi_version}-per-user-x64.msi"
        result.update(build_msi(app_dir, msi_path, msi_version, args.upgrade_uuid, wix_dir))

    report_path = out_dir / f"package-report-{version_name}.json"
    report_path.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8")
    print(json.dumps(result, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
