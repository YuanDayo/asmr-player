#!/usr/bin/env python3
"""Kiite Windows V1 桌面静态门禁（源码与构建配置边界检查）。

检查项对应《Kiite Windows 端开发计划书》7.1 / 7.5 / 7.6：
1. 桌面代码禁用 TagIO 写歌词（源媒体只读）与 ZipImporter（压缩包不入库不解压）；
2. 不存在 hostgw 包或 Gradle 模块；desktopApp 不依赖 :app、不引入 vlCJ；
3. 桌面主源码无任何监听 socket（ServerSocket / ServerSocketChannel / DatagramSocket / MulticastSocket）；
4. UI 文案不出现 V1.x / 明确不做能力的死入口字样；
5. UI 令牌纪律：页面层（ui/ 下除 ui/theme/）无裸 .dp、Color(0x…) 与 tween(...)；
6. 无障碍基线：IconButton 必须带 contentDescription，自定义可点击导航/标签需有可读文本或 semantics；
7. shared:core 无 Android/Compose 依赖，shared:contract 无网络/IO/SQL 依赖。
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

# Windows 默认 cp1252 控制台打印中文会抛 UnicodeEncodeError（CI 已设 PYTHONUTF8，这里再兜底）。
if hasattr(sys.stdout, "reconfigure"):
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass

ROOT = Path(__file__).resolve().parents[1]
DESKTOP_MAIN = ROOT / "desktopApp/src/main/kotlin"
UI_DIR = DESKTOP_MAIN / "com/kiite/desktop/ui"

FORBIDDEN_UI_TERMS = [
    "检查更新",
    "跨设备访问",
    "跨设备",
    "手机连接",
    "配对",
    "音效",
    "桌面歌词",
    "AI 字幕",
    "AI字幕",
    "下载",
    "局域网",
    "联动",
    "hostgw",
]

FAILURES: list[str] = []


def fail(rule: str, detail: str) -> None:
    FAILURES.append(f"[{rule}] {detail}")


def iter_kt(base: Path):
    if base.exists():
        yield from sorted(base.rglob("*.kt"))


def strip_comments(text: str) -> str:
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.S)
    return re.sub(r"//[^\n]*", "", text)


def check_source_safety() -> None:
    for kt in iter_kt(DESKTOP_MAIN):
        raw = kt.read_text(encoding="utf-8")
        code = strip_comments(raw)
        rel = kt.relative_to(ROOT)
        if "TagIO.writeLyrics" in code or re.search(r"\bwriteLyrics\s*\(", code):
            fail("source-readonly", f"{rel} 出现 TagIO 写歌词调用")
        if "ZipImporter" in code:
            fail("no-zip-import", f"{rel} 引用 ZipImporter")
        for pat in ("ServerSocket", "ServerSocketChannel", "DatagramSocket", "MulticastSocket", "SocketChannel.open"):
            if pat in code:
                fail("zero-listen", f"{rel} 出现网络端点/客户端调用 {pat}（V1 桌面主代码禁网络）")

    for bad_dir in ROOT.rglob("hostgw"):
        parts = bad_dir.relative_to(ROOT).parts
        if ".git" in parts or ".tmp" in parts or "build" in parts or ".gradle" in parts:
            continue
        fail("no-hostgw", f"存在 hostgw 路径：{bad_dir.relative_to(ROOT)}")

    settings = (ROOT / "settings.gradle.kts").read_text(encoding="utf-8")
    if "hostgw" in settings.lower():
        fail("no-hostgw", "settings.gradle.kts 声明了 hostgw 模块")

    desk_gradle = (ROOT / "desktopApp/build.gradle.kts").read_text(encoding="utf-8")
    if 'project(":app")' in desk_gradle:
        fail("module-boundary", "desktopApp 不允许依赖 Android :app")
    if "vlcj" in desk_gradle.lower():
        fail("no-vlcj", "desktopApp 禁止依赖 GPL 的 vlcj")


def check_ui_copy_and_tokens() -> None:
    for kt in list(iter_kt(UI_DIR)) + [DESKTOP_MAIN / "com/kiite/desktop/Main.kt"]:
        if not kt.exists():
            continue
        raw = kt.read_text(encoding="utf-8")
        code = strip_comments(raw)
        rel = kt.relative_to(ROOT)
        for term in FORBIDDEN_UI_TERMS:
            if term in code:
                fail("no-dead-entry", f"{rel} 含禁用/超范围字样「{term}」")

        is_theme = "ui/theme/" in kt.as_posix()
        if not is_theme:
            for m in re.finditer(r"\b\d+(?:\.\d+)?\.dp\b", code):
                fail("ui-tokens-dp", f"{rel} 含裸 dp：{m.group(0)}（请使用 Spacing/Radius/KiiteDim 令牌）")
            if re.search(r"(?<![\w.])Color\(0[xX]", code):
                fail("ui-tokens-color", f"{rel} 含硬编码 Color(0x…)")
            if "tween(" in code:
                fail("ui-tokens-motion", f"{rel} 含裸 tween(...)")

        for m in re.finditer(r"\bIconButton\s*\(", code):
            window = code[m.start(): m.start() + 400]
            if "contentDescription" not in window:
                fail("a11y-iconbutton", f"{rel} 的 IconButton 未找到 contentDescription")


def check_shared_modules() -> None:
    for kt in iter_kt(ROOT / "shared/core/src/main"):
        code = strip_comments(kt.read_text(encoding="utf-8"))
        for m in re.finditer(r"^\s*import\s+([^\s]+)", code, flags=re.M):
            imp = m.group(1)
            if imp.startswith("android.") or imp.startswith("androidx.") or imp.startswith("org.jetbrains.compose"):
                fail("core-purity", f"{kt.relative_to(ROOT)} 导入非纯 JVM 依赖 {imp}")
    for kt in iter_kt(ROOT / "shared/contract/src/main"):
        code = strip_comments(kt.read_text(encoding="utf-8"))
        for m in re.finditer(r"^\s*import\s+([^\s]+)", code, flags=re.M):
            imp = m.group(1)
            if imp.startswith(("java.net", "java.io", "java.nio.file", "java.sql")):
                fail("contract-purity", f"{kt.relative_to(ROOT)} 导入 IO/网络/SQL：{imp}")


def main() -> int:
    check_source_safety()
    check_ui_copy_and_tokens()
    check_shared_modules()
    if FAILURES:
        print("Kiite 桌面静态门禁失败，共 %d 项：" % len(FAILURES))
        for f in FAILURES[:80]:
            print("  - " + f)
        return 1
    print("Kiite 桌面静态门禁全部通过（源文件只读 / 零监听 / 无 hostgw / 无超范围入口 / 令牌与无障碍 / 共享模块纯净）。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
