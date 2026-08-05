@echo off
setlocal EnableExtensions

REM Build Daily Mobility Tracker RELEASE APK on Windows.
REM
REM Differences from debug APK:
REM   - Build type: release (isDebuggable=false)
REM   - Output path: app\build\outputs\apk\release\
REM   - Signing: keystore.properties if present, otherwise debug keystore
REM   - Same app features/code; minify is currently off for both
REM
REM Usage:
REM   build-release-apk.bat
REM   build-release-apk.bat clean

cd /d "%~dp0"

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
echo === Debug vs Release ===
echo Debug APK:   app\build\outputs\apk\debug\app-debug.apk
echo              - debuggable, debug-signed, for development
echo Release APK: app\build\outputs\apk\release\app-release.apk
echo              - not debuggable, for sharing / sideloading
echo.

if exist "keystore.properties" (
  echo Signing: release keystore from keystore.properties
) else (
  echo Signing: debug keystore fallback
  echo          Create keystore.properties for a real release signature.
  echo          See keystore.properties.example
)

echo.
echo === Building RELEASE APK ===
echo.

if /i "%~1"=="clean" (
  call gradlew.bat clean assembleRelease --no-daemon
) else (
  call gradlew.bat assembleRelease --no-daemon
)
if errorlevel 1 goto :fail

set "APK="
if exist "app\build\outputs\apk\release\app-release.apk" (
  set "APK=app\build\outputs\apk\release\app-release.apk"
) else if exist "app\build\outputs\apk\release\app-release-unsigned.apk" (
  set "APK=app\build\outputs\apk\release\app-release-unsigned.apk"
)

echo.
if defined APK if exist "%APK%" (
  echo BUILD SUCCESSFUL
  echo Release APK: %CD%\%APK%
  for %%I in ("%APK%") do echo Size: %%~zI bytes
  echo.
  echo Install example:
  echo   adb install -r "%APK%"
  exit /b 0
)

echo BUILD finished but release APK was not found under:
echo   %CD%\app\build\outputs\apk\release\
dir /b "app\build\outputs\apk\release\" 2>nul
exit /b 1

:fail
echo.
echo BUILD FAILED
exit /b 1
