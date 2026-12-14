@echo off
chcp 65001 >nul
setlocal
pushd "%~dp0"
set "JAVA=java"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
if not exist target\classes\server\ServerMain.class call build.cmd
if errorlevel 1 (popd & exit /b 1)
"%JAVA%" -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 -cp "target\classes;lib\gson-2.13.1.jar" gsg.client.ui.ClientMain localhost 9999 A
popd
