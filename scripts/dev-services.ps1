<#
  Starts/stops QueueFlow's local infrastructure installed by install-tools.ps1.

    .\scripts\dev-services.ps1 start    # MySQL (3307) + Mailpit (SMTP 1026, inbox http://localhost:8026)
    .\scripts\dev-services.ps1 stop
    .\scripts\dev-services.ps1 status
#>
param([ValidateSet('start', 'stop', 'status')][string]$Action = 'status')

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$tools = Join-Path $root '.tools'
$myIni = Join-Path $tools 'my.ini'
$mysqld = Join-Path $tools 'mysql\bin\mysqld.exe'
$mysqladmin = Join-Path $tools 'mysql\bin\mysqladmin.exe'
$mailpit = Join-Path $tools 'mailpit\mailpit.exe'
$mailpitData = Join-Path $tools 'mailpit-data'
$MysqlPort = 3307
$SmtpPort = 1026
$MailUiPort = 8026

function Test-Port($port) {
    $c = New-Object System.Net.Sockets.TcpClient
    try { $c.Connect('127.0.0.1', $port); return $true } catch { return $false } finally { $c.Close() }
}

function Wait-Port($port, $seconds) {
    for ($i = 0; $i -lt $seconds; $i++) { if (Test-Port $port) { return $true }; Start-Sleep -Seconds 1 }
    return $false
}

if (-not (Test-Path $mysqld) -or -not (Test-Path $mailpit)) {
    throw 'Tools are not installed yet. Run .\scripts\install-tools.ps1 first.'
}

switch ($Action) {
    'start' {
        if (Test-Port $MysqlPort) {
            Write-Host "MySQL   already running on $MysqlPort"
        } else {
            Start-Process -FilePath $mysqld -ArgumentList "--defaults-file=`"$myIni`"" -WindowStyle Hidden | Out-Null
            if (Wait-Port $MysqlPort 60) { Write-Host "MySQL   started on 127.0.0.1:$MysqlPort" -ForegroundColor Green }
            else { throw "MySQL did not start - see $tools\logs\mysql.err" }
        }
        if (Test-Port $SmtpPort) {
            Write-Host "Mailpit already running (SMTP $SmtpPort)"
        } else {
            New-Item -ItemType Directory -Force $mailpitData | Out-Null
            $mailArgs = @('--smtp', "127.0.0.1:$SmtpPort", '--listen', "127.0.0.1:$MailUiPort",
                      '--database', (Join-Path $mailpitData 'mailpit.db'))
            Start-Process -FilePath $mailpit -ArgumentList $mailArgs -WindowStyle Hidden | Out-Null
            if (Wait-Port $SmtpPort 20) { Write-Host "Mailpit started - inbox http://localhost:$MailUiPort" -ForegroundColor Green }
            else { throw 'Mailpit did not start' }
        }
    }
    'stop' {
        $ErrorActionPreference = 'Continue'
        if (Test-Port $MysqlPort) {
            & $mysqladmin --port=$MysqlPort --host=127.0.0.1 -u root shutdown 2>$null | Out-Null
            Write-Host 'MySQL   stopped'
        } else { Write-Host 'MySQL   not running' }
        $mp = Get-Process -Name mailpit -ErrorAction SilentlyContinue | Where-Object { $_.Path -eq $mailpit }
        if ($mp) { $mp | Stop-Process -Force; Write-Host 'Mailpit stopped' } else { Write-Host 'Mailpit not running' }
    }
    'status' {
        $m = if (Test-Port $MysqlPort) { "running on 127.0.0.1:$MysqlPort" } else { 'stopped' }
        $s = if (Test-Port $SmtpPort) { "running - SMTP $SmtpPort, inbox http://localhost:$MailUiPort" } else { 'stopped' }
        Write-Host "MySQL   : $m"
        Write-Host "Mailpit : $s"
    }
}
