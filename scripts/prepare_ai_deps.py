#!/usr/bin/env python3
"""P0 依赖准备脚本：拉取并校验 AI 原生依赖（sherpa-onnx 静态 AAR + llama.cpp 源码）。

设计约束（见《Kiite-字幕识别与自动翻译计划书》§8.4 / P0-1）：
- 二进制与源码包都不进 Git：默认落在仓库根目录 `.tmp/ai-deps/`（已在 .gitignore）。
- 版本、字节数、SHA-256 全部硬编码在本脚本里，下载后先验哈希再解压/使用。
- 支持断点续传（`.part` + Range），失败保留 `.part` 供下次继续。
- `--check` 只做离线校验，不发起任何网络请求（适合 CI 缓存命中时使用）。

用法：
    python scripts/prepare_ai_deps.py            # 下载 + 校验 + 解压
    python scripts/prepare_ai_deps.py --check    # 只校验本地已有产物
    python scripts/prepare_ai_deps.py --dir D:/somewhere/ai-deps
"""
from __future__ import annotations

import argparse
import hashlib
import sys
import tarfile
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_DIR = REPO_ROOT / ".tmp" / "ai-deps"

# ── 固定版本与信任根 ────────────────────────────────────────────────────────────
SHERPA_VERSION = "v2.0.4"
SHERPA_AAR = {
    "name": "sherpa-onnx-static-link-onnxruntime-2.0.4.aar",
    "url": "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.4/"
           "sherpa-onnx-static-link-onnxruntime-2.0.4.aar",
    "size": 42_076_452,
    "sha256": "0a8a733aeec4da28f0a22375606ee1c7d8b9c7125babd707a9a0d4e3a3975087",
}

# llama.cpp 上游 master @ 2026-12-29；src/llama-arch.cpp 已含 LLM_ARCH_HUNYUAN_DENSE（"hunyuan-dense"）。
LLAMA_CPP_COMMIT = "2bbde6cd123cb9e344cb7fe4f58746c7f28a204d"
LLAMA_CPP_TARBALL = {
    "name": f"llama.cpp-{LLAMA_CPP_COMMIT[:10]}.tar.gz",
    "url": f"https://codeload.github.com/ggml-org/llama.cpp/tar.gz/{LLAMA_CPP_COMMIT}",
    "size": 43_486_006,
    "sha256": "67155d7dd33fa9fa7869b7205a89fb3935d10a3497d2a996890dbd1a9eb7a773",
}

# 运行时必须存在的条目（缺任何一个都说明 AAR 拿错了版本）。
REQUIRED_AAR_ENTRIES = [
    "classes.jar",
    "jni/arm64-v8a/libsherpa-onnx-jni.so",
    "AndroidManifest.xml",
]


def log(msg: str) -> None:
    print(f"[ai-deps] {msg}", flush=True)


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
    return h.hexdigest()


def verify_file(path: Path, spec: dict) -> bool:
    if not path.is_file():
        return False
    size = path.stat().st_size
    if size != spec["size"]:
        log(f"大小不符: {path.name} = {size} B，期望 {spec['size']} B")
        return False
    digest = sha256_file(path)
    if digest != spec["sha256"]:
        log(f"SHA-256 不符: {path.name} = {digest}")
        return False
    return True


def download(spec: dict, dst: Path, retries: int = 3) -> None:
    """流式下载到 `.part`，支持 Range 续传；校验通过后原子改名。"""
    part = dst.with_name(dst.name + ".part")
    if part.exists() and part.stat().st_size > spec["size"]:
        part.unlink()

    for attempt in range(1, retries + 1):
        offset = part.stat().st_size if part.exists() else 0
        if offset == spec["size"]:
            break
        headers = {"User-Agent": "kiite-ai-deps/1"}
        if offset > 0:
            headers["Range"] = f"bytes={offset}-"
        log(f"下载 {spec['name']}（从 {offset} / {spec['size']} B 开始，第 {attempt} 次）")
        try:
            req = urllib.request.Request(spec["url"], headers=headers)
            with urllib.request.urlopen(req, timeout=60) as resp:
                status = resp.status
                if offset > 0 and status == 200:
                    # 服务端忽略 Range：从头覆盖，避免拼出损坏文件。
                    log("服务端未接受 Range，从头下载")
                    offset = 0
                mode = "ab" if offset > 0 and status == 206 else "wb"
                done = offset
                last_log = time.time()
                with part.open(mode) as f:
                    while True:
                        block = resp.read(1 << 20)
                        if not block:
                            break
                        f.write(block)
                        done += len(block)
                        if done > spec["size"]:
                            raise IOError(f"响应超出目录声明大小 {spec['size']} B")
                        if time.time() - last_log >= 5:
                            log(f"  {done / 1_048_576:.1f} / {spec['size'] / 1_048_576:.1f} MiB")
                            last_log = time.time()
            if part.stat().st_size == spec["size"]:
                break
            log(f"连接提前结束：{part.stat().st_size} / {spec['size']} B，将续传")
        except (urllib.error.URLError, IOError, TimeoutError) as e:
            log(f"下载中断: {e!r}")
            if attempt == retries:
                raise SystemExit(f"[ai-deps] 下载失败（已保留 {part.name} 供重试）")
            time.sleep(2 * attempt)

    if not verify_file(part, spec):
        bad = part.with_name(part.name + ".bad")
        if bad.exists():
            bad.unlink()
        part.rename(bad)
        raise SystemExit(f"[ai-deps] 校验失败，已隔离为 {bad.name}；请检查镜像或网络")
    part.replace(dst)


def inspect_aar(path: Path) -> None:
    with zipfile.ZipFile(path) as z:
        names = set(z.namelist())
        missing = [e for e in REQUIRED_AAR_ENTRIES if e not in names]
        if missing:
            raise SystemExit(f"[ai-deps] AAR 缺少条目: {missing}")
        so = z.getinfo("jni/arm64-v8a/libsherpa-onnx-jni.so")
        log(f"AAR arm64-v8a libsherpa-onnx-jni.so: 解压后 {so.file_size} B / 压缩后 {so.compress_size} B")
        abis = sorted({n.split("/")[1] for n in names if n.startswith("jni/") and n.count("/") >= 2})
        log(f"AAR 含 ABI: {', '.join(abis)}（Gradle 侧用 abiFilters 只打 arm64-v8a）")


def safe_extract_tar(archive: Path, dest: Path) -> Path:
    dest.mkdir(parents=True, exist_ok=True)
    with tarfile.open(archive, "r:gz") as tf:
        for member in tf.getmembers():
            target = (dest / member.name).resolve()
            if not str(target).startswith(str(dest.resolve())):
                raise SystemExit(f"[ai-deps] 拒绝越界路径: {member.name}")
            if member.issym() or member.islnk():
                raise SystemExit(f"[ai-deps] 拒绝链接条目: {member.name}")
        tf.extractall(dest)
    return dest / f"llama.cpp-{LLAMA_CPP_COMMIT}"


def main() -> int:
    ap = argparse.ArgumentParser(description="准备并校验 Kiite AI 原生依赖")
    ap.add_argument("--dir", type=Path, default=DEFAULT_DIR, help="依赖缓存目录（默认 .tmp/ai-deps）")
    ap.add_argument("--check", action="store_true", help="只校验已有文件，不下载")
    args = ap.parse_args()

    out: Path = args.dir
    out.mkdir(parents=True, exist_ok=True)

    aar_path = out / SHERPA_AAR["name"]
    if verify_file(aar_path, SHERPA_AAR):
        log(f"sherpa AAR 已就绪且校验通过: {aar_path.name}")
    elif args.check:
        raise SystemExit(f"[ai-deps] 缺少或校验失败: {aar_path}")
    else:
        download(SHERPA_AAR, aar_path)
        log("sherpa AAR 下载并校验通过")
    inspect_aar(aar_path)

    tar_path = out / LLAMA_CPP_TARBALL["name"]
    if verify_file(tar_path, LLAMA_CPP_TARBALL):
        log(f"llama.cpp 源码包已就绪且校验通过: {tar_path.name}")
    elif args.check:
        raise SystemExit(f"[ai-deps] 缺少或校验失败: {tar_path}")
    else:
        download(LLAMA_CPP_TARBALL, tar_path)
        log("llama.cpp 源码包下载并校验通过")

    src_dir = out / f"llama.cpp-{LLAMA_CPP_COMMIT}"
    arch_cpp = src_dir / "src" / "llama-arch.cpp"
    if not arch_cpp.is_file():
        if args.check:
            raise SystemExit(f"[ai-deps] 源码未解压: {src_dir}")
        src_dir = safe_extract_tar(tar_path, out)
        log(f"已解压到 {src_dir}")
    if '"hunyuan-dense"' not in arch_cpp.read_text(encoding="utf-8", errors="replace"):
        raise SystemExit("[ai-deps] 源码缺少 hunyuan-dense 架构支持，commit 不对")
    log(f"llama.cpp @ {LLAMA_CPP_COMMIT[:10]} 已确认支持 hunyuan-dense")

    log("全部就绪。")
    log(f"  AAR:  {aar_path}")
    log(f"  源码: {src_dir}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
