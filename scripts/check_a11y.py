#!/usr/bin/env python3
"""无障碍静态门禁：拦截「图标按钮没有可读名称」「点击图片没有描述」两类最常见的 TalkBack 问题。

为什么是静态规则而不是仪器测试：
本仓库没有 instrumented test / 无设备 CI，但这两类问题在 Compose 代码里有确定形态，
用几十行正则 + 括号配平就能在 CI 拦住，且不会因主题/设备差异误报：

1. `IconButton` / `FilledIconButton` / `FilledTonalIconButton` / `IconToggleButton` /
   `OutlinedIconButton`：按钮块内必须有可读名称 ——
   - `Icon(..., "文字")` / `Icon(..., contentDescription = "文字")`（描述不能是 null），或
   - 块内带 `Text(...)`（文字按钮，TalkBack 读文字），或
   - `Modifier.semantics { contentDescription = "..." }`，或
   - 已知自带描述的图标组件（见 `LABELED_COMPONENTS`）。
2. `SubcomposeAsyncImage`（可交互的大图 / 缩略图）：必须给出非空 `contentDescription`。

用法：
    python scripts/check_a11y.py          # 0 违例退出 0，否则列出文件:行号并退出 1
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
UI_DIR = ROOT / "app/src/main/java/com/kiite/player"

BUTTONS = (
    "IconButton",
    "FilledIconButton",
    "FilledTonalIconButton",
    "OutlinedIconButton",
    "IconToggleButton",
)

# 这些组件内部已经给 Icon 写了 contentDescription（或展示文字），按名称放行。
LABELED_COMPONENTS = ("PlayPauseIcon",)

IDENT = r"[A-Za-z_][A-Za-z0-9_]*"


def mask_code(text: str) -> str:
    """把注释与字符串内容替换成空格（保留长度与换行），方便做括号配平。"""
    out = list(text)
    i, n = 0, len(text)

    def blank(a: int, b: int) -> None:
        for k in range(a, min(b, n)):
            if out[k] != "\n":
                out[k] = " "

    while i < n:
        c = text[i]
        if c == "/" and i + 1 < n and text[i + 1] == "/":
            j = text.find("\n", i)
            if j < 0:
                j = n
            blank(i, j)
            i = j
        elif c == "/" and i + 1 < n and text[i + 1] == "*":
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            blank(i, j)
            i = j
        elif c == '"':
            # 三引号字符串
            if text.startswith('"""', i):
                j = text.find('"""', i + 3)
                j = n if j < 0 else j + 3
            else:
                j = i + 1
                while j < n:
                    if text[j] == "\\":
                        j += 2
                        continue
                    if text[j] == '"' or text[j] == "\n":
                        j += 1
                        break
                    j += 1
            blank(i + 1, max(i + 1, j - 1))
            i = j
        elif c == "'":
            j = i + 1
            while j < n:
                if text[j] == "\\":
                    j += 2
                    continue
                if text[j] == "'" or text[j] == "\n":
                    j += 1
                    break
                j += 1
            i = j
        else:
            i += 1
    return "".join(out)


def find_call_end(masked: str, open_paren: int) -> int:
    """从 `(` 的下标找到匹配的 `)` 之后，并吸收紧随的尾随 lambda `{ ... }`。"""
    depth = 0
    i = open_paren
    n = len(masked)
    while i < n:
        if masked[i] == "(":
            depth += 1
        elif masked[i] == ")":
            depth -= 1
            if depth == 0:
                i += 1
                break
        i += 1
    k = i
    while k < n and masked[k] in " \t\r\n":
        k += 1
    if k < n and masked[k] == "{":
        depth = 0
        while k < n:
            if masked[k] == "{":
                depth += 1
            elif masked[k] == "}":
                depth -= 1
                if depth == 0:
                    k += 1
                    break
            k += 1
        return k
    return i


def line_of(text: str, pos: int) -> int:
    return text.count("\n", 0, pos) + 1


def split_top_level(s: str) -> list[str]:
    """按顶层逗号切参数（忽略括号 / 字符串里的逗号）。"""
    parts: list[str] = []
    depth = 0
    start = 0
    i, n = 0, len(s)
    in_str = False
    while i < n:
        c = s[i]
        if in_str:
            if c == "\\":
                i += 2
                continue
            if c == '"':
                in_str = False
        elif c == '"':
            in_str = True
        elif c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        elif c == "," and depth == 0:
            parts.append(s[start:i])
            start = i + 1
        i += 1
    tail = s[start:]
    if tail.strip():
        parts.append(tail)
    return parts


def iter_calls(masked: str, names: tuple[str, ...]):
    """按出现顺序产出 (name, start, end)。"""
    pattern = re.compile(r"(?<![A-Za-z0-9_.])(" + "|".join(re.escape(n) for n in names) + r")\s*\(")
    for m in pattern.finditer(masked):
        # 排除定义（fun IconButton(...)）与带接收者的调用
        prefix = masked[max(0, m.start() - 12):m.start()]
        if re.search(r"\bfun\s+$", prefix):
            continue
        open_paren = m.end() - 1
        yield m.group(1), m.start(), find_call_end(masked, open_paren)


def icon_has_label(block_original: str, block_masked: str) -> bool:
    """块里的 `Icon(...)` 调用是否有非空 contentDescription。"""
    for m in re.finditer(r"(?<![A-Za-z0-9_.])Icon\s*\(", block_masked):
        open_paren = m.end() - 1
        end = find_call_end(block_masked, open_paren)
        call_original = block_original[m.start():end]
        # 去掉尾随 lambda（Icon 没有，但防御一下）
        inner = call_original[call_original.find("(") + 1: call_original.rfind(")")]
        if re.search(r"\bcontentDescription\s*=\s*(?!null\b)", inner):
            return True
        args = [a.strip() for a in split_top_level(inner)]
        if len(args) >= 2 and args[1] and not re.fullmatch(r"null", args[1]):
            return True
    return False


def has_named_content_description(block_original: str) -> bool:
    return bool(re.search(r"\bcontentDescription\s*=\s*(?!null\b)", block_original))


def check_file(path: Path) -> list[tuple[int, str]]:
    text = path.read_text(encoding="utf-8")
    masked = mask_code(text)
    problems: list[tuple[int, str]] = []

    for name, start, end in iter_calls(masked, BUTTONS):
        block = text[start:end]
        block_masked = masked[start:end]
        labeled = (
            has_named_content_description(block)
            or bool(re.search(r"\bsemantics\s*\{", block_masked))
            or bool(re.search(r"(?<![A-Za-z0-9_.])Text\s*\(", block_masked))
            or any(
                re.search(r"(?<![A-Za-z0-9_.])" + re.escape(c) + r"\s*\(", block_masked)
                for c in LABELED_COMPONENTS
            )
            or icon_has_label(block, block_masked)
        )
        if not labeled:
            problems.append((line_of(text, start), f"{name} 缺少可读名称（Icon contentDescription / Text / semantics）"))

    for name, start, end in iter_calls(masked, ("SubcomposeAsyncImage",)):
        block = text[start:end]
        if re.search(r"\bcontentDescription\s*=\s*null\b", block):
            problems.append((line_of(text, start), "SubcomposeAsyncImage 缺少可读描述（contentDescription = null）"))

    return problems


def main() -> int:
    files = sorted(UI_DIR.rglob("*.kt"))
    total = 0
    for f in files:
        if "ui/theme/" in f.as_posix():
            continue
        for line, msg in check_file(f):
            total += 1
            print(f"{f.relative_to(ROOT).as_posix()}:{line}: {msg}")
    if total:
        print(f"✗ 无障碍检查未通过：{total} 处问题")
        return 1
    print(f"✓ 无障碍静态检查通过：扫描 {len(files)} 个文件，未发现无名称的图标按钮或点击图片")
    return 0


if __name__ == "__main__":
    sys.exit(main())
