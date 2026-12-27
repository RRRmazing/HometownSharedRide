param([int]$Port = 8000, [switch]$SkipInstall)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
$envFile = Join-Path $projectRoot '.env'
if (Test-Path -LiteralPath $envFile) {
    Get-Content -LiteralPath $envFile -Encoding UTF8 | ForEach-Object {
        $line = $_.Trim()
        if (-not $line -or $line.StartsWith('#') -or $line -notmatch '^(?<key>[A-Za-z_][A-Za-z0-9_]*)=(?<value>.*)$') { return }
        $key = $Matches.key
        $value = $Matches.value.Trim().Trim('"').Trim("'")
        if ([string]::IsNullOrEmpty([Environment]::GetEnvironmentVariable($key))) {
            [Environment]::SetEnvironmentVariable($key, $value, 'Process')
        }
    }
}
$pythonPath = Join-Path $projectRoot '.venv\Scripts\python.exe'
if (-not (Test-Path -LiteralPath $pythonPath)) {
    python -m venv .venv
    if ($LASTEXITCODE -ne 0) { throw 'Python 3.11+ is required.' }
}
if (-not $SkipInstall) {
    & $pythonPath -m pip install -r backend\requirements.lock.txt
    if ($LASTEXITCODE -ne 0) { throw 'Dependency installation failed.' }
}
New-Item -ItemType Directory -Force -Path (Join-Path $projectRoot '.runtime') | Out-Null
if (-not $env:DATABASE_URL) {
    $dbPath = (Join-Path $projectRoot '.runtime\demo.db').Replace('\', '/')
    $env:DATABASE_URL = "sqlite:///$dbPath"
}
$env:AUTO_CREATE_TABLES = 'false'
Set-Location -LiteralPath (Join-Path $projectRoot 'backend')
& $pythonPath -m alembic upgrade head
if ($LASTEXITCODE -ne 0) { throw 'Database migration failed.' }
& $pythonPath -m app.seed
if ($LASTEXITCODE -ne 0) { throw 'Demo data initialization failed.' }
Write-Host "Android emulator server: http://10.0.2.2:$Port/"
Write-Host 'Phone: use this computer LAN IP in the app connection settings.'
Write-Host 'Demo accounts: 13800000001 / 002 / 003 / 009; password Hometown123!'
& $pythonPath -m uvicorn app.main:app --host 0.0.0.0 --port $Port
