<#
  Starts the QueueFlow web UI on http://localhost:5173 (proxies /api and /ws to the backend on :8080).
#>
$ErrorActionPreference = 'Stop'
Set-Location (Join-Path $PSScriptRoot 'frontend')
if (-not (Test-Path 'node_modules')) {
    Write-Host 'Installing frontend dependencies (first run)...' -ForegroundColor Cyan
    npm install
}
npm run dev
