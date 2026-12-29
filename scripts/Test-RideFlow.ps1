param(
    [Parameter(Mandatory=$true)][string]$Serial,
    [int]$AdbPort=5038,
    [int]$ApiPort=18018,
    [int]$DatabasePort=55432,
    [string]$PostgresBin='',
    [switch]$SkipBuild,
    [string]$TestClass='cn.hometown.ride.RideFlowJourneyTest'
)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $root
$adb='C:\Users\xfx\AppData\Local\Android\Sdk\platform-tools\adb.exe'
if($env:ANDROID_HOME) {$adb=Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'}
if(("$(& $adb -P $AdbPort -s $Serial shell getprop ro.kernel.qemu)").Trim() -ne '1') {throw 'Use a dedicated emulator; this runner never clears a real phone.'}
if(-not $PostgresBin) {$PostgresBin=Join-Path $root '.tools\postgresql\pgsql\bin'}
$database='test_rideflow_'+(Get-Date -Format yyyyMMddHHmmss)+'_'+([guid]::NewGuid().ToString('N').Substring(0,6))
$output=Join-Path $root ('artifacts\ride-flow\'+$database)
New-Item -ItemType Directory -Force -Path $output | Out-Null
& (Join-Path $PostgresBin 'createdb.exe') -h 127.0.0.1 -p $DatabasePort -U hometown $database
if($LASTEXITCODE -ne 0) {throw 'Dedicated test database creation failed.'}
$previousDatabase=$env:DATABASE_URL
$previousAuto=$env:AUTO_CREATE_TABLES
$previousPort=$env:RIDE_FLOW_TEST_PORT
$env:DATABASE_URL="postgresql+psycopg://hometown@127.0.0.1:$DatabasePort/$database"
$env:AUTO_CREATE_TABLES='false'
$env:RIDE_FLOW_TEST_PORT="$ApiPort"
$python=Join-Path $root '.venv\Scripts\python.exe'
$server=$null
try {
    Push-Location backend
    try {
        & $python -m alembic upgrade head
        if($LASTEXITCODE -ne 0) {throw 'Migration failed.'}
        & $python -m app.seed
        if($LASTEXITCODE -ne 0) {throw 'Demo seed failed.'}
    } finally {Pop-Location}
    if(-not $SkipBuild) {
        if(-not $env:JAVA_HOME) {$env:JAVA_HOME='D:\MyApps\AndroidStudio\jbr'}
        & .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --no-daemon
        if($LASTEXITCODE -ne 0) {throw 'Test APK build failed.'}
    }
    $server=Start-Process -FilePath $python -ArgumentList (Join-Path $root 'backend\tests\ride_flow_fixture_server.py') -WorkingDirectory $root -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $output 'api.log') -RedirectStandardError (Join-Path $output 'api-error.log')
    $ready=$false
    for($attempt=0;$attempt -lt 25;$attempt++) {
        try {Invoke-RestMethod "http://127.0.0.1:$ApiPort/health" -TimeoutSec 1 | Out-Null;$ready=$true;break} catch {Start-Sleep -Milliseconds 400}
    }
    if(-not $ready -or $server.HasExited) {throw 'Isolated UI backend did not start.'}
    & $adb -P $AdbPort -s $Serial reverse "tcp:$ApiPort" "tcp:$ApiPort"
    & $adb -P $AdbPort -s $Serial install -r app\build\outputs\apk\debug\app-debug.apk
    if($LASTEXITCODE -ne 0) {throw 'App install failed.'}
    & $adb -P $AdbPort -s $Serial install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
    if($LASTEXITCODE -ne 0) {throw 'Instrumentation install failed.'}
    & $adb -P $AdbPort -s $Serial shell pm clear cn.hometown.ride.debug
    $result=& $adb -P $AdbPort -s $Serial shell am instrument -w -e class $TestClass -e backendUrl "http://127.0.0.1:$ApiPort/" cn.hometown.ride.debug.test/androidx.test.runner.AndroidJUnitRunner | Tee-Object -FilePath (Join-Path $output 'instrumentation.txt')
    & $adb -P $AdbPort -s $Serial pull /sdcard/Android/data/cn.hometown.ride.debug/files/. $output
    if(($result -join "`n") -notmatch 'OK \(1 test\)') {throw "Ride flow integration failed; see $output"}
    Write-Output "PASS: $output"
} finally {
    & $adb -P $AdbPort -s $Serial reverse --remove "tcp:$ApiPort" 2>$null
    if($server -and -not $server.HasExited) {Stop-Process -Id $server.Id -ErrorAction SilentlyContinue}
    $env:DATABASE_URL=$previousDatabase
    $env:AUTO_CREATE_TABLES=$previousAuto
    $env:RIDE_FLOW_TEST_PORT=$previousPort
}
