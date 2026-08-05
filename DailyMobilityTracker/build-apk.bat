@echo off
setlocal EnableExtensions

REM Build Daily Mobility Tracker debug APK on Windows.
REM Usage:
REM   build-apk.bat
REM   build-apk.bat clean
REM   build-apk.bat release

cd /d "%~dp0"

set "ACTION=%~1"
if "%ACTION%"=="" set "ACTION=debug"

if not exist "gradlew.bat" (
  echo ERROR: gradlew.bat not found. Run this script from DailyMobilityTracker\.
  exit /b 1
)

if not defined JAVA_HOME (
  echo WARNING: JAVA_HOME is not set. Gradle will try to find a JDK automatically.
) else (
  echo Using JAVA_HOME=%JAVA_HOME%
)

if not defined ANDROID_HOME (
  if exist "%LOCALAPPDATA%\Android\Sdk" (
    set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
  )
)
if defined ANDROID_HOME (
  set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
  echo Using ANDROID_HOME=%ANDROID_HOME%
) else (
  echo WARNING: ANDROID_HOME is not set. Ensure local.properties contains sdk.dir=...
)

if not exist "local.properties" (
  if defined ANDROID_HOME (
    echo sdk.dir=%ANDROID_HOME:\=/%> local.properties
    echo Created local.properties
  )
)

echo.
echo === Building Daily Mobility Tracker ^(%ACTION%^) ===
echo.

if /i "%ACTION%"=="clean" (
  call gradlew.bat clean --no-daemon
  if errorlevel 1 goto :fail
  set "ACTION=debug"
)

if /i "%ACTION%"=="debug" (
  call gradlew.bat assembleDebug --no-daemon
  if errorlevel 1 goto :fail
  set "APK=app\build\outputs\apk\debug\app-debug.apk"
) else if /i "%ACTION%"=="release" (
  echo NOTE: Prefer build-release-apk.bat for release builds.
  call gradlew.bat assembleRelease --no-daemon
  if errorlevel 1 goto :fail
  if exist "app\build\outputs\apk\release\app-release.apk" (
    set "APK=app\build\outputs\apk\release\app-release.apk"
  ) else (
    set "APK=app\build\outputs\apk\release\app-release-unsigned.apk"
  )
) else if /i "%ACTION%"=="test" (
  call gradlew.bat clean test assembleDebug --no-daemon
  if errorlevel 1 goto :fail
  set "APK=app\build\outputs\apk\debug\app-debug.apk"
) else (
  echo Unknown option: %ACTION%
  echo Usage: build-apk.bat [debug^|release^|clean^|test]
  exit /b 1
)

echo.
if exist "%APK%" (
  echo BUILD SUCCESSFUL
  echo APK: %CD%\%APK%
  for %%I in ("%APK%") do echo Size: %%~zI bytes
  exit /b 0
) else (
  echo BUILD finished but APK was not found at:
  echo   %CD%\%APK%
  exit /b 1
)

:fail
echo.
echo BUILD FAILED
exit /b 1
