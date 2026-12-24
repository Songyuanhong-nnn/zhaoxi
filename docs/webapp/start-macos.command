#!/usr/bin/env bash
# 朝夕 Zhaoxi · 跨端主机（macOS 双击运行）
cd "$(dirname "$0")" || exit 1
if ! command -v node >/dev/null 2>&1; then
  echo "需要 Node.js 18+：brew install node 或 https://nodejs.org/"
  read -r -p "按回车退出 / Press Enter to exit"
  exit 1
fi
exec node server.mjs --open
