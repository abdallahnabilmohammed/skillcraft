@echo off
title Stop SkillCraft
powershell -NoProfile -ExecutionPolicy Bypass -Command "foreach ($port in @(5173, 8080, 8025)) { $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue; foreach ($c in $conns) { Stop-Process -Id $c.OwningProcess -Force -ErrorAction SilentlyContinue; Write-Host ('Stopped PID ' + $c.OwningProcess + ' on port ' + $port) } }; Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Write-Host 'All SkillCraft local services and tunnels stopped.'"
pause
