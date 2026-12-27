param(
    [Parameter(Mandatory = $true)][string]$Serial,
    [string]$AdbPath = '',
    [ValidateRange(1024, 65535)][int]$ApiPort = 18001,
    [switch]$Watch,
    [ValidateRange(1, 1440)][int]$DurationMinutes = 240,
    [ValidateRange(2, 60)][int]$IntervalSeconds = 3
)
$ErrorActionPreference = 'Stop'
if (-not $AdbPath) { $AdbPath = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe' }
if (-not (Test-Path -LiteralPath $AdbPath -PathType Leaf)) { throw 'Specify the installed adb.exe with -AdbPath.' }
$deadline = (Get-Date).AddMinutes($DurationMinutes)
$lastState = ''
$nextHealthCheck = Get-Date
do {
    try { $deviceOutput = & $AdbPath -s $Serial get-state 2>$null } catch { $deviceOutput = '' }
    $connected = $LASTEXITCODE -eq 0 -and "$deviceOutput".Trim() -eq 'device'
    if ($connected) {
        try { $routes = & $AdbPath -s $Serial reverse --list 2>$null } catch { $routes = @() }
        $routeReady = $LASTEXITCODE -eq 0 -and ($routes -join "`n") -match "\btcp:$ApiPort\s+tcp:$ApiPort\b"
        if (-not $routeReady) {
            try { & $AdbPath -s $Serial reverse "tcp:$ApiPort" "tcp:$ApiPort" 2>$null | Out-Null } catch {
                if (-not $Watch) { throw }
            }
            if ($LASTEXITCODE -eq 0) {
                Write-Output "$(Get-Date -Format o) USB route restored: tcp:$ApiPort -> tcp:$ApiPort"
            } elseif (-not $Watch) { throw 'USB forwarding failed; unlock the phone and check USB debugging authorization.' }
        }
        if ($lastState -ne 'connected') { Write-Output "$(Get-Date -Format o) Phone connected; forwarding check active." }
        $lastState = 'connected'
        if ((Get-Date) -ge $nextHealthCheck) {
            try {
                $health = Invoke-RestMethod -Uri "http://127.0.0.1:$ApiPort/health" -TimeoutSec 2
                if ($health.status -ne 'ok') { throw 'Unexpected health response.' }
                if (-not $Watch) { Write-Output 'Backend health: ok' }
            } catch {
                Write-Output "$(Get-Date -Format o) Backend unavailable on port $ApiPort; this helper only restores USB forwarding."
                if (-not $Watch) { throw }
            }
            $nextHealthCheck = (Get-Date).AddSeconds(30)
        }
    } else {
        if (-not $Watch) { throw 'Phone is disconnected or unauthorized; connect, unlock and allow USB debugging.' }
        if ($lastState -ne 'disconnected') { Write-Output "$(Get-Date -Format o) Waiting for the selected phone to reconnect or authorize." }
        $lastState = 'disconnected'
    }
    if (-not $Watch) { break }
    Start-Sleep -Seconds $IntervalSeconds
} while ((Get-Date) -lt $deadline)
if ($Watch) { Write-Output "$(Get-Date -Format o) Connection watch completed after $DurationMinutes minutes." }
