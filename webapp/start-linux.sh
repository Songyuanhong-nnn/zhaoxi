#!/usr/bin/env bash
# 朝夕 Zhaoxi · 跨端主机（Linux / Steam Deck 等）
cd "$(dirname "$0")" || exit 1
if ! command -v node >/dev/null 2>&1; then
  echo "需要 Node.js 18+（例：sudo apt install nodejs npm） / Node.js 18+ required"
  exit 1
fi
exec node server.mjs --open
