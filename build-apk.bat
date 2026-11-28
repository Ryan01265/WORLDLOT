@echo off
setlocal
cd /d "%~dp0"

echo [WORLDLOT] Verifica licenze Android SDK (se disponibile sdkmanager)...
if defined ANDROID_HOME if exist "%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" (
    (for /l %%i in (1,1,20) do @echo y) | "%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" --licenses >nul 2>&1
    call "%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-36.1" "build-tools;36.0.0" >nul 2>&1
)

echo [WORLDLOT] Compilazione APK Debug in corso...
call "%~dp0gradlew.bat" :app:assembleDebug --no-daemon --stacktrace
if errorlevel 1 (
    echo.
    echo [ERRORE] Compilazione fallita. Verifica di avere JDK 17 o 21 e Android SDK 36.1 installati.
    exit /b 1
)

copy /Y "%~dp0app\build\outputs\apk\debug\app-debug.apk" "%~dp0WORLDLOT.apk" >nul
echo.
echo [OK] APK generato con successo: %~dp0WORLDLOT.apk
endlocal
