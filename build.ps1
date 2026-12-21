param(
    [switch]$Deploy
)

$ErrorActionPreference = "Stop"

$projectRoot = $PSScriptRoot
$version = "1.0.0"
$jarName = "shatter-storage-$version.jar"

# Resolve JDK 25+ toolchain
$jdkBin = $null
if ($env:JAVA_HOME) {
    $candidateJavac = Join-Path $env:JAVA_HOME "bin\javac.exe"
    if (Test-Path $candidateJavac) {
        $verOut = & $candidateJavac -version 2>&1
        if ($verOut -match "javac (\d+)" -and [int]$Matches[1] -ge 25) {
            $jdkBin = Join-Path $env:JAVA_HOME "bin"
        }
    }
}
if (-not $jdkBin) {
    $hytaleJreBin = Join-Path $env:APPDATA "Hytale\install\release\package\jre\latest\bin"
    if (Test-Path (Join-Path $hytaleJreBin "javac.exe")) {
        $jdkBin = $hytaleJreBin
    }
}
if (-not $jdkBin) {
    $androidJbr = "C:\Program Files\Android\Android Studio\jbr\bin"
    if (Test-Path (Join-Path $androidJbr "javac.exe")) {
        $jdkBin = $androidJbr
    }
}
if (-not $jdkBin) {
    throw "Could not find a Java 25+ JDK (checked JAVA_HOME, Hytale JRE, and Android Studio JBR)."
}

$javac = Join-Path $jdkBin "javac.exe"
$jarTool = Join-Path $jdkBin "jar.exe"

# Locate HytaleServer.jar
$serverJar = Join-Path $env:APPDATA "Hytale\install\release\package\game\latest\Server\HytaleServer.jar"
if (-not (Test-Path $serverJar)) {
    throw "Could not find HytaleServer.jar at: $serverJar"
}

$buildDir = Join-Path $projectRoot "build"
$classesDir = Join-Path $buildDir "classes"
$stageDir = Join-Path $buildDir "stage"
$libsDir = Join-Path $buildDir "libs"
$outJar = Join-Path $libsDir $jarName

if (Test-Path $buildDir) {
    Remove-Item -Recurse -Force $buildDir
}
New-Item -ItemType Directory -Force -Path $classesDir, $stageDir, $libsDir | Out-Null

# Collect sources
$sources = Get-ChildItem -Path (Join-Path $projectRoot "src\main\java") -Recurse -Filter "*.java" |
    Select-Object -ExpandProperty FullName
if (-not $sources) {
    throw "No Java source files found under src\main\java."
}

Write-Host "Compiling $($sources.Count) Java files with $javac..."
& $javac --release 25 -encoding UTF-8 -Xlint:all -cp $serverJar -d $classesDir $sources
if ($LASTEXITCODE -ne 0) {
    throw "javac failed with exit code $LASTEXITCODE"
}

# Stage compiled classes and resources
Copy-Item -Recurse -Path (Join-Path $classesDir "*") -Destination $stageDir
Copy-Item -Recurse -Path (Join-Path $projectRoot "src\main\resources\*") -Destination $stageDir

Write-Host "Packaging $outJar..."
& $jarTool --create --file $outJar -C $stageDir .
if ($LASTEXITCODE -ne 0) {
    throw "jar failed with exit code $LASTEXITCODE"
}

Write-Host "Built: $outJar"

if ($Deploy) {
    $modsDir = Join-Path $env:APPDATA "Hytale\UserData\Mods"
    if (-not (Test-Path $modsDir)) {
        New-Item -ItemType Directory -Force -Path $modsDir | Out-Null
    }
    $deployTarget = Join-Path $modsDir $jarName
    Copy-Item -Force -Path $outJar -Destination $deployTarget
    Write-Host "Deployed: $deployTarget"

    # Sync run\mods so it contains ONLY shatter-storage and smorbis
    $runModsDir = Join-Path $projectRoot "run\mods"
    if (Test-Path $runModsDir) {
        Get-ChildItem -Path $runModsDir -Force | Remove-Item -Recurse -Force
    } else {
        New-Item -ItemType Directory -Force -Path $runModsDir | Out-Null
    }
    Copy-Item -Force -Path $outJar -Destination (Join-Path $runModsDir $jarName)
    $smorbisJar = Join-Path $modsDir "smorbis-1.0.0.jar"
    if (Test-Path $smorbisJar) {
        Copy-Item -Force -Path $smorbisJar -Destination (Join-Path $runModsDir "smorbis-1.0.0.jar")
    } else {
        Write-Warning "smorbis-1.0.0.jar not found at $smorbisJar"
    }
    Write-Host "Synced test server mods in: $runModsDir"
}
