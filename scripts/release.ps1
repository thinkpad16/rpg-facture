# Builds the jar for players: checks words and recipes, runs every test, builds without the test tools, looks inside.
# Puts it with CHANGELOG.md in build\release. Publishes nothing.
$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
Set-Location $repoRoot

if (-not $env:JAVA_HOME) {
    $jdk21 = Get-ChildItem (Join-Path $env:USERPROFILE '.gradle\jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -like '*21*' } | Select-Object -First 1 -ExpandProperty FullName
    if ($jdk21) { $env:JAVA_HOME = $jdk21 }
}

$env:PYTHONUTF8 = '1'
& python -I .agents\skills\mod-assets-and-emi\scripts\validate_mod.py
if ($LASTEXITCODE -ne 0) { throw "validate_mod.py found mistakes" }
& .\gradlew.bat test remapJar --console=plain -q
if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }

$version = (Select-String -Path gradle.properties -Pattern '^mod_version=(.+)$').Matches[0].Groups[1].Value.Trim()
$jar = Join-Path $repoRoot "build\libs\fabric-mod-template-$version.jar"
$dev = Get-Content gradle\dev-classes.txt | Where-Object { $_ -and -not $_.StartsWith('#') }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($jar)
try { $names = $zip.Entries | ForEach-Object { $_.FullName } } finally { $zip.Dispose() }
$left = $dev | Where-Object { $names -contains "$_.class" }
if ($left) { throw "Test classes are still in the jar: $($left -join ', ')" }

$out = Join-Path $repoRoot 'build\release'
New-Item -ItemType Directory -Force $out | Out-Null
Copy-Item $jar, (Join-Path $repoRoot 'CHANGELOG.md') -Destination $out -Force
Write-Output "RELEASE_READY: build\release\fabric-mod-template-$version.jar ($([math]::Round((Get-Item $jar).Length / 1MB, 1)) MB)"
