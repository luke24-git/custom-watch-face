# Quadrante Sportivo - Galaxy Watch 4

![Quadrante](docs/quadrante.png)

## Cosa fa
- Ora, data, batteria, passi, km, battito, calorie stimate dai passi
- Tasto Allenamento (Samsung Health) e comandi musicali
- Titolo e artista del brano che suona sul telefono (provato con YT Music)
- Tasti casuale e ripetizione, con icona che segue lo stato di YT Music
- Dopo 2 minuti di pausa il brano si toglie dal quadrante
- NFC acceso con Google Wallet, spento circa 10 s dopo l'uscita
- Posizione accesa con Samsung Health e in allenamento, poi spenta

Valori in rosso: batteria <= 20%, battito >= 120, meno di 6000 passi dopo le 18.

## Cosa serve
Un PC Windows, un Galaxy Watch 4, il telefono Android abbinato all'orologio e un cavo USB.

## 1. Preparare il PC
```powershell
winget install --id Git.Git -e
winget install --id Google.AndroidStudio -e
```
Aprire Android Studio, completare la configurazione iniziale e in SDK Manager installare
Android SDK Platform 37 e Platform-Tools. Poi chiudere e riaprire PowerShell.

## 2. Preparare orologio e telefono
- Orologio: Impostazioni > Info orologio > Informazioni software, toccare 7 volte
  "Versione software". In Opzioni sviluppatore attivare Debug ADB e Debug wireless.
  Stessa rete Wi-Fi del PC.
- Orologio: configurare Google Wallet (con una carta) e Samsung Health.
- Telefono: attivare le Opzioni sviluppatore e il Debug USB, collegare il cavo e
  accettare la richiesta.

## 3. Scaricare e installare
```powershell
cd "$env:USERPROFILE\Desktop"
git clone https://github.com/luke24-git/custom-watch-face.git
cd custom-watch-face
powershell -ExecutionPolicy Bypass -File .\installa.ps1
```
La prima volta lo script chiede il codice di associazione (sull'orologio: Debug wireless >
Associa nuovo dispositivo).

Lo script compila, installa su orologio e telefono, concede i permessi, attiva il servizio
NFC/posizione, disattiva i controlli multimediali Samsung (e la loro icona in basso),
tiene lo schermo acceso fino a un'ora e imposta il quadrante.

Attenzione: sostituisce l'elenco dei servizi di accessibilità già attivi sull'orologio.

## 4. A mano sull'orologio
- Doppia pressione del tasto: Google Wallet (Impostazioni > Funzioni avanzate > Personalizza tasti)
- Alla fine spegnere Debug ADB e Debug wireless

## Se qualcosa non va
Per i comandi qui sotto, dalla cartella della repo:
```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
.\connetti.ps1
```

### Installazione fallita per firma diversa (app installata da un altro PC)
```powershell
& $adb -s $env:ANDROID_SERIAL uninstall it.luca.quadrantesportivo.face
& $adb -s $env:ANDROID_SERIAL uninstall it.luca.quadrantesportivo
& $adb -d uninstall it.luca.quadrantesportivo
powershell -ExecutionPolicy Bypass -File .\installa.ps1
```

### Il titolo del brano non compare
Con il telefono collegato via USB:
```powershell
$p = "it.luca.quadrantesportivo"
& $adb -d shell cmd notification disallow_listener "$p/$p.Brani"
& $adb -d shell cmd notification allow_listener "$p/$p.Brani"
```

### Riattivare i controlli multimediali Samsung
```powershell
& $adb -s $env:ANDROID_SERIAL shell pm enable com.samsung.android.mediacontroller
& $adb -s $env:ANDROID_SERIAL shell pm enable com.samsung.android.wearable.media.sessions
```
