#!/usr/bin/env python3
"""悬浮层遮挡门禁：断言静止态下正文节点不与底部导航胶囊相交，且留出安全净距。

为什么需要它：
参考截图（HyperLight 关于页）里底部液态玻璃胶囊直接压住了开发者说明与 `OS4.0` 文字 ——
这是「悬浮层没给内容留 inset」的典型事故。只靠截图人工看，页面一多、皮肤一多、字号一多
就必然漏；这里把规则做成对 `uiautomator dump` XML 的几何断言，挂进 `ui_verify.sh` 自动复验。

规则（对应 docs/UI-SPEC.md「悬浮层与遮挡纪律」）：
1. 定位胶囊：`resource-id="kiite_nav_capsule"`（由 AppRoot 的 FloatingNavBar 打上
   `testTagsAsResourceId`，见 `ui/AppRoot.kt`）；找不到时可加 `--allow-no-capsule`
   表示该页本来就不显示底栏（如播放页展开态、整屏 WebView 二级页）。
2. 应用自己（`--package`，默认 `com.kiite.player`）的所有**可见内容节点**（有 text /
   content-desc / clickable）不得与胶囊矩形相交（交集面积 > 0 即失败）。
3. 内容节点底边 ≤ 胶囊顶边 − `clearance`（由 `--clearance-dp` 与 `--density` 折算像素，
   默认 4dp × 3.0；与 `Spacing.barClearance` 同源）。
4. 内容节点不得出现在胶囊下方（`top > capsule.bottom`）。

用法：
    python scripts/check_overlap.py --xml dump.xml
    python scripts/check_overlap.py --adb                 # 从已连接设备实时 dump
    python scripts/check_overlap.py --selftest            # 解析器自测（不依赖设备）
    python scripts/check_overlap.py --xml dump.xml --allow-no-capsule

退出码：0 通过；1 遮挡/净距不足；2 参数或解析错误。
"""

from __future__ import annotations

import argparse
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from dataclasses import dataclass
from pathlib import Path

BOUNDS_RE = re.compile(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]")
DEFAULT_CAPSULE_ID = "kiite_nav_capsule"
DEFAULT_PACKAGE = "com.kiite.player"


@dataclass(frozen=True)
class Node:
    text: str
    desc: str
    res_id: str
    pkg: str
    cls: str
    clickable: bool
    bounds: tuple[int, int, int, int]
    parent: int

    @property
    def label(self) -> str:
        return self.text or self.desc or self.res_id or self.cls.rsplit(".", 1)[-1]

    @property
    def width(self) -> int:
        return max(0, self.bounds[2] - self.bounds[0])

    @property
    def height(self) -> int:
        return max(0, self.bounds[3] - self.bounds[1])


def parse_bounds(raw: str) -> tuple[int, int, int, int] | None:
    m = BOUNDS_RE.fullmatch((raw or "").strip())
    if not m:
        return None
    return int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4))


def parse_dump(xml_text: str) -> list[Node]:
    """把 uiautomator XML 拉平成带 parent 下标的节点列表（文档顺序）。"""
    root = ET.fromstring(xml_text)
    nodes: list[Node] = []

    def walk(elem: ET.Element, parent: int) -> None:
        for child in elem:
            if child.tag != "node":
                continue
            bounds = parse_bounds(child.get("bounds", ""))
            idx = len(nodes)
            if bounds is not None:
                nodes.append(
                    Node(
                        text=child.get("text", "") or "",
                        desc=child.get("content-desc", "") or "",
                        res_id=child.get("resource-id", "") or "",
                        pkg=child.get("package", "") or "",
                        cls=child.get("class", "") or "",
                        clickable=(child.get("clickable", "") == "true"),
                        bounds=bounds,
                        parent=parent,
                    )
                )
            else:
                idx = parent  # 畸形 bounds：挂到父节点下，不参与几何判断
            walk(child, idx)
    walk(root, -1)
    return nodes


def subtree_indices(nodes: list[Node], root_idx: int) -> set[int]:
    children: dict[int, list[int]] = {}
    for i, n in enumerate(nodes):
        children.setdefault(n.parent, []).append(i)
    out: set[int] = set()
    stack = [root_idx]
    while stack:
        cur = stack.pop()
        if cur in out:
            continue
        out.add(cur)
        stack.extend(children.get(cur, []))
    return out


def is_visible_content(n: Node, package: str) -> bool:
    if n.pkg != package:
        return False
    if n.width <= 0 or n.height <= 0:
        return False
    return bool(n.text.strip() or n.desc.strip() or n.clickable)


def intersect(a: tuple[int, int, int, int], b: tuple[int, int, int, int]) -> tuple[int, int, int, int] | None:
    x1, y1 = max(a[0], b[0]), max(a[1], b[1])
    x2, y2 = min(a[2], b[2]), min(a[3], b[3])
    if x2 <= x1 or y2 <= y1:
        return None
    return x1, y1, x2, y2


@dataclass
class CheckResult:
    ok: bool
    capsule_found: bool
    capsule_bounds: tuple[int, int, int, int] | None
    overlaps: list[tuple[Node, tuple[int, int, int, int]]]
    too_tight: list[tuple[Node, int]]
    below: list[Node]
    messages: list[str]


def check(
    nodes: list[Node],
    *,
    capsule_id: str = DEFAULT_CAPSULE_ID,
    package: str = DEFAULT_PACKAGE,
    clearance_px: int = 12,
    allow_no_capsule: bool = False,
) -> CheckResult:
    messages: list[str] = []
    cap_idx = next((i for i, n in enumerate(nodes) if n.res_id == capsule_id), None)
    if cap_idx is None:
        if allow_no_capsule:
            messages.append("未找到导航胶囊（--allow-no-capsule：该页按约定隐藏底栏）")
            return CheckResult(True, False, None, [], [], [], messages)
        messages.append(f"未找到导航胶囊 resource-id={capsule_id}（若该页本就不显示底栏，请加 --allow-no-capsule）")
        return CheckResult(False, False, None, [], [], [], messages)

    cap = nodes[cap_idx]
    hidden = subtree_indices(nodes, cap_idx)
    overlaps: list[tuple[Node, tuple[int, int, int, int]]] = []
    too_tight: list[tuple[Node, int]] = []
    below: list[Node] = []

    for i, n in enumerate(nodes):
        if i in hidden or not is_visible_content(n, package):
            continue
        inter = intersect(n.bounds, cap.bounds)
        if inter is not None:
            overlaps.append((n, inter))
            continue
        if n.bounds[1] > cap.bounds[3]:
            below.append(n)
            continue
        gap = cap.bounds[1] - n.bounds[3]
        if gap < clearance_px:
            too_tight.append((n, gap))

    ok = not overlaps and not too_tight and not below
    if overlaps:
        messages.append(f"× {len(overlaps)} 个正文/可点节点与底部导航胶囊相交（被压住）：")
        for n, inter in overlaps[:12]:
            messages.append(
                f"    「{n.label[:28]}」 bounds={list(n.bounds)} ∩ capsule={list(inter)}"
            )
    if too_tight:
        messages.append(f"× {len(too_tight)} 个内容节点离胶囊底边不足 {clearance_px}px（净距不够）：")
        for n, gap in too_tight[:12]:
            messages.append(f"    「{n.label[:28]}」 gap={gap}px bounds={list(n.bounds)}")
    if below:
        messages.append(f"× {len(below)} 个内容节点落在胶囊下方：")
        for n in below[:12]:
            messages.append(f"    「{n.label[:28]}」 bounds={list(n.bounds)}")
    if ok:
        messages.append(
            f"✓ 无遮挡：胶囊 bounds={list(cap.bounds)}，正文节点均在胶囊上方且净距 ≥ {clearance_px}px"
        )
    return CheckResult(ok, True, cap.bounds, overlaps, too_tight, below, messages)


# ---------------- adb 实时 dump ----------------

def dump_from_adb(adb: str, serial: str | None) -> str:
    base = [adb] + (["-s", serial] if serial else [])
    remote = "/sdcard/kiite-ui-dump.xml"
    subprocess.run(base + ["shell", "uiautomator", "dump", remote], check=True, capture_output=True)
    proc = subprocess.run(base + ["exec-out", "cat", remote], check=True, capture_output=True)
    return proc.stdout.decode("utf-8", errors="replace")


# ---------------- 自测 ----------------

def _node_xml(text: str = "", desc: str = "", res_id: str = "", clickable: bool = False, bounds: str = "", pkg: str = DEFAULT_PACKAGE) -> str:
    return (
        f'<node text="{text}" content-desc="{desc}" resource-id="{res_id}" '
        f'class="android.view.View" package="{pkg}" clickable="{str(clickable).lower()}" '
        f'checked="false" enabled="true" bounds="{bounds}" />'
    )


def selftest() -> int:
    def doc(inner: str) -> str:
        return f'<hierarchy rotation="0"><node text="" resource-id="" class="android.widget.FrameLayout" package="{DEFAULT_PACKAGE}" bounds="[0,0][1080,2400]">{inner}</node></hierarchy>'

    capsule = (
        '<node text="" resource-id="kiite_nav_capsule" class="android.view.View" '
        f'package="{DEFAULT_PACKAGE}" clickable="false" bounds="[40,2148][1040,2300]">'
        + _node_xml(desc="首页", clickable=True, bounds="[40,2148][370,2300]")
        + "</node>"
    )
    cases: list[tuple[str, str, dict, bool]] = [
        (
            "clean",
            doc(_node_xml(text="最后一行正文", bounds="[40,1900][1040,2000]") + capsule),
            dict(clearance_px=12),
            True,
        ),
        (
            "overlap",
            doc(_node_xml(text="被压住的说明文字", bounds="[40,2100][1040,2200]") + capsule),
            dict(clearance_px=12),
            False,
        ),
        (
            "tight",
            doc(_node_xml(text="太贴胶囊的一行", bounds="[40,2120][1040,2140]") + capsule),
            dict(clearance_px=12),
            False,
        ),
        (
            "below",
            doc(_node_xml(text="胶囊下面", bounds="[40,2320][1040,2380]") + capsule),
            dict(clearance_px=12),
            False,
        ),
        (
            "no-capsule-allowed",
            doc(_node_xml(text="播放页只有正文", bounds="[40,1900][1040,2000]")),
            dict(clearance_px=12, allow_no_capsule=True),
            True,
        ),
        (
            "no-capsule-forbidden",
            doc(_node_xml(text="播放页只有正文", bounds="[40,1900][1040,2000]")),
            dict(clearance_px=12),
            False,
        ),
        (
            "other-package-ignored",
            doc(_node_xml(text="系统手势条", pkg="com.android.systemui", bounds="[0,2330][1080,2400]") + capsule),
            dict(clearance_px=12),
            True,
        ),
    ]
    failed = 0
    for name, xml, kwargs, expect_ok in cases:
        res = check(parse_dump(xml), **kwargs)
        good = res.ok == expect_ok
        print(("  ✓ " if good else "  × ") + f"selftest/{name}: ok={res.ok} (expect {expect_ok})")
        if not good:
            failed += 1
            for m in res.messages:
                print("      " + m)
    if failed:
        print(f"× 自测失败 {failed} 项")
        return 1
    print("✓ check_overlap 自测全部通过")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="底部导航胶囊遮挡门禁（uiautomator dump 几何断言）")
    src = parser.add_mutually_exclusive_group()
    src.add_argument("--xml", help="uiautomator dump 的 XML 文件路径")
    src.add_argument("--adb", action="store_true", help="从已连接设备实时 dump")
    src.add_argument("--selftest", action="store_true", help="运行内置自测用例")
    parser.add_argument("--serial", help="adb 设备序列号（多设备时指定）")
    parser.add_argument("--adb-path", default="adb", help="adb 可执行文件路径（默认 PATH 中的 adb）")
    parser.add_argument("--capsule-id", default=DEFAULT_CAPSULE_ID, help="导航胶囊 resource-id")
    parser.add_argument("--package", default=DEFAULT_PACKAGE, help="被测应用包名")
    parser.add_argument("--clearance-dp", type=float, default=4.0, help="正文与胶囊的最小净距（dp，默认 4）")
    parser.add_argument("--density", type=float, default=3.0, help="设备 density（px = dp × density，默认 3.0）")
    parser.add_argument("--allow-no-capsule", action="store_true", help="允许页面不显示底部胶囊（如播放页展开态）")
    args = parser.parse_args()

    if args.selftest:
        return selftest()

    if args.adb:
        try:
            xml_text = dump_from_adb(args.adb_path, args.serial)
        except Exception as exc:  # noqa: BLE001
            print(f"× adb dump 失败：{exc}")
            return 2
    elif args.xml:
        try:
            xml_text = Path(args.xml).read_text(encoding="utf-8")
        except OSError as exc:
            print(f"× 读取 XML 失败：{exc}")
            return 2
    else:
        parser.print_help()
        return 2

    try:
        nodes = parse_dump(xml_text)
    except ET.ParseError as exc:
        print(f"× XML 解析失败：{exc}")
        return 2

    clearance_px = int(round(args.clearance_dp * args.density))
    res = check(
        nodes,
        capsule_id=args.capsule_id,
        package=args.package,
        clearance_px=clearance_px,
        allow_no_capsule=args.allow_no_capsule,
    )
    for m in res.messages:
        print(m)
    return 0 if res.ok else 1


if __name__ == "__main__":
    sys.exit(main())
