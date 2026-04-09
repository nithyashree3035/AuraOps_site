# AuraOps - Start All Services
# Usage: .\start.ps1

Write-Host ""
Write-Host "  ╔══════════════════════════════════╗" -ForegroundColor Cyan
Write-Host "  ║      AuraOps - Starting Up...    ║" -ForegroundColor Cyan
Write-Host "  ╚══════════════════════════════════╝" -ForegroundColor Cyan
Write-Host ""

$rootDir     = $PSScriptRoot
$frontendDir = Join-Path $rootDir "frontend"

# ── Kill any leftovers ──────────────────────────────────
Write-Host "[*] Stopping existing node/java processes..." -ForegroundColor Yellow
Get-Process | Where-Object { $_.ProcessName -match "^(java|node)$" } | Stop-Process -Force -ErrorAction SilentlyContinue
Start-Sleep -Milliseconds 800

# ── Check Java ──────────────────────────────────────────
$javaCmd = Get-Command java -ErrorAction SilentlyContinue
$javaOk = $null -ne $javaCmd
if ($javaOk) {
    Write-Host "[✓] Java found" -ForegroundColor Green
} else {
    Write-Host ""
    Write-Host "  ⚠️  Java NOT found on this machine." -ForegroundColor Red
    Write-Host "  ➡  Download Java 21 from: https://adoptium.net/" -ForegroundColor Yellow
    Write-Host "  ➡  After installing, restart this terminal and re-run start.ps1" -ForegroundColor Yellow
    Write-Host ""
    Write-Host "  Starting FRONTEND ONLY for now..." -ForegroundColor Cyan
    Write-Host ""
}

# ── Start Backend (only if Java is present) ─────────────
$backend = $null
if ($javaOk) {
    Write-Host "[1] Starting Spring Boot backend (port 8080)..." -ForegroundColor Blue
    $backend = Start-Process "cmd.exe" `
        -ArgumentList "/c title AuraOps-BACKEND && mvnw.cmd spring-boot:run" `
        -WorkingDirectory $rootDir `
        -PassThru
    Start-Sleep -Milliseconds 500
} else {
    Write-Host "[1] Backend SKIPPED (Java not installed)" -ForegroundColor DarkGray
}

# ── Start Frontend ──────────────────────────────────────
Write-Host "[2] Starting Vite frontend (port 3000)..." -ForegroundColor Magenta
$frontend = Start-Process "cmd.exe" `
    -ArgumentList "/c title AuraOps-FRONTEND && npm run dev" `
    -WorkingDirectory $frontendDir `
    -PassThru

Write-Host ""
Write-Host "  ─────────────────────────────────────" -ForegroundColor DarkGray
if ($javaOk) {
    Write-Host "  ✅ Backend  → http://localhost:8080" -ForegroundColor Blue
}
Write-Host "  ✅ Frontend → http://localhost:3000" -ForegroundColor Magenta
Write-Host "  ─────────────────────────────────────" -ForegroundColor DarkGray
Write-Host ""
Write-Host "  Press Ctrl+C to stop all services." -ForegroundColor DarkGray
Write-Host ""

# ── Wait and cleanup on exit ────────────────────────────
try {
    Wait-Process -Id $frontend.Id -ErrorAction SilentlyContinue
    if ($backend) { Wait-Process -Id $backend.Id -ErrorAction SilentlyContinue }
} finally {
    Write-Host "`n[*] Shutting down all services..." -ForegroundColor Yellow
    if ($frontend) { Stop-Process -Id $frontend.Id -Force -ErrorAction SilentlyContinue }
    if ($backend)  { Stop-Process -Id $backend.Id  -Force -ErrorAction SilentlyContinue }
    Get-Process | Where-Object { $_.ProcessName -match "^(java|node)$" } | Stop-Process -Force -ErrorAction SilentlyContinue
    Write-Host "[✓] All stopped." -ForegroundColor Cyan
}
