#!/usr/bin/env python3
"""准备 M0 libvlc 格式矩阵实测样本（输出目录默认 .tmp/test-media，不入库）。

样本来源：
  - sh3.ape / sample.flac（51.flac）：samples.ffmpeg.org 公共解码测试样本，SHA-256 固定校验；
    选择官方参考编码的 FLAC（VLC 自带 flac 编码器不会回写 STREAMINFO total_samples，导致时长为 0）。
  - tone12.wav：Python 合成 12 秒 44.1kHz 立体声正弦和弦。
  - sample.mp3 / sample.m4a / sample.ogg / sample.opus：由 VLC `--play-and-exit` 完整转码生成。
  - video.mp4 / video.mkv / video.webm：Python 通过 stdin 管道喂入 12 秒 320x240 RGB24 动态画面，
    由 VLC rawvideo demuxer + h264/vp8 编码器封装生成（避免静态单图提前结束）。

依赖：--vlc-dir 指向官方便携版完整 VLC 目录（含 vlc.exe，非精简后的 bundled-libvlc）。
网络不可用时如本地已有通过 SHA-256 校验的 sh3.ape / sample.flac 则直接复用。
"""
from __future__ import annotations

import argparse
import hashlib
import math
import pathlib
import struct
import subprocess
import urllib.request
import wave

SHA256_PINS = {
    "sh3.ape": (
        "https://samples.ffmpeg.org/monkeyaudio/sh3.ape",
        "9b8e89b81a87001648d58dc9ef440a5b9b8c214a4df07bd22776da1ff6e32004",
    ),
    "sample.flac": (
        "https://samples.ffmpeg.org/flac/51.flac",
        "fc145cdd57e04a81d47205792b1530d54d714039a00a19179647708402cf4183",
    ),
    # VLC 自带 Ogg muxer 写出的索引 seek 后会立即 EOF，采用 libogg 参考工具封装的样本
    "sample.ogg": (
        "https://samples.ffmpeg.org/flac/01_-_dungeon.ogg",
        "be67d426aa7f4f5e44788527a5e1a013fd91a03c57ed1509b384f6eee96cabba",
    ),
}


def sha256_of(p: pathlib.Path) -> str:
    return hashlib.sha256(p.read_bytes()).hexdigest()


def ensure_pinned_download(out_dir: pathlib.Path, name: str, url: str, expected_sha: str) -> pathlib.Path:
    dst = out_dir / name
    if dst.is_file() and sha256_of(dst) == expected_sha:
        return dst
    tmp = out_dir / (name + ".download")
    # 某些代理环境下证书吊销列表查询失败，需允许回退；此处先用标准校验
    try:
        with urllib.request.urlopen(url, timeout=30) as resp, open(tmp, "wb") as f:
            f.write(resp.read())
    except Exception:
        # Windows 吊销检查受限时调用 curl --ssl-no-revoke
        subprocess.run(["curl", "-sS", "--ssl-no-revoke", "--max-time", "60", "-o", str(tmp), url], check=True)
    actual = sha256_of(tmp)
    if actual != expected_sha:
        raise RuntimeError(f"{name} SHA-256 不匹配：期望 {expected_sha} 实际 {actual}")
    tmp.replace(dst)
    return dst


def run_vlc(vlc_dir: pathlib.Path, args: list[str], input_bytes: bytes | None = None) -> None:
    vlc = vlc_dir / "vlc.exe"
    r = subprocess.run(
        [str(vlc), "-I", "dummy", "--no-plugins-cache", "--no-media-library", "--play-and-exit"] + args,
        cwd=str(vlc_dir), input=input_bytes, capture_output=True, timeout=120,
    )
    if r.returncode != 0:
        raise RuntimeError(f"vlc 转码失败 rc={r.returncode}: {r.stderr.decode('utf-8', errors='ignore')[-500:]}")


def make_wav(path: pathlib.Path) -> None:
    sr, dur = 44100, 12
    with wave.open(str(path), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(sr)
        frames = bytearray()
        for i in range(sr * dur):
            t = i / sr
            freq = [261.63, 329.63, 392.0, 523.25][int(t // 3) % 4]
            v = int(12000 * math.sin(2 * math.pi * freq * t) + 3000 * math.sin(2 * math.pi * freq * 2 * t))
            frames += struct.pack("<hh", v, v)
        w.writeframes(bytes(frames))


def make_rawvideo_payload(w: int = 320, h: int = 240, fps: int = 24, seconds: int = 12) -> bytes:
    n_frames = fps * seconds
    frames = []
    for f in range(n_frames):
        cx = (f * 5) % w
        cy = (f * 3) % h
        buf = bytearray(w * h * 3)
        for y in range(h):
            base = y * w * 3
            for x in range(w):
                idx = base + x * 3
                v = 250 if (x - cx) ** 2 + (y - cy) ** 2 < 900 else (x + f * 2) % 256
                buf[idx] = (v + y) & 0xFF
                buf[idx + 1] = (x ^ (f * 4)) & 0xFF
                buf[idx + 2] = (v + x // 2) & 0xFF
        frames.append(bytes(buf))
    return b"".join(frames)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--vlc-dir", default=None, help="官方完整便携版 VLC 目录（含 vlc.exe）")
    ap.add_argument("--out", default=None)
    args = ap.parse_args()

    repo = pathlib.Path(__file__).resolve().parent.parent
    vlc_dir = pathlib.Path(args.vlc_dir) if args.vlc_dir else repo / ".tmp/win-tools/vlc-root/vlc-3.0.21"
    out_dir = pathlib.Path(args.out) if args.out else repo / ".tmp/test-media"
    out_dir.mkdir(parents=True, exist_ok=True)

    for name, (url, sha) in SHA256_PINS.items():
        ensure_pinned_download(out_dir, name, url, sha)
        print("ready", name)

    wav = out_dir / "tone12.wav"
    make_wav(wav)
    audio_jobs = [
        ("sample.mp3", "acodec=mp3,ab=192", "es"),
        ("sample.m4a", "acodec=aac,ab=192", "mp4"),
        ("sample.opus", "acodec=opus,ab=128", "ogg"),
    ]
    for name, trans, mux in audio_jobs:
        out = out_dir / name
        if out.exists():
            out.unlink()
        sout = f"#transcode{{vcodec=none,{trans}}}:std{{access=file,mux={mux},dst={out.as_posix()}}}"
        run_vlc(vlc_dir, [str(wav), "--sout", sout])
        assert out.is_file() and out.stat().st_size > 50000, f"{name} 生成异常"
        print("ready", name)

    payload = make_rawvideo_payload()
    for name, vtrans, mux in [
        ("video.mp4", "vcodec=h264,vb=600", "mp4"),
        ("video.mkv", "vcodec=H264,vb=600", "mkv"),
        ("video.webm", "vcodec=VP80,vb=500", "webm"),
    ]:
        out = out_dir / name
        if out.exists():
            out.unlink()
        sout = f"#transcode{{{vtrans},acodec=none}}:std{{access=file,mux={mux},dst={out.as_posix()}}}"
        run_vlc(
            vlc_dir,
            ["--demux=rawvideo", "--rawvid-width=320", "--rawvid-height=240",
             "--rawvid-chroma=RV24", "--rawvid-fps=24", "-", "--sout", sout],
            input_bytes=payload,
        )
        assert out.is_file() and out.stat().st_size > 50000, f"{name} 生成异常"
        print("ready", name)


if __name__ == "__main__":
    main()
