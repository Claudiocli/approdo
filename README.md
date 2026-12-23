# Approdo

Browser e downloader per Fire TV, pensato per il telecomando.

- Indirizzi e ricerca (DuckDuckGo, Google, Bing)
- Browser con puntatore virtuale, preferiti, cronologia, video a schermo intero
- Download con avanzamento e annullamento; installazione degli APK
- Gestore file: esplora memoria interna e USB; apri, installa, rinomina, copia,
  sposta, elimina, crea cartelle ([privacy](PRIVACY.md))
- Solo API Android di base, nessuna libreria esterna. minSdk 22 (Fire OS 5)

Non funziona sui dispositivi con Vega OS, che non eseguono APK Android.

## Scaricare

**[approdo.apk](https://github.com/Claudiocli/approdo/releases/latest/download/approdo.apk)** (ultima versione)

## Accesso ai file

Nella scheda "File" premi "Autorizza l'accesso a tutti i file". Se la TV non
mostra la schermata (alcune con Fire OS 8), da computer:

    adb shell appops set --uid it.approdo.tv MANAGE_EXTERNAL_STORAGE allow

Le cartelle `Android/data` delle altre app restano protette dal sistema.

## Telecomando (nel browser)

| Tasto | Azione |
|---|---|
| Frecce | muovono il puntatore (in cima alla pagina, "su" va alla barra) |
| OK | clic |
| ◀◀ / ▶▶ | scorrono la pagina |
| ☰ | barra degli indirizzi |
| Indietro | pagina precedente, poi Home |

## Compilare

Servono JDK 17+, Gradle 8.9+ e l'SDK Android (platform 36).

    gradle assembleRelease   # app/build/outputs/apk/release/app-release.apk
    tests/run.sh             # prove di indirizzi e download, senza SDK

## Installare sulla Fire TV

1. Impostazioni › La mia Fire TV › Opzioni sviluppatore: attiva "Debug ADB"
   (se la voce manca: Informazioni, premi 7 volte sul nome del dispositivo).
2. Dal computer: `adb connect IP_DELLA_TV` e poi `adb install approdo.apk`.\
   In alternativa scarica il link qui sopra direttamente sulla TV, se hai già un downloader.
3. Per installare app da Approdo, autorizzalo in "Installa app sconosciute".

## Pubblicazione

Ogni push su `master` che tocca l'app la compila e aggiorna la release della
versione corrente (`versionName` in `app/build.gradle`).

Per poter aggiornare l'app senza disinstallarla serve una chiave di firma fissa.
In Settings › Secrets and variables › Actions crea `KEYSTORE_BASE64` (il file
della chiave codificato in base64, alias `approdo`) e `KEYSTORE_PASSWORD`.
Senza, l'APK è firmato con una chiave di prova diversa a ogni compilazione.

## Limiti della versione 1.0

- I download continuano solo finché il sistema tiene viva l'app.
- Una sola scheda del browser.
- Non sono supportati i link `blob:` e `data:`.
