---
description: Compact project map, build/safety rules, and token-saving workflow for fabric-mod-template (Fallen Eden RPG modpack).
---

# fabric-mod-template (`mod_template`) — Project Rules

## Environment & Shell
- **Stack:** Minecraft `1.21.1`, Fabric Loader `0.20.1`, Fabric API `0.116.17+1.21.1`, Loom `1.17.21`, Official Mojang Mappings, split `main`/`client` source sets.
- **JDK 21:** `$env:JAVA_HOME = 'C:\Users\pasec\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2'`
- **Shell:** Windows PowerShell 5.1 — use `;` (never `&&`/`||`), PowerShell cmdlets instead of POSIX flags.
- **RPG Modpack Dev Mods:** `-PdevMods=libs/pack-rpg` (from `C:\Users\pasec\AppData\Local\ua.com.minestar.launcher\packs\falleneden`).
- **Prism Test Instance:** `FallenEdenTest` (`C:\Users\pasec\AppData\Roaming\PrismLauncher\instances\FallenEdenTest`).

## Hard Safety & Compatibility Rules
- **NEVER** kill the user's open Prism Launcher Minecraft (`FallenEdenTest`) without asking. Check `Win32_Process` before running `deploy-prism.ps1`.
- **NEVER** modify or delete `run/saves/Poligon`.
- **NEVER** `git push` unless the user explicitly asks.
- **Keep EMI optional:** `modClientCompileOnly`; all EMI classes stay inside `src/client/.../client/compat/emi/` (never import EMI in `main` or unconditionally in `ClientSmith`).
- **EMI Card Height Ceiling:** Keep ALL EMI cards **`<= 158px`** tall (visual icon tiles, zero stacked multi-paragraph walls of text) so nothing overflows EMI's frame at GUI scale 3–4.
- **Quality & Recipe Invariants:**
  - All professions (Blacksmith, Jeweler, Alchemist, Gatherer, Miner, Cook) strictly follow **material quality ceiling + minigame skill** (plain vanilla materials cap at `★★` Green; `★★★`/`★★★★` require matching quality materials).
  - All `data/mod_template/forging/*.json` recipes must remain **template-free, base-free, and 100% unique** (zero ingredient-multiset collisions).
  - Keep `SmithOil.KEY = "mod_template_forge_oil"` separate from `WeaponOil.KEY = "mod_template_oil"`.
  - Keep **100% UK/EN key and placeholder parity** between `uk_ua.json` and `en_us.json`.

## Compact Codebase Map
- **Blacksmith / Forge (`src/main/.../smith/`, `forge/`):** `ForgeWork.java`, `AnvilWork.java`, `ForgingRecipes.java`, `SmithOil.java`, `SmithPerks.java`, `ForgeAnvilBlockEntity.java`, `ForgeHearthBlockEntity.java`, `QuenchBarrelBlockEntity.java`, `ForgeFlame.java`, `ForgeMetalLogic.java`, `SmithSelfTest.java`.
- **Client Smith & HUD (`src/client/.../client/`):** `ClientSmith.java`, `smith/ForgeInspectHud.java`, `smith/ProfessionInspectHud.java`, `smith/ForgeUi.java`, `smith/ClientSmithPerks.java`, `compat/emi/{EmiForging,EmiForgeStages,EmiForgeScenes,EmiForgeWidgets,EmiProfessions,EmiForgeJump,EmiUnlocks}.java`.
- **Other Professions (`src/main/.../`):** `jeweler/`, `alchemy/`, `gather/`, `mining/`, `farmer/`, `cook/`, `ore/`.
- **Resources (`src/main/resources/`):** `assets/mod_template/lang/{uk_ua,en_us}.json`, `assets/mod_template/textures/`, `data/mod_template/forging/*.json`.
- **Tests:** `src/test/java/.../ModTemplateTest.java`.

## Token & Quota Efficiency
- Use the on-demand skills in `.agents/skills/` (`fabric-mod-workflow`, `mod-assets-and-emi`) instead of re-deriving build/validation commands.
- Delegate broad codebase searches, multi-file audits, or large log triage to the `research` subagent with `Model: "flash"` (or `"flash_lite"`) to keep main context lean and preserve heavy reasoning quota.
- Batch independent `read_file` / `edit_file` / search calls in parallel; read targeted line ranges rather than whole large files.
- Keep user replies concise, in Ukrainian, with clickable `file://` links (forward slashes).
