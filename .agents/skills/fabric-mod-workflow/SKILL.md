---
name: fabric-mod-workflow
description: >-
  Build, test, run the live RPG dev client (SmithSelfTest + EMI reload check), and safely
  deploy fabric-mod-template to the FallenEdenTest Prism Launcher instance on Windows PowerShell 5.1.
  Use whenever compiling, running tests, verifying changes in-game, or deploying to Prism.
---

# Fabric Mod Build, Live Verify & Prism Deploy

All commands run in Windows PowerShell 5.1 from `c:\Users\pasec\IdeaProjects\fabric-mod-template` using JDK 21.

## 1. Compile + JUnit Tests
Prefer the noise-filtered wrapper (runs `validate_mod.py` + `gradlew.bat build` with JDK 21 and suppresses repetitive compiler warning spam):
```powershell
python .agents/skills/token-smart-dev/scripts/code_lookup.py build
```
Raw fallback if full compiler output is needed:
```powershell
$env:JAVA_HOME = 'C:\Users\pasec\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2'; .\gradlew.bat build --console=plain
```
Confirm `BUILD SUCCESSFUL`. Fix any compiler errors or JUnit failures in `ModTemplateTest` before proceeding.

## 2. Live RPG Client Verification (`SmithSelfTest` + EMI)
1. Remove any stale result file:
   ```powershell
   if (Test-Path "run\mod_template\smith_selftest.txt") { Remove-Item "run\mod_template\smith_selftest.txt" -Force }
   ```
2. Launch the dev client in background (`IsDaemon: true`, `WaitMsBeforeAsync: 500`):
   ```powershell
   $env:JAVA_HOME = 'C:\Users\pasec\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2'; .\gradlew.bat runClient "-PquickPlay=New World" -PdevMods=libs/pack-rpg -PsmithSelfTest --console=plain
   ```
3. Schedule a ~60–70s timer via `schedule` (never busy-wait or `Start-Sleep`), then inspect results:
   ```powershell
   Get-Content "run\mod_template\smith_selftest.txt" -Tail 10
   Select-String -Path "run\logs\latest.log" -Pattern "Reloaded EMI|mod_template.*ERROR|Exception.*mod_template|Missing texture.*mod_template" | Select-Object -Last 20
   ```
   - `smith_selftest.txt` must end with `(ok)`.
   - `latest.log` must contain `[EMI] Reloaded EMI` with 0 `mod_template` errors or missing textures.
4. Stop ONLY the dev client task via `manage_task` (`kill`) — never kill Prism Launcher!

## 3. Safe Prism Launcher Deploy
Check whether `FallenEdenTest` is currently running before deploying (to avoid file lock and never interrupt the user's session):
```powershell
$prism = Get-CimInstance Win32_Process -Filter "Name='javaw.exe' OR Name='java.exe'" | Where-Object { $_.CommandLine -match 'FallenEdenTest' }
if ($prism) {
    Write-Output "PRISM_OPEN"
} else {
    powershell -ExecutionPolicy Bypass -File .\scripts\deploy-prism.ps1 -SkipBuild
}
```
- If `PRISM_OPEN`: do NOT kill it; inform the user that the new JAR is built in `build/libs/` and ready once they close Minecraft.
- Never touch `run/saves/Poligon`.
