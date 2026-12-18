#!/usr/bin/env bash
# 每次更新后把云端内容（源码 / 文档 / 脚本 / 配置）提交并推送到 GitHub。
# 用法：scripts/sync_cloud.sh "<提交信息>" [--dry-run]
# 本地专属目录（.workbuddy/ .verify/ .tmp/ 构建产物 签名密钥）不入库，见 docs/CLOUD-LOCAL.md。
set -euo pipefail

MSG="${1:-}"
DRY=0
if [ "${2:-}" = "--dry-run" ]; then DRY=1; fi
if [ -z "$MSG" ]; then
  echo "用法：$0 \"<提交信息>\" [--dry-run]"
  exit 2
fi

# git 位置：PATH 里有就用；Windows 精简安装的 Git 常不在 PATH（见 HANDOVER）
GIT=""
if command -v git >/dev/null 2>&1; then
  GIT="git"
elif [ -x "/d/android-dev/git/cmd/git.exe" ]; then
  GIT="/d/android-dev/git/cmd/git.exe"
elif [ -x "/c/Program Files/Git/cmd/git.exe" ]; then
  GIT="/c/Program Files/Git/cmd/git.exe"
else
  echo "找不到 git，请把 git 加入 PATH 或设 GIT=/path/to/git"
  exit 1
fi

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

BRANCH="$("$GIT" rev-parse --abbrev-ref HEAD)"
if [ "$BRANCH" != "main" ]; then
  echo "当前分支是 $BRANCH。云端协同以 main 为准：请先合并 / 切回 main 再上传。"
  exit 1
fi

"$GIT" add -A

# 本地文件守卫：这些路径只能留在本机（.gitignore 已挡，双保险）
BAD="$("$GIT" diff --cached --name-only --diff-filter=ACMR | grep -E '(^|/)(\.workbuddy|\.verify|\.tmp)/|(^|/)keystore\.properties$|(^|/)local\.properties$|\.(apk|aab|jks|keystore)$' || true)"
if [ -n "$BAD" ]; then
  echo "拒绝上传：以下文件属于本地，不该进云端仓库（已从暂存区撤回）："
  echo "$BAD" | sed 's/^/  - /'
  echo "$BAD" | while IFS= read -r f; do
    if [ -n "$f" ]; then "$GIT" reset -q HEAD -- "$f" >/dev/null 2>&1 || true; fi
  done
  echo "如需长期共享其中的结论，请整理成 docs/ 或 HANDOVER.md 里的文字后再上传。"
  exit 1
fi

if "$GIT" diff --cached --quiet; then
  echo "没有需要上传的云端改动（工作区已与最新提交一致）。"
  exit 0
fi

if [ "$DRY" = "1" ]; then
  echo "（--dry-run）将提交以下文件："
  "$GIT" diff --cached --stat
  exit 0
fi

"$GIT" commit -q -m "$MSG"
echo "已提交：$("$GIT" log --oneline -1)"

echo "同步远端 main（rebase）…"
"$GIT" -c core.editor=true pull --rebase --autostash origin main
echo "上传到 origin/main…"
"$GIT" push origin main
echo "上传完成：$("$GIT" log --oneline -1)"
