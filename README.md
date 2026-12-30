# Quadrante Sportivo - Galaxy Watch 4

![Quadrante](docs/quadrante.png)

## Cosa fa
- Ora, data, batteria, passi, km, battito, calorie stimate dai passi
- Tasto Allenamento (Samsung Health) e comandi musicali
- NFC acceso con Google Wallet, spento circa 10 s dopo l'uscita
- Posizione accesa con Samsung Health e in allenamento, poi spenta

Valori in rosso: batteria <= 20%, battito >= 120, meno di 6000 passi dopo le 18.

## Prima di iniziare
- Sul PC: Android Studio (include il JDK) e Android SDK con piattaforma 37
- Sull'orologio: Google Wallet (con una carta) e Samsung Health configurati

## 1. Collegare l'orologio
Sull'orologio: Impostazioni > Info orologio > Informazioni software, toccare 7 volte
"Versione software". In Opzioni sviluppatore attivare Debug ADB e Debug wireless.
PC e orologio sulla stessa rete Wi-Fi.

Poi, dalla cartella della repo:
```powershell
.\connetti.ps1
```
La prima volta lo script chiede il codice di associazione (sull'orologio: Debug wireless >
Associa nuovo dispositivo).

## 2. Compilare e installare (dalla cartella della repo)
Per i comandi `& $adb` qui sotto:
```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
```

```powershell
.\installa.ps1
```
Compila, installa, concede i permessi, attiva il servizio NFC/posizione,
disattiva il controller multimediale Samsung e imposta il quadrante.

Attenzione: sostituisce l'elenco dei servizi di accessibilità già attivi.

Se l'installazione fallisce perché l'app è firmata con un'altra chiave
(per esempio da un altro PC), disinstallarla e rilanciare lo script:
```powershell
& $adb uninstall it.luca.quadrantesportivo.face
& $adb uninstall it.luca.quadrantesportivo
```

Per riattivare il controller multimediale Samsung:
```powershell
& $adb shell pm enable com.samsung.android.mediacontroller
```

## 3. A mano sull'orologio
- Doppia pressione del tasto: Google Wallet (Impostazioni > Funzioni avanzate > Personalizza tasti)
- Alla fine spegnere Debug ADB e Debug wireless

## 4. Se qualcosa non va

### Collegare di nuovo l'orologio
Con l'orologio già associato e Debug wireless attivo:
```powershell
.\connetti.ps1
```

### Il titolo del brano non compare sul quadrante
Telefono collegato via USB (Debug USB attivo). Riavvia l'ascolto delle notifiche:
```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$p = "it.luca.quadrantesportivo"
& $adb -d shell cmd notification disallow_listener "$p/$p.Brani"
& $adb -d shell cmd notification allow_listener "$p/$p.Brani"
```

### Icona musicale in basso sul quadrante
La mostra il servizio multimediale Samsung. Per disattivarlo:
```powershell
.\connetti.ps1
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" -s $env:ANDROID_SERIAL shell pm disable-user --user 0 com.samsung.android.wearable.media.sessions
```
Se l'icona resta, riavviare l'orologio. Si perdono i controlli multimediali di sistema.
Per riattivarli, usare lo stesso comando con `pm enable` al posto di `pm disable-user --user 0`.
