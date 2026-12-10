$ErrorActionPreference = "Stop"
$projectRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$privateDir = Join-Path (Split-Path $projectRoot -Parent) "MDS_TV_OS_PRIVATE"
$keyStore = Join-Path $privateDir "mds-tv-release.jks"
$secretsFile = Join-Path $privateDir "GITHUB_SECRETS.txt"

if (!(Test-Path $keyStore)) { throw "Keystore non trovato: $keyStore" }
if (!(Test-Path $secretsFile)) { throw "File credenziali non trovato: $secretsFile" }
$secretText = Get-Content -Raw $secretsFile
function Read-SecretValue([string]$name, [string]$source) {
    $match = [regex]::Match($source, "(?m)^$([regex]::Escape($name))\s*=\s*(.+)$")
    if (!$match.Success) { throw "Secret non trovato nel file privato: $name" }
    return $match.Groups[1].Value.Trim()
}

$env:MDS_RELEASE_STORE_FILE = $keyStore
$env:MDS_RELEASE_STORE_PASSWORD = Read-SecretValue "MDS_RELEASE_STORE_PASSWORD" $secretText
$env:MDS_RELEASE_KEY_ALIAS = Read-SecretValue "MDS_RELEASE_KEY_ALIAS" $secretText
$env:MDS_RELEASE_KEY_PASSWORD = Read-SecretValue "MDS_RELEASE_KEY_PASSWORD" $secretText
Set-Location $projectRoot

if (!(Get-Command gradle -ErrorAction SilentlyContinue)) {
    throw "Gradle non trovato nel PATH. Avvia questo script dal terminale configurato di Android Studio oppure configura Gradle 8.2."
}

gradle assembleRelease
Write-Host "APK Release creato in app\build\outputs\apk\release\."
Write-Host "Installa questo APK per la prima adozione OTA. Non usare l'APK Debug per gli aggiornamenti futuri."
