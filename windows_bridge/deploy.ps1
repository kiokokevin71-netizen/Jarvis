param(
  [string]$TargetPath = (Join-Path $env:USERPROFILE "Jarvis-Bridge-Deploy\Jarvis-feature-jarvis-windows-mt5-bridge\windows_bridge"),
  [switch]$InstallDependencies
)

$ErrorActionPreference = "Stop"
$SourcePath = (Resolve-Path $PSScriptRoot).Path
$TargetPath = [System.IO.Path]::GetFullPath($TargetPath)

if (-not (Test-Path (Join-Path $SourcePath "main.py"))) { throw "Source main.py not found. Run this script from the extracted windows_bridge folder." }
if (-not (Test-Path $TargetPath)) { New-Item -ItemType Directory -Path $TargetPath -Force | Out-Null }

$listener = Get-NetTCPConnection -LocalPort 8000 -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
if ($listener) {
  throw "Port 8000 is currently owned by PID $($listener.OwningProcess). Stop the running Jarvis bridge with Ctrl+C, then rerun deploy.ps1."
}

$files = @("main.py", "start.ps1", "install.ps1", "requirements.txt", "README.md", ".env.example", "deploy.ps1")
$stamp = Get-Date -Format "yyyyMMdd-HHmmss"
$backup = Join-Path $TargetPath "backup-$stamp"
New-Item -ItemType Directory -Path $backup -Force | Out-Null

foreach ($name in $files) {
  $source = Join-Path $SourcePath $name
  if (Test-Path $source) {
    $destination = Join-Path $TargetPath $name
    if (Test-Path $destination) { Copy-Item $destination (Join-Path $backup $name) -Force }
    Copy-Item $source $destination -Force
  }
}

# Deliberately do not overwrite .env, .venv, SQLite databases, logs, or user configuration.
$python = Join-Path $TargetPath ".venv\Scripts\python.exe"
if (-not (Test-Path $python)) {
  throw "Bridge files were updated, but the existing .venv was not found. Run .\install.ps1 from the target directory once."
}

Set-Location $TargetPath
& $python -m py_compile .\main.py
if ($LASTEXITCODE -ne 0) { throw "Bridge Python compilation failed. Backup is at $backup." }

if ($InstallDependencies) {
  & $python -m pip install -r .\requirements.txt
  if ($LASTEXITCODE -ne 0) { throw "Dependency installation failed. Backup is at $backup." }
}

Write-Host ""
Write-Host "JARVIS BRIDGE DEPLOYMENT COMPLETE" -ForegroundColor Green
Write-Host ("Updated files: {0}" -f ($files -join ", "))
Write-Host "Preserved: .env, .venv, databases, logs, and all unrelated files."
Write-Host ("Backup: {0}" -f $backup)
Write-Host "Next: run .\start.ps1 from this directory."
