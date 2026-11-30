$rootDir = $PSScriptRoot
$stoppedAny = $false

foreach ($port in @(5173, 8080, 8025, 1025)) {
    $conns = Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue
    foreach ($c in $conns) {
        if ($c.OwningProcess -gt 0) {
            Stop-Process -Id $c.OwningProcess -Force -ErrorAction SilentlyContinue
            Write-Host "Stopped PID $($c.OwningProcess) on port $port" -ForegroundColor Yellow
            $stoppedAny = $true
        }
    }
}

foreach ($procName in @("cloudflared", "mailpit")) {
    $procs = Get-Process -Name $procName -ErrorAction SilentlyContinue
    foreach ($p in $procs) {
        Stop-Process -Id $p.Id -Force -ErrorAction SilentlyContinue
        Write-Host "Stopped $procName (PID $($p.Id))" -ForegroundColor Yellow
        $stoppedAny = $true
    }
}

$urlFile = Join-Path $rootDir ".logs\tunnel-url.txt"
if (Test-Path $urlFile) {
    Remove-Item -Path $urlFile -Force -ErrorAction SilentlyContinue
}

if ($stoppedAny) {
    Write-Host "All SkillCraft background services and tunnels stopped." -ForegroundColor Green
} else {
    Write-Host "No SkillCraft services were running." -ForegroundColor Cyan
}
