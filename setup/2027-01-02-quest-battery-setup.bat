@echo off
setlocal EnableExtensions DisableDelayedExpansion
title Quest Battery setup

rem Installs Quest Battery on a Meta Quest headset plugged in by USB, and turns on the overlay that
rem shows it in games. It only talks to the headset. It changes nothing on this PC, apart from one
rem small temporary file that it deletes at the end.

set "APP=app.questbattery"
set "TOOL=com.oculus.ovrmonitormetricsservice"
set "STORE=https://www.meta.com/experiences/ovr-metrics-tool/2372625889463779/"
set "OUT=%TEMP%\quest-battery-setup-%RANDOM%.txt"
set "ADB="
set "APK="

echo.
echo   Quest Battery setup
echo   -------------------
echo.

rem ---- Find adb and the app file: next to this file first, then in Downloads.
call :look "%~dp0."
call :look "%~dp0platform-tools"
call :look "%USERPROFILE%\Downloads"
call :look "%USERPROFILE%\Downloads\platform-tools"
if not defined ADB for %%F in (adb.exe) do if not "%%~$PATH:F"=="" set "ADB=%%~$PATH:F"
if not defined ADB goto no_adb
if not defined APK goto no_apk
echo   App file: "%APK%"
echo.

rem ---- Find the headset.
"%ADB%" start-server >nul 2>&1
:find
set "SERIAL="
set "WAITING="
set "OTHER="
"%ADB%" devices >"%OUT%" 2>&1
for /f "usebackq tokens=1,2" %%A in ("%OUT%") do call :device "%%A" "%%B"
if defined SERIAL goto found
if defined WAITING goto not_allowed
if defined OTHER goto wrong_device
echo   No headset found. Check that:
echo     - the headset is on, and plugged into this PC with a cable that carries data
echo     - developer mode is on for the headset
echo     - other programs that use the headset, such as SideQuest, are closed
goto again
:not_allowed
echo   The headset has not allowed this PC yet.
echo     - put it on and choose Allow when it asks about USB debugging
echo     - if nothing shows, unplug the cable and plug it in again
goto again
:wrong_device
echo   Found another Android device, but no Quest headset.
echo     - plug in the headset
:again
echo.
echo   Press any key to check again, or close this window to stop.
pause >nul
echo.
goto find

:found
echo   [1 of 4] Found your %MODEL%

rem ---- Install the app. Keeps its settings when it is already there.
echo   [2 of 4] Installing Quest Battery. This can take a minute.
:install
"%ADB%" -s %SERIAL% install -r "%APK%" >"%OUT%" 2>&1
findstr /c:"Success" "%OUT%" >nul
if not errorlevel 1 goto installed
findstr /c:"INSTALL_FAILED_UPDATE_INCOMPATIBLE" "%OUT%" >nul
if not errorlevel 1 goto other_key
findstr /c:"INSTALL_FAILED_VERSION_DOWNGRADE" "%OUT%" >nul
if not errorlevel 1 goto keep_newer
findstr /c:"INSTALL_FAILED_INSUFFICIENT_STORAGE" "%OUT%" >nul
if not errorlevel 1 goto no_space
goto failed

:other_key
echo.
echo   An older Quest Battery is installed that was signed with a different key, so Android
echo   will not update it. It has to be removed first. Only its settings are lost.
set "ANSWER="
set /p "ANSWER=  Remove the old one and continue? Type Y and press Enter: "
if /i not "%ANSWER%"=="Y" goto stopped
"%ADB%" -s %SERIAL% uninstall %APP% >"%OUT%" 2>&1
findstr /c:"Success" "%OUT%" >nul
if errorlevel 1 goto failed
echo   Removed. Installing again.
goto install

:keep_newer
echo            The headset already has a newer version, so that one stays.

:installed
rem Older headset software has no such permission and allows notifications anyway.
"%ADB%" -s %SERIAL% shell -n pm grant %APP% android.permission.POST_NOTIFICATIONS >nul 2>&1

rem ---- Meta's tool draws over games. It has to come from the store, with the owner's account.
set "ASKED="
:tool
"%ADB%" -s %SERIAL% shell -n pm path %TOOL% >"%OUT%" 2>&1
findstr /b /c:"package:" "%OUT%" >nul
if not errorlevel 1 goto have_tool
if defined ASKED goto tool_missing
set "ASKED=1"
echo   [3 of 4] OVR Metrics Tool by Meta is missing. It is free, and shows the battery over games.
"%ADB%" -s %SERIAL% shell -n am start -a android.intent.action.VIEW -d "%STORE%" >nul 2>&1
echo            Its store page should now be open in the headset. If not, search the store for it.
goto ask_tool
:tool_missing
echo            Still not installed.
:ask_tool
set "ANSWER="
set /p "ANSWER=           Press Enter once it is installed, or type S and press Enter to skip: "
if /i "%ANSWER%"=="S" goto no_tool
goto tool

:have_tool
echo   [3 of 4] OVR Metrics Tool is installed
call :setting ENABLE_OVERLAY
call :setting DISABLE_GRAPH
call :setting ENABLE_STATS
call :setting ENABLE_STAT --es stat battery_level_percentage
"%ADB%" -s %SERIAL% shell -n am start -n %APP%/.MainActivity >"%OUT%" 2>&1
findstr /c:"Starting" "%OUT%" >nul
if errorlevel 1 goto failed
echo   [4 of 4] Overlay turned on, and Quest Battery opened
echo.
echo   Almost done. Two switches are left, and both are in the headset:
echo     1. In Quest Battery, switch on Battery readout.
echo     2. Choose Open OVR Metrics Tool there, and switch on Display Debug Data on Overlay.
echo   Then start your game, or restart it if it was running.
goto end

:no_tool
"%ADB%" -s %SERIAL% shell -n am start -n %APP%/.MainActivity >nul 2>&1
echo   [4 of 4] Quest Battery is installed and open. Without OVR Metrics Tool it cannot show
echo            over games. Run this file again once you have the tool.
goto end

:no_adb
echo   Cannot find adb.exe. Put this file in your platform-tools folder, next to adb.exe,
echo   and run it from there. Do not run it from inside a zip file.
goto end
:no_apk
echo   Cannot find the app file, 2027-01-02-quest-battery-v1.0.apk.
echo   Put it in the same folder as this file and run this again.
goto end
:no_space
echo   The headset is out of storage. Free some space and run this again.
goto end
:stopped
echo   Stopped. Nothing was changed.
goto end
:failed
echo.
echo   That did not work. This is what the headset answered:
echo.
type "%OUT%"
echo.
echo   Send Claude a picture of this window to get it fixed.

:end
if exist "%OUT%" del "%OUT%"
echo.
echo   Press any key to close.
pause >nul
exit /b

rem ---- Looks in one folder for adb and the app file. The last name in the list is the newest.
:look
if not defined ADB if exist "%~1\adb.exe" set "ADB=%~f1\adb.exe"
if defined APK exit /b
for /f "delims=" %%F in ('dir /b /a-d /on "%~1\*quest-battery-v*.apk" 2^>nul') do set "APK=%~f1\%%F"
exit /b

rem ---- Takes one line of "adb devices": the serial number and the state.
:device
if "%~2"=="unauthorized" set "WAITING=1"
if "%~2"=="offline" set "WAITING=1"
if not "%~2"=="device" exit /b
if defined SERIAL exit /b
set "NAME="
for /f "delims=" %%M in ('call "%ADB%" -s %~1 shell -n getprop ro.product.model 2^>nul') do set "NAME=%%M"
echo "%NAME%" | findstr /i /c:"Quest" >nul
if errorlevel 1 (
    set "OTHER=1"
    exit /b
)
set "SERIAL=%~1"
set "MODEL=%NAME%"
exit /b

rem ---- Sends one setting to OVR Metrics Tool, which may not have been opened yet.
:setting
"%ADB%" -s %SERIAL% shell -n am broadcast --include-stopped-packages -n %TOOL%/.SettingsBroadcastReceiver -a %TOOL%.%* >nul 2>&1
exit /b
