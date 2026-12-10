#!/usr/bin/env python3
"""Static project checks for MDS TV OS 3.3.0. Does not replace Android build/TV QA."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
JAVA_FILES = [
    ROOT / "app/src/main/java/it/mds/tvos/MainActivity.java",
    ROOT / "app/src/main/java/it/mds/tvos/UpdateInstallProvider.java",
]
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
GRADLE = ROOT / "app/build.gradle"
WORKFLOW = ROOT / ".github/workflows/android.yml"
README = ROOT / "README.md"
GITIGNORE = ROOT / ".gitignore"

errors, checks = [], []
def check(condition, message):
    (checks if condition else errors).append(message)

missing = [str(path.relative_to(ROOT)) for path in JAVA_FILES + [MANIFEST, GRADLE, WORKFLOW, README, GITIGNORE] if not path.is_file()]
check(not missing, "File sorgente e configurazione presenti" if not missing else "File mancanti: " + ", ".join(missing))
if missing:
    print("MDS TV OS — controllo statico")
    for item in errors:
        print("[ERRORE]", item)
    sys.exit(1)

sources = {p.name: p.read_text(encoding="utf-8") for p in JAVA_FILES}
main = sources["MainActivity.java"]
provider = sources["UpdateInstallProvider.java"]
manifest = MANIFEST.read_text(encoding="utf-8")
gradle = GRADLE.read_text(encoding="utf-8")
workflow = WORKFLOW.read_text(encoding="utf-8")
readme = README.read_text(encoding="utf-8")
gitignore = GITIGNORE.read_text(encoding="utf-8")

try:
    ET.parse(MANIFEST)
    check(True, "Manifest XML valido")
except ET.ParseError as exc:
    check(False, f"Manifest XML non valido: {exc}")

for token, label in [
    ('package="it.mds.tvos"', "Package coerente"),
    ('android:minSdkVersion="19"', "Compatibilita minima API 19"),
    ('android:targetSdkVersion="28"', "Target SDK conservativo per Android 4.4"),
    ('android.intent.category.HOME', "Launcher HOME registrato"),
    ('android.intent.category.LEANBACK_LAUNCHER', "Launcher Leanback registrato"),
    ('android.intent.category.LAUNCHER', "Launcher standard registrato"),
    ('android:screenOrientation="landscape"', "Orientamento landscape"),
    ('android.permission.INTERNET', "Permesso Internet browser/OTA"),
    ('android.permission.ACCESS_NETWORK_STATE', "Permesso stato rete"),
    ('android:name=".UpdateInstallProvider"', "Provider APK OTA dichiarato"),
    ('${applicationId}.updateprovider', "Authority provider variabile per build variant"),
    ('android:grantUriPermissions="true"', "Permesso temporaneo di lettura APK"),
]:
    check(token in manifest, label)

for token, label in [
    ("namespace 'it.mds.tvos'", "Namespace Gradle coerente"),
    ("versionCode 13", "Version code incrementato per aggiornamento sicuro"),
    ("versionName '3.3.0'", "Versione 3.3.0"),
    ("minSdk 19", "Min SDK 19"),
    ("targetSdk 28", "Target SDK 28"),
    ("sourceCompatibility JavaVersion.VERSION_1_8", "Bytecode Java 8"),
    ("buildConfig true", "BuildConfig OTA generato"),
    ("OTA_ENABLED", "OTA disabilitato su Debug e abilitato su Release"),
    ("MDS_GITHUB_OWNER", "Owner GitHub configurabile"),
    ("MDS_GITHUB_REPOSITORY", "Repository GitHub configurabile"),
    ("MDS_RELEASE_STORE_FILE", "Firma release configurabile"),
]:
    check(token in gradle, label)

for token, label in [
    ("java-version: '17'", "CI usa JDK 17"),
    ('platforms;android-34', "CI installa Android SDK 34"),
    ("gradle-version: '8.2'", "CI usa Gradle 8.2"),
    ("python3 tools/validate_project.py", "CI esegue controlli statici"),
    ("gradle assembleDebug", "CI compila Debug"),
    ("gradle assembleRelease", "CI compila Release"),
    ("MDS_RELEASE_KEYSTORE_BASE64", "CI usa keystore persistente da Secrets"),
    ("softprops/action-gh-release@v2", "CI pubblica Release"),
    ("sha256sum", "CI pubblica checksum SHA-256"),
    ("contents: write", "CI autorizzata a pubblicare release"),
]:
    check(token in workflow, label)

def strip_java_literals(text):
    pattern = re.compile(r'''/\*.*?\*/|//[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*' ''', re.S | re.X)
    return pattern.sub(" ", text)

for filename, source in sources.items():
    lex = strip_java_literals(source)
    for left, right in (("{", "}"), ("(", ")"), ("[", "]")):
        depth, valid = 0, True
        for ch in lex:
            if ch == left:
                depth += 1
            elif ch == right:
                depth -= 1
                if depth < 0:
                    valid = False
                    break
        valid = valid and depth == 0
        check(valid, f"{filename}: delimitatori {left}{right} bilanciati")
    check('"\n' not in source, f"{filename}: nessuna stringa Java spezzata su newline")

for token, label in [
    ("PAGE_HOME", "Home"),
    ("PAGE_APPS", "Libreria applicazioni"),
    ("PAGE_MEDIA", "Media center"),
    ("PAGE_BROWSER", "Browser integrato"),
    ("PAGE_SETTINGS", "Impostazioni"),
    ("PAGE_UPDATES", "Pagina aggiornamenti"),
    ("networkErrorMessage(Throwable error)", "Diagnostica TLS, certificati, DNS e timeout"),

    ("isAllowedReleaseAssetUrl(String address)", "Asset OTA consentiti solo da HTTPS GitHub Releases"),
    ("verifyUpdatePackage(File apk)", "Identità pacchetto e versione APK verificate prima dell'installazione"),
    ("signatureFingerprints(Signature[] signatures)", "Firma APK confrontata con quella installata"),
    ("commitVerifiedDownload(File temporary, File target)", "Sostituzione APK atomica con ripristino"),
    ("64L * 1024L * 1024L", "Limite dimensione download OTA"),
    ("setAllowUniversalAccessFromFileURLs(false)", "Browser senza accesso universale da file URL"),
    ("TLS 1.2 non disponibile dal provider SSL", "TLS legacy controlla protocolli supportati"),
    ("PAGE_MIRROR", "Centro MDS Mirror"),
    ("buildMirrorPage()", "Schermata dedicata al mirroring"),
    ("findMirrorApps(boolean airPlay)", "Rilevamento dei ricevitori installati"),
    ("openMiracastReceiver()", "Avvio ricevitore Miracast"),
    ('key.contains("mcast")', "Rilevamento ricevitore MCAST"),
    ('key.contains("imirror")', "Rilevamento ricevitore AirPlay iMirror"),
    ("WebView", "Motore browser WebView"),
    ("setJavaScriptEnabled(true)", "JavaScript browser"),
    ("openAirPlayReceiver()", "Pulsante ricevitore AirPlay iPhone"),
    ("com.ionitech.airscreen", "Rilevamento AirScreen installato"),
    ("updateDownloadRunning", "Blocco download OTA duplicati"),
    ("if (!BuildConfig.OTA_ENABLED)", "Build Debug impedita dal canale OTA release"),
    ("browserView.goBack()", "Navigazione browser indietro"),
    ("enqueueBrowserDownload", "Download browser"),
    ("IconView extends View", "Icone disegnate dal codice"),
    ("networkStatusLabel()", "Barra stato rete dinamica"),
    ("openWirelessSettings()", "Fallback impostazioni wireless"),
    ("android.settings.WIFI_DISPLAY_SETTINGS", "Intent Wi-Fi Display"),
    ("Intent.CATEGORY_LAUNCHER", "Rilevamento app standard"),
    ("android.intent.category.LEANBACK_LAUNCHER", "Rilevamento app TV"),
    ("setComponent(new ComponentName", "Avvio app tramite componente"),
    ("Settings.ACTION_WIFI_SETTINGS", "Collegamento Wi-Fi"),
    ("Settings.ACTION_DISPLAY_SETTINGS", "Collegamento display"),
    ("Settings.ACTION_SOUND_SETTINGS", "Collegamento audio"),
    ("Settings.ACTION_DATE_SETTINGS", "Collegamento data e ora"),
    ("BuildConfig.GITHUB_OWNER", "OTA punta al repo configurabile"),
    ("/releases/latest", "Ricerca ultima release GitHub"),
    ('endsWith(".apk.sha256")', "Ricerca asset checksum SHA-256"),
    ("sha256(temporary)", "Verifica integrita APK scaricato"),
    ("TLSv1.2", "Compatibilita TLS per Android legacy"),
    ("application/vnd.android.package-archive", "Installazione APK Android"),
    ("KEYCODE_BACK", "Tasto Indietro"),
    ("KEYCODE_MENU", "Menu telecomando"),
    ("com.assem.launcher", "Launcher di fabbrica preservato"),
]:
    check(token in main, label)

for token, label in [
    ("extends ContentProvider", "Provider contenuti APK"),
    ("ParcelFileDescriptor.open", "Trasferimento APK senza file URI"),
    ("MDS-TV-OS-update.apk", "Provider limita il file installabile"),
    ('android:exported="false"', "Provider non esportato"),
]:
    check(token in provider + manifest, label)

check(not (ROOT / "MDS_TV_OS_PRIVATE").exists(), "Keystore privato non incluso nel repository")
check("*.jks" in gitignore and "*.keystore" in gitignore, "Keystore esclusi dal controllo versione")
check("non disinstallare" in readme.lower(), "Procedura di recupero launcher OEM documentata")
check("non è una rom" in readme.lower(), "Limite launcher/firmware documentato")
check("AIRPLAY" in readme.upper() and "MIRACAST" in readme.upper(), "Limite iPhone e Miracast documentato")

print("MDS TV OS 3.3.0 — controllo statico")
for item in checks:
    print("[OK]", item)
for item in errors:
    print("[ERRORE]", item)
print(f"Risultato: {len(checks)} controlli superati, {len(errors)} errori")
print("NOTA: i controlli statici non sostituiscono la compilazione Android e la prova sul televisore.")
sys.exit(1 if errors else 0)
