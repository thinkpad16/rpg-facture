---
name: fabric-mod-workflow
description: >-
  Build and test, live dev-client self-test, Minecraft log and crash-report triage, and safe deploy
  to the FallenEdenTest Prism instance for this Fabric mod. Use when compiling, running tests,
  checking a change in-game, reading game logs or crash reports, or deploying to Prism.
---

# Build, verify, triage, deploy

PowerShell 5.1 from the repo root. `JAVA_HOME` (JDK 21) is set by `.claude/settings.json`.
`CL` below = `python .agents/skills/token-smart-dev/scripts/code_lookup.py`.

## Build and tests
- `CL build`: runs `validate_mod.py`, then `gradlew build`. On success it prints 2 lines. On failure it prints only
  the `error:`/`FAILED` lines; the full log is in `build/tmp/last_build_failure.log` (open only the lines you need).
- Faster loops: `CL build --task compileClientJava --no-validate`, `CL build --tests-only`.
- Results without a rerun: `python tools/context.py tests` (shows when they were written).
- Never let raw `gradlew` output into context. If you must run it, pipe it through `| Select-Object -Last 40`.

## Live dev-client self-test
1. Delete `run\mod_template\smith_selftest.txt` if it exists.
2. Start it with `run_in_background`:
   `.\gradlew.bat runClient "-PquickPlay=New World" -PdevMods=libs/pack-rpg -PsmithSelfTest --console=plain`
3. Wait with `Monitor` (an until-loop on `Test-Path run\mod_template\smith_selftest.txt`, capped at about 120 s). Don't use a sleep loop.
4. `Get-Content run\mod_template\smith_selftest.txt -Tail 10` must end with `(ok)`.
   `python tools/context.py log dev --mod` must show `Reloaded EMI` and no `mod_template` errors.
5. Stop only that background task, by its id. Never stop Prism or the user's game.

## Logs and crashes
- `python tools/context.py log prism|dev [--mod] [--grep RE]` shows the loader version, the Forging/Jewelcraft counts,
  the EMI reload, deduplicated errors, and the mod's own lines with `L<n>` numbers. It falls back to the newest
  `.log.gz` when `latest.log` is empty.
- `python tools/context.py crash prism|dev` shows the newest crash report: description, exception, Caused-by chain, mod frames.
- Read the raw log only at the `L<n>` lines named (Read with offset/limit). Never scan it whole.

## Deploy to Prism (FallenEdenTest)
- This app's shell virtualizes writes into `%APPDATA%`, so run the deploy in the Terminal panel:
  `mcp__terminal__run_in_terminal` with `powershell -NoProfile -ExecutionPolicy Bypass -File scripts\deploy-prism.ps1`
  (add `-SkipBuild` when `build/libs` is fresh). Then read the result with `mcp__terminal__read_terminal`.
- The script refuses while the game is running: it prints `PRISM_OPEN` and exits with code 3. When that happens,
  tell the user the jar is ready in `build/libs`. Never close Minecraft or Prism without asking.
- Never touch `run/saves/Poligon`. Never `git push`.
