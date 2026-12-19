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
  - All `data/mod_template/recipe/forging/*.json` recipes must remain **template-free, base-free, and 100% unique** (zero ingredient-multiset collisions).
  - Keep `SmithOil.KEY = "mod_template_forge_oil"` separate from `WeaponOil.KEY = "mod_template_oil"`.
  - Keep **100% UK/EN key and placeholder parity** between `uk_ua.json` and `en_us.json`.

## Compact Codebase Map
- **Blacksmith / Forge (`src/main/.../smith/`, `forge/`):** `ForgeWork`, `AnvilWork`, `ForgingRecipes`, `SmithOil`, `SmithPerks`, `ForgeAnvilBlockEntity`, `ForgeHearthBlockEntity`, `QuenchBarrelBlockEntity`, `ForgeFlame`, `ForgeMetalLogic`, `SmithSelfTest`.
- **Miner / Ore / Crucible / Crystals (`src/main/.../mining/`, `ore/`):** `Mining`, `MiningContent`, `MinerData`, `MinerWorld`, `GoldPan`, `Polishing`, `Seismoprobe`, `OreQuality`, `GemVeins`, `VeinGlow`, `MiningSelfTest`; `mining/crucible/{CrucibleRecipes,CrucibleSmelterBlock,CrucibleSmelterBlockEntity}`; `mining/crystal/{RpgCrystalBlock,RpgCrystalBlockEntity,RpgCrystalGeometry,CrystalCaveMobs,CrystalSpiderEntity,CrystalZombieEntity,CrystalSkeletonEntity}`; `ore/{RpgOreBlock,RpgOreBlockEntity,RpgOreTier,FissureLayout,OreFaceBasis,VeinCluster}`.
- **Client HUD, Renderers & EMI (`src/client/.../client/`):** `ClientSmith`, `smith/{ForgeInspectHud,ProfessionInspectHud,ForgeUi,ClientSmithPerks}`, `mining/{ClientMining,MinerWorldSession}`, `render/`, `compat/emi/{EmiForging,EmiForgePath,EmiForgeStages,EmiForgeScenes,EmiForgeWidgets,EmiMining,EmiJewelcraft,EmiProfessions,EmiForgeJump,EmiUnlocks}`.
- **Other Professions (`src/main/.../`):** `jeweler/`, `alchemy/`, `gather/`, `farmer/`, `cook/`.
- **Resources (`src/main/resources/`):** `assets/mod_template/lang/{uk_ua,en_us}.json`, `assets/mod_template/textures/`, `data/mod_template/recipe/{forging,jewelcraft}/*.json`.
- **Tests:** `src/test/java/.../ModTemplateTest.java`.

## Token & Quota Efficiency
- Prefer `python tools/context.py java ClassName methodName` for exact Java methods (omit method for outline), `python tools/context.py tests` for saved JUnit results and `python tools/context.py log [path]` for log triage. Check freshness and inspect raw details for failures.
- Use on-demand skills in `.agents/skills/` (`token-smart-dev`, `fabric-mod-workflow`, `mod-assets-and-emi`) instead of re-deriving commands.
- Prefer `.agents/skills/token-smart-dev/scripts/code_lookup.py` (`outline`, `find`, `files`, `lang`, `build`) to locate exact `Lstart-Lend` ranges, search lang keys, and run noise-filtered builds before calling `read_file`.
- Delegate broad codebase searches, multi-file audits, or large log triage to the `research` subagent with `Model: "flash"` (or `"flash_lite"`) to keep main context lean and preserve heavy reasoning quota.
- Batch independent `read_file` / `edit_file` calls in parallel; use `edit_file(Edits=[...])` for multiple edits in one file.
- Keep user replies concise, in Ukrainian, with clickable `file://` links (forward slashes).
