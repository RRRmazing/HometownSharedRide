param([Parameter(Mandatory = $true)][string]$Serial, [int]$AdbPort = 5037, [switch]$SkipBuild, [int]$ApiPort = 18003, [string]$PostgresBin = "", [int]$DatabasePort = 55432)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$adbPath = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
if (("$(& $adbPath -P $AdbPort -s $Serial shell getprop ro.kernel.qemu)").Trim() -eq '1') { throw 'Use the connected physical phone for this script.' }
# Only our dedicated acceptance package is reset. The user app is never cleared.
$ownedMarker = Join-Path $projectRoot ".runtime/phone-acceptance-owned-$Serial.txt"
$existing = & $adbPath -P $AdbPort -s $Serial shell pm path cn.hometown.ride.acceptance130
if ($existing -and -not (Test-Path -LiteralPath $ownedMarker)) { throw 'Acceptance package already exists without our ownership marker; refusing to reset it.' }
if (-not $SkipBuild) {
    if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'D:\MyApps\AndroidStudio\jbr' }
    & .\gradlew.bat :app:assemblePhoneAcceptance :app:assemblePhoneAcceptanceAndroidTest -PrideTestBuildType=phoneAcceptance --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'Test APK build failed.' }
}
$runId = Get-Date -Format 'yyyyMMdd_HHmmss'
$resultPath = Join-Path $projectRoot "artifacts\phone\$runId"
New-Item -ItemType Directory -Force -Path $resultPath | Out-Null
$pgBin = if ($PostgresBin) { $PostgresBin } else { Join-Path $projectRoot '.tools\postgresql\pgsql\bin' }
if (-not (Test-Path -LiteralPath (Join-Path $pgBin 'createdb.exe'))) { throw 'Specify your installed PostgreSQL bin folder with -PostgresBin, or prepare the local demo tools first.' }
$database = "test_phone_$runId"
& (Join-Path $pgBin 'pg_isready.exe') -h 127.0.0.1 -p $DatabasePort *> $null
if ($LASTEXITCODE -ne 0) {
    if (-not (Test-Path -LiteralPath (Join-Path $projectRoot '.tools\pgdata\PG_VERSION'))) { throw 'Start a local PostgreSQL instance first, or run Start-PostgresDemo.ps1.' }
    & (Join-Path $pgBin 'pg_ctl.exe') -D (Join-Path $projectRoot '.tools\pgdata') -l (Join-Path $projectRoot '.tools\postgres.log') -o "-p $DatabasePort -h 127.0.0.1" -w start
    if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL startup failed.' }
}
& (Join-Path $pgBin 'createdb.exe') -h 127.0.0.1 -p $DatabasePort -U hometown $database
if ($LASTEXITCODE -ne 0) { throw 'Isolated database creation failed.' }
$previousUrl = $env:DATABASE_URL
$previousAuto = $env:AUTO_CREATE_TABLES
$env:DATABASE_URL = "postgresql+psycopg://hometown@127.0.0.1:$DatabasePort/$database"
$env:AUTO_CREATE_TABLES = 'false'
$pythonPath = Join-Path $projectRoot '.venv\Scripts\python.exe'
$backendPath = Join-Path $projectRoot 'backend'
$serverProcess = $null
$reverseCreated = $false
try {
    Push-Location -LiteralPath $backendPath
    try {
        & $pythonPath -m alembic upgrade head
        if ($LASTEXITCODE -ne 0) { throw 'Migration failed.' }
        & $pythonPath -m app.seed
        if ($LASTEXITCODE -ne 0) { throw 'Seed failed.' }
    } finally { Pop-Location }
    $serverProcess = Start-Process -FilePath $pythonPath -ArgumentList '-m','uvicorn','app.main:app','--host','127.0.0.1','--port',"$ApiPort" -WorkingDirectory $backendPath -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $resultPath 'api.log') -RedirectStandardError (Join-Path $resultPath 'api-error.log')
    $ready = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if ($serverProcess.HasExited) { throw 'Isolated backend exited.' }
        try { Invoke-RestMethod -Uri "http://127.0.0.1:$ApiPort/health" -TimeoutSec 1 | Out-Null; $ready = $true; break } catch { Start-Sleep -Milliseconds 500 }
    }
    if (-not $ready) { throw 'Backend startup timed out.' }
    & $adbPath -P $AdbPort -s $Serial reverse "tcp:$ApiPort" "tcp:$ApiPort"
    if ($LASTEXITCODE -ne 0) { throw 'Emulator backend route failed.' }
    $reverseCreated = $true
    & $adbPath -P $AdbPort -s $Serial install -r app\build\outputs\apk\phoneAcceptance\app-phoneAcceptance.apk
    if ($LASTEXITCODE -ne 0) { throw 'App installation failed.' }
    & $adbPath -P $AdbPort -s $Serial install -r app\build\outputs\apk\androidTest\phoneAcceptance\app-phoneAcceptance-androidTest.apk
    if ($LASTEXITCODE -ne 0) { throw 'Test installation failed.' }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $ownedMarker) | Out-Null
    'Dedicated test package created by this script' | Set-Content -LiteralPath $ownedMarker
    & $adbPath -P $AdbPort -s $Serial shell pm clear cn.hometown.ride.acceptance130
    $result = & $adbPath -P $AdbPort -s $Serial shell am instrument -w -e class cn.hometown.ride.MapBatchJourneyTest -e backendUrl "http://127.0.0.1:$ApiPort/" cn.hometown.ride.acceptance130.test/androidx.test.runner.AndroidJUnitRunner | Tee-Object -FilePath (Join-Path $resultPath 'instrumentation.txt')
    $passed = ($result -join "`n") -match 'OK \(1 test\)'
    $layoutPassed = $false
    $featurePassed = $false
    # Screen/font settings on the user's phone are preserved.
    # Narrow/large-font coverage is run separately on the emulator.
    $layoutPassed = $null
    if ($passed) {
        $feature = & $adbPath -P $AdbPort -s $Serial shell am instrument -w -e class cn.hometown.ride.MapFeatureJourneyTest -e backendUrl "http://127.0.0.1:$ApiPort/" cn.hometown.ride.acceptance130.test/androidx.test.runner.AndroidJUnitRunner | Tee-Object -FilePath (Join-Path $resultPath 'feature-instrumentation.txt')
        $featurePassed = ($feature -join "`n") -match 'OK \(1 test\)'
    }
    $reviewPassed = $false
    if ($featurePassed) {
        $review = & $adbPath -P $AdbPort -s $Serial shell am instrument -w -e class cn.hometown.ride.MapReviewJourneyTest -e backendUrl "http://127.0.0.1:$ApiPort/" cn.hometown.ride.acceptance130.test/androidx.test.runner.AndroidJUnitRunner | Tee-Object -FilePath (Join-Path $resultPath 'review-instrumentation.txt')
        $reviewPassed = ($review -join "`n") -match 'OK \(1 test\)'
    }
    $passed = $passed -and $featurePassed -and $reviewPassed
    & $adbPath -P $AdbPort -s $Serial pull /sdcard/Android/data/cn.hometown.ride.acceptance130/files/. $resultPath
    [ordered]@{ date=(Get-Date -Format o); passed=$passed; layoutPassed=$layoutPassed; featurePassed=$featurePassed; reviewPassed=$reviewPassed; database=$database; serial=$Serial; apkSha256=(Get-FileHash app/build/outputs/apk/phoneAcceptance/app-phoneAcceptance.apk -Algorithm SHA256).Hash; type='physical-phone-isolated-package'; layoutOnPhone=$false; apiPort=$ApiPort } | ConvertTo-Json | Set-Content (Join-Path $resultPath 'summary.json') -Encoding utf8
    if (-not $passed) { throw "Native UI integration failed. Results: $resultPath" }
    Write-Output "Native UI integration passed. Results: $resultPath"
} finally {
    if ($reverseCreated) { & $adbPath -P $AdbPort -s $Serial reverse --remove "tcp:$ApiPort" }
    if ($serverProcess -and -not $serverProcess.HasExited) {
        Get-CimInstance Win32_Process -Filter "ParentProcessId=$($serverProcess.Id)" | ForEach-Object { Stop-Process -Id $_.ProcessId -ErrorAction SilentlyContinue }
        Stop-Process -Id $serverProcess.Id -ErrorAction SilentlyContinue
    }
    $env:DATABASE_URL = $previousUrl
    $env:AUTO_CREATE_TABLES = $previousAuto
}
