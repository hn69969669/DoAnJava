@echo off
setlocal
set "APP_PORTABLE=true"
if not "%~1"=="" set "SERVER_PORT=%~1"
call "%~dp0CHAY_HO_SO.cmd" demo
