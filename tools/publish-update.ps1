# Makes a new version of the app and the folder that kept.itskxi.com serves, so phones can update themselves.
# It uploads nothing. The folder holds the newest version of each app and always has to be uploaded whole.
#
#   .\tools\publish-update.ps1 -Notes "What is new"                      the test app (Kept Dev)
#   .\tools\publish-update.ps1 -Channel release -Notes "What is new"     the real app (Kept), asks for no password
param(
    [ValidateSet('dev', 'release')][string]$Channel = 'dev',
    [string]$Notes = '',
    # For example 1.1.0; left out, the name stays and only the number behind it goes up.
    [string]$VersionName = '',
    # Pack the version as it is, without raising its number.
    [switch]$KeepNumber
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$utf8 = New-Object System.Text.UTF8Encoding($false)

$gradle = Join-Path $root 'app\build.gradle.kts'
$text = [IO.File]::ReadAllText($gradle)
$code = [int][regex]::Match($text, 'versionCode = (\d+)').Groups[1].Value
if ($code -lt 1) { throw 'No versionCode in app\build.gradle.kts' }
if (-not $KeepNumber) { $code++ }
if ($VersionName -and $VersionName -notmatch '^\d+\.\d+\.\d+$') { throw 'VersionName looks like 1.2.3' }
$changed = [regex]::Replace($text, 'versionCode = \d+', "versionCode = $code")
if ($VersionName) { $changed = [regex]::Replace($changed, 'versionName = "[^"]*"', "versionName = `"$VersionName`"") }
$name = [regex]::Match($changed, 'versionName = "([^"]*)"').Groups[1].Value
if ($changed -ne $text) { [IO.File]::WriteAllText($gradle, $changed, $utf8) }

try {
    if ($Channel -eq 'release') {
        & (Join-Path $PSScriptRoot 'build-release.ps1') | Out-Host
        $apk = Join-Path $root 'app\build\outputs\apk\release\money.apk'
        $package = 'com.itskxi.money'
    } else {
        $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
        Push-Location $root
        try {
            & .\gradlew.bat assembleDebug --parallel --console=plain --quiet
            if ($LASTEXITCODE -ne 0) { throw 'The build failed' }
        } finally { Pop-Location }
        $apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
        $package = 'com.itskxi.money.dev'
        $name = "$name-dev"
    }
} catch {
    # A version that was never made does not use up a number.
    [IO.File]::WriteAllText($gradle, $text, $utf8)
    throw
}

$site = Join-Path $root 'dist\kept-update'
New-Item -ItemType Directory -Force $site | Out-Null
Get-ChildItem $site -File | Where-Object { $_.Name -match ('^' + [regex]::Escape($package) + '-\d+\.bin$') } | Remove-Item
$file = "$package-$code.bin"
$packed = Join-Path $site $file
$from = [IO.File]::OpenRead($apk)
$to = [IO.File]::Create($packed)
$zip = New-Object IO.Compression.GZipStream($to, [IO.Compression.CompressionLevel]::Optimal)
try { $from.CopyTo($zip) } finally { $zip.Dispose(); $to.Dispose(); $from.Dispose() }
$size = (Get-Item $packed).Length
# Cloudflare Pages takes no larger file.
if ($size -gt 25MB) { throw "The packed app is $size bytes, more than the 25 MB the site takes" }

$info = [ordered]@{
    versionCode = $code
    versionName = $name
    notes       = $Notes
    file        = $file
    fileBytes   = $size
    sha256      = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLowerInvariant()
}
[IO.File]::WriteAllText((Join-Path $site "$package.json"), ($info | ConvertTo-Json), $utf8)
[IO.File]::WriteAllText((Join-Path $site '_headers'), "/*`n  X-Robots-Tag: noindex`n/*.json`n  Cache-Control: no-store`n", $utf8)
# With this page a missing file is an error; without it the site would answer with some other page.
[IO.File]::WriteAllText((Join-Path $site '404.html'), '<!doctype html><title>Not found</title><p>Not found</p>', $utf8)

"Version $name ($code) is in $site"
Get-ChildItem $site | Select-Object Name, Length | Format-Table -AutoSize
