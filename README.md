# MDS TV OS 3.3.0

Launcher Android in landscape, progettato per la Zenyth / piattaforma MStar indicata nei test (Android 4.4.4, API 19). **Non è una ROM e non sostituisce Android, il firmware o i servizi proprietari MStar.** Non disinstalla, disabilita o modifica il launcher OEM `com.assem.launcher`.

## Interfaccia 3.2

- Home ridisegnata con dashboard, stato rete/orologio, accesso rapido, app preferite e centro TV.
- Icone vettoriali disegnate dal codice: non dipendono dai caratteri o dai font installati sul firmware.
- Barra superiore con stato Wi-Fi/rete aggiornato ogni 15 secondi e ora locale.
- Navigazione Home / App / Media / Web / Sistema / Update; focus visibile con telecomando.
- Layout landscape adattivo alla densità e alla risoluzione.

## Funzioni

### Applicazioni
- Rilevamento di `CATEGORY_LAUNCHER` e `CATEGORY_LEANBACK_LAUNCHER`.
- Duplicati rimossi per componente app.
- Avvio tramite `ComponentName`; servizi MStar senza Activity di launcher non vengono toccati.

### Media
- Selettori Android per video, audio, immagini e file.
- Elenco dei lettori multimediali installati che espongono un'attività avviabile.

### Browser MDS
- Browser basato sul `WebView` di Android: indirizzo/ricerca, Invio, indietro, avanti, ricarica e preferiti rapidi.
- Supporto JavaScript e DOM storage per i siti che lo richiedono.
- Download gestiti dal Download Manager Android.
- Non concede accesso ai file locali alle pagine web e non ignora gli errori TLS.
- **Limite:** il WebView di Android 4.4.4 è vecchio. Alcuni siti moderni, login, streaming protetti e servizi che richiedono Chromium recente possono non funzionare.

### Aggiornamenti su Android 4.4
- Il client OTA abilita TLS 1.2 solo se il provider SSL del dispositivo lo dichiara supportato; non disabilita la verifica dei certificati né quella del nome host.
- Gli errori di rete mostrano la catena delle cause, distinguendo DNS, timeout, protocollo TLS e certificati non attendibili.
- In caso di errore certificato controllare data e ora del televisore. Se il certificato CA non è presente nel vecchio archivio di Android 4.4, la release va installata manualmente oppure occorre aggiornare in modo verificato il trust store del firmware.

### MDS Mirror Center
- Nuova sezione dedicata al mirroring, accessibile dalla barra principale e dalla Home.
- Scansione delle app installate e avviabili che si presentano come ricevitori AirPlay/iMirror/AirScreen/AirServer/AirPin e Miracast/MCAST/Wi-Fi Display.
- Avvio diretto del ricevitore trovato, con priorità alle app di sistema; se non viene trovato un ricevitore Miracast, apre le impostazioni wireless del firmware.
- **iPhone usa AirPlay, non Miracast:** il mirroring nativo dell'iPhone funziona soltanto se sulla TV è presente un ricevitore AirPlay compatibile e avviabile. Un ricevitore MCAST/Miracast da solo non basta. MDS non dichiara di implementare AirPlay autonomamente.
- MDS non implementa un nuovo protocollo AirPlay: integra e avvia i ricevitori già presenti. L'effettiva compatibilità dipende dal firmware e va verificata sulla Zenyth.

### Impostazioni e diagnostica
- Collegamenti a Wi-Fi, reti, display, audio, data/ora, gestione applicazioni e info dispositivo.
- Le voci di sistema vengono mostrate se Android espone la relativa Activity. Il collegamento wireless dispone di fallback.
- Diagnostica locale: modello, versione Android, ABI CPU, RAM disponibile, memoria e stato rete.

## Aggiornamenti OTA GitHub

La pagina **Update** implementa il controllo dell'ultima GitHub Release, download progressivo, confronto SHA-256 e apertura dell'installatore Android tramite un `ContentProvider` read-only. Il controllo automatico è limitato a una volta ogni 12 ore; la verifica manuale è sempre disponibile.

- Owner: `MaestroGang`
- Repository: `MDS-TV-OS`
- API: `https://api.github.com/repos/MaestroGang/MDS-TV-OS/releases/latest`
- Il repository deve essere **pubblico** per consentire alla TV di leggere Releases senza un token GitHub nell'app.
- Ogni Release deve contenere un APK `.apk` e il corrispondente file `.apk.sha256`.
- Ogni APK OTA deve mantenere la stessa chiave di firma. Android richiede conferma nell'installatore; non è prevista installazione silenziosa senza privilegi di sistema.

### Firma persistente

Il pacchetto completo distribuito all'utente contiene una cartella separata `MDS_TV_OS_PRIVATE`, accanto alla cartella di progetto `MDS_TV_OS_FINAL`. Contiene il keystore personale e i dati per creare i GitHub Actions Secrets. **Non copiare questa cartella nel repository e non caricarla mai su GitHub.**

Crea in GitHub **Settings → Secrets and variables → Actions** i repository secrets:
- `MDS_RELEASE_KEYSTORE_BASE64`
- `MDS_RELEASE_STORE_PASSWORD`
- `MDS_RELEASE_KEY_ALIAS`
- `MDS_RELEASE_KEY_PASSWORD`

I valori sono nel pacchetto privato offline. Conserva una copia offline del file `mds-tv-release.jks`: se lo perdi, non potrai più firmare aggiornamenti compatibili.

### Pubblicazione automatica

- Push su `main`: controlli statici e compilazione APK Debug, pubblicato come Artifact GitHub.
- Tag `v*` (es. `v3.3.0`): compilazione Release firmata, SHA-256 e GitHub Release.
- La TV controlla la Release più recente e propone l'installazione se la versione è più nuova.

Per la prima adozione OTA è necessario installare una **Release firmata** (non il vecchio APK Debug) da USB o file manager. Il Debug usa application ID `it.mds.tvos.debug`; Release usa `it.mds.tvos`.

## Compilazione

- Android Studio con JDK 17 / Embedded JDK.
- Gradle 8.2, Android Gradle Plugin 8.2.2, Android SDK Platform 34.
- `minSdk 19`, `targetSdk 28`, Java 8 bytecode.

APK Debug: **Build → Build Bundle(s) / APK(s) → Build APK(s)**, in `app/build/outputs/apk/debug/app-debug.apk`.

La release firmata si genera tramite GitHub Actions usando i quattro secrets e un tag `vX.Y.Z`, oppure impostando le variabili `MDS_RELEASE_*` prima di `gradle assembleRelease`.

## Installazione e ripristino

1. Installa la prima Release firmata.
2. Mantieni installato `com.assem.launcher`.
3. Verifica avvio, telecomando, impostazioni, wireless e rete.
4. Solo dopo i test scegli MDS come launcher predefinito.
5. Per tornare indietro seleziona il launcher di fabbrica dalle impostazioni Android o cancella l'associazione predefinita. **Non disinstallare il launcher originale `com.assem.launcher`.**

## Controlli

Esegui `python3 tools/validate_project.py` per controlli statici. La CI compila Debug e Release firmata e pubblica APK + SHA-256. I controlli automatici non sostituiscono la prova sul televisore fisico: compatibilità del telecomando, receiver MCAST e AirPlay devono essere verificati sulla Zenyth. Il progetto non viene dichiarato privo di bug finché non è compilato con Android SDK e testato sulla Zenyth reale.
