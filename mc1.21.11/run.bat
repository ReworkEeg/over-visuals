@echo off
cd /d "%~dp0"
echo Starting Minecraft 1.21.11 with Over Visuals.
echo Everything needed is installed automatically on the first start (5-15 minutes), then it starts fast.
echo.
call "%~dp0_gradle.bat" runClient
if errorlevel 1 echo. & echo FAILED. Send a screenshot or the text of the error above.
pause
