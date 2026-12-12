@echo off
cd /d "%~dp0"
echo Over Visuals: installing everything needed (Java 21, Gradle, Minecraft 1.21.4, Fabric, libraries).
echo Nothing is installed into Windows: everything goes into this folder.
echo.
call "%~dp0_gradle.bat" --prepare
if errorlevel 1 (
  echo.
  echo INSTALL FAILED. Send a screenshot or the text above.
) else (
  echo.
  echo DONE. Now start OverVisualsLauncher.exe or run.bat
)
pause
