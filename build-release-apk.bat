@echo off
REM Convenience launcher from the repo root.
cd /d "%~dp0DailyMobilityTracker"
call build-release-apk.bat %*
exit /b %ERRORLEVEL%
