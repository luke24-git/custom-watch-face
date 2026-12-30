cd $PSScriptRoot
if (!$env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"

.\gradlew clean assembleDebug
if ($LASTEXITCODE -ne 0) { exit 1 }

# Orologio (Debug wireless attivo)
.\connetti.ps1
& $adb install -r --no-streaming app\build\outputs\apk\debug\app-debug.apk
if ($LASTEXITCODE -ne 0) { exit 1 }
& $adb install -r --no-streaming watchface\build\outputs\apk\debug\watchface-debug.apk
if ($LASTEXITCODE -ne 0) { exit 1 }

$p = "it.luca.quadrantesportivo"
& $adb shell pm grant $p android.permission.WRITE_SECURE_SETTINGS
& $adb shell pm grant $p android.permission.ACTIVITY_RECOGNITION
& $adb shell pm grant $p android.permission.BODY_SENSORS
& $adb shell pm grant $p android.permission.BODY_SENSORS_BACKGROUND
& $adb shell pm grant $p android.permission.health.READ_HEART_RATE
& $adb shell pm grant $p android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND
& $adb shell cmd notification allow_listener "$p/$p.MediaListener"
& $adb shell settings put secure enabled_accessibility_services "$p/$p.LifecycleToggleAccessibilityService"
& $adb shell settings put secure accessibility_enabled 1
& $adb shell pm disable-user --user 0 com.samsung.android.mediacontroller
& $adb shell pm disable-user --user 0 com.samsung.android.wearable.media.sessions
& $adb shell settings put system screen_off_timeout 3600000
& $adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-watchface --es watchFaceId "$p.face"

# Telefono (cavo USB e Debug USB attivo)
Remove-Item Env:ANDROID_SERIAL -ErrorAction SilentlyContinue
if (-not (& $adb devices -l | Where-Object { $_ -match "\sdevice\s" -and $_ -notmatch "^\d+\.\d+\.\d+\.\d+:|_adb-tls|^emulator-" })) {
    Write-Host "Telefono non collegato via USB: salto l'app del telefono"
    exit 0
}
& $adb -d install -r phone\build\outputs\apk\debug\phone-debug.apk
if ($LASTEXITCODE -ne 0) { exit 1 }
$p = "it.luca.quadrantesportivo"
& $adb -d shell cmd notification allow_listener "$p/$p.Brani"
& $adb -d shell appops set $p GET_USAGE_STATS allow
