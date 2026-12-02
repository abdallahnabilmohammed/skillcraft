$ErrorActionPreference = "Stop"

$rootDir = $PSScriptRoot
$logsDir = Join-Path $rootDir ".logs"
if (-not (Test-Path $logsDir)) {
    New-Item -ItemType Directory -Path $logsDir -Force | Out-Null
}

$env:Path = [Environment]::GetEnvironmentVariable("Path", "User") + ";" + [Environment]::GetEnvironmentVariable("Path", "Machine")

$cfCmd = Get-Command cloudflared -ErrorAction SilentlyContinue
$cfExe = if ($cfCmd) {
    $cfCmd.Source
} elseif (Test-Path "$env:LOCALAPPDATA\Programs\cloudflared\cloudflared.exe") {
    "$env:LOCALAPPDATA\Programs\cloudflared\cloudflared.exe"
} else {
    throw "cloudflared is not installed. Please install cloudflared first."
}

# 1. Permit Cloudflare quick-tunnel hostnames on Vite dev server (DNS rebinding safe allowlist)
$env:VITE_ALLOWED_HOSTS = ".trycloudflare.com"
$existingVite = Get-NetTCPConnection -LocalPort 5173 -State Listen -ErrorAction SilentlyContinue
foreach ($conn in $existingVite) {
    if ($conn.OwningProcess -gt 0) {
        Stop-Process -Id $conn.OwningProcess -Force -ErrorAction SilentlyContinue
    }
}
if ($existingVite) {
    Start-Sleep -Milliseconds 300
}

# Ensure SkillCraft local services (Mailpit + Backend + Frontend) are running silently in background
& (Join-Path $rootDir "start-skillcraft.ps1") -NoBrowser

# 2. Stop any previous/stale cloudflared tunnel so we always get a fresh active URL
Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
Start-Sleep -Milliseconds 400

$cfOutLog = Join-Path $logsDir "cloudflared.out.log"
$cfErrLog = Join-Path $logsDir "cloudflared.err.log"
$urlFile  = Join-Path $logsDir "tunnel-url.txt"

Write-Host ""
Write-Host "Opening Public Cloudflare Quick Tunnel in background..." -ForegroundColor Yellow

$tunnelUrl = $null
$rateLimited = $false
$maxAttempts = 3

for ($attempt = 1; $attempt -le $maxAttempts; $attempt++) {
    Get-Process cloudflared -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue
    Remove-Item $cfOutLog, $cfErrLog, $urlFile -Force -ErrorAction SilentlyContinue

    Start-Process -FilePath $cfExe `
        -ArgumentList @("tunnel", "--url", "http://127.0.0.1:5173") `
        -WindowStyle Hidden `
        -RedirectStandardOutput $cfOutLog `
        -RedirectStandardError $cfErrLog | Out-Null

    $rateLimited = $false
    for ($i = 0; $i -lt 45; $i++) {
        foreach ($logFile in @($cfErrLog, $cfOutLog)) {
            if (Test-Path $logFile) {
                $content = Get-Content -Path $logFile -Raw -ErrorAction SilentlyContinue
                if ($content -match "https://[a-z0-9-]+\.trycloudflare\.com") {
                    $tunnelUrl = $Matches[0]
                    break
                }
                if ($content -match "status 429|Too Many Requests") {
                    $rateLimited = $true
                    break
                }
            }
        }
        if ($tunnelUrl -or $rateLimited) { break }
        Start-Sleep -Milliseconds 500
    }

    if ($tunnelUrl) { break }
    if ($rateLimited -and $attempt -lt $maxAttempts) {
        Write-Host "[WARN] Cloudflare Quick Tunnel returned HTTP 429 (rate limited). Retrying in 5s ($attempt/$maxAttempts)..." -ForegroundColor Yellow
        Start-Sleep -Seconds 5
    }
}

if (-not $tunnelUrl) {
    if ($rateLimited) {
        throw "Cloudflare Quick Tunnel is temporarily rate-limiting requests (HTTP 429 from trycloudflare.com). Wait 1-2 minutes and retry, or use a named Cloudflare tunnel / ngrok."
    }
    throw "Cloudflare Tunnel did not produce a URL in time. Check .logs\cloudflared.err.log"
}

# Wait briefly for edge tunnel registration
for ($i = 0; $i -lt 20; $i++) {
    $content = Get-Content -Path $cfErrLog -Raw -ErrorAction SilentlyContinue
    if ($content -match "Registered tunnel connection") {
        break
    }
    Start-Sleep -Milliseconds 500
}

# Save URL & copy to clipboard
Set-Content -Path $urlFile -Value $tunnelUrl -Encoding UTF8
try {
    Set-Clipboard -Value $tunnelUrl
    $copied = $true
} catch {
    $copied = $false
}

Write-Host ""
Write-Host "============================================================" -ForegroundColor Magenta
Write-Host "   PUBLIC SKILLCRAFT LINK IS LIVE (RUNNING IN BACKGROUND)" -ForegroundColor Yellow
Write-Host "============================================================" -ForegroundColor Magenta
Write-Host ""
Write-Host "  Share URL:     $tunnelUrl" -ForegroundColor Green
if ($copied) {
    Write-Host "  Clipboard:     Copied automatically! (Just press Ctrl+V)" -ForegroundColor Cyan
}
Write-Host "  Saved In:      .logs\tunnel-url.txt" -ForegroundColor Gray
Write-Host "  Mailpit Inbox: http://localhost:8025" -ForegroundColor White
Write-Host ""
Write-Host "  You can safely CLOSE this window now." -ForegroundColor White
Write-Host "  All services & tunnel keep running in the background." -ForegroundColor White
Write-Host "  To stop everything later, run: stop-skillcraft.bat" -ForegroundColor Gray
Write-Host "============================================================" -ForegroundColor Magenta
