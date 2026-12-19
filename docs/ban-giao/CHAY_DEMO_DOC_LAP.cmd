@echo off
setlocal
cd /d "%~dp0"
set "JAR=goc-tin-0.1.0-SNAPSHOT.jar"
set "GOCTIN_JAVA=java.exe"
if defined JAVA_HOME set "GOCTIN_JAVA=%JAVA_HOME%\bin\java.exe"
"%GOCTIN_JAVA%" -XshowSettings:properties -version 2>&1 | findstr /E /C:"java.specification.version = 21" >nul
if errorlevel 1 (
  echo Can Java 21. Chon Java 21 tu JAVA_HOME hoac PATH.
  pause
  exit /b 1
)
if not exist "%JAR%" (
  echo Can dat %JAR% cung thu muc voi lenh chay demo.
  pause
  exit /b 1
)
if not defined APP_LIBRARY set "APP_LIBRARY=mac-dinh"
if not defined SERVER_PORT set "SERVER_PORT=8080"
echo Demo offline tai http://127.0.0.1:%SERVER_PORT% . Nhan Ctrl+C de dung.
"%GOCTIN_JAVA%" -jar "%JAR%" --spring.profiles.active=demo --server.address=127.0.0.1 --app.sync.scheduled-enabled=false
exit /b %ERRORLEVEL%
