param([string]$DatabaseUrl = '')
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath (Join-Path $projectRoot 'backend')
try {
if ($DatabaseUrl) {
    # Fixtures intentionally recreate tables. Refuse accidental use of a demo/real database.
    $databaseName = ($DatabaseUrl.TrimEnd('/') -split '/')[-1]
    if ($databaseName -notmatch '(^test_|_test$)') { throw 'Use a dedicated test database named test_* or *_test.' }
    $env:TEST_DATABASE_URL = $DatabaseUrl
} else { Remove-Item Env:TEST_DATABASE_URL -ErrorAction SilentlyContinue }
$reportPath = Join-Path $projectRoot 'artifacts\backend-tests.xml'
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $reportPath) | Out-Null
& (Join-Path $projectRoot '.venv\Scripts\python.exe') -m pytest tests -q --junitxml $reportPath
if ($LASTEXITCODE -ne 0) { throw 'Backend checks failed.' }
} finally { Pop-Location }
