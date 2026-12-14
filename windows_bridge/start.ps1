$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
$python = Join-Path $PSScriptRoot ".venv\Scripts\python.exe"
if (-not (Test-Path $python)) { throw "Run .\install.ps1 first." }
if (-not (Test-Path ".env")) { throw ".env missing. Run .\install.ps1." }
$line = Get-Content ".env" | Where-Object { $_ -match '^JARVIS_API_TOKEN=' } | Select-Object -First 1
if (-not $line) { throw "JARVIS_API_TOKEN missing." }
$token = $line.Substring("JARVIS_API_TOKEN=".Length).Trim()
if ([string]::IsNullOrWhiteSpace($token) -or $token -eq "GENERATED_BY_INSTALLER") { throw "Invalid API token. Re-run install." }
$tsIp = $null
$tailscaleExe = (Get-Command tailscale.exe -ErrorAction SilentlyContinue).Source
if (-not $tailscaleExe -and (Test-Path "$env:ProgramFiles\Tailscale\tailscale.exe")) {
  $tailscaleExe = "$env:ProgramFiles\Tailscale\tailscale.exe"
}
if ($tailscaleExe) { $tsIp = (& $tailscaleExe ip -4 2>$null | Select-Object -First 1) }
if ([string]::IsNullOrWhiteSpace($tsIp)) { throw "Tailscale IPv4 not found. Install/start Tailscale and sign in before starting." }
$port = 8000
Write-Host ""
Write-Host "JARVIS MT5 BRIDGE" -ForegroundColor Cyan
Write-Host "---------------------------------------------"
Write-Host "Status:          STARTING"
Write-Host ("Local URL:       http://127.0.0.1:{0}" -f $port)
Write-Host ("Tailscale URL:   http://{0}:{1}" -f $tsIp, $port) -ForegroundColor Green
Write-Host ("Bearer Token:    {0}" -f $token) -ForegroundColor Yellow
Write-Host ("Health Check:    http://{0}:{1}/health" -f $tsIp, $port)
Write-Host "---------------------------------------------"
Write-Host "Keep this token private. Press Ctrl+C to stop."
& $python -m uvicorn main:app --host 0.0.0.0 --port $port --workers 1
