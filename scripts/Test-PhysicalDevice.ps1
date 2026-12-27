param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$AdbPath = '',
    [int]$ApiPort = 18001,
    [int]$DatabasePort = 55432,
    [switch]$SkipBuild,
    [switch]$SkipInstall,
    [switch]$KeepBackend
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not $AdbPath) { $AdbPath = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
if (-not (Test-Path -LiteralPath $AdbPath)) { throw 'Specify the installed Android SDK adb.exe with -AdbPath.' }
if ((& $AdbPath -s $Serial get-state) -ne 'device') { throw 'Unlock the phone and authorize USB debugging first.' }
$emulatorFlag = & $AdbPath -s $Serial shell getprop ro.kernel.qemu
if ("$emulatorFlag".Trim() -eq '1') { throw 'Use Test-Android.ps1 for an emulator.' }

$package = 'cn.hometown.ride.devicecheck'
$existingReverse = & $AdbPath -s $Serial reverse --list
if ($existingReverse -match "\btcp:$ApiPort\b") { throw 'The selected phone reverse port is already in use; choose another -ApiPort.' }
if (-not $SkipBuild) {
    if (-not $env:JAVA_HOME -and (Test-Path -LiteralPath 'D:\MyApps\AndroidStudio\jbr')) { $env:JAVA_HOME = 'D:\MyApps\AndroidStudio\jbr' }
    if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Split-Path -Parent (Split-Path -Parent $AdbPath) }
    & .\gradlew.bat :app:assembleDeviceCheck :app:assembleDeviceCheckAndroidTest :app:lintDeviceCheck :app:testDeviceCheckUnitTest -PrideTestBuildType=deviceCheck --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'Physical-device APK build/check failed.' }
}
$appApk = Join-Path $projectRoot 'app\build\outputs\apk\deviceCheck\app-deviceCheck.apk'
$testApk = Join-Path $projectRoot 'app\build\outputs\apk\androidTest\deviceCheck\app-deviceCheck-androidTest.apk'
if (-not (Test-Path -LiteralPath $appApk) -or -not (Test-Path -LiteralPath $testApk)) { throw 'Build both deviceCheck APKs first.' }

$runId = (Get-Date -Format 'yyyyMMdd_HHmmss') + '_' + [guid]::NewGuid().ToString('N').Substring(0, 6)
$resultPath = Join-Path $projectRoot "artifacts\device-check\$runId"
New-Item -ItemType Directory -Force -Path $resultPath | Out-Null
$pgBin = Join-Path $projectRoot '.tools\postgresql\pgsql\bin'
$pgData = Join-Path $projectRoot '.tools\pgdata'
& (Join-Path $pgBin 'pg_ctl.exe') -D $pgData status *> $null
if ($LASTEXITCODE -ne 0) {
    & (Join-Path $pgBin 'pg_ctl.exe') -D $pgData -l (Join-Path $projectRoot '.tools\postgres.log') -o "-p $DatabasePort -h 127.0.0.1" -w start
    if ($LASTEXITCODE -ne 0) { throw 'Local PostgreSQL startup failed.' }
}
$database = 'hometown_device_test_' + $runId
& (Join-Path $pgBin 'createdb.exe') -h 127.0.0.1 -p $DatabasePort -U hometown $database
if ($LASTEXITCODE -ne 0) { throw 'Dedicated PostgreSQL database creation failed.' }
$previousUrl = $env:DATABASE_URL
$previousAutoCreate = $env:AUTO_CREATE_TABLES
$env:DATABASE_URL = "postgresql+psycopg://hometown@127.0.0.1:$DatabasePort/$database"
$env:AUTO_CREATE_TABLES = 'false'
$pythonPath = Join-Path $projectRoot '.venv\Scripts\python.exe'
$backendPath = Join-Path $projectRoot 'backend'
$serverProcess = $null
$reverseCreated = $false
$completed = $false
$displayBefore = @(& $AdbPath -s $Serial shell wm size; & $AdbPath -s $Serial shell wm density; & $AdbPath -s $Serial shell settings get system font_scale)
$originalAppBefore = @(& $AdbPath -s $Serial shell pm path cn.hometown.ride.debug)
try {
    Push-Location -LiteralPath $backendPath
    try {
        & $pythonPath -m alembic upgrade head
        if ($LASTEXITCODE -ne 0) { throw 'Test database migrations failed.' }
        & $pythonPath -m app.seed
        if ($LASTEXITCODE -ne 0) { throw 'Test data initialization failed.' }
    } finally { Pop-Location }
    $serverProcess = Start-Process -FilePath $pythonPath -ArgumentList '-m','uvicorn','app.main:app','--host','127.0.0.1','--port',"$ApiPort" -WorkingDirectory $backendPath -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $resultPath 'api.log') -RedirectStandardError (Join-Path $resultPath 'api-error.log')
    $ready = $false
    for ($attempt = 0; $attempt -lt 30; $attempt++) {
        if ($serverProcess.HasExited) { throw 'Dedicated backend exited; inspect api-error.log.' }
        try { Invoke-RestMethod -Uri "http://127.0.0.1:$ApiPort/health" -TimeoutSec 1 | Out-Null; $ready = $true; break } catch { Start-Sleep -Milliseconds 500 }
    }
    if (-not $ready) { throw 'Dedicated backend startup timed out.' }
    & $AdbPath -s $Serial reverse "tcp:$ApiPort" "tcp:$ApiPort"
    if ($LASTEXITCODE -ne 0) { throw 'USB backend tunnel failed.' }
    $reverseCreated = $true
    if ($SkipInstall) {
        $installedOutput = & $AdbPath -s $Serial shell pm path $package
        $installedPath = "$installedOutput".Trim() -replace '^package:', ''
        if (-not $installedPath.StartsWith('/data/app/')) { throw 'The acceptance APK is not installed.' }
        $installedHash = ([string](& $AdbPath -s $Serial shell sha256sum $installedPath) -split '\s+')[0]
        if ($installedHash -ne (Get-FileHash -LiteralPath $appApk -Algorithm SHA256).Hash) { throw 'Installed acceptance APK differs; retry without -SkipInstall.' }
    } else {
        & $AdbPath -s $Serial install -r $appApk
        if ($LASTEXITCODE -ne 0) { throw 'Allow installation via USB on the phone, then retry.' }
    }
    $testPackageOutput = & $AdbPath -s $Serial shell pm path "$package.test"
    $testPackagePath = "$testPackageOutput".Trim() -replace '^package:', ''
    $testPackageHash = ''
    if ($testPackagePath.StartsWith('/data/app/')) {
        $testPackageHash = ([string](& $AdbPath -s $Serial shell sha256sum $testPackagePath) -split '\s+')[0]
    }
    if ($testPackageHash -ne (Get-FileHash -LiteralPath $testApk -Algorithm SHA256).Hash) {
        & $AdbPath -s $Serial install -r $testApk
        if ($LASTEXITCODE -ne 0) { throw 'Test APK installation failed.' }
    }
    # Only the separate acceptance package is reset; the user's debug app is untouched.
    & $AdbPath -s $Serial shell pm clear $package
    if ($LASTEXITCODE -ne 0) { throw 'Acceptance package initialization failed.' }
    $result = & $AdbPath -s $Serial shell am instrument -w -e class cn.hometown.ride.RedesignJourneyTest -e backendUrl "http://127.0.0.1:$ApiPort/" "$package.test/androidx.test.runner.AndroidJUnitRunner" | Tee-Object -FilePath (Join-Path $resultPath 'instrumentation.txt')
    $passed = ($result -join "`n") -match 'OK \(1 test\)'
    $remoteScreenshots = & $AdbPath -s $Serial shell ls "/sdcard/Android/data/$package/files/*.png"
    foreach ($remoteScreenshot in $remoteScreenshots) {
        $remoteFile = $remoteScreenshot.Trim()
        if ($remoteFile.EndsWith('.png')) {
            & $AdbPath -s $Serial pull $remoteFile (Join-Path $resultPath ($remoteFile -split '/')[-1])
            if ($LASTEXITCODE -ne 0) { throw 'Screenshot extraction failed.' }
        }
    }
    $appProcessOutput = & $AdbPath -s $Serial shell pidof $package
    $appProcessId = "$appProcessOutput".Trim()
    if ($appProcessId -match '^\d+$') {
        & $AdbPath -s $Serial logcat -d -t 1500 "--pid=$appProcessId" | Set-Content -LiteralPath (Join-Path $resultPath 'logcat.txt') -Encoding utf8
    }
    $displayAfter = @(& $AdbPath -s $Serial shell wm size; & $AdbPath -s $Serial shell wm density; & $AdbPath -s $Serial shell settings get system font_scale)
    $originalAppAfter = @(& $AdbPath -s $Serial shell pm path cn.hometown.ride.debug)
    $summary = [ordered]@{
        date = (Get-Date -Format o)
        manufacturer = (& $AdbPath -s $Serial shell getprop ro.product.manufacturer).Trim()
        model = (& $AdbPath -s $Serial shell getprop ro.product.model).Trim()
        android = (& $AdbPath -s $Serial shell getprop ro.build.version.release).Trim()
        sdk = (& $AdbPath -s $Serial shell getprop ro.build.version.sdk).Trim()
        package = $package
        apkSha256 = (Get-FileHash -LiteralPath $appApk -Algorithm SHA256).Hash
        database = $database
        backendPort = $ApiPort
        backendPid = $serverProcess.Id
        passed = $passed
        runner = 'platform-accessibility-instrumentation'
        displayBefore = $displayBefore
        displayAfter = $displayAfter
        displayPreserved = ($displayBefore -join "`n") -eq ($displayAfter -join "`n")
        originalAppPathPreserved = ($originalAppBefore -join "`n") -eq ($originalAppAfter -join "`n")
        note = 'Phone test uses an isolated package and PostgreSQL database. No phone display settings are modified.'
    }
    $summary | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath (Join-Path $resultPath 'summary.json') -Encoding utf8
    if (-not $passed) { throw "Physical-device integration failed. Results: $resultPath" }
    if (-not $summary.displayPreserved -or -not $summary.originalAppPathPreserved) { throw 'Phone baseline differs after acceptance; inspect summary.json.' }
    $completed = $true
    Write-Output "Physical-device integration passed. Results: $resultPath"
} finally {
    if (-not ($KeepBackend -and $completed)) {
        if ($reverseCreated) { & $AdbPath -s $Serial reverse --remove "tcp:$ApiPort" }
        if ($serverProcess -and -not $serverProcess.HasExited) {
            Get-CimInstance Win32_Process -Filter "ParentProcessId=$($serverProcess.Id)" | ForEach-Object { Stop-Process -Id $_.ProcessId -ErrorAction SilentlyContinue }
            Stop-Process -Id $serverProcess.Id -ErrorAction SilentlyContinue
        }
    }
    $env:DATABASE_URL = $previousUrl
    $env:AUTO_CREATE_TABLES = $previousAutoCreate
}
