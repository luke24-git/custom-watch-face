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

Gli indirizzi compaiono sull'orologio (le due porte sono diverse).

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb pair IP:PORTA_ASSOCIAZIONE CODICE
& $adb connect IP:PORTA
```

Se un comando risponde `more than one device`, eseguire
`$env:ANDROID_SERIAL = "IP:PORTA"` (la stessa usata in `connect`).

## 2. Compilare e installare (dalla cartella della repo)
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
