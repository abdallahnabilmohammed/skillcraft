@echo off
title SkillCraft Launcher
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-skillcraft.ps1"
if errorlevel 1 (
    echo.
    echo [ERROR] SkillCraft failed to start. See messages above.
    pause
)
