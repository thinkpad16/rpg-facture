# RPG Facture (Minecraft 1.21.1 · Fabric)

A modular RPG professions & gathering mod for **Minecraft 1.21.1 (Fabric)**, built with Official Mojang Mappings and designed to grow with additional professions over time.

## Toolchain

- **Minecraft**: `1.21.1`
- **Mappings**: Official Mojang Mappings (`loom.officialMojangMappings()`)
- **Fabric Loader**: `0.19.3`
- **Fabric API**: `0.116.17+1.21.1`
- **Fabric Loom**: `1.17-SNAPSHOT`
- **Gradle**: `9.6.1`
- **Java**: `21` (split `main` / `client` source sets, JUnit 5)

## Implemented Modules

### Mining — RPG Fracture Ore Veins
- **5 Ore Tiers (Tier I–V)**: `Sunbrass`, `Glacite`, `Verdantite`, `Astralite`, and `Draconite` — each with distinct 3D crystal & crust silhouettes, unique fissure crack patterns, distinct cave vein growth shapes, and progressive difficulty.
- **3D Surface-Hugging Minigame**: Connected multi-face ore veins wrap seamlessly across flat rock faces, 90° wall-to-floor inside creases, and 90° rock ledges with precision strike & accuracy-scaled drops (capped at 8 resources per vein by default).
- **Rarity-Scaled Cave Worldgen**: Strict dry natural cave placement avoiding dungeons, structures, water, and lava, with progressively lower spawn chances for higher-tier ores.
- **Creative Regenerating Ore Nodes**: Placeable regenerating variants for each tier (`regenerating_*_deposit`) with visual fissure recharge progress and configurable cooldowns.
- **Datapack & Config Support**:
  - Auto-generated config at `config/mod_template.json`
  - Per-world datapack overrides at `data/<namespace>/rpg_ores/_global.json` and `data/<namespace>/rpg_ores/<tier>.json`
  - Live server-to-client sync via `/reload` or `/orevein reload`

### Planned Modules
- Additional RPG professions, gathering mechanics, and progression systems.

## Build & Run

```bash
# Run unit tests and build mod JAR
./gradlew test build

# Launch dev client / server
./gradlew runClient             # with the RPG Series mods from libs/pack-rpg (the RPG weapons need them)
./gradlew runClient -PbareMods  # this mod and Fabric API only: no RPG weapons
./gradlew runServer
```

## Admin Commands

- `/orevein info <tier>` — inspect live merged settings for a tier
- `/orevein reload` — reload config & datapacks and sync connected players
- `/orevein place <tier> [regenerating]` — place an ore deposit ahead of you
- `/orevein showcase` — spawn a 5-tier 3D corner vein showcase
