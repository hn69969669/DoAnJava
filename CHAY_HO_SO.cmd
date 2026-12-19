@echo off
setlocal
cd /d "%~dp0"
set "JAR=goc-tin-0.1.0-SNAPSHOT.jar"
if exist pom.xml set "JAR=target\goc-tin-0.1.0-SNAPSHOT.jar"
if not exist "%JAR%" (
  echo Chua co JAR. Can dung Maven Wrapper de dung ung dung.
  exit /b 1
)
set "JAVA_EXE=java.exe"
if defined JAVA_HOME set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
call :is21
if not errorlevel 1 goto javaReady
for /d %%J in ("%LOCALAPPDATA%\Programs\Microsoft OpenJDK\jdk-21*") do if exist "%%~J\bin\java.exe" (
  set "JAVA_HOME=%%~J"
  set "JAVA_EXE=%%~J\bin\java.exe"
  call :is21
  if not errorlevel 1 goto javaReady
)
set "JAVA_HOME="
set "JAVA_EXE=java.exe"
if exist "ung-dung\windows-x64\java-21-runtime\bin\java.exe" for %%J in ("ung-dung\windows-x64\java-21-runtime\bin\java.exe") do set "JAVA_EXE=%%~sJ"

call :is21
if errorlevel 1 (
  echo Can JDK 21. Xem README.md.
  pause
  exit /b 1
)
:javaReady
set "MODE="
if /I "%~1"=="demo" set "MODE=demo"
if /I "%~1"=="normal" set "MODE=normal"
if /I "%~1"=="personal" set "MODE=personal"
if /I "%~1"=="connected" set "MODE=personal"
if defined MODE goto chosen
choice /C DTC /M "D = Demo, T = Thong thuong, C = Ca nhan"
if errorlevel 4 exit /b 1
if errorlevel 3 (set "MODE=personal") else if errorlevel 2 (set "MODE=normal") else (set "MODE=demo")
:chosen
set "APP_LIBRARY=mac-dinh"
if /I "%~1"=="connected" (
  set "APP_LIBRARY=youtube-ca-nhan"
)
if "%~1"=="" set /p "APP_LIBRARY=Ten ho so (a-z, 0-9, -, _, Enter de dung mac-dinh): "
if not defined SERVER_PORT if "%MODE%"=="personal" set "SERVER_PORT=8096"
if not defined SERVER_PORT set "SERVER_PORT=8080"
powershell.exe -NoProfile -Command "if ($env:APP_LIBRARY -cnotmatch '^[a-z0-9][a-z0-9_-]{0,31}$' -or $env:SERVER_PORT -notmatch '^[0-9]{1,5}$' -or [int]$env:SERVER_PORT -notin (1..65535)) { exit 1 }; if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains [int]$env:SERVER_PORT) { exit 2 }"
if errorlevel 1 (
  echo Ho so hoac cong khong hop le, hoac cong dang ban. Dung phien cu hoac dat SERVER_PORT khac.
  pause
  exit /b 1
)
echo Goc Tin - %MODE% - http://127.0.0.1:%SERVER_PORT% - Ctrl+C de dung
if /I "%APP_PORTABLE%"=="true" set "APP_LIBRARY="
if not defined APP_OPEN_BROWSER set "APP_OPEN_BROWSER=true"
if not defined APP_SYNC_SCHEDULED_ENABLED set "APP_SYNC_SCHEDULED_ENABLED=true"
if not defined APP_YOUTUBE_PUBLIC_SYNC_ENABLED set "APP_YOUTUBE_PUBLIC_SYNC_ENABLED=true"
if "%MODE%"=="demo" (
  set "GOCTIN_YOUTUBE_SYNC_ENABLED=false"
  set "APP_SYNC_SCHEDULED_ENABLED=false"
  set "APP_YOUTUBE_PUBLIC_SYNC_ENABLED=false"
  set "APP_TRANSLATION_ENABLED=false"
  set "YOUTUBE_API_KEY="
)
"%JAVA_EXE%" -XX:TieredStopAtLevel=1 -jar "%JAR%" --spring.profiles.active=%MODE% --server.address=127.0.0.1 --server.port=%SERVER_PORT%
set "RC=%ERRORLEVEL%"
if not "%RC%"=="0" pause
exit /b %RC%

:is21
"%JAVA_EXE%" -XshowSettings:properties -version 2>&1 | findstr /E /C:"java.specification.version = 21" >nul
exit /b %errorlevel%
