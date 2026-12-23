#!/usr/bin/env bash
# 设备端性能采样（批次 8 / F）：只读采集，不改用户数据、不卸载。
#
# 前置：设备（真机或模拟器）已连接、已安装 com.kiite.player，并且当前停在曲库页
# （或任意可滚动列表页）；脚本会按当前屏幕尺寸做几次上下滑动。
#
# 用法：
#   scripts/perf_probe.sh [输出目录]          # 默认 .verify/perf-<日期>
#   ADB=/path/to/adb scripts/perf_probe.sh    # 指定 adb
#
# 输出：<输出目录>/perf-probe.txt（内存 / 冷启动耗时 / 列表滚动与横竖屏帧统计）。
# 说明：本机没有 AVD/真机时脚本无法运行；执行结果与测试设备信息由人工填进
# docs/performance-report.md 的「设备端」一节。
set -u

ANDROID_HOME="${ANDROID_HOME:-/d/android-dev/sdk}"
if [ -z "${ADB:-}" ]; then
  if [ -x "$ANDROID_HOME/platform-tools/adb.exe" ]; then
    ADB="$ANDROID_HOME/platform-tools/adb.exe"
  else
    ADB="adb"
  fi
fi
PKG="${PKG:-com.kiite.player}"
OUT="${1:-.verify/perf-$(date +%Y%m%d-%H%M)}"
mkdir -p "$OUT"
REPORT="$OUT/perf-probe.txt"

if ! "$ADB" get-state >/dev/null 2>&1; then
  echo "!! 没有可用的设备（adb get-state 失败）。请先连接真机或启动模拟器。"
  exit 1
fi

line() { echo "$@" | tee -a "$REPORT"; }
: > "$REPORT"
line "== Kiite Player 设备性能采样 =="
line "时间: $(date '+%Y-%m-%d %H:%M:%S')"
line "设备: $("$ADB" shell getprop ro.product.manufacturer | tr -d '\r') $("$ADB" shell getprop ro.product.model | tr -d '\r')"
line "系统: Android $("$ADB" shell getprop ro.build.version.release | tr -d '\r') (SDK $("$ADB" shell getprop ro.build.version.sdk | tr -d '\r'))"
SIZE="$("$ADB" shell wm size | tr -d '\r' | tail -1)"
DENSITY="$("$ADB" shell wm density | tr -d '\r' | tail -1)"
line "屏幕: $SIZE / $DENSITY"

# 从 wm size 取宽高（Physical size: 1080x2400）
WH=$(printf '%s' "$SIZE" | sed -n 's/.*: *\([0-9]*\)x\([0-9]*\).*/\1 \2/p')
W="${WH%% *}"; H="${WH##* }"
[ -z "$W" ] && W=1080
[ -z "$H" ] && H=2400
CX=$((W / 2))
Y1=$((H * 65 / 100))
Y2=$((H * 35 / 100))

line ""
line "-- 1. 冷启动耗时 (am start -W) --"
"$ADB" shell am force-stop "$PKG" >/dev/null 2>&1
"$ADB" shell am start -W -n "$PKG/.MainActivity" 2>&1 | tr -d '\r' | grep -E "TotalTime|WaitTime|Status" | tee -a "$REPORT" | sed 's/^/  /'
sleep 6

line ""
line "-- 2. 内存占用 (dumpsys meminfo) --"
"$ADB" shell dumpsys meminfo "$PKG" 2>/dev/null | tr -d '\r' \
  | grep -E "TOTAL PSS|TOTAL RSS|Java Heap:|Native Heap:|Graphics:" | head -6 | tee -a "$REPORT" | sed 's/^/  /'

line ""
line "-- 3. 列表滚动帧统计 (gfxinfo) --"
"$ADB" shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1
for _ in 1 2 3 4 5 6; do
  "$ADB" shell input swipe "$CX" "$Y1" "$CX" "$Y2" 260 >/dev/null 2>&1
  sleep 1
done
sleep 1
"$ADB" shell dumpsys gfxinfo "$PKG" 2>/dev/null | tr -d '\r' \
  | grep -E "Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Number Missed Vsync" \
  | tee -a "$REPORT" | sed 's/^/  /'

line ""
line "-- 4. 横屏切换帧统计（user_rotation 1 → 0） --"
"$ADB" shell settings put system accelerometer_rotation 0 >/dev/null 2>&1
"$ADB" shell dumpsys gfxinfo "$PKG" reset >/dev/null 2>&1
"$ADB" shell settings put system user_rotation 1 >/dev/null 2>&1
sleep 3
"$ADB" shell settings put system user_rotation 0 >/dev/null 2>&1
sleep 3
"$ADB" shell dumpsys gfxinfo "$PKG" 2>/dev/null | tr -d '\r' \
  | grep -E "Total frames rendered|Janky frames|90th percentile|95th percentile|99th percentile" \
  | tee -a "$REPORT" | sed 's/^/  /'

line ""
line "== 采样完成，报告：$REPORT =="
