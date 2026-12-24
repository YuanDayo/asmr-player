#!/usr/bin/env python3
"""界面令牌门禁：禁止在 UI 层新写硬编码颜色与裸 dp。

为什么不用 ktlint / detekt 的自定义规则：
两者都要引入插件与依赖版本，离线构建与 CI 缓存都会多一层不确定性；
而这条规则本身只是「数一数正则」，用 30 行 Python 更可控，也不需要动构建脚本。

规则（详见 docs/UI-SPEC.md 第 1 节）：

1. `Color(0x...)` —— 页面层颜色必须来自 `MaterialTheme.colorScheme`。
   例外：`ui/theme/` 下定义调色板的文件。
2. 裸 `12.dp` —— 间距/圆角必须走 `Spacing.*` / `Radius.*` / `IconSize.*`。
   例外：`1.dp`（发丝线）不计；`ui/theme/` 下定义令牌的文件不计。
3. 裸 `tween(...)` / `spring(...)` —— 时长与曲线必须走 `Motion.*`，
   转场组合走 `MotionTransitions.kt` 的具名函数。
   例外：`ui/theme/` 下定义 spec 的文件不计。
4. **未收口的按钮与圆角**（2026-12 重构新增，对应 docs/UI-SPEC.md「悬浮层与遮挡纪律」）：
   - `Button(` / `TextButton(` / `OutlinedButton(` / `FilledButton(` / `ElevatedButton(` ——
     页面层只允许三种语义按钮 `PrimaryAction` / `SecondaryAction` / `TextAction`
     （`components/ActionButton.kt`）；该文件本身是唯一实现，豁免。
   - `RoundedCornerShape(` / `SmoothRoundedCornerShape(` —— 页面圆角只能走
     `asmrShape(Radius.*)`；只允许 `ui/theme/` 与 `ui/AsmrCard.kt`（形状实现处）。
   这两类同样计入基线（`legacy`），新增会被拦下，改造后下降的数值可用
   `--write-baseline` 锁定。

用法：

    python scripts/check_ui_tokens.py                 # 与基线比较，新增即失败
    python scripts/check_ui_tokens.py --write-baseline # 重新生成基线（改造完成后）

基线文件 `.ui-token-baseline.json` 记录每个文件当前的违规数量。这样存量代码
不会被一次性判死，但**任何新增**都会被拦下 —— 这正是「逐步替换」需要的语义。
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
UI_DIR = ROOT / "app/src/main/java/com/kiite/player/ui"
BASELINE = ROOT / ".ui-token-baseline.json"

# ui/theme/ 是令牌与调色板本身的定义处，天然允许出现具体数值
EXEMPT_PREFIXES = ("ui/theme/",)

BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
# 字符串字面量必须**先于**块注释被抹掉：`coverPicker.launch("image/*")` 里的 `/*`
# 会让块注释正则从那里一路吃到下一个 `*/`，中间的真实代码整段看不见 ——
# 之前半个 LibraryScreen.kt 就是这么被跳过的（门禁静默放行，比报错更危险）。
STRING_RE = re.compile(r'"""(?:.|\n)*?"""|"(?:\\.|[^"\\\n])*"')
COLOR_RE = re.compile(r"Color\(0x")
# 前面不能是数字或小数点：22.dp 里的 "2.dp" 不算一次；"1.dp" 发丝线放行
DP_RE = re.compile(r"(?<![\d.])(\d+)\.dp\b")

# 「具名常量」不算魔法数字：`private val MiniCover = 36.dp` 是有名字的，
# 能 grep、能一处改，这就够了。真正要拦的是散在布局里的 `padding(13.dp)`。
DECL_RE = re.compile(
    r"^\s*(?:private\s+|internal\s+|public\s+|protected\s+)?"
    r"(?:const\s+)?(?:val|var)\s+\w+\s*(?::\s*[\w.<>?]+)?\s*=\s*\d+\.dp\s*$"
)

# 跨家族误用：间距令牌当圆角、圆角当内边距之类。能编译，语义全错，
# 之前批量替换就出过一次 `asmrShape(Spacing.xl)`。
MISUSE_RES = [
    (re.compile(r"asmrShape\(\s*Spacing\."), "把间距令牌当圆角用了"),
    (re.compile(r"(?:RoundedCornerShape|\.clip)\(\s*Spacing\."), "把间距令牌当圆角用了"),
    (re.compile(r"padding\([^)]*\bRadius\."), "把圆角令牌当内边距用了"),
    (re.compile(r"\.size\(\s*Radius\."), "把圆角令牌当尺寸用了"),
]

# 裸动效 spec：时长/曲线必须走 `Motion.*` 或 `MotionTransitions` 的具名转场。
# `\b` 保证 `between(` 不会被误判（"between" 里的 tween 前面是字母，没有词边界）。
MOTION_RE = re.compile(r"\btween\s*[<(]|\bspring\s*[<(]")

# 未收口的旧控件：页面层不许再新增 Material 按钮与裸圆角形状。
# `\b` 保证 `IconButton(` / `TextButton` 的定义文件里的同类名不会误伤（`IconButton` 前是字母，没有词边界）。
LEGACY_BUTTON_RE = re.compile(r"\b(?:TextButton|Button|OutlinedButton|FilledButton|ElevatedButton)\s*\(")
LEGACY_SHAPE_RE = re.compile(r"\b(?:RoundedCornerShape|SmoothRoundedCornerShape)\s*\(")

# 唯一实现处豁免：三件套按钮封装了 TextButton、asmrShape 内部用 RoundedCornerShape。
LEGACY_BUTTON_ALLOWED = ("app/src/main/java/com/kiite/player/ui/components/ActionButton.kt",)
LEGACY_SHAPE_ALLOWED = ("app/src/main/java/com/kiite/player/ui/AsmrCard.kt",)


def rel(path: Path) -> str:
    return path.relative_to(ROOT).as_posix()


def _blank(match: re.Match) -> str:
    """把匹配到的内容换成等量换行：抹掉它，但保住行号（报错要指到正确的行）。"""
    return "\n" * match.group(0).count("\n")


def strip_literals(text: str) -> str:
    """先抹字符串字面量，再抹块注释 —— 顺序不能反。

    反过来的话，`"image/*"` 里的 `/*` 会被当成注释开头，一路吃到下一个 `*/`，
    中间的真实代码整段消失。这类静默漏检比报错更难发现。
    """
    return BLOCK_COMMENT_RE.sub(_blank, STRING_RE.sub(_blank, text))


def scan() -> tuple[dict[str, dict[str, int]], list[str], list[str]]:
    result: dict[str, dict[str, int]] = {}
    misuses: list[str] = []
    motion_hits: list[str] = []
    for path in sorted(UI_DIR.rglob("*.kt")):
        name = rel(path)
        if any(name.endswith(p) or f"/{p}" in name for p in EXEMPT_PREFIXES):
            continue
        colors = 0
        dps = 0
        legacy = 0
        text = strip_literals(path.read_text(encoding="utf-8"))
        count_legacy_btn = name not in LEGACY_BUTTON_ALLOWED
        count_legacy_shape = name not in LEGACY_SHAPE_ALLOWED
        for i, line in enumerate(text.splitlines(), 1):
            code = line.split("//")[0]
            colors += len(COLOR_RE.findall(code))
            for pattern, why in MISUSE_RES:
                if pattern.search(code):
                    misuses.append(f"  {name}:{i} {why} —— {line.strip()[:70]}")
            if MOTION_RE.search(code):
                motion_hits.append(f"  {name}:{i} 裸 tween/spring —— {line.strip()[:70]}")
            if count_legacy_btn:
                legacy += len(LEGACY_BUTTON_RE.findall(code))
            if count_legacy_shape:
                legacy += len(LEGACY_SHAPE_RE.findall(code))
            if DECL_RE.match(code):
                continue      # 具名常量，放行
            dps += sum(1 for n in DP_RE.findall(code) if int(n) > 1)
        if colors or dps or legacy:
            result[name] = {"color": colors, "dp": dps, "legacy": legacy}
    return result, misuses, motion_hits


def load_baseline() -> dict[str, dict[str, int]] | None:
    if not BASELINE.exists():
        return None
    try:
        return json.loads(BASELINE.read_text(encoding="utf-8"))
    except json.JSONDecodeError:
        print(f"! 基线文件解析失败，忽略：{rel(BASELINE)}")
        return None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--write-baseline", action="store_true")
    args = parser.parse_args()

    current, misuses, motion_hits = scan()

    if args.write_baseline:
        BASELINE.write_text(
            json.dumps(current, ensure_ascii=False, indent=2, sort_keys=True) + "\n",
            encoding="utf-8",
        )
        total_c = sum(v.get("color", 0) for v in current.values())
        total_d = sum(v.get("dp", 0) for v in current.values())
        total_l = sum(v.get("legacy", 0) for v in current.values())
        print(
            f"已写入基线：{rel(BASELINE)}（{len(current)} 个文件，"
            f"颜色 {total_c} 处，裸 dp {total_d} 处，未收口按钮/圆角 {total_l} 处）"
        )
        return 0

    baseline = load_baseline()
    if baseline is None:
        print("! 没有基线文件，本次只做统计不判失败。需要收紧时运行 --write-baseline 后再提交。")

    regressions: list[str] = []
    for name, counts in sorted(current.items()):
        old = (baseline or {}).get(name, {"color": 0, "dp": 0, "legacy": 0})
        for kind, label in (("color", "硬编码颜色"), ("dp", "裸 dp"), ("legacy", "未收口按钮/圆角")):
            delta = counts.get(kind, 0) - old.get(kind, 0)
            if delta > 0:
                regressions.append(f"  {name}: {label} +{delta}（现 {counts.get(kind, 0)}）")

    if misuses:
        print("× 令牌跨家族误用（能编译但语义错）：")
        print("\n".join(misuses))
        return 1

    if motion_hits:
        print("× 业务代码里出现裸动效 spec，请改用 Motion.* 或 MotionTransitions 的具名转场：")
        print("\n".join(motion_hits))
        print("  时长与曲线集中定义在 ui/theme/Motion.kt，转场组合在 ui/theme/MotionTransitions.kt。")
        return 1

    if regressions:
        print("× 新增了硬编码样式，请改用令牌（Spacing / Radius / IconSize / colorScheme）：")
        print("\n".join(regressions))
        print("\n改造完成后可用 --write-baseline 更新基线。")
        return 1

    total_c = sum(v.get("color", 0) for v in current.values())
    total_d = sum(v.get("dp", 0) for v in current.values())
    total_l = sum(v.get("legacy", 0) for v in current.values())
    improved = 0
    if baseline:
        for name, counts in current.items():
            old = baseline.get(name)
            if old and (
                counts.get("color", 0) < old.get("color", 0)
                or counts.get("dp", 0) < old.get("dp", 0)
                or counts.get("legacy", 0) < old.get("legacy", 0)
            ):
                improved += 1
    print(
        f"✓ UI 令牌检查通过：{len(current)} 个 UI 文件，颜色 {total_c} 处、裸 dp {total_d} 处、"
        f"未收口按钮/圆角 {total_l} 处（≤ 基线）"
    )
    if improved:
        print(f"  有 {improved} 个文件比基线更干净了，可以重新生成基线锁定成果。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
