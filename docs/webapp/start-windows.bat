@echo off
chcp 65001 >nul
title 朝夕 Zhaoxi · 跨端主机
where node >nul 2>nul
if errorlevel 1 (
  echo 需要先安装 Node.js 18 或更高版本：https://nodejs.org/
  echo Node.js 18+ is required: https://nodejs.org/
  pause
  exit /b 1
)
node "%~dp0server.mjs" --open
pause
