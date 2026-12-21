param(
    [switch]$ValidateOnly,
    [switch]$SkipBuild
)

$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
if (-not $SkipBuild) {
    & (Join-Path $projectRoot "build.ps1") -Deploy
    if ($LASTEXITCODE -ne 0) {
        throw "build.ps1 -Deploy failed with exit code $LASTEXITCODE"
    }
}

$javaExe = Join-Path $env:APPDATA "Hytale\install\release\package\jre\latest\bin\java.exe"
$serverJar = Join-Path $env:APPDATA "Hytale\install\release\package\game\latest\Server\HytaleServer.jar"
$assetsZip = Join-Path $env:APPDATA "Hytale\install\release\package\game\latest\Assets.zip"
$prefabCache = Join-Path $env:APPDATA "Hytale\UserData\PrefabCache"
$runDir = Join-Path $projectRoot "run"
$runModsDir = Join-Path $runDir "mods"

if (-not (Test-Path $javaExe)) {
    throw "Could not find Hytale Java runtime at: $javaExe"
}
if (-not (Test-Path $serverJar)) {
    throw "Could not find HytaleServer.jar at: $serverJar"
}
if (-not (Test-Path $runModsDir)) {
    New-Item -ItemType Directory -Force -Path $runModsDir | Out-Null
}

Write-Host "Test server mods in ${runModsDir}:"
Get-ChildItem -Path $runModsDir | ForEach-Object { Write-Host "  - $($_.Name)" }

$serverArgs = @(
    "-Xms768M",
    "-Xmx3G",
    "-XX:+IgnoreUnrecognizedVMOptions",
    "-XX:+UseCompactObjectHeaders",
    "-XX:+UseShenandoahGC",
    "-XX:ShenandoahGCMode=generational",
    "-jar", $serverJar,
    "--bind", "127.0.0.1:5520",
    "--assets=$assetsZip",
    "--prefab-cache=$prefabCache",
    "--auth-mode=authenticated",
    "--allow-op",
    "--disable-sentry"
)

if ($ValidateOnly) {
    $serverArgs += @("--validate-assets", "--shutdown-after-validate")
}

Push-Location $runDir
try {
    & $javaExe @serverArgs
    $exitCode = $LASTEXITCODE
} finally {
    Pop-Location
}

if ($exitCode -ne 0) {
    exit $exitCode
}
