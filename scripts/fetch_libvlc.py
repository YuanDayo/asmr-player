#!/usr/bin/env python3
"""下载、SHA-256 校验并解压 VideoLAN 官方 libvlc 3.0.21 分发包与源码包，随后生成 LGPL 精简运行时。"""
from __future__ import annotations

import hashlib
import subprocess
import sys
import tarfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
WORK = ROOT / ".tmp/win-tools"
VLC_VER = "3.0.21"

ZIP_URL = f"https://download.videolan.org/pub/videolan/vlc/{VLC_VER}/win64/vlc-{VLC_VER}-win64.zip"
XZ_URL = f"https://download.videolan.org/pub/videolan/vlc/{VLC_VER}/vlc-{VLC_VER}.tar.xz"
ZIP_SHA256 = "a0b7ec02b50adf6417eed014fb8df50af39690505a4225b85b3dc2ed17d14843"
XZ_SHA256 = "24dbbe1d7dfaeea0994d5def0bbde200177347136dbfe573f5b6a4cee25afbb0"


def sha256_file(p: Path) -> str:
    h = hashlib.sha256()
    with p.open("rb") as f:
        for chunk in iter(lambda: f.read(1024 * 1024), b""):
            h.update(chunk)
    return h.hexdigest()


def fetch(url: str, dest: Path, expected: str) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and sha256_file(dest) == expected:
        print(f"[skip-download] {dest.name} 已存在且 SHA-256 匹配")
        return
    tmp = dest.with_suffix(dest.suffix + ".part")
    if tmp.exists():
        tmp.unlink()
    cmd = ["curl", "--ssl-no-revoke", "-L", "--fail", "--retry", "3", "-o", str(tmp), url]
    subprocess.run(cmd, check=True)
    got = sha256_file(tmp)
    if got != expected:
        tmp.unlink(missing_ok=True)
        raise SystemExit(f"SHA-256 校验失败：{url} 期望 {expected} 实得 {got}")
    tmp.replace(dest)


def main() -> int:
    fetch(ZIP_URL, WORK / f"vlc-{VLC_VER}-win64.zip", ZIP_SHA256)
    fetch(XZ_URL, WORK / f"vlc-{VLC_VER}.tar.xz", XZ_SHA256)

    vlc_root = WORK / "vlc-root" / f"vlc-{VLC_VER}"
    if not (vlc_root / "libvlc.dll").is_file():
        extract_tmp = WORK / "vlc-extract"
        extract_tmp.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(WORK / f"vlc-{VLC_VER}-win64.zip") as zf:
            zf.extractall(extract_tmp)
        target_parent = vlc_root.parent
        target_parent.mkdir(parents=True, exist_ok=True)
        src = extract_tmp / f"vlc-{VLC_VER}"
        if vlc_root.exists():
            import shutil
            shutil.rmtree(vlc_root)
        import shutil
        shutil.move(str(src), str(vlc_root))

    src_modules = WORK / f"vlc-{VLC_VER}/modules"
    if not src_modules.is_dir():
        src_extract = WORK / "vlc-src-extract"
        src_extract.mkdir(parents=True, exist_ok=True)
        with tarfile.open(WORK / f"vlc-{VLC_VER}.tar.xz", "r:xz") as tf:
            try:
                tf.extractall(src_extract, filter="data")
            except TypeError:
                tf.extractall(src_extract)
        src_dir = src_extract / f"vlc-{VLC_VER}"
        dst_dir = WORK / f"vlc-{VLC_VER}"
        if dst_dir.exists():
            import shutil
            shutil.rmtree(dst_dir)
        import shutil
        shutil.move(str(src_dir), str(dst_dir))

    subprocess.run([
        sys.executable,
        str(ROOT / "scripts/prepare_libvlc.py"),
        "--vlc-dir", str(vlc_root),
        "--src-modules", str(src_modules),
    ], cwd=str(ROOT), check=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
