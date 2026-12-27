@echo off
setlocal
set "GAME=%~dp0QuickTweaks"
set "JAVA=%~dp0..\jre\bin"
if not exist "%GAME%\Unciv.jar" (
    echo Could not find QuickTweaks\Unciv.jar. Extract the entire Quick Tweaks folder first.
    pause
    exit /b 1
)
if not exist "%JAVA%\javaw.exe" (
    echo Place the Quick Tweaks folder next to Unciv.exe and the jre folder.
    echo Use the Unciv 4.22.3 Windows 64-bit download. See README.md.
    pause
    exit /b 1
)
cd /d "%GAME%" || exit /b 1
if /i "%~1"=="--version" goto version
start "" "%JAVA%\javaw.exe" "-Duser.home=%GAME%" -Xmx4G -jar "%GAME%\Unciv.jar" "--data-dir=%GAME%"
exit /b %errorlevel%
:version
"%JAVA%\java.exe" "-Duser.home=%GAME%" -jar "%GAME%\Unciv.jar" --version
exit /b %errorlevel%
