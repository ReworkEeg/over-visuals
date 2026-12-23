@echo off
rem Over Visuals: automatic setup of everything that is needed, then runs the given Gradle task.
rem   [1/3] Java 21  - found on the PC (JDK 21-23) or downloaded once into .tools\jdk
rem   [2/3] Gradle   - downloaded once into .gradle-dist
rem   [3/3] Minecraft 1.21.11, Fabric, libraries, game assets - downloaded once into .gradle-home
rem Usage: _gradle.bat <task...>   or   _gradle.bat --prepare  (only install, run nothing)
rem Gradle uses its own settings folder (.gradle-home), so broken global settings in %USERPROFILE%\.gradle
rem (for example org.gradle.java.home from another project) cannot break the start.
setlocal EnableDelayedExpansion
cd /d "%~dp0"
set "ROOT=%~dp0"
set "GRADLE_USER_HOME=%ROOT%.gradle-home"
set "GRADLE_OPTS="
set "JAVA_OPTS="
set "JAVA_TOOL_OPTIONS="
set "MARK=%GRADLE_USER_HOME%\ov-ready-137.txt"

rem ================= [1/3] Java 21 =================
echo [1/3] Java 21...
set "JH="
call :try "%ROOT%.tools\jdk"
if not defined JH if defined JAVA_HOME call :try "%JAVA_HOME%"
if not defined JH (
  for /f "delims=" %%p in ('where javac 2^>nul') do if not defined JH call :try "%%~dpp.."
)
if not defined JH (
  for /d %%d in ("%ProgramFiles%\Eclipse Adoptium\jdk-2*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\jdk-2*" "%ProgramFiles%\Java\jdk-2*" "%ProgramFiles%\Microsoft\jdk-2*" "%ProgramFiles%\Zulu\zulu-2*") do if not defined JH call :try "%%~d"
)
if not defined JH call :getjdk
if not defined JH goto nojava
echo       OK: !JH!
set "JAVA_HOME=!JH!"
set "PATH=!JH!\bin;%PATH%"

rem ================= [2/3] Gradle =================
echo [2/3] Gradle 8.14.3...
set "GDIR=%ROOT%.gradle-dist"
set "GBAT=%GDIR%\gradle-8.14.3\bin\gradle.bat"
if exist "%GBAT%" goto gradleok
echo       downloading (one time only, ~130 MB)...
if not exist "%GDIR%" mkdir "%GDIR%"
call :fetch "https://services.gradle.org/distributions/gradle-8.14.3-bin.zip" "%GDIR%\gradle.zip"
if errorlevel 1 goto nodownload
call :unzip "%GDIR%\gradle.zip" "%GDIR%"
del /q "%GDIR%\gradle.zip" 2>nul
if not exist "%GBAT%" goto nodownload
:gradleok
echo       OK

rem ================= [3/3] Minecraft, Fabric, libraries =================
echo [3/3] Minecraft 1.21.11, Fabric and libraries...
if exist "%MARK%" goto ready
echo       first time only: downloading the game and libraries, this takes 5-15 minutes...
set /a TRY=0
:prepare
set /a TRY+=1
call "%GBAT%" "-Dorg.gradle.java.home=!JH!" downloadAssets classes --stacktrace
if not errorlevel 1 goto prepared
if !TRY! GEQ 3 goto prepfail
echo       download was interrupted, retry !TRY! of 2 in 5 seconds...
timeout /t 5 /nobreak >nul
goto prepare
:prepared
> "%MARK%" echo ready
:ready
echo       OK
if /i "%~1"=="--prepare" exit /b 0

call "%GBAT%" "-Dorg.gradle.java.home=!JH!" %* --stacktrace
exit /b %errorlevel%

rem ---------------------------------------------------------------------------
rem :try <folder> - takes the folder if bin\javac.exe is version 21..23
rem (Gradle 8.14.3 and Fabric Loom do not run on Java 24+, so a newer JDK is skipped)
:try
set "CAND=%~f1"
if not exist "%CAND%\bin\javac.exe" exit /b 0
set "JV="
for /f "tokens=2" %%v in ('^""%CAND%\bin\javac.exe" -version 2^>^&1^"') do set "JV=%%v"
set "JMAJOR="
for /f "delims=.-+" %%m in ("%JV%") do set "JMAJOR=%%m"
if not defined JMAJOR exit /b 0
set /a JNUM=JMAJOR 2>nul
if %JNUM% LSS 21 exit /b 0
if %JNUM% GTR 23 exit /b 0
set "JH=%CAND%"
exit /b 0

rem :getjdk - portable JDK 21 (Eclipse Temurin) into .tools\jdk
:getjdk
echo       JDK 21 not found ^(JDK 24+ does not work with Gradle 8.14.3^).
echo       downloading portable JDK 21 (one time only, ~190 MB)...
set "TOOLS=%ROOT%.tools"
if exist "%TOOLS%\jdk" rmdir /s /q "%TOOLS%\jdk"
if exist "%TOOLS%\unpacked" rmdir /s /q "%TOOLS%\unpacked"
if not exist "%TOOLS%" mkdir "%TOOLS%"
call :fetch "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jdk/hotspot/normal/eclipse" "%TOOLS%\jdk.zip"
if errorlevel 1 exit /b 0
call :unzip "%TOOLS%\jdk.zip" "%TOOLS%\unpacked"
del /q "%TOOLS%\jdk.zip" 2>nul
for /f "delims=" %%d in ('dir /b /ad "%TOOLS%\unpacked" 2^>nul') do if not exist "%TOOLS%\jdk" move "%TOOLS%\unpacked\%%d" "%TOOLS%\jdk" >nul
rmdir /s /q "%TOOLS%\unpacked" 2>nul
call :try "%TOOLS%\jdk"
exit /b 0

rem :fetch <url> <file> - curl (fast, resumes, retries), then PowerShell as a fallback
:fetch
set "FURL=%~1"
set "FOUT=%~2"
if exist "%FOUT%" del /q "%FOUT%"
for /l %%i in (1,1,3) do (
  if not exist "!FOUT!" (
    curl.exe -fL --retry 3 --retry-delay 3 -C - -o "!FOUT!.part" "!FURL!" && move /y "!FOUT!.part" "!FOUT!" >nul
  )
)
if exist "%FOUT%" exit /b 0
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol='Tls12'; Invoke-WebRequest -UseBasicParsing $env:FURL -OutFile $env:FOUT"
if exist "%FOUT%" exit /b 0
exit /b 1

rem :unzip <zip> <folder> - built-in tar (fast), then PowerShell as a fallback
:unzip
set "UZ=%~1"
set "UD=%~2"
if not exist "%UD%" mkdir "%UD%"
tar -xf "%UZ%" -C "%UD%" 2>nul
if not errorlevel 1 exit /b 0
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Expand-Archive -Force -LiteralPath $env:UZ -DestinationPath $env:UD"
exit /b 0

:nojava
echo.
echo ERROR: could not download JDK 21. Check the internet connection and run again,
echo or install "Temurin JDK 21" from https://adoptium.net
exit /b 1

:nodownload
echo.
echo ERROR: could not download Gradle. Check the internet connection and run again.
exit /b 1

:prepfail
echo.
echo ERROR: could not download Minecraft libraries 3 times in a row.
echo Check the internet connection (VPN/antivirus can block it) and run again - finished parts are kept.
exit /b 1
