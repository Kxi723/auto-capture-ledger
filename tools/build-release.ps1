# Builds the real app and signs it with the owner's key (see setup-signing.ps1). Shows no secret.
# Gradle only makes the unsigned app; the key and password are used here, after it is done.
param(
    [string]$Directory = (Join-Path $env:USERPROFILE '.money-signing'),
    [string]$BuildTools = 'C:\Tool\android-sdk\build-tools\36.0.0'
)
$ErrorActionPreference = 'Stop'

$key = Join-Path $Directory 'money-release.jks'
$stored = Join-Path $Directory 'password.txt'
if (-not (Test-Path $key) -or -not (Test-Path $stored)) { throw 'No signing key yet. Run tools\setup-signing.ps1 first.' }

$root = Split-Path $PSScriptRoot -Parent
$out = Join-Path $root 'app\build\outputs\apk\release'
$signed = Join-Path $out 'money.apk'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
if (Test-Path $signed) { Remove-Item $signed }

Push-Location $root
try {
    & .\gradlew.bat assembleRelease --parallel --console=plain
    if ($LASTEXITCODE -ne 0) { throw 'The build failed' }
} finally {
    Pop-Location
}

$env:MONEY_KEY_PASSWORD = (New-Object System.Net.NetworkCredential('', (Get-Content $stored | ConvertTo-SecureString))).Password
try {
    & "$BuildTools\apksigner.bat" sign --ks $key --ks-key-alias money --ks-pass env:MONEY_KEY_PASSWORD --out $signed (Join-Path $out 'app-release-unsigned.apk')
    if ($LASTEXITCODE -ne 0) { throw 'Signing failed' }
} finally {
    Remove-Item Env:MONEY_KEY_PASSWORD -ErrorAction SilentlyContinue
}
& "$BuildTools\apksigner.bat" verify $signed
if ($LASTEXITCODE -ne 0) { throw 'The signature is not valid' }
Get-Item $signed | Select-Object FullName, Length, LastWriteTime | Format-List
