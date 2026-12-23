# Makes the signing key of the real app. Run it once, by the owner, who chooses the password.
#
# The key and the password never enter the project folder. The password is stored encrypted by Windows, so
# only this Windows account on this computer can use it, and build-release.ps1 needs no typing.
param(
    [string]$Directory = (Join-Path $env:USERPROFILE '.money-signing'),
    [string]$Keytool = 'C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe',
    # For testing the script only; normally it asks.
    [securestring]$Password
)
$ErrorActionPreference = 'Stop'

$key = Join-Path $Directory 'money-release.jks'
$stored = Join-Path $Directory 'password.txt'
if (Test-Path $key) {
    Write-Host "A signing key already exists: $key"
    Write-Host 'Nothing was changed. A new key could not update the app that is installed.'
    exit 1
}

function ConvertTo-Plain([securestring]$Secret) { (New-Object System.Net.NetworkCredential('', $Secret)).Password }

if (-not $Password) {
    Write-Host 'Choose a password for the signing key: at least 8 letters, digits or simple signs.'
    Write-Host 'Nothing is shown while you type. Keep it in your password manager.'
    while ($true) {
        $Password = Read-Host 'Password' -AsSecureString
        $again = Read-Host 'Password again' -AsSecureString
        if ((ConvertTo-Plain $Password) -cne (ConvertTo-Plain $again)) { Write-Host 'They are not the same. Try again.'; continue }
        # Other characters can be read differently by the Java tools.
        if ((ConvertTo-Plain $Password) -notmatch '^[\x21-\x7E]{8,}$') { Write-Host 'Too short, or it has a space or a special letter. Try again.'; continue }
        break
    }
}

New-Item -ItemType Directory -Force $Directory | Out-Null
$env:MONEY_KEY_PASSWORD = ConvertTo-Plain $Password
try {
    # The password goes through the environment, so it is in no command line or history.
    & $Keytool -genkeypair -keystore $key -storetype PKCS12 -alias money -keyalg RSA -keysize 4096 -validity 36500 `
        -dname 'CN=Money' -storepass:env MONEY_KEY_PASSWORD
    if ($LASTEXITCODE -ne 0) { throw 'keytool could not make the key' }
    ConvertFrom-SecureString $Password | Set-Content -Encoding ascii $stored
    Write-Host ''
    Write-Host "Done. The key is $key"
    Write-Host 'Copy that file somewhere safe, such as your Google Drive. Without it and the password, the app can never be updated.'
    Write-Host ''
    Write-Host 'The fingerprint for Google (public, not a secret):'
    & $Keytool -list -v -keystore $key -alias money -storepass:env MONEY_KEY_PASSWORD | Select-String 'SHA1:' | ForEach-Object { $_.Line.Trim() }
} finally {
    Remove-Item Env:MONEY_KEY_PASSWORD -ErrorAction SilentlyContinue
}
