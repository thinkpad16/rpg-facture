param(
    [string]$InstanceName = "FallenEdenTest",
    [switch]$SkipBuild,
    [switch]$Launch
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

if (-not $SkipBuild) {
    if (-not $env:JAVA_HOME) {
        $jdk21 = Get-ChildItem (Join-Path $env:USERPROFILE '.gradle\jdks') -Directory -ErrorAction SilentlyContinue |
            Where-Object { $_.Name -like '*21*' } | Select-Object -First 1 -ExpandProperty FullName
        if ($jdk21) {
            $env:JAVA_HOME = $jdk21
        }
    }
    Write-Host "Building mod jar..." -ForegroundColor Cyan
    & .\gradlew.bat remapJar -PdevMods=libs/pack-rpg
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle remapJar failed with exit code $LASTEXITCODE"
    }
}

$jar = Get-ChildItem (Join-Path $repoRoot 'build\libs') -Filter 'fabric-mod-template-*.jar' |
    Where-Object { $_.Name -notlike '*-sources.jar' -and $_.Name -notlike '*-dev.jar' } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1
if (-not $jar) {
    throw "Could not find built fabric-mod-template-*.jar in build\libs"
}

$prismData = Join-Path $env:APPDATA 'PrismLauncher'
$instDir = Join-Path $prismData "instances\$InstanceName"
$modsDir = Join-Path $instDir 'minecraft\mods'
if (-not (Test-Path $modsDir)) {
    throw "Prism instance '$InstanceName' not found at $instDir"
}

Get-ChildItem $modsDir -Filter 'fabric-mod-template-*.jar' -ErrorAction SilentlyContinue | Remove-Item -Force
Copy-Item $jar.FullName -Destination (Join-Path $modsDir $jar.Name) -Force
Write-Host "Deployed $($jar.Name) -> $modsDir" -ForegroundColor Green

if ($Launch) {
    $prismExe = Join-Path $env:LOCALAPPDATA 'Programs\PrismLauncher\prismlauncher.exe'
    if (-not (Test-Path $prismExe)) {
        throw "Prism Launcher executable not found at $prismExe"
    }
    Write-Host "Launching Prism instance '$InstanceName'..." -ForegroundColor Cyan
    Start-Process -FilePath $prismExe -ArgumentList "--launch `"$InstanceName`""
}
