@echo off
rem Starts jlint with the Java found through JAVA_HOME or the PATH. jlint needs Java 25 or newer.
setlocal

set "APP_HOME=%~dp0.."
set "JAVA_CMD=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"

set "MAJOR="
for /f tokens^=3^ delims^=^" %%v in ('"%JAVA_CMD%" -version 2^>^&1 ^| findstr /i " version "') do (
  if not defined MAJOR for /f "delims=." %%m in ("%%v") do set "MAJOR=%%m"
)
if not defined MAJOR (
  echo jlint: No Java installation found. Install Java 25 or newer, or set JAVA_HOME. 1>&2
  exit /b 2
)
if %MAJOR% LSS 25 (
  echo jlint: Java 25 or newer is required, but found Java %MAJOR%. 1>&2
  echo jlint: Install Java 25 or point JAVA_HOME at it. 1>&2
  exit /b 2
)

set "JAR="
for %%f in ("%APP_HOME%\lib\jlint-cli-*-all.jar") do set "JAR=%%f"
if not defined JAR (
  echo jlint: Cannot find lib\jlint-cli-^<version^>-all.jar next to the bin directory. 1>&2
  exit /b 2
)

"%JAVA_CMD%" %JLINT_OPTS% -jar "%JAR%" %*
exit /b %ERRORLEVEL%
