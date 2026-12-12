@echo off
cd /d "%~dp0"
call "%~dp0_gradle.bat" build
if errorlevel 1 goto fail
echo.
echo DONE. Mod file is in build\libs
explorer "%~dp0build\libs"
pause
exit /b 0
:fail
echo.
echo FAILED. Send a screenshot or the text of the error above.
pause
exit /b 1
