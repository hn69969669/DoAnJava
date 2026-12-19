@echo off
setlocal
set "APP_PORTABLE=true"
if /I "%~1"=="--mau" goto demo
if not "%~1"=="" set "SERVER_PORT=%~1"
if /I "%~2"=="--mau" goto demo
call "%~dp0CHAY_HO_SO.cmd" normal
exit /b %errorlevel%
:demo
call "%~dp0CHAY_HO_SO.cmd" demo
