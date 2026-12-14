$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

$python = Join-Path $PSScriptRoot ".venv\Scripts\python.exe"
if (-not (Test-Path $python)) { throw "Run .\install.ps1 first." }
if (-not (Test-Path ".env")) { throw ".env missing. Run .\install.ps1." }

$line = Get-Content ".env" | Where-Object { $_ -match '^JARVIS_API_TOKEN=' } | Select-Object -First 1
if (-not $line) { throw "JARVIS_API_TOKEN missing." }
$token = $line.Substring("JARVIS_API_TOKEN=".Length).Trim().Trim('"').Trim("'")
if ([string]::IsNullOrWhiteSpace($token) -or $token -eq "GENERATED_BY_INSTALLER") {
  throw "Invalid API token. Run .\install.ps1."
}

# Resolve the PC's actual Tailscale MagicDNS name from Tailscale itself.
$tailscaleExe = (Get-Command tailscale.exe -ErrorAction SilentlyContinue).Source
if (-not $tailscaleExe -and (Test-Path "$env:ProgramFiles\Tailscale\tailscale.exe")) {
  $tailscaleExe = "$env:ProgramFiles\Tailscale\tailscale.exe"
}
if (-not $tailscaleExe) { throw "tailscale.exe not found. Install Tailscale and sign in." }

$tsState = (& $tailscaleExe status --json | ConvertFrom-Json)
$magicDns = [string]$tsState.Self.DNSName
$magicDns = $magicDns.Trim().TrimEnd(".")
$tsIp = (& $tailscaleExe ip -4 2>$null | Select-Object -First 1)
if ([string]::IsNullOrWhiteSpace($magicDns) -and [string]::IsNullOrWhiteSpace($tsIp)) {
  throw "Tailscale is not connected. Start Tailscale and sign in."
}

# Prefer the exact running MT5 terminal path so the Python bridge attaches to the same install.
$terminal = Get-CimInstance Win32_Process -Filter "Name = 'terminal64.exe'" -ErrorAction SilentlyContinue |
  Where-Object { $_.ExecutablePath } | Select-Object -First 1
if ($terminal -and $terminal.ExecutablePath) {
  $env:MT5_PATH = $terminal.ExecutablePath
  Write-Host ("MT5 terminal:    {0}" -f $terminal.ExecutablePath)
} else {
  Write-Warning "terminal64.exe was not found by process inspection. MT5 Python will use its default terminal discovery; keep MT5 open."
}

$port = 8000
$connectHost = if (-not [string]::IsNullOrWhiteSpace($magicDns)) { $magicDns } else { $tsIp }
Write-Host ""
Write-Host "JARVIS WINDOWS MT5 BRIDGE" -ForegroundColor Cyan
Write-Host "------------------------------------------------"
Write-Host "Status:          STARTING"
Write-Host ("Local URL:       http://127.0.0.1:{0}" -f $port)
if ($magicDns) {
  Write-Host ("PC MagicDNS:     {0}" -f $magicDns) -ForegroundColor Green
  Write-Host ("Android URL:     http://{0}:{1}" -f $magicDns, $port) -ForegroundColor Green
}
if ($tsIp) { Write-Host ("Tailscale IPv4:  {0}" -f $tsIp) }
Write-Host ("Health Check:    http://{0}:{1}/health" -f $connectHost, $port)
Write-Host ("API Status:      http://{0}:{1}/api/v1/bridge/status" -f $connectHost, $port)
Write-Host ("Bearer Token:    {0}" -f $token) -ForegroundColor Yellow
Write-Host "------------------------------------------------"
Write-Host "Use the Android URL above in Jarvis Settings. Keep this window open."
Write-Host "Token is secret. Do not send it to anyone."
Write-Host ""

& $python -m uvicorn main:app --host 0.0.0.0 --port $port --workers 1
