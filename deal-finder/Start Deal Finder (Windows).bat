@echo off
title Deal Finder
cd /d "%~dp0"
where node >nul 2>nul
if errorlevel 1 (
  echo Node.js is not installed. Download it from https://nodejs.org and run this file again.
  start "" https://nodejs.org
  pause
  exit /b 1
)
node app.js
pause
