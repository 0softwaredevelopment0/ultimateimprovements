<#
.SYNOPSIS
Builds every UltimateImprovements plugin JAR and deploys the fresh set to the
Minecraft server's plugins directory over SSH (key auth, no sudo needed).

.DESCRIPTION
Pipeline:
  1. delete build/                     (always start from a clean artifact tree)
  2. gradlew.bat build                 (compile + test + shadow jars into build\libs)
  3. ssh: rm -f <remote>/UI-*.jar      (drop the old plugin jars before upload)
  4. scp: upload build\libs\UI-*-all.jar
  5. ssh: verify the remote plugin list

Environment overrides: SSH_KEY, REMOTE_TARGET, REMOTE_PLUGINS.

.NOTES
If PowerShell blocks unsigned local scripts (CurrentUser policy RemoteSigned),
run it with:
    powershell -ExecutionPolicy Bypass -File .\scripts\build\deploy_to_server.ps1 -Yes

.EXAMPLE
.\scripts\build\deploy_to_server.ps1

.EXAMPLE
.\scripts\build\deploy_to_server.ps1 -Yes
#>
[CmdletBinding()]
param(
    [switch]$Yes
)

$ErrorActionPreference = 'Stop'

$Root = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
$RemoteTarget = if ($env:REMOTE_TARGET) { $env:REMOTE_TARGET } else { 'user@rizer001.opik.net' }
$RemotePlugins = if ($env:REMOTE_PLUGINS) { $env:REMOTE_PLUGINS } else { '/opt/mcservers/minecraft/plugins' }
$KeyPath = if ($env:SSH_KEY) { $env:SSH_KEY } else { Join-Path $HOME '.ssh/id_ed25519' }

if (-not (Test-Path -LiteralPath $KeyPath)) {
    throw "SSH key not found at $KeyPath (set SSH_KEY to override)"
}

$SshOptions = @(
    '-o', 'BatchMode=yes',
    '-o', 'ConnectTimeout=30',
    '-o', 'StrictHostKeyChecking=accept-new',
    '-i', $KeyPath,
    '-o', 'IdentitiesOnly=yes'
)

Write-Host "[deploy] Target: $RemoteTarget`:$RemotePlugins"

if (-not $Yes) {
    Write-Host '[deploy] This will:'
    Write-Host '           - delete the local build\ directory'
    Write-Host '           - run gradlew.bat build'
    Write-Host "           - delete REMOTE $RemotePlugins/UI-*.jar"
    Write-Host '           - upload the freshly built UI-*-all.jar files'
    $answer = Read-Host '[deploy] Continue? [y/N]'
    if ($answer -notmatch '^(?i)y(es)?$') {
        Write-Host '[deploy] Aborted.'
        exit 1
    }
}

# Fail before a long build if the host is unreachable or the key is rejected.
Write-Host '[deploy] Checking SSH connectivity...'
& ssh @SshOptions $RemoteTarget "test -d '$RemotePlugins'"
if ($LASTEXITCODE -ne 0) {
    throw "cannot access $RemotePlugins on $RemoteTarget"
}

$buildDir = Join-Path $Root 'build'
if (Test-Path -LiteralPath $buildDir) {
    Write-Host '[deploy] Removing local build\ ...'
    Remove-Item -LiteralPath $buildDir -Recurse -Force
}

Write-Host '[deploy] Building (gradlew.bat build) ...'
Push-Location $Root
try {
    & .\gradlew.bat build
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle build failed (exit $LASTEXITCODE)"
    }
} finally {
    Pop-Location
}

$libsDir = Join-Path $Root 'build\libs'
$jars = @(Get-ChildItem -LiteralPath $libsDir -File -Filter 'UI-*-all.jar' | Sort-Object Name)
if ($jars.Count -eq 0) {
    throw "no UI-*-all.jar found in $libsDir"
}

$core = $jars | Where-Object { $_.Name -like 'UI-Core-*' } | Select-Object -First 1
if (-not $core) {
    throw 'UI-Core jar not found in build\libs'
}
$version = $core.BaseName -replace '^UI-Core-', '' -replace '-all$', ''

Write-Host "[deploy] Version $version - $($jars.Count) JAR(s) to upload:"
$jars | ForEach-Object { Write-Host "           $($_.Name)" }

Write-Host '[deploy] Deleting old remote UI-*.jar ...'
& ssh @SshOptions $RemoteTarget "rm -f '$RemotePlugins'/UI-*.jar"
if ($LASTEXITCODE -ne 0) {
    throw "remote delete failed (exit $LASTEXITCODE)"
}

Write-Host '[deploy] Uploading ...'
& scp @SshOptions $jars.FullName "$RemoteTarget`:$RemotePlugins/"
if ($LASTEXITCODE -ne 0) {
    throw "scp failed (exit $LASTEXITCODE)"
}

Write-Host '[deploy] Remote plugins directory now contains:'
& ssh @SshOptions $RemoteTarget "ls -1 '$RemotePlugins'/UI-*.jar | sed 's#.*/##'"

Write-Host "[deploy] Done: version $version deployed."
