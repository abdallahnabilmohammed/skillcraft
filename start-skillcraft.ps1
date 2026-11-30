param(
    [switch]$NoBrowser
)

$ErrorActionPreference = "Stop"

$rootDir = $PSScriptRoot
$backendDir = Join-Path $rootDir "backend"
$frontendDir = Join-Path $rootDir "frontend"
$logsDir = Join-Path $rootDir ".logs"
if (-not (Test-Path $logsDir)) {
    New-Item -ItemType Directory -Path $logsDir -Force | Out-Null
}

# Load User environment variables (JAVA_HOME = JDK 21 LTS, SKILLCRAFT_* DB/JWT/Admin vars)
$userJavaHome = [Environment]::GetEnvironmentVariable("JAVA_HOME", "User")
if (-not $userJavaHome) {
    throw "JAVA_HOME User environment variable is not set. Please configure JDK 21 LTS."
}
$env:JAVA_HOME = $userJavaHome.TrimEnd('\')
$env:Path = "$env:JAVA_HOME\bin;C:\Program Files\nodejs;" + [Environment]::GetEnvironmentVariable("Path", "User") + ";" + [Environment]::GetEnvironmentVariable("Path", "Machine")

foreach ($var in @(
    "SKILLCRAFT_DB_URL",
    "SKILLCRAFT_DB_USERNAME",
    "SKILLCRAFT_DB_PASSWORD",
    "SKILLCRAFT_JWT_SECRET",
    "SKILLCRAFT_ADMIN_EMAIL",
    "SKILLCRAFT_ADMIN_NAME",
    "SKILLCRAFT_ADMIN_PASSWORD"
)) {
    $val = [Environment]::GetEnvironmentVariable($var, "User")
    if ($val) {
        [Environment]::SetEnvironmentVariable($var, $val, "Process")
    }
}

function Test-PortListening {
    param([int]$Port)
    try {
        $client = New-Object System.Net.Sockets.TcpClient
        $async = $client.BeginConnect("127.0.0.1", $Port, $null, $null)
        $connected = $async.AsyncWaitHandle.WaitOne(250, $false)
        if ($connected) {
            $client.EndConnect($async)
            $client.Close()
            return $true
        }
        $client.Close()
        return $false
    } catch {
        return $false
    }
}

Write-Host "====================================================" -ForegroundColor Cyan
Write-Host "   SkillCraft - Starting Background Stack" -ForegroundColor Yellow
Write-Host "====================================================" -ForegroundColor Cyan

# Check SQL Server port 1435
if (-not (Test-PortListening -Port 1435)) {
    Write-Host "[WARN] SQL Server does not appear to be listening on port 1435." -ForegroundColor Red
    Write-Host "       Make sure Windows Service 'SQL Server (MSSQLSERVER02)' is running." -ForegroundColor Yellow
}

# 1. Start Mailpit silently in background (SMTP :1025, Web UI :8025)
if (Test-PortListening -Port 8025) {
    Write-Host "[OK] Mailpit is already running in background (http://localhost:8025)" -ForegroundColor Green
} else {
    $mailpitCmd = Get-Command mailpit -ErrorAction SilentlyContinue
    $mailpitExe = if ($mailpitCmd) {
        $mailpitCmd.Source
    } elseif (Test-Path "$env:LOCALAPPDATA\Programs\mailpit\mailpit.exe") {
        "$env:LOCALAPPDATA\Programs\mailpit\mailpit.exe"
    } else {
        throw "mailpit.exe not found. Please install Mailpit."
    }
    Write-Host "[1/3] Starting Mailpit in background (http://localhost:8025)..." -ForegroundColor White
    Start-Process -FilePath $mailpitExe `
        -ArgumentList @("--smtp", "127.0.0.1:1025", "--listen", "127.0.0.1:8025") `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logsDir "mailpit.out.log") `
        -RedirectStandardError (Join-Path $logsDir "mailpit.err.log") | Out-Null
}

# 2. Start Backend silently in background (Spring Boot on JDK 21, Port 8080)
$jarRelative = "target\skillcraft-backend-0.1.0-SNAPSHOT.jar"
$jarFull = Join-Path $backendDir $jarRelative
if (-not (Test-Path $jarFull)) {
    Write-Host "[INFO] Backend JAR not found. Building with Maven (mvn package -DskipTests)..." -ForegroundColor Yellow
    Push-Location $backendDir
    try {
        & mvn package -DskipTests
        if ($LASTEXITCODE -ne 0) { throw "Maven package failed." }
    } finally {
        Pop-Location
    }
}

if (Test-PortListening -Port 8080) {
    Write-Host "[OK] SkillCraft Backend is already running in background (http://localhost:8080)" -ForegroundColor Green
} else {
    Write-Host "[2/3] Starting SkillCraft Backend in background (JDK 21, http://localhost:8080)..." -ForegroundColor White
    Start-Process -FilePath "$env:JAVA_HOME\bin\java.exe" `
        -WorkingDirectory $backendDir `
        -ArgumentList @("-jar", $jarRelative) `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logsDir "backend.out.log") `
        -RedirectStandardError (Join-Path $logsDir "backend.err.log") | Out-Null
}

# 3. Start Frontend silently in background (Vite Dev Server on Port 5173)
if (Test-PortListening -Port 5173) {
    Write-Host "[OK] SkillCraft Frontend is already running in background (http://localhost:5173)" -ForegroundColor Green
} else {
    $nodeExe = "C:\Program Files\nodejs\node.exe"
    $viteBin = Join-Path $frontendDir "node_modules\vite\bin\vite.js"
    if (-not (Test-Path $nodeExe)) {
        $nodeCmd = Get-Command node -ErrorAction SilentlyContinue
        if ($nodeCmd) { $nodeExe = $nodeCmd.Source } else { throw "node.exe not found." }
    }
    if (-not (Test-Path $viteBin)) {
        throw "Vite not found in frontend\node_modules. Run 'npm install' in frontend first."
    }
    Write-Host "[3/3] Starting SkillCraft Frontend in background (http://localhost:5173)..." -ForegroundColor White
    Start-Process -FilePath $nodeExe `
        -WorkingDirectory $frontendDir `
        -ArgumentList @("node_modules\vite\bin\vite.js") `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $logsDir "frontend.out.log") `
        -RedirectStandardError (Join-Path $logsDir "frontend.err.log") | Out-Null
}

# Wait for Backend health check & Frontend port
Write-Host ""
Write-Host "Waiting for Backend & Frontend to become ready..." -ForegroundColor Cyan
$backendUp = $false
for ($i = 0; $i -lt 50; $i++) {
    try {
        $health = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/v1/health" -TimeoutSec 2 -UseBasicParsing
        if ($health.status -eq "UP") {
            $backendUp = $true
            break
        }
    } catch {}
    Start-Sleep -Seconds 1
}

$frontendUp = $false
for ($i = 0; $i -lt 20; $i++) {
    if (Test-PortListening -Port 5173) {
        $frontendUp = $true
        break
    }
    Start-Sleep -Milliseconds 500
}

$lanIp = (Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias "Wi-Fi*","Ethernet*" -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike "169.254.*" -and $_.IPAddress -ne "127.0.0.1" } |
    Select-Object -First 1 -ExpandProperty IPAddress)

Write-Host ""
Write-Host "====================================================" -ForegroundColor Green
Write-Host "   SkillCraft is RUNNING IN BACKGROUND!" -ForegroundColor Green
Write-Host "====================================================" -ForegroundColor Green
Write-Host "  Frontend (Local):  http://localhost:5173" -ForegroundColor White
if ($lanIp) {
    Write-Host "  Frontend (Wi-Fi):  http://${lanIp}:5173" -ForegroundColor White
}
Write-Host "  Backend Swagger:   http://localhost:8080/swagger-ui/index.html" -ForegroundColor White
Write-Host "  Mailpit Emails:    http://localhost:8025" -ForegroundColor White
Write-Host "  Logs Folder:       .logs\" -ForegroundColor Gray
Write-Host "  Stop Everything:   Run stop-skillcraft.bat" -ForegroundColor Gray
Write-Host "====================================================" -ForegroundColor Green

if (-not $backendUp) {
    Write-Host "[WARN] Backend did not report UP yet. Check .logs\backend.out.log and .logs\backend.err.log" -ForegroundColor Yellow
}
if (-not $frontendUp) {
    Write-Host "[WARN] Frontend port 5173 did not open yet. Check .logs\frontend.err.log" -ForegroundColor Yellow
}

if ($backendUp -and $frontendUp -and (-not $NoBrowser)) {
    Start-Process "http://localhost:5173"
}
