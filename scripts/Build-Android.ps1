param([switch]$SkipLint)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot
if (-not $env:JAVA_HOME) {
    $studioJava = 'D:\MyApps\AndroidStudio\jbr'
    if (Test-Path -LiteralPath $studioJava) { $env:JAVA_HOME = $studioJava }
}
if (-not $env:ANDROID_HOME) {
    $sdkPath = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
    if (Test-Path -LiteralPath $sdkPath) { $env:ANDROID_HOME = $sdkPath }
}
if ($SkipLint) { & .\gradlew.bat :app:assembleDebug --no-daemon }
else { & .\gradlew.bat :app:assembleDebug :app:lintDebug :app:testDebugUnitTest --no-daemon }
if ($LASTEXITCODE -ne 0) { throw 'Android build/check failed.' }
$artifactPath = Join-Path $projectRoot 'artifacts'
New-Item -ItemType Directory -Force -Path $artifactPath | Out-Null
Copy-Item -LiteralPath app\build\outputs\apk\debug\app-debug.apk -Destination (Join-Path $artifactPath 'HometownSharedRide-1.1.0-debug.apk') -Force
Get-FileHash -LiteralPath (Join-Path $artifactPath 'HometownSharedRide-1.1.0-debug.apk') -Algorithm SHA256
