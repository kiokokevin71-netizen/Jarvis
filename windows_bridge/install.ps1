$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
if (-not (Get-Command py -ErrorAction SilentlyContinue)) { throw "Python launcher not found. Install 64-bit Python 3.12." }
if (-not (Test-Path ".venv\Scripts\python.exe")) { py -3.12 -m venv .venv }
& ".venv\Scripts\python.exe" -m pip install --upgrade pip
& ".venv\Scripts\python.exe" -m pip install -r requirements.txt
# Restrict inbound TCP/8000 to Tailscale peer addresses. Run elevated for automatic rule creation.
$principal = New-Object Security.Principal.WindowsPrincipal([Security.Principal.WindowsIdentity]::GetCurrent())
$isAdmin = $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if ($isAdmin) {
  $ruleName = "Jarvis MT5 Bridge Tailscale"
  if (-not (Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue)) {
    New-NetFirewallRule -DisplayName $ruleName -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8000 -RemoteAddress "100.64.0.0/10" -Profile Any | Out-Null
  }
  Write-Host "Windows Firewall rule configured for Tailscale peers (100.64.0.0/10)." -ForegroundColor Green
} else {
  Write-Warning "Not running as Administrator. Add an inbound TCP 8000 firewall rule scoped to remote 100.64.0.0/10 before phone access."
}
if (-not (Test-Path ".env")) {
  $token = & ".venv\Scripts\python.exe" -c "import secrets; print(secrets.token_urlsafe(48))"
  $template = Get-Content ".env.example" -Raw
  $template = $template.Replace("JARVIS_API_TOKEN=GENERATED_BY_INSTALLER", "JARVIS_API_TOKEN=$token")
  Set-Content -Path ".env" -Value $template -Encoding ascii
  Write-Host "Created .env with a random API token." -ForegroundColor Green
} else { Write-Host "Existing .env preserved." -ForegroundColor Yellow }
Write-Host "Install complete. Start MT5 + Tailscale, then run .\start.ps1."
