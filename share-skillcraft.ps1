$ErrorActionPreference = "Stop"

$rootDir = $PSScriptRoot
$env:Path = [Environment]::GetEnvironmentVariable("Path", "User") + ";" + [Environment]::GetEnvironmentVariable("Path", "Machine")

$cfCmd = Get-Command cloudflared -ErrorAction SilentlyContinue
$cfExe = if ($cfCmd) {
    $cfCmd.Source
} elseif (Test-Path "$env:LOCALAPPDATA\Programs\cloudflared\cloudflared.exe") {
    "$env:LOCALAPPDATA\Programs\cloudflared\cloudflared.exe"
} else {
    throw "cloudflared is not installed. Please install cloudflared first."
}

# Ensure SkillCraft local services (Mailpit + Backend + Frontend) are running first
& (Join-Path $rootDir "start-skillcraft.ps1")

Write-Host ""
Write-Host "====================================================" -ForegroundColor Magenta
Write-Host "   Opening Public Cloudflare Quick Tunnel..." -ForegroundColor Yellow
Write-Host "   Keep this window OPEN while friends are testing!" -ForegroundColor White
Write-Host "   Press Ctrl+C or close window to stop sharing." -ForegroundColor Gray
Write-Host "====================================================" -ForegroundColor Magenta
Write-Host ""

& $cfExe tunnel --url http://127.0.0.1:5173
