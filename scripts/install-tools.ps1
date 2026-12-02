<#
  One-time setup of QueueFlow's local infrastructure (no admin rights, no Docker, nothing installed system-wide):

    .tools\mysql        portable MySQL 8.4 server   -> 127.0.0.1:3307
    .tools\mysql-data   QueueFlow's database files
    .tools\mailpit      Mailpit local mail catcher  -> SMTP 127.0.0.1:1026, inbox http://localhost:8026

  Ports differ from the usual 3306/1025/8025 so QueueFlow can run next to other local projects.

  Usage:  .\scripts\install-tools.ps1
  Then:   .\scripts\dev-services.ps1 start
#>
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'   # Invoke-WebRequest is very slow with the progress bar

$MysqlVersion = '8.4.13'
$MysqlPort = 3307
$DbName = 'queueflow'
$DbUser = 'queueflow'
$DbPassword = 'queueflow'

$root = Split-Path -Parent $PSScriptRoot
$tools = Join-Path $root '.tools'
$downloads = Join-Path $tools 'downloads'
$mysqlDir = Join-Path $tools 'mysql'
$dataDir = Join-Path $tools 'mysql-data'
$logDir = Join-Path $tools 'logs'
$mailpitDir = Join-Path $tools 'mailpit'
$myIni = Join-Path $tools 'my.ini'
New-Item -ItemType Directory -Force $tools, $downloads, $logDir, $mailpitDir | Out-Null

function Get-File($url, $target) {
    if (Test-Path $target) { Write-Host "  already downloaded: $(Split-Path -Leaf $target)"; return }
    Write-Host "  downloading $url"
    Invoke-WebRequest -Uri $url -OutFile "$target.part" -UseBasicParsing
    Move-Item "$target.part" $target
}

# ---------------------------------------------------------------- MySQL binaries
Write-Host '[1/4] MySQL server' -ForegroundColor Cyan
if (-not (Test-Path (Join-Path $mysqlDir 'bin\mysqld.exe'))) {
    $zip = Join-Path $downloads "mysql-$MysqlVersion-winx64.zip"
    Get-File "https://cdn.mysql.com/Downloads/MySQL-8.4/mysql-$MysqlVersion-winx64.zip" $zip
    Write-Host '  extracting (this takes a minute)...'
    $tmp = Join-Path $tools 'mysql-extract'
    if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
    Expand-Archive $zip -DestinationPath $tmp
    Move-Item (Join-Path $tmp "mysql-$MysqlVersion-winx64") $mysqlDir
    Remove-Item -Recurse -Force $tmp
} else {
    Write-Host '  already installed'
}

# ---------------------------------------------------------------- my.ini
$fwd = { param($p) $p -replace '\\', '/' }
@"
[mysqld]
basedir=$(& $fwd $mysqlDir)
datadir=$(& $fwd $dataDir)
port=$MysqlPort
bind-address=127.0.0.1
mysqlx=OFF
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
log-error=$(& $fwd (Join-Path $logDir 'mysql.err'))
pid-file=$(& $fwd (Join-Path $logDir 'mysql.pid'))
max_connections=100

[client]
port=$MysqlPort
host=127.0.0.1
"@ | Set-Content -Path $myIni -Encoding ascii

# ---------------------------------------------------------------- database initialisation
Write-Host '[2/4] Database' -ForegroundColor Cyan
$mysqld = Join-Path $mysqlDir 'bin\mysqld.exe'
$mysql = Join-Path $mysqlDir 'bin\mysql.exe'
$mysqladmin = Join-Path $mysqlDir 'bin\mysqladmin.exe'
if (-not (Test-Path (Join-Path $dataDir 'mysql'))) {
    # a previous, interrupted initialisation leaves a partial folder; mysqld requires an empty one
    if (Test-Path $dataDir) { Remove-Item -Recurse -Force $dataDir }
    Write-Host '  initialising data directory...'
    # MySQL logs progress to stderr; Windows PowerShell would treat that as an error, so relax it here
    $ErrorActionPreference = 'Continue'
    & $mysqld "--defaults-file=$myIni" --initialize-insecure 2>&1 | Out-Null
    if (-not (Test-Path (Join-Path $dataDir 'mysql'))) { throw "MySQL initialisation failed - see $logDir\mysql.err" }

    Write-Host '  starting temporarily to create the QueueFlow database and user...'
    $proc = Start-Process -FilePath $mysqld -ArgumentList "--defaults-file=`"$myIni`"" -WindowStyle Hidden -PassThru
    $ready = $false
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Seconds 1
        & $mysqladmin --port=$MysqlPort --host=127.0.0.1 -u root ping 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
    }
    if (-not $ready) { Stop-Process -Id $proc.Id -Force; throw "MySQL did not start - see $logDir\mysql.err" }

    $sql = @"
CREATE DATABASE IF NOT EXISTS $DbName CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '$DbUser'@'localhost' IDENTIFIED BY '$DbPassword';
CREATE USER IF NOT EXISTS '$DbUser'@'127.0.0.1' IDENTIFIED BY '$DbPassword';
GRANT ALL PRIVILEGES ON $DbName.* TO '$DbUser'@'localhost';
GRANT ALL PRIVILEGES ON $DbName.* TO '$DbUser'@'127.0.0.1';
FLUSH PRIVILEGES;
"@
    $sql | & $mysql --port=$MysqlPort --host=127.0.0.1 -u root
    if ($LASTEXITCODE -ne 0) { throw 'Creating database/user failed' }
    & $mysqladmin --port=$MysqlPort --host=127.0.0.1 -u root shutdown 2>$null | Out-Null
    Start-Sleep -Seconds 2
    $ErrorActionPreference = 'Stop'
    Write-Host "  database '$DbName' and user '$DbUser' created"
} else {
    Write-Host '  data directory already initialised'
}

# ---------------------------------------------------------------- Mailpit
Write-Host '[3/4] Mailpit (local email inbox)' -ForegroundColor Cyan
if (-not (Test-Path (Join-Path $mailpitDir 'mailpit.exe'))) {
    $zip = Join-Path $downloads 'mailpit-windows-amd64.zip'
    Get-File 'https://github.com/axllent/mailpit/releases/latest/download/mailpit-windows-amd64.zip' $zip
    Expand-Archive $zip -DestinationPath $mailpitDir -Force
} else {
    Write-Host '  already installed'
}

Write-Host '[4/4] Done' -ForegroundColor Green
Write-Host @"

  MySQL   : 127.0.0.1:$MysqlPort  database=$DbName  user=$DbUser  password=$DbPassword
            (root has no password and only listens on 127.0.0.1)
  Mailpit : SMTP 127.0.0.1:1026, inbox http://localhost:8026

  Next:  .\scripts\dev-services.ps1 start
"@
