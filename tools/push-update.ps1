# Puts the newest app files on the "updates" branch of the public repository, where phones look for them.
# The branch always holds one commit with the newest version of each app, so the repository does not grow.
# Run it after publish-update.ps1.
#
#   .\tools\push-update.ps1
param([string]$Remote = '')
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$site = Join-Path $root 'dist\kept-update'
if (-not $Remote) { $Remote = & git -C $root remote get-url origin }
if (-not $Remote) { throw 'No address to push to' }

# Every version file must come with its app, or phones would find an update they cannot fetch.
$versions = @(Get-ChildItem $site -Filter '*.json')
if ($versions.Count -eq 0) { throw 'Nothing to upload. Run tools\publish-update.ps1 first.' }
$files = foreach ($version in $versions) {
    $info = Get-Content $version.FullName -Raw -Encoding UTF8 | ConvertFrom-Json
    $app = Get-Item (Join-Path $site $info.file)
    if ($app.Length -ne $info.fileBytes) { throw "$($info.file) does not have the size in $($version.Name)" }
    $version
    $app
}

$work = Join-Path ([IO.Path]::GetTempPath()) ('updates-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $work | Out-Null
try {
    $files | Copy-Item -Destination $work
    & git -C $work init --quiet --initial-branch=updates
    & git -C $work config core.autocrlf false
    & git -C $work config user.name (& git -C $root config user.name)
    & git -C $work config user.email (& git -C $root config user.email)
    & git -C $work add --all
    & git -C $work commit --quiet -m 'App files for updating from inside the app'
    if ($LASTEXITCODE -ne 0) { throw 'Could not commit the app files' }
    & git -C $work push --quiet --force $Remote updates
    if ($LASTEXITCODE -ne 0) { throw 'Could not push the app files' }
} finally {
    Remove-Item -Recurse -Force $work
}
"Uploaded: $(($files | ForEach-Object Name) -join ', ')"
