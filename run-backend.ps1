<#
  Starts the QueueFlow backend (Spring Boot) on http://localhost:8080

  Usage:
    .\run-backend.ps1            # local portable MySQL (127.0.0.1:3307) + Mailpit, started automatically
    .\run-backend.ps1 -H2        # no MySQL needed: in-memory database, data lost on stop

  First time only:  .\scripts\install-tools.ps1   (downloads portable MySQL + Mailpit into .tools\)
  Override the database with DB_URL / DB_USERNAME / DB_PASSWORD environment variables if needed.
#>
param([switch]$H2)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

if ($H2) {
    Set-Location (Join-Path $root 'backend')
    Write-Host 'Starting QueueFlow backend with in-memory H2 database...' -ForegroundColor Cyan
    & .\mvnw.cmd spring-boot:run '-Dspring-boot.run.profiles=h2'
    return
}

if (-not $env:DB_URL) {
    if (-not (Test-Path (Join-Path $root '.tools\mysql\bin\mysqld.exe'))) {
        Write-Host 'Local MySQL is not installed yet. Run .\scripts\install-tools.ps1 first (one time),' -ForegroundColor Yellow
        Write-Host 'or start with .\run-backend.ps1 -H2 to use an in-memory database.' -ForegroundColor Yellow
        exit 1
    }
    & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $root 'scripts\dev-services.ps1') start
}

Set-Location (Join-Path $root 'backend')
Write-Host 'Starting QueueFlow backend (MySQL 127.0.0.1:3307, emails -> Mailpit http://localhost:8026)...' -ForegroundColor Cyan
& .\mvnw.cmd spring-boot:run
