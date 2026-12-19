# Blacksmith Forging Datapacks (recipe type `mod_template:forging`)

Every forging recipe and **every forging stage** can be added or customized via standard Minecraft datapacks with zero Java code. Server recipes automatically sync to all connected clients and EMI on join and `/reload`. The jeweler's recipes work the same way, with the type `mod_template:jewelcraft` (fields: `result`, `kind` = `wand`/`staff`/`instrument`/`ring`/`necklace`/`crown`, `tier`, `level`, `strikes`, `metal`, optional `base`, `parts`).

## File Location

Forging recipes are ordinary recipes of the game, so they live with the others and any recipe tool (DataRewriter, KubeJS-style datapack tooling) can remove, replace or add them:

```text
<world>/datapacks/<your_pack>/data/<namespace>/recipe/<any_path>.json      with "type": "mod_template:forging"
```

> Replacing a built-in recipe: a file with the same path, `data/mod_template/recipe/forging/<name>.json`.
> Removing one: a DataRewriter `recipes.remove` rule (by id `mod_template:forging/<name>` or by output), or its editor. The piece then goes back to its normal crafting recipe.
> A recipe naming items of a mod that may be missing should carry `"fabric:load_conditions": [{"condition": "fabric:registry_contains", "registry": "minecraft:item", "values": [...]}]`; the built-in ones do.

The old folder `data/<namespace>/forging/<name>.json` (no `"type"`) still works; a file there with a built-in recipe's path (`data/mod_template/forging/<name>.json`) replaces it, as before.

## Full Schema (All Fields)

```json
{
  "type": "mod_template:forging",
  "result": "my_mod:obsidian_greatsword",
  "kind": "weapon",
  "tier": 5,
  "level": 80,
  "strikes": 12,
  "metal": { "item": "minecraft:netherite_ingot", "count": 3 },
  "alloy": "mod_template:draconite_ingot",
  "parts": [
    { "item": "minecraft:blaze_rod", "count": 1 },
    { "item": "#c:leathers", "count": 2 }
  ],
  "stages": {
    "strikes": 12,
    "flames": ["coal", "amethyst", "magma", "dragon"],
    "mid_quench": true,
    "quench": true,
    "tempering": 6,
    "heavy_hammer": true,
    "sharpen": true,
    "oil": true
  }
}
```

> Note: Every key inside `"stages"` may also be written at the top level of the JSON object. If both exist, `"stages"` takes precedence. All stage keys are optional — omit any field to inherit automatic tier/complexity defaults.

## Field Reference

| Field | Type | Default | Description |
| --- | --- | --- | --- |
| `result` | string (item ID) | *required* | Output item ID. Recipe is skipped cleanly if the mod is not installed. |
| `metal` | `{ "item": id, "count": int }` | *required* | Primary metal heated in the Hearth before welding. |
| `kind` | `"weapon" \| "armor" \| "shield"` | `"weapon"` | Gear category (used for default hammer, complexity & XP weight). |
| `tier` | int (`1..5`) | `2` | Forging tier (`2` Basic, `3` Rare, `4` Epic, `5` Legendary). |
| `level` | int (`0..100`) | `0` | Required Blacksmith level to forge on the Anvil. |
| `alloy` | item ID or `"none"` | auto by `level` | Optional RPG ore ingot required alongside `metal` (`"none"` disables it). |
| `parts` | array of `{ "item": id or "#tag", "count": int }` (also `{ "tag": id, "count": n }` or `{ "ingredient": {...}, "count": n }`) | `[]` | Extra ingredients laid on the Anvil (metal parts heat in Hearth; wood/leather/gems lay cold). |
| `strikes` | int (`1..24`) | auto (`6..12`) | Total Anvil forging steps (includes 1 final tempering step if `tempering > 0`). |
| `stages.flames` | string[] (`1..6`) | auto by `tier`/`level` | Ordered Hearth flames per heat cycle: `"coal"`, `"soul"`, `"amethyst"`, `"blaze"` (or `"magma"`), `"dragon"`. Array length sets exact heat cycle count! |
| `stages.mid_quench` | boolean | `true` (if `flames.length > 1`) | Require a mid-forge water plunge in the Quench Barrel between heat cycles. Set `false` to reheat directly in the Hearth. |
| `stages.quench` | boolean | `true` | Require final hot (`≥450°C`) water quenching after the Anvil. Set `false` to advance immediately on the Anvil. |
| `stages.tempering` | int (`0..10`) | auto (`3..7`) | Number of alternating tempering sweep passes on the Anvil. Set `0` to skip tempering completely. |
| `stages.heavy_hammer` | boolean | auto by item/kind | `true` requires Heavy Sledgehammer, `false` requires Light Forge Hammer. Shorthand `"hammer": "heavy" \| "light"` is also accepted. |
| `stages.sharpen` | boolean | `true` for melee weapons | Require mandatory Grindstone sharpening stage before finalization. |
| `stages.oil` | boolean | `true` | Require mandatory Forge Oil coating stage before finalization. |

## Examples

### 1. Fast Custom Starter Knife (Single Coal Heat, No Tempering, No Oil)

```json
{
  "type": "mod_template:forging",
  "result": "minecraft:iron_sword",
  "kind": "weapon",
  "tier": 2,
  "level": 0,
  "metal": { "item": "minecraft:iron_ingot", "count": 2 },
  "alloy": "none",
  "parts": [{ "item": "minecraft:stick", "count": 1 }],
  "stages": {
    "strikes": 4,
    "flames": ["coal"],
    "tempering": 0,
    "quench": true,
    "sharpen": true,
    "oil": false
  }
}
```

### 2. Multi-Flame Raid Boss Relic (4 Flames, Mid-Quenches, 8 Tempering Passes)

```json
{
  "type": "mod_template:forging",
  "result": "minecraft:netherite_axe",
  "kind": "weapon",
  "tier": 5,
  "level": 90,
  "metal": { "item": "minecraft:netherite_ingot", "count": 3 },
  "alloy": "mod_template:draconite_ingot",
  "parts": [
    { "item": "minecraft:blaze_rod", "count": 2 },
    { "item": "minecraft:nether_star", "count": 1 }
  ],
  "stages": {
    "strikes": 14,
    "flames": ["coal", "soul", "magma", "dragon"],
    "mid_quench": true,
    "quench": true,
    "tempering": 8,
    "heavy_hammer": true,
    "sharpen": true,
    "oil": true
  }
}
```
