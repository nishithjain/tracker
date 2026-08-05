# Build Daily Mobility Tracker APK on Windows (PowerShell)
# Usage:
#   .\build-apk.ps1
#   .\build-apk.ps1 -Clean
#   .\build-apk.ps1 -Configuration release
#   .\build-apk.ps1 -Test

[CmdletBinding()]
param(
    [ValidateSet("debug", "release")]
    [string]$Configuration = "debug",
    [switch]$Clean,
    [switch]$Test
)

$ErrorActionPreference = "Stop"
Set-Location -Path $PSScriptRoot

if (-not (Test-Path ".\gradlew.bat")) {
    throw "gradlew.bat not found. Run this script from DailyMobilityTracker."
}

if (-not $env:ANDROID_HOME -and (Test-Path "$env:LOCALAPPDATA\Android\Sdk")) {
    $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA "Android\Sdk"
}
if ($env:ANDROID_HOME) {
    $env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
    Write-Host "Using ANDROID_HOME=$env:ANDROID_HOME"
}

if (-not (Test-Path ".\local.properties") -and $env:ANDROID_HOME) {
    $sdkDir = $env:ANDROID_HOME -replace '\\', '/'
    "sdk.dir=$sdkDir" | Set-Content -Path ".\local.properties" -Encoding ASCII
    Write-Host "Created local.properties"
}

$tasks = @()
if ($Clean -or $Test) { $tasks += "clean" }
if ($Test) { $tasks += "test" }
if ($Configuration -eq "release") {
    $tasks += "assembleRelease"
    $apk = "app\build\outputs\apk\release\app-release-unsigned.apk"
} else {
    $tasks += "assembleDebug"
    $apk = "app\build\outputs\apk\debug\app-debug.apk"
}

Write-Host ""
Write-Host "=== Building Daily Mobility Tracker ($($tasks -join ' ')) ==="
Write-Host ""

& .\gradlew.bat @tasks --no-daemon
if ($LASTEXITCODE -ne 0) {
    throw "Gradle build failed with exit code $LASTEXITCODE"
}

if (-not (Test-Path $apk)) {
    throw "APK not found at $apk"
}

$full = (Resolve-Path $apk).Path
$size = (Get-Item $apk).Length
Write-Host ""
Write-Host "BUILD SUCCESSFUL"
Write-Host "APK: $full"
Write-Host "Size: $size bytes"
