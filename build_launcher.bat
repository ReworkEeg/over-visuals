@echo off
rem Rebuilds OverVisualsLauncher.exe from launcher\*.cs with the C# compiler built into Windows.
cd /d "%~dp0"
set "CSC=%WINDIR%\Microsoft.NET\Framework64\v4.0.30319\csc.exe"
if not exist "%CSC%" set "CSC=%WINDIR%\Microsoft.NET\Framework\v4.0.30319\csc.exe"
"%CSC%" /nologo /target:winexe /out:OverVisualsLauncher.exe /win32icon:launcher\launcher.ico /r:System.Windows.Forms.dll /r:System.Drawing.dll /r:System.IO.Compression.dll /r:System.IO.Compression.FileSystem.dll /r:System.Security.dll /resource:launcher\hero.jpg,hero.jpg /codepage:65001 /optimize+ launcher\*.cs
if errorlevel 1 (echo FAILED) else (echo DONE: OverVisualsLauncher.exe)
pause
