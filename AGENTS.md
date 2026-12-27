---
description: Compact project map, build/safety rules, and token-saving workflow for fabric-mod-template (Fallen Eden RPG modpack).
---

# fabric-mod-template (`mod_template`) — Project Rules

## Environment & Shell
- **Stack:** Minecraft `1.21.1`, Fabric Loader `0.20.1`, Fabric API `0.116.17+1.21.1`, Loom `1.17.21`, Official Mojang Mappings, split `main`/`client` source sets.
- **JDK 21:** `$env:JAVA_HOME = 'C:\Users\pasec\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2'` (Claude Code gets this from `.claude/settings.json`)
- **Shell:** Windows PowerShell 5.1 — use `;` (never `&&`/`||`), PowerShell cmdlets instead of POSIX flags.
- **RPG Modpack Dev Mods:** `-PdevMods=libs/pack-rpg` (from `C:\Users\pasec\AppData\Local\ua.com.minestar.launcher\packs\falleneden`).
- **Prism Test Instance:** `FallenEdenTest` (`C:\Users\pasec\AppData\Roaming\PrismLauncher\instances\FallenEdenTest`).

## Hard Safety & Compatibility Rules
- **NEVER** kill the user's open Prism Launcher Minecraft (`FallenEdenTest`) without asking. `deploy-prism.ps1` checks `Win32_Process` itself.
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
- **Miner / Ore / Crucible / Crystals (`src/main/.../mining/`, `ore/`):** `Mining`, `MiningContent`, `MinerData`, `MinerWorld`, `GoldPan`, `PanFinds`, `TreasureHunt`, `Polishing`, `Seismoprobe`, `OreQuality`, `GemVeins`, `VeinGlow`, `MiningSelfTest`; `mining/crucible/{CrucibleRecipes,CrucibleSmelterBlock,CrucibleSmelterBlockEntity}`; `mining/crystal/{RpgCrystalBlock,RpgCrystalBlockEntity,RpgCrystalGeometry,CrystalCaveMobs,CrystalSpiderEntity,CrystalZombieEntity,CrystalSkeletonEntity}`; `ore/{RpgOreBlock,RpgOreBlockEntity,RpgOreTier,FissureLayout,OreFaceBasis,VeinCluster}`.
- **Client HUD, Renderers & EMI (`src/client/.../client/`):** `ClientSmith`, `smith/{ForgeInspectHud,ProfessionInspectHud,ForgeUi,ClientSmithPerks}`, `mining/{ClientMining,MinerWorldSession}`, `render/`, `compat/emi/{EmiForging,EmiForgePath,EmiForgeStages,EmiForgeScenes,EmiForgeWidgets,EmiMining,EmiJewelcraft,EmiProfessions,EmiForgeJump,EmiUnlocks}`.
- **Other Professions (`src/main/.../`):** `jeweler/`, `alchemy/`, `gather/`, `farmer/`, `cook/`.
- **Mentor quests (`quest/`, `quest/npc/`, `ledger/`, `command/{QuestCommand,Perms}`):** level gates, NPCs_LD dialogs (only `quest/npc/NpcsLdMentors` may name that mod), crash-safe player records. Stories live in `tools/quests/stories/*.txt`; `python tools/quests/build_quests.py` regenerates quest data, dialogs, presets, lang keys and icons, so never edit those outputs by hand. Admin guide: `docs/QUESTS_UK.md`.
- **Land claims (`compat/Claims`, `compat/OpacClaims`):** own packets and wide effects must ask `Claims.mayChange/mayUse/mayTouch`; only `OpacClaims` may name Open Parties and Claims. In-game check: `runClient -Pclaims` with `FALLEN_EDEN_QUESTS=6` in a throwaway world.
- **Resources (`src/main/resources/`):** `assets/mod_template/lang/{uk_ua,en_us}.json`, `assets/mod_template/textures/`, `data/mod_template/recipe/{forging,jewelcraft}/*.json`.
- **Drawn textures (`tools/textures/`):** `ores`, `royal`, `quest`, `single`, `sickness` hold the pictures as text; `python tools/textures/install.py` writes them into the mod. Change the drawing there, not the PNG.
- **Tests:** `src/test/java/.../ModTemplateTest.java`.

## Token-Cheap Commands (short, fixed output — use instead of raw builds, logs, jars or whole files)
`CL` = `python .agents/skills/token-smart-dev/scripts/code_lookup.py`; `CX` = `python tools/context.py` (`CX -h` lists all).
- **Build + tests:** `CL build` (`--tests-only`, `--task compileClientJava --no-validate`). Saved results without a rerun: `CX tests`.
- **Code:** `CL outline File.java [regex]` gives `Lstart-Lend`; read only those lines. Also `CL find "re" [main|client|test|res]`, `CL files "re"`, `CL lang "key"`, `CX java Class [method]`.
- **Game logs / crashes:** `CX log prism|dev [--mod] [--grep RE]` and `CX crash prism|dev`. Open raw logs only at the `L<n>` lines named.
- **Third-party jar API** (`libs/`, pack `mods/`): `CX jar NAME [CLASS_RE] [-m]` (mod id, entrypoints, packages; `-m` runs `javap -public`). Don't unzip or javap by hand.
- **Recipes + lang/recipe validation:** `CX recipes`.
- **Release:** `scripts/release.ps1` builds the players' jar without the test tools (`gradle/dev-classes.txt`; game code must never name them). `-PdevTools` keeps them; the deploy script passes it.
- **Deploy:** `scripts/deploy-prism.ps1` refuses with `PRISM_OPEN` (exit 3) while the game runs. Claude Code runs it in the Terminal panel, because the app shell virtualizes `%APPDATA%`.
- **Skills** (on demand): `fabric-mod-workflow` (build, self-test, logs, deploy) and `mod-assets-and-emi` (lang, EMI, recipes, textures). They live in `.agents/skills/`; the Claude Code copies are in `.claude/skills/`, so update both.
- Give broad searches, audits and big log triage to a cheap subagent. Batch independent reads and edits.
- Keep user replies concise, in Ukrainian, with clickable file links.
