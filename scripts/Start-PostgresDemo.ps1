param([string]$PostgresBin = '', [int]$DatabasePort = 55432, [int]$ApiPort = 8000, [switch]$SkipInstall)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
if (-not $PostgresBin) { $PostgresBin = Join-Path $projectRoot '.tools\postgresql\pgsql\bin' }
if (-not (Test-Path -LiteralPath (Join-Path $PostgresBin 'pg_ctl.exe'))) { throw 'Set -PostgresBin to a PostgreSQL bin directory, or use docker compose / Start-Demo.ps1.' }
$dataPath = Join-Path $projectRoot '.tools\pgdata'
if (-not (Test-Path -LiteralPath (Join-Path $dataPath 'PG_VERSION'))) {
    & (Join-Path $PostgresBin 'initdb.exe') -D $dataPath -U hometown -A trust --encoding UTF8 --locale C
    if ($LASTEXITCODE -ne 0) { throw 'initdb failed.' }
}
& (Join-Path $PostgresBin 'pg_ctl.exe') -D $dataPath status *> $null
if ($LASTEXITCODE -ne 0) {
    & (Join-Path $PostgresBin 'pg_ctl.exe') -D $dataPath -l (Join-Path $projectRoot '.tools\postgres.log') -o "-p $DatabasePort -h 127.0.0.1" -w start
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL failed to start.' }
}
$exists = & (Join-Path $PostgresBin 'psql.exe') -h 127.0.0.1 -p $DatabasePort -U hometown -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = 'hometown_demo'"
if ($LASTEXITCODE -ne 0) { throw 'Cannot query PostgreSQL.' }
if ($exists -ne '1') {
    & (Join-Path $PostgresBin 'createdb.exe') -h 127.0.0.1 -p $DatabasePort -U hometown hometown_demo
    if ($LASTEXITCODE -ne 0) { throw 'Demo database creation failed.' }
}
# This portable cluster is for local classroom use and only listens on loopback.
# Use the password-protected Docker deployment for a shared server.
$env:DATABASE_URL = "postgresql+psycopg://hometown@127.0.0.1:$DatabasePort/hometown_demo"
& (Join-Path $PSScriptRoot 'Start-Demo.ps1') -Port $ApiPort -SkipInstall:$SkipInstall
