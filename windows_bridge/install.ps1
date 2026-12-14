$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot
if (-not (Get-Command py -ErrorAction SilentlyContinue)) { throw "Python launcher not found. Install 64-bit Python 3.12." }
if (-not (Test-Path ".venv\Scripts\python.exe")) { py -3.12 -m venv .venv }
& ".venv\Scripts\python.exe" -m pip install --upgrade pip
& ".venv\Scripts\python.exe" -m pip install -r requirements.txt
if (-not (Test-Path ".env")) {
  $token = & ".venv\Scripts\python.exe" -c "import secrets; print(secrets.token_urlsafe(48))"
  $template = Get-Content ".env.example" -Raw
  $template = $template.Replace("JARVIS_API_TOKEN=GENERATED_BY_INSTALLER", "JARVIS_API_TOKEN=$token")
  Set-Content -Path ".env" -Value $template -Encoding ascii
  Write-Host "Created .env with a random API token." -ForegroundColor Green
} else { Write-Host "Existing .env preserved." -ForegroundColor Yellow }
Write-Host "Install complete. Start MT5 + Tailscale, then run .\start.ps1."
