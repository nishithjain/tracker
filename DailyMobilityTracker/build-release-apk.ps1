# Build Daily Mobility Tracker RELEASE APK on Windows (PowerShell)
#
# Debug vs Release:
#   Debug   -> app\build\outputs\apk\debug\app-debug.apk (debuggable)
#   Release -> app\build\outputs\apk\release\app-release.apk (not debuggable)
#
# Usage:
#   .\build-release-apk.ps1
#   .\build-release-apk.ps1 -Clean

[CmdletBinding()]
param(
    [switch]$Clean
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

Write-Host ""
Write-Host "=== Debug vs Release ==="
Write-Host "Debug APK:   app\build\outputs\apk\debug\app-debug.apk"
Write-Host "             - debuggable, for development"
Write-Host "Release APK: app\build\outputs\apk\release\app-release.apk"
Write-Host "             - not debuggable, for sharing / sideloading"
Write-Host ""

if (Test-Path ".\keystore.properties") {
    Write-Host "Signing: release keystore from keystore.properties"
} else {
    Write-Host "Signing: debug keystore fallback"
    Write-Host "         Create keystore.properties for a real release signature."
    Write-Host "         See keystore.properties.example"
}

$tasks = @()
if ($Clean) { $tasks += "clean" }
$tasks += "assembleRelease"

Write-Host ""
Write-Host "=== Building RELEASE APK ($($tasks -join ' ')) ==="
Write-Host ""

& .\gradlew.bat @tasks --no-daemon
if ($LASTEXITCODE -ne 0) {
    throw "Gradle build failed with exit code $LASTEXITCODE"
}

$candidates = @(
    "app\build\outputs\apk\release\app-release.apk",
    "app\build\outputs\apk\release\app-release-unsigned.apk"
)
$apk = $candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $apk) {
    throw "Release APK not found under app\build\outputs\apk\release\"
}

$full = (Resolve-Path $apk).Path
$size = (Get-Item $apk).Length
Write-Host ""
Write-Host "BUILD SUCCESSFUL"
Write-Host "Release APK: $full"
Write-Host "Size: $size bytes"
Write-Host ""
Write-Host "Install example:"
Write-Host "  adb install -r `"$apk`""
