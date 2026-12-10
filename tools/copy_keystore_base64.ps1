$ErrorActionPreference = "Stop"
$projectRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$privateDir = Join-Path (Split-Path $projectRoot -Parent) "MDS_TV_OS_PRIVATE"
$key = Join-Path $privateDir "mds-tv-release.jks"
if (!(Test-Path $key)) { throw "Keystore non trovato: $key" }
$bytes = [System.IO.File]::ReadAllBytes($key)
$b64 = [Convert]::ToBase64String($bytes)
Set-Clipboard -Value $b64
Write-Host "Base64 del keystore copiato negli appunti."
Write-Host "Incollalo nel GitHub Secret MDS_RELEASE_KEYSTORE_BASE64."
