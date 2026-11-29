$ErrorActionPreference = "Stop"

$rootDir = $PSScriptRoot
$backendDir = Join-Path $rootDir "backend"
$frontendDir = Join-Path $rootDir "frontend"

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
Write-Host "   SkillCraft - Starting Local Stack" -ForegroundColor Yellow
Write-Host "====================================================" -ForegroundColor Cyan

# Check SQL Server port 1435
if (-not (Test-PortListening -Port 1435)) {
    Write-Host "[WARN] SQL Server does not appear to be listening on port 1435." -ForegroundColor Red
    Write-Host "       Make sure Windows Service 'SQL Server (MSSQLSERVER02)' is running." -ForegroundColor Yellow
}

# 1. Start Mailpit (SMTP :1025, Web UI :8025)
if (Test-PortListening -Port 8025) {
    Write-Host "[OK] Mailpit is already running on http://localhost:8025" -ForegroundColor Green
} else {
    Write-Host "[1/3] Starting Mailpit (http://localhost:8025)..." -ForegroundColor White
    Start-Process -FilePath "powershell.exe" -ArgumentList @(
        "-NoExit", "-Command",
        "`$Host.UI.RawUI.WindowTitle = 'SkillCraft - Mailpit (Port 8025)'; " +
        "`$env:Path = [Environment]::GetEnvironmentVariable('Path','User') + ';' + [Environment]::GetEnvironmentVariable('Path','Machine'); " +
        "mailpit --smtp 127.0.0.1:1025 --listen 127.0.0.1:8025"
    )
}

# 2. Start Backend (Spring Boot on JDK 21, Port 8080)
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
    Write-Host "[OK] SkillCraft Backend is already running on http://localhost:8080" -ForegroundColor Green
} else {
    Write-Host "[2/3] Starting SkillCraft Backend (JDK 21, http://localhost:8080)..." -ForegroundColor White
    $backendCmd = "`$Host.UI.RawUI.WindowTitle = 'SkillCraft - Backend (Port 8080)'; " +
        "`$env:JAVA_HOME = [Environment]::GetEnvironmentVariable('JAVA_HOME','User').TrimEnd('\'); " +
        "foreach (`$v in @('SKILLCRAFT_DB_URL','SKILLCRAFT_DB_USERNAME','SKILLCRAFT_DB_PASSWORD','SKILLCRAFT_JWT_SECRET','SKILLCRAFT_ADMIN_EMAIL','SKILLCRAFT_ADMIN_NAME','SKILLCRAFT_ADMIN_PASSWORD')) { [Environment]::SetEnvironmentVariable(`$v, [Environment]::GetEnvironmentVariable(`$v,'User'), 'Process') }; " +
        "& `"`$env:JAVA_HOME\bin\java.exe`" -jar `"$jarRelative`""
    Start-Process -FilePath "powershell.exe" -WorkingDirectory $backendDir -ArgumentList @("-NoExit", "-Command", $backendCmd)
}

# 3. Start Frontend (Vite Dev Server on Port 5173)
if (Test-PortListening -Port 5173) {
    Write-Host "[OK] SkillCraft Frontend is already running on http://localhost:5173" -ForegroundColor Green
} else {
    Write-Host "[3/3] Starting SkillCraft Frontend (http://localhost:5173)..." -ForegroundColor White
    $frontendCmd = "`$Host.UI.RawUI.WindowTitle = 'SkillCraft - Frontend (Port 5173)'; " +
        "`$env:Path = 'C:\Program Files\nodejs;' + [Environment]::GetEnvironmentVariable('Path','User') + ';' + [Environment]::GetEnvironmentVariable('Path','Machine'); " +
        "& 'C:\Program Files\nodejs\npm.cmd' run dev"
    Start-Process -FilePath "powershell.exe" -WorkingDirectory $frontendDir -ArgumentList @("-NoExit", "-Command", $frontendCmd)
}

# Wait for Backend health check
Write-Host ""
Write-Host "Waiting for Backend & Frontend to become ready..." -ForegroundColor Cyan
$backendUp = $false
for ($i = 0; $i -lt 45; $i++) {
    try {
        $health = Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/v1/health" -TimeoutSec 2 -UseBasicParsing
        if ($health.status -eq "UP") {
            $backendUp = $true
            break
        }
    } catch {}
    Start-Sleep -Seconds 1
}

$lanIp = (Get-NetIPAddress -AddressFamily IPv4 -InterfaceAlias "Wi-Fi*","Ethernet*" -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike "169.254.*" -and $_.IPAddress -ne "127.0.0.1" } |
    Select-Object -First 1 -ExpandProperty IPAddress)

Write-Host ""
Write-Host "====================================================" -ForegroundColor Green
Write-Host "   SkillCraft is READY!" -ForegroundColor Green
Write-Host "====================================================" -ForegroundColor Green
Write-Host "  Frontend (Local):  http://localhost:5173" -ForegroundColor White
if ($lanIp) {
    Write-Host "  Frontend (Wi-Fi):  http://${lanIp}:5173" -ForegroundColor White
}
Write-Host "  Backend Swagger:   http://localhost:8080/swagger-ui/index.html" -ForegroundColor White
Write-Host "  Mailpit Emails:    http://localhost:8025" -ForegroundColor White
Write-Host "  Stop All Services: Run stop-skillcraft.bat" -ForegroundColor Gray
Write-Host "====================================================" -ForegroundColor Green

if ($backendUp) {
    Start-Process "http://localhost:5173"
} else {
    Write-Host "[WARN] Backend is still starting; check the 'SkillCraft - Backend' window." -ForegroundColor Yellow
}
