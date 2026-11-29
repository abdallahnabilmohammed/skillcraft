@echo off
title Share SkillCraft via Cloudflare Tunnel
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0share-skillcraft.ps1"
if errorlevel 1 (
    echo.
    echo [ERROR] Could not start SkillCraft public tunnel.
    pause
)
