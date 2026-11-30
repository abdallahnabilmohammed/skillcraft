@echo off
title SkillCraft Background Launcher
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0start-skillcraft.ps1"
echo.
if errorlevel 1 (
    echo [ERROR] SkillCraft failed to start. See messages above.
) else (
    echo You can safely close this window. Services remain running in the background.
)
pause
