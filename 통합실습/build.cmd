@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion
pushd "%~dp0"
set "JAVAC=javac"
if defined JAVA_HOME set "JAVAC=%JAVA_HOME%\bin\javac.exe"
if not exist target\classes mkdir target\classes
(
for /r "%~dp0src\UI" %%f in (*.java) do (
  set "SOURCE=%%f"
  echo "!SOURCE:\=/!"
)
for /r "%~dp0src\server" %%f in (*.java) do (
  set "SOURCE=%%f"
  echo "!SOURCE:\=/!"
)
for /r "%~dp0src\GameLogic\src\main\java" %%f in (*.java) do (
  set "SOURCE=%%f"
  echo "!SOURCE:\=/!"
)
) > target\sources.txt
"%JAVAC%" --release 21 -encoding UTF-8 -cp "lib\gson-2.13.1.jar" -d target\classes @target\sources.txt
if errorlevel 1 (popd & exit /b 1)
xcopy "hwatu_image\*" "target\classes\resource\hwatu_image\" /E /I /Y >nul
if errorlevel 1 (popd & exit /b 1)
xcopy "bgm\*" "target\classes\resource\bgm\" /E /I /Y >nul
if errorlevel 1 (popd & exit /b 1)
echo BUILD PASSED
popd
