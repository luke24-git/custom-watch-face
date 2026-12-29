cd $PSScriptRoot
if (!$env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$adb = "$env:ANDROID_HOME\platform-tools\adb.exe"

.\gradlew clean assembleDebug
if ($LASTEXITCODE -ne 0) { exit 1 }

& $adb install -r --no-streaming app\build\outputs\apk\debug\app-debug.apk
if ($LASTEXITCODE -ne 0) { exit 1 }
& $adb install -r --no-streaming watchface\build\outputs\apk\debug\watchface-debug.apk
if ($LASTEXITCODE -ne 0) { exit 1 }

$p = "it.luca.quadrantesportivo"
& $adb shell pm grant $p android.permission.WRITE_SECURE_SETTINGS
& $adb shell pm grant $p android.permission.ACTIVITY_RECOGNITION
& $adb shell cmd notification allow_listener "$p/$p.MediaListener"
& $adb shell settings put secure enabled_accessibility_services "$p/$p.LifecycleToggleAccessibilityService"
& $adb shell settings put secure accessibility_enabled 1
& $adb shell pm disable-user --user 0 com.samsung.android.mediacontroller
& $adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-watchface --es watchFaceId "$p.face"
