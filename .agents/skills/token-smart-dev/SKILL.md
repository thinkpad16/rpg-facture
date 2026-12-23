---
name: token-smart-dev
description: >-
  Token-efficient code navigation, symbol outlining, lang lookup, and noise-filtered Gradle builds
  for fabric-mod-template. Use before reading large Java/JSON files (>300 lines), searching across
  multiple packages, or running build/test loops.
---

# Token-Smart Development Workflow

Use `.agents/skills/token-smart-dev/scripts/code_lookup.py` to avoid reading 1,000+ line files or verbose compiler warning logs into context.

## 1. Targeted Reading (`outline` -> `read_file`)
Never read large files (`ForgeWork.java`, `RpgOreBlockEntity.java`, `ModTemplateTest.java`, `SmithSelfTest.java`, `uk_ua.json`) whole.
```powershell
python .agents/skills/token-smart-dev/scripts/code_lookup.py outline ForgeWork.java [regex]
```
- Accepts relative path OR unique filename (e.g., `RpgOreBlockEntity.java`).
- Returns exact `Lstart-Lend` line ranges for every class/method/constructor (add `--consts` for constants).
- Then call `read_file` with exact `StartLine` / `EndLine` only on the target methods.

## 2. Fast Compact Search (`find` / `files` / `lang`)
```powershell
python .agents/skills/token-smart-dev/scripts/code_lookup.py find "CrystalCaveMobs" [java|main|client|test|res|all] --limit 30
python .agents/skills/token-smart-dev/scripts/code_lookup.py files "crystal|crucible"
python .agents/skills/token-smart-dev/scripts/code_lookup.py lang "crystal_spider"
```
- `find` uses smart-case regex, skips `build/`/`run/`/binaries, and caps output cleanly.
- `lang` prints `key | UK | EN` side-by-side without opening the 1,800+ line lang JSONs.

## 3. Noise-Filtered Validated Build (`build`)
```powershell
python .agents/skills/token-smart-dev/scripts/code_lookup.py build
python .agents/skills/token-smart-dev/scripts/code_lookup.py build --tests-only
python .agents/skills/token-smart-dev/scripts/code_lookup.py build --task compileJava --no-validate
```
- Automatically sets JDK 21, runs `validate_mod.py` first (fast-fail on lang/recipe errors), then runs `gradlew.bat`.
- On success: prints 2-line summary instead of 150+ lines of Guava/deprecation warnings.
- On failure: prints only real `error:` / `FAILED` / `Assertion` diagnostics and saves the full raw log to `build/tmp/last_build_failure.log`.
- For deduplicated Minecraft logs, crash reports, third-party jar APIs, recipe counts and saved JUnit XMLs (no Gradle rerun), use `python tools/context.py log prism|dev [--mod]`, `crash prism|dev`, `jar NAME [CLASS_RE] [-m]`, `recipes` and `tests`.

## 4. Subagent & Context Discipline
- **Broad exploration / audits / log triage:** delegate to `research` subagent with `Model: "flash"` (or `"flash_lite"` for simple mechanical inventories) and ask for a tight bullet summary with `file:line` citations.
- **Batch independent calls:** issue parallel `read_file` / `edit_file` calls in one turn; combine multi-site edits to the same file in one `edit_file(Edits=[...])` call.
- **Long sessions:** suggest `/compact` (or a fresh chat per profession) once history exceeds ~25 turns.
