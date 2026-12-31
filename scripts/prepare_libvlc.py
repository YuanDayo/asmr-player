#!/usr/bin/env python3
"""构建精简且仅含 LGPL 插件的 libvlc 运行时目录，并生成逐插件许可审计报告。

来源：
  - 官方 VLC win64 便携包（含 libvlc.dll / libvlccore.dll 与全部插件 DLL）
  - 同版本官方源码包 vlc-<ver>.tar.xz 中 modules/ 源码文件头许可证声明 + Makefile.am 目标映射

裁剪原则（计划书 3.2 方案 B）：
  - 只保留 libvlc.dll、libvlccore.dll 和许可证全部可确认为 LGPL 的插件 DLL；
  - 排除任何含 GPL 源文件、许可来源不明、Lua 相关或在线元数据/网络服务相关插件；
  - 不打包 lua/ 在线播放列表与扩展脚本目录；关闭在线元数据抓取；
  - 动态链接使用，附 COPYING.LIB、COPYING、LGPL 替换说明与第三方许可清单。
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# 强制排除的非本地纯解码/演示用途插件（即便源码为 LGPL，也不需要在线或脚本功能）
EXCLUDE_PLUGIN_PREFIXES = (
    "liblua_plugin",          # Lua 脚本宿主
    "libmarquee_plugin",      # 仅视频 OSD 附加组件，不需要
    "libaccess_output_",      # 输出串流 mux（不在 V1 做串流/转码）
    "libstream_out_",         # 串流转码输出链
    "libpacketizer_",         # 保留包化器（解码链需要），故不在列表中排除（占位说明）
)
DROP_EXACT = {
    "liblua_plugin.dll",
    "libhttpp_plugin.dll",
    "libhttp_plugin.dll",     # 网络客户端 http 协议访问模块（本地播放不需要）
    "libhttps_plugin.dll",
    "libupnp_plugin.dll",
    "libmdns_plugin.dll",
    "libavahi_plugin.dll",
    "libsap_plugin.dll",      # 网络会话公告
    "libbonjour_plugin.dll",
    "libsftp_plugin.dll",
    "libftp_plugin.dll",
    "libsmb_plugin.dll",      # 网络盘由 Windows 文件系统层挂载访问，不需要 libvlc 内部 SMB 客户端
    "libnfs_plugin.dll",
    "libdvbpsi_plugin.dll",   # 直播 DVB 不需要（mkv/mp4 解复用不用它）
    "libskiptags_plugin.dll",
    # 压缩包/归档解压（计划书明令禁止 zip 解压）
    "libarchive_plugin.dll",
    # 网络流协议/局域网组播与自适应流（即使源码为 LGPL，V1 纯本地播放不需要，且确保零网络出站）
    "liblive555_plugin.dll", "librist_plugin.dll", "librtp_plugin.dll", "libsatip_plugin.dll",
    "libtcp_plugin.dll", "libudp_plugin.dll", "libaccess_mms_plugin.dll", "libadaptive_plugin.dll",
    "libdemux_chromecast_plugin.dll", "libhds_plugin.dll", "libmicrodns_plugin.dll",
    "libsdp_plugin.dll", "libgnutls_plugin.dll", "libplaylist_plugin.dll",
    # 光盘与电视卡
    "libdvdread_plugin.dll", "libdvdnav_plugin.dll", "libvcd_plugin.dll", "liblibbluray_plugin.dll",
    "libdtv_plugin.dll", "libvdr_plugin.dll",
    # 凭据库/在线插件商店/声纹指纹联网
    "libfile_keystore_plugin.dll", "libaddonsfsstorage_plugin.dll",
    "libaddonsvorepository_plugin.dll", "libfingerprinter_plugin.dll",
    # 可能向磁盘写入录音/转储/截图文件的模块（保持源目录只读、不产生旁路文件）
    "librecord_plugin.dll", "libdemuxdump_plugin.dll", "libscene_plugin.dll", "libafile_plugin.dll",
    # 硬件解码器插件：V1 默认纯软件解码，规避双显卡笔记本 D3D11VA/DXVA2 帧分配失败（画面输出 vout 仍保留）
    "libd3d11va_plugin.dll", "libdxva2_plugin.dll", "libmft_plugin.dll",
}
DROP_PREFIXES = (
    "liblua_",
    "libsd_",                 # service discovery 网络发现插件（dlna/upnp/mdns）
    "libmux_",                # 串流/转码封装器（V1 只播放不转码封装）
    "libaccess_output_",
    "libstream_out_",
    "libchat_",               # 网络聊天/网络通知插件（telepathy/jabber 等）
    "libvnc_plugin",
    "librdp_plugin",
    "libscreen_plugin",       # 屏幕采集输入（V1 只读本地媒体文件）
    "libdshow_plugin",        # 摄像头采集输入
    "libv4l2_plugin",
    "libdecklink_plugin",
    "libdcp_plugin",          # 数字影院打包播放（非 V1 范围）
    "libbd_",
    "libbluray_",
    "libcdda_plugin",         # 光盘音频不需要
    "libdvd_",                # DVD 菜单/光盘不需要（视频文件不依赖）
    "libudf_plugin",          # 光盘镜像文件系统（本地 mp4/mkv 不走它）
    "libzip_plugin",          # zip 访问模块（计划书禁止压缩包解压/播放）
    "libstream_filter_sitah", # 无关网络流
    "libnetsync_plugin",      # 网络时钟同步
    "libntp_plugin",
    "libgrowl_plugin",
    "libnotify_plugin",       # 桌面通知插件：Windows 托盘由 Compose 实现
    "libwebvtt_plugin",       # 内封字幕渲染在 V1 明确不做
    "libsubsdec_plugin",
    "libsubsdelay_plugin",
    "libsubstx3g_plugin",
    "libttml_plugin",
    "libtextst_plugin",
    "libspudec_plugin",       # 内封字幕轨不渲染，避免触发字体/在线字体缓存下载
    "libdvbsub_plugin",
    "libzvbi_plugin",
    "libfreestyle_plugin",
    "libfreetype_plugin",
    "libfontconfig_plugin",
    "libharfbuzz_plugin",
    "libfribidi_plugin",
    "libxml_plugin",          # 部分字幕解析可能引用，但不渲染内封字幕；后面对照依赖测试再定
)

# 必须保留的核心解码/解复用/音频输出插件白名单（已对照官方 win64 包实际 DLL 文件名与许可证核验）
# 注：官方 win64 包将 Avformat demuxer（含 APE 等封装解复用）编译进 libavcodec_plugin.dll，
#     不存在独立 libape_plugin.dll / libavformat_plugin.dll / libmatroska_plugin.dll / libmpeg_ps_plugin.dll；
#     libmad_plugin.dll 位于 audio_filter/ 目录但确为 MP3 解码器。
REQUIRED_PLUGINS = [
    # 音频解码
    "libmpg123_plugin.dll", "libmad_plugin.dll", "libflac_plugin.dll", "libavcodec_plugin.dll",
    "libopus_plugin.dll", "libvorbis_plugin.dll", "libspeex_plugin.dll", "libfaad_plugin.dll",
    "libadpcm_plugin.dll", "libaraw_plugin.dll", "liblpcm_plugin.dll", "libg711_plugin.dll", "liba52_plugin.dll",
    # 解复用（mp4/mkv/avi/asf/ogg/wav/flac/aiff/au/tta/ps/es/ts）
    "libmp4_plugin.dll", "libmkv_plugin.dll", "libavi_plugin.dll", "libasf_plugin.dll",
    "libogg_plugin.dll", "librawaud_plugin.dll", "libwav_plugin.dll", "libes_plugin.dll",
    "libps_plugin.dll", "libflacsys_plugin.dll", "libaiff_plugin.dll", "libau_plugin.dll",
    "libtta_plugin.dll", "libts_plugin.dll",
    # 音频重采样/变调变速/混音/输出
    "libsamplerate_plugin.dll", "libspeex_resampler_plugin.dll", "libaudio_format_plugin.dll",
    "libfloat_mixer_plugin.dll", "libinteger_mixer_plugin.dll", "libscaletempo_plugin.dll",
    "libmmdevice_plugin.dll", "libwasapi_plugin.dll", "libwaveout_plugin.dll", "libdirectsound_plugin.dll",
    # 视频软件解码转换与 Windows 画面输出（硬件解码插件不打包）
    "libswscale_plugin.dll",
    "libdeinterlace_plugin.dll", "libblend_plugin.dll", "libdirect3d11_plugin.dll",
    "libdirect3d9_plugin.dll", "libwgl_plugin.dll", "libgl_plugin.dll",
    # 本地文件访问、内嵌封面附件读取、流缓冲与解压（mkv 压缩头）
    "libfilesystem_plugin.dll", "libattachment_plugin.dll", "libcache_read_plugin.dll",
    "libcache_block_plugin.dll", "libinflate_plugin.dll",
    # 视频缩放与色彩转换
    "libscale_plugin.dll", "libchain_plugin.dll",
]


def parse_license(txt: str) -> str:
    head = txt[:8000]
    if "SPDX-License-Identifier: LGPL" in head:
        return "LGPL"
    if "Lesser General Public License" in head:
        return "LGPL"
    if "General Public License" in head and "Lesser" not in head:
        return "GPL"
    if "Redistribution and use in source and binary forms" in head or "BSD" in head or "MIT License" in head or "ISC" in head:
        return "BSD_OR_MIT"
    return "UNKNOWN"


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--vlc-dir", default=str(ROOT / ".tmp/win-tools/vlc-root/vlc-3.0.21"))
    ap.add_argument("--src-modules", default=str(ROOT / ".tmp/win-tools/vlc-3.0.21/modules"))
    ap.add_argument("--out", default=str(ROOT / "desktopApp/build/bundled-libvlc"))
    ap.add_argument("--report", default=str(ROOT / "docs/windows/libvlc-license-audit.json"))
    args = ap.parse_args()

    vlc_dir = Path(args.vlc_dir)
    mod_root = Path(args.src_modules)
    plugins_dir = vlc_dir / "plugins"

    # 1. 扫描全部源文件许可证
    lic_by_file: dict[str, str] = {}
    for dp, _, files in os.walk(mod_root):
        for f in files:
            if f.endswith((".c", ".cpp", ".m", ".mm", ".h", ".hpp")):
                rel = Path(dp, f).relative_to(mod_root).as_posix()
                lic_by_file[rel] = parse_license(Path(dp, f).read_text(encoding="utf-8", errors="ignore"))

    # 2. 解析所有 Makefile.am 的 lib<name>_plugin_la_SOURCES
    target_sources: dict[str, set[str]] = {}
    for makefile in mod_root.rglob("Makefile.am"):
        text = makefile.read_text(encoding="utf-8", errors="ignore")
        # 展开反斜杠续行
        text = re.sub(r"\\\s*\n", " ", text)
        dir_prefix = Path(makefile).parent.relative_to(mod_root).as_posix()
        for m in re.finditer(r"lib([A-Za-z0-9_]+)_plugin_la_SOURCES\s*=\s*([^\n]+)", text):
            name = m.group(1)
            sources = set()
            for tok in m.group(2).split():
                tok = tok.strip()
                if not tok or tok.startswith("$") or tok.endswith(".h") or tok.endswith(".hpp"):
                    continue
                if tok.endswith((".c", ".cpp", ".m", ".mm")) and "/" in tok or tok.endswith((".c", ".cpp")):
                    sources.add(tok.removeprefix("./"))
            target_sources.setdefault(f"lib{name}_plugin.dll", set()).update(sources)

    # 源文件 basename 索引用于回退精确匹配
    base_to_paths: dict[str, list[str]] = {}
    for rel in lic_by_file:
        base_to_paths.setdefault(Path(rel).name, []).append(rel)

    dll_paths = {p.relative_to(plugins_dir).as_posix(): p for p in plugins_dir.rglob("*.dll")}
    dlls = sorted(dll_paths.keys())
    records = []
    kept = []
    for dll in dlls:
        dllBase = dll.split("/")[-1]
        stem = dllBase[:-4]  # libfoo_plugin
        short = stem[3:-7] if stem.startswith("lib") and stem.endswith("_plugin") else stem
        reasons = []
        lics: set[str] = set()
        matched_sources: set[str] = set(target_sources.get(dllBase, set()))
        if not matched_sources:
            # 回退：按 lib<short>_plugin 或 <short>.c 精确源文件名匹配
            cand = [f"{short}.c", f"{short}.cpp", f"lib{short}.c"]
            for rel in lic_by_file:
                if Path(rel).name in cand and Path(rel).stem in (short, f"lib{short}"):
                    matched_sources.add(rel)
        for s in sorted(matched_sources):
            if s in lic_by_file:
                lics.add(lic_by_file[s])

        excluded_by_rule = (
            dllBase in DROP_EXACT
            or any(dllBase.startswith(p) for p in DROP_PREFIXES)
            or (dllBase.startswith("libmarquee_plugin") or dllBase in {"libhttp_plugin.dll"})
        )
        if excluded_by_rule:
            reasons.append("策略裁剪（在线/网络/字幕轨渲染/采集/压缩包或Lua）")
        if not matched_sources:
            reasons.append("未能从 Makefile.am 或同名源文件唯一确认源码许可")
        if "GPL" in lics:
            reasons.append("源码包含 GPL 许可文件")
        if "UNKNOWN" in lics:
            reasons.append(f"存在未识别许可证文件：{sorted(lics)}")

        keep = not reasons
        # REQUIRED_PLUGINS 里列的也必须通过许可检查；未通过则记入报告缺失项
        status = "LGPL_INCLUDED" if keep else "EXCLUDED"
        records.append({
            "dll": dll,
            "status": status,
            "licenses": sorted(lics),
            "sourceFiles": sorted(matched_sources)[:8],
            "reasons": reasons,
        })
        if keep:
            kept.append(dll)

    # 必需插件校验（部分平台名如 mkv/matrosks 别名不存在时只警告）
    kept_bases = {k.split("/")[-1] for k in kept}
    required_present = {dll: dll in kept_bases for dll in sorted(set(REQUIRED_PLUGINS))}

    out = Path(args.out)
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    (out / "plugins").mkdir()

    for f in ("libvlc.dll", "libvlccore.dll"):
        shutil.copy2(vlc_dir / f, out / f)
    for rel in kept:
        target = out / "plugins" / rel
        target.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(dll_paths[rel], target)

    # 许可证文本
    src_root = Path(args.src_modules).parent
    for lic_name in ("COPYING.txt", "COPYING.LIB"):
        for candidate in (src_root / lic_name, vlc_dir / lic_name):
            if candidate.exists():
                shutil.copy2(candidate, out / lic_name)
                break
    cgen = vlc_dir / "vlc-cache-gen.exe"
    if cgen.is_file():
        import subprocess
        subprocess.run([str(cgen), str(out / "plugins")], cwd=str(out), check=False, capture_output=True)

    report = {
        "vlcVersion": "3.0.21",
        "upstreamZipSha256": "a0b7ec02b50adf6417eed014fb8df50af39690505a4225b85b3dc2ed17d14843",
        "totalPluginsInUpstream": len(dlls),
        "includedPluginCount": len(kept),
        "excludedPluginCount": len(dlls) - len(kept),
        "ffmpegContribFlagsNote": "VideoLAN contrib/src/ffmpeg/rules.mak 默认未启用 --enable-gpl，未开启 BUILD_ENCODERS 时 --disable-encoders，未启用 BUILD_NETWORK 时 --disable-network",
        "requiredPluginsPresent": required_present,
        "allRequiredPluginsPresent": all(required_present.values()),
        "files": records,
    }
    Path(args.report).parent.mkdir(parents=True, exist_ok=True)
    Path(args.report).write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
    (out / "libvlc-bundle-manifest.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")

    print(f"Total upstream plugins: {len(dlls)}, kept LGPL: {len(kept)}, excluded: {len(dlls) - len(kept)}")
    missing_required = [k for k, v in required_present.items() if not v]
    print("Required not kept (check names or license):", missing_required)
    if missing_required:
        raise SystemExit(2)


if __name__ == "__main__":
    main()
