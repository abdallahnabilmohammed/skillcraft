@echo off
title Stop SkillCraft
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0stop-skillcraft.ps1"
echo.
pause
