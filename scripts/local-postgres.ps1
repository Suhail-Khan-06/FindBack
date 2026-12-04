<#
.SYNOPSIS
  Project-local PostgreSQL 17 for FindBack development (no system-wide install, no Docker).

.DESCRIPTION
  Downloads the official zonky "embedded-postgres-binaries" artifact (PostgreSQL 17 for Windows x64)
  from Maven Central into .tools/pgsql, initialises a data directory in .data/postgres and runs the
  server on port 5433 so it never collides with another PostgreSQL on the default port 5432.

  Usage:
    ./scripts/local-postgres.ps1 setup    # download binaries + initdb + create database (idempotent)
    ./scripts/local-postgres.ps1 start
    ./scripts/local-postgres.ps1 stop
    ./scripts/local-postgres.ps1 status
    ./scripts/local-postgres.ps1 reset    # stop, delete .data/postgres, set up again

  Credentials (local development only): user findback / password findback / database findback.
#>
param(
    [Parameter(Position = 0)]
    [ValidateSet('setup', 'start', 'stop', 'status', 'reset')]
    [string]$Command = 'status',
    [int]$Port = 5433
)

$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
$Tools = Join-Path $Root '.tools'
$PgHome = Join-Path $Tools 'pgsql'
$DataDir = Join-Path $Root '.data\postgres'
$LogFile = Join-Path $Root '.data\postgres.log'
$Version = '17.12.0'
$Tar = Join-Path $env:SystemRoot 'System32\tar.exe'

function Install-Binaries {
    if (Test-Path (Join-Path $PgHome 'bin\pg_ctl.exe')) { return }
    $download = Join-Path $Tools 'download'
    New-Item -ItemType Directory -Force $download, $PgHome | Out-Null
    $jar = Join-Path $download "embedded-postgres-binaries-windows-amd64-$Version.jar"
    $url = "https://repo1.maven.org/maven2/io/zonky/test/postgres/embedded-postgres-binaries-windows-amd64/$Version/embedded-postgres-binaries-windows-amd64-$Version.jar"
    Write-Host "Downloading PostgreSQL $Version binaries..."
    Invoke-WebRequest -Uri $url -OutFile $jar -UseBasicParsing
    Push-Location $download
    try {
        & $Tar -xf $jar 'postgres-windows-x86_64.txz'
        & $Tar -xf 'postgres-windows-x86_64.txz' -C $PgHome
    } finally { Pop-Location }
}

function Initialize-Cluster {
    if (Test-Path (Join-Path $DataDir 'PG_VERSION')) { return }
    New-Item -ItemType Directory -Force (Split-Path $DataDir) | Out-Null
    $pwFile = Join-Path $Tools 'pwfile.txt'
    Set-Content -Path $pwFile -Value 'findback' -Encoding ascii -NoNewline
    try {
        & (Join-Path $PgHome 'bin\initdb.exe') -D $DataDir -U findback --pwfile=$pwFile `
            --auth=scram-sha-256 --encoding=UTF8 --locale=C | Out-Host
    } finally { Remove-Item $pwFile -ErrorAction SilentlyContinue }
    # Create the application database through single-user mode (the binaries ship without psql).
    # cmd.exe redirection is used because PowerShell pipes prepend a byte-order mark.
    $sqlFile = Join-Path $Tools 'create-db.sql'
    [System.IO.File]::WriteAllText($sqlFile, "CREATE DATABASE findback;`n")
    try {
        cmd.exe /c "`"$(Join-Path $PgHome 'bin\postgres.exe')`" --single -D `"$DataDir`" postgres < `"$sqlFile`" > NUL 2>&1"
    } finally { Remove-Item $sqlFile -ErrorAction SilentlyContinue }
    Write-Host 'Initialised cluster and created database "findback".'
}

function Test-Running {
    & (Join-Path $PgHome 'bin\pg_ctl.exe') status -D $DataDir *> $null
    return $LASTEXITCODE -eq 0
}

function Start-Server {
    if (Test-Running) { Write-Host "PostgreSQL already running on port $Port."; return }
    # Start detached: pg_ctl's child process would otherwise keep this console's output handles open.
    Start-Process -FilePath (Join-Path $PgHome 'bin\pg_ctl.exe') -WindowStyle Hidden -ArgumentList @(
        'start', '-D', "`"$DataDir`"", '-l', "`"$LogFile`"", '-o', "`"-p $Port -c listen_addresses=localhost`"")
    $deadline = (Get-Date).AddSeconds(30)
    while (-not (Test-Running)) {
        if ((Get-Date) -gt $deadline) { throw "PostgreSQL did not start; see $LogFile" }
        Start-Sleep -Milliseconds 500
    }
    Write-Host "PostgreSQL running: jdbc:postgresql://localhost:$Port/findback (findback/findback)"
}

function Stop-Server {
    if (-not (Test-Running)) { Write-Host 'PostgreSQL is not running.'; return }
    & (Join-Path $PgHome 'bin\pg_ctl.exe') stop -D $DataDir -m fast -w | Out-Host
}

switch ($Command) {
    'setup' { Install-Binaries; Initialize-Cluster; Start-Server }
    'start' { Install-Binaries; Initialize-Cluster; Start-Server }
    'stop' { Stop-Server }
    'status' { if (Test-Running) { Write-Host "Running (port $Port)" } else { Write-Host 'Stopped' } }
    'reset' { Stop-Server; Remove-Item -Recurse -Force $DataDir -ErrorAction SilentlyContinue; Install-Binaries; Initialize-Cluster; Start-Server }
}
