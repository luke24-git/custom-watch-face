# Quadrante Sportivo - Galaxy Watch 4

![Quadrante](docs/quadrante.png)

## Cosa fa
- Ora, data, batteria, passi, km, battito, calorie stimate dai passi
- Tasto Allenamento (Samsung Health) e comandi musicali
- NFC acceso con Google Wallet, spento circa 10 s dopo l'uscita
- Posizione accesa con Samsung Health e in allenamento, poi spenta

Valori in rosso: batteria <= 20%, battito >= 120, meno di 6000 passi dopo le 18.

## Prima di iniziare
- Sul PC: Android SDK Platform-Tools (adb) e questa repo
- Sull'orologio: Google Wallet (con una carta) e Samsung Health configurati

## 1. Collegare l'orologio
Sull'orologio: Impostazioni > Info orologio > Informazioni software, toccare 7 volte
"Versione software". In Opzioni sviluppatore attivare Debug ADB e Debug wireless.
PC e orologio sulla stessa rete Wi-Fi.

Gli indirizzi compaiono sull'orologio (le due porte sono diverse).

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb pair IP:PORTA_ASSOCIAZIONE CODICE
& $adb connect IP:PORTA
```

Se un comando risponde `more than one device`, eseguire
`$env:ANDROID_SERIAL = "IP:PORTA"` (la stessa usata in `connect`).

## 2. Installare (dalla cartella della repo)

Scaricare `controlli.apk` e `quadrante.apk` dall'ultima release
e metterli nella cartella `apk\` della repo (crearla se manca).

```powershell
cd "$env:USERPROFILE\Desktop\custom-watch-face"   # adattare se la repo è altrove
& $adb install -r --no-streaming apk\controlli.apk
& $adb install -r --no-streaming apk\quadrante.apk
```

## 3. Permessi
```powershell
$p = "it.luca.quadrantesportivo"
& $adb shell pm grant $p android.permission.WRITE_SECURE_SETTINGS
& $adb shell pm grant $p android.permission.ACTIVITY_RECOGNITION
& $adb shell cmd notification allow_listener "$p/$p.MediaListener"
```

## 4. Servizio NFC e posizione
Attenzione: sostituisce l'elenco dei servizi di accessibilita gia attivi.
```powershell
& $adb shell settings put secure enabled_accessibility_services "$p/$p.LifecycleToggleAccessibilityService"
& $adb shell settings put secure accessibility_enabled 1
```

## 5. Disattivare il controller multimediale Samsung
Evita che si apra sopra il quadrante quando parte la musica.
```powershell
& $adb shell pm disable-user --user 0 com.samsung.android.mediacontroller
```
Per riattivarlo:
```powershell
& $adb shell pm enable com.samsung.android.mediacontroller
```

## 6. Attivare il quadrante
```powershell
& $adb shell am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation set-watchface --es watchFaceId it.luca.quadrantesportivo.face
```

## 7. A mano sull'orologio
- Doppia pressione del tasto: Google Wallet (Impostazioni > Funzioni avanzate > Personalizza tasti)
- Alla fine spegnere Debug ADB e Debug wireless