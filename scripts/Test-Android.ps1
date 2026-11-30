param([string]$Serial, [int]$AdbPort = 5037, [switch]$SkipBuild)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not $Serial) { throw 'Specify a dedicated test emulator with -Serial. The app data on that emulator will be cleared.' }
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$adbPath = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
if (-not $SkipBuild) {
    if (-not $env:JAVA_HOME -and (Test-Path -LiteralPath 'D:\MyApps\AndroidStudio\jbr')) { $env:JAVA_HOME = 'D:\MyApps\AndroidStudio\jbr' }
    & .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'Test APK build failed.' }
}
$artifactPath = Join-Path $projectRoot 'artifacts'
$runtimePath = Join-Path $projectRoot '.runtime'
New-Item -ItemType Directory -Force -Path $artifactPath,$runtimePath | Out-Null
$testDbPath = Join-Path $runtimePath ('android-test-' + [guid]::NewGuid().ToString('N') + '.db')
$previousUrl = $env:DATABASE_URL
$env:DATABASE_URL = 'sqlite:///' + $testDbPath.Replace('\', '/')
$pythonPath = Join-Path $projectRoot '.venv\Scripts\python.exe'
$backendPath = Join-Path $projectRoot 'backend'
Push-Location -LiteralPath $backendPath
& $pythonPath -m app.seed
Pop-Location
if ($LASTEXITCODE -ne 0) { throw 'Test data initialization failed.' }
$serverProcess = Start-Process -FilePath $pythonPath -ArgumentList '-m','uvicorn','app.main:app','--host','0.0.0.0','--port','8001' -WorkingDirectory $backendPath -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $artifactPath 'android-api.log') -RedirectStandardError (Join-Path $artifactPath 'android-api-error.log')
try {
    $ready = $false
    for ($attempt = 0; $attempt -lt 20; $attempt++) {
        try { Invoke-RestMethod -Uri http://127.0.0.1:8001/health -TimeoutSec 1 | Out-Null; $ready = $true; break } catch { Start-Sleep -Milliseconds 500 }
    }
    if (-not $ready -or $serverProcess.HasExited) { throw 'Dedicated test API did not start (port 8001 may already be used).' }
    & $adbPath -P $AdbPort -s $Serial install -r app\build\outputs\apk\debug\app-debug.apk
    if ($LASTEXITCODE -ne 0) { throw 'App installation failed.' }
    & $adbPath -P $AdbPort -s $Serial install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
    if ($LASTEXITCODE -ne 0) { throw 'Test app installation failed.' }
    & $adbPath -P $AdbPort -s $Serial shell pm clear cn.hometown.ride.debug | Out-Null
    $result = & $adbPath -P $AdbPort -s $Serial shell am instrument -w cn.hometown.ride.debug.test/androidx.test.runner.AndroidJUnitRunner
    $result | Tee-Object -FilePath (Join-Path $artifactPath 'android-instrumentation.txt')
    if (($result -join "`n") -notmatch 'OK \(1 test\)') { throw 'Android integration test failed. See artifacts/android-instrumentation.txt.' }
    $screenshotPath = Join-Path $artifactPath 'screenshots'
    New-Item -ItemType Directory -Force -Path $screenshotPath | Out-Null
    $remoteScreenshots = & $adbPath -P $AdbPort -s $Serial shell ls /sdcard/Android/data/cn.hometown.ride.debug/files/*.png
    foreach ($remoteScreenshot in $remoteScreenshots) {
        $remoteFile = $remoteScreenshot.Trim()
        if ($remoteFile.EndsWith('.png')) {
            & $adbPath -P $AdbPort -s $Serial pull $remoteFile (Join-Path $screenshotPath ($remoteFile -split '/')[-1])
            if ($LASTEXITCODE -ne 0) { throw 'Screenshot extraction failed.' }
        }
    }
} finally {
    # Stop only the process started by this invocation.
    if (-not $serverProcess.HasExited) {
        Get-CimInstance Win32_Process -Filter "ParentProcessId=$($serverProcess.Id)" | ForEach-Object { Stop-Process -Id $_.ProcessId -ErrorAction SilentlyContinue }
        Stop-Process -Id $serverProcess.Id -ErrorAction SilentlyContinue
    }
    $env:DATABASE_URL = $previousUrl
}
