<#
One-time release signing key setup for SoftyFy Android.
- Keeps the .jks OUTSIDE the repo (LocalAppData\SoftyFy by default).
- Writes gitignored android/keystore.properties (for local signed builds) and
  android/keystore-base64.txt (value for the GitHub Actions secret).
- Never commit either file or the .jks.
#>
param(
    [string] $Alias = "softyfy",
    [string] $KeyStoreDir = (Join-Path $env:LOCALAPPDATA "SoftyFy"),
    [string] $AppDir = (Split-Path -Parent $PSScriptRoot),
    [string] $Password = ""
)

$ErrorActionPreference = "Stop"

if ([string]::IsNullOrWhiteSpace($Password)) {
    $bytes = New-Object byte[] 24
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $Password = -join ($bytes | ForEach-Object { $_.ToString("x2") })
}

$keytool = Get-Command keytool -ErrorAction SilentlyContinue
if (-not $keytool) {
    throw "keytool not found in PATH. Install a JDK (e.g. Eclipse Adoptium 17/21) and retry."
}

New-Item -ItemType Directory -Force -Path $KeyStoreDir | Out-Null
$jks = Join-Path $KeyStoreDir "softyfy-release.jks"
if (Test-Path $jks) {
    throw "Keystore already exists at $jks. Back it up; reusing a different key breaks APK upgrades."
}

& $keytool.Source -genkeypair -v `
    -keystore $jks `
    -alias $Alias `
    -keyalg RSA -keysize 2048 -validity 10000 `
    -storepass $Password -keypass $Password `
    -dname "CN=SoftyFy, OU=Mobile, O=SoftyFy, L=Personal, ST=Personal, C=IN"
if ($LASTEXITCODE -ne 0) { throw "keytool failed with exit code $LASTEXITCODE" }

$jksPosix = $jks.Replace('\', '/')
$propertiesText = @"
storeFile=$jksPosix
storePassword=$Password
keyAlias=$Alias
keyPassword=$Password
"@
[IO.File]::WriteAllText(
    (Join-Path $AppDir "keystore.properties"),
    $propertiesText,
    (New-Object System.Text.UTF8Encoding($false))
)

[Convert]::ToBase64String([IO.File]::ReadAllBytes($jks)) |
    Set-Content -NoNewline -Encoding ascii (Join-Path $AppDir "keystore-base64.txt")

Write-Host ""
Write-Host "Release keystore created: $jks"
Write-Host "Local signing config: $(Join-Path $AppDir 'keystore.properties') (gitignored)"
Write-Host "GitHub secret value written to: $(Join-Path $AppDir 'keystore-base64.txt') (gitignored)"
Write-Host ""
Write-Host "Add these repository secrets (Settings -> Secrets and variables -> Actions):"
Write-Host "  ANDROID_KEYSTORE_BASE64 = contents of keystore-base64.txt"
Write-Host "  ANDROID_STORE_PASSWORD  = $Password"
Write-Host "  ANDROID_KEY_ALIAS       = $Alias"
Write-Host "  ANDROID_KEY_PASSWORD    = $Password"
Write-Host ""
Write-Host "Back up $jks and the password safely. Losing them means you cannot sign future updates."
