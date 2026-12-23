---
name: mod-assets-and-emi
description: >-
  Validate UK/EN lang parity, EMI literal translation keys, forging recipe uniqueness (zero
  templates/base/collisions), and apply compact EMI UI (<= 158px) and pixel-art asset standards
  for fabric-mod-template. Use when editing lang JSONs, EMI screens, forging recipes, or textures.
---

# Mod Assets, Lang Parity & EMI UI Standards

## 1. One-Command Validator
Run after any edit to `uk_ua.json`, `en_us.json`, `client/compat/emi/*.java`, or `data/mod_template/recipe/forging/*.json`:
```powershell
python .agents/skills/mod-assets-and-emi/scripts/validate_mod.py
```
(`python tools/context.py recipes` also prints the recipe count per folder, then runs the validator.)
This checks in <1 second:
- 100% key parity between `uk_ua.json` and `en_us.json`.
- 100% placeholder count parity (`%s`, `%d`, `%1$s`, `%2$s`, etc.).
- Every literal `translatable("...")` key in `client/compat/emi/*.java` exists in both lang files.
- All forging recipe JSONs have zero `"base"` fields, zero smithing templates/upgrade crystals, and 0 duplicate ingredient multisets.

## 2. EMI Compact Visual UI Rules
- **Height cap:** Keep every EMI card `<= 158px` tall (`ForgingPage = 134px`, `StageCard = 158px`, `FlamesCard <= 154px`, `HeatCard = 140px`, `EmiProfessions.GuideCard = 138px`) so nothing overflows EMI's frame or collides with bottom workstations on GUI scale 3–4.
- **Visual-first:** Use station/item icons + 1–2 word scannable values (`1020–1220°C`, `5×`, `ПКМ`) inside cards, and put detailed explanations in hover tooltips or click-through animated guides.
- **No dynamic-height mismatch:** Always ensure `getDisplayHeight()` matches the exact backdrop height drawn in `addWidgets(...)`.

## 3. Texture & Pixel-Art Standards
- Procedural PNG generators should live in the artifact `scratch/` dir (never commit throwaway scripts into `src/`).
- Keep 16×16 / 32×32 medieval-fantasy pixel silhouettes sharp (no blurry anti-aliasing, rich specular/rim shading, clear inventory silhouette contrast).

### Sprites from a reference sheet (`scripts/pixel_sprites.py`)
When the user sends a captioned grid of icons, **shrink the user's own icons; don't redraw them from scratch**
(the user rejected hand-redrawn versions: the reference art is what they want, only at 16×16).
1. Put the names in reading order into `names.txt`, then run:
   `python .agents/skills/mod-assets-and-emi/scripts/pixel_sprites.py downscale SHEET --cols 8 --rows 5 --names names.txt --out DIR --review DIR/_review_sheet.png`
   - Default `--method smooth`: crops the icon without its 1 px webp rim, area-averages it to 16×16
     with premultiplied alpha (the sheet background never bleeds in), cuts alpha hard at 50 % (0/255 only), then snaps
     every pixel to a `--colors 14` palette taken from the icon's own core colours.
   - Alternatives: `carve` and `uniform` read the native pixels and drop whole rows/columns
     (`--uniform-for name,...` applies `uniform` to just those names). The user said these "ripple", and that the extra
     edge and smoothing passes on them made it worse. `block` plus an added outline is only for non-pixel-art references.
**If the user's sheet already shows finished 16×16 art** (each tile is a 16×16 icon upscaled, as in the user's own
burger sheet), only cut it, don't process it: `downscale SHEET --cols 8 --rows 4 --names names.txt --method exact --px auto
--pad 3 --caption 0.2 --out DIR --review DIR/_review_sheet.png`. It reads each art pixel 1:1 and centres it in 16×16,
with hard alpha. Check that `--caption` doesn't cut the bottom rows of tall items (compare bboxes at 0.25/0.2/0.17).
**Where sprites go (user rule):** `C:\Users\pasec\Desktop\textures_for_Food\<dish>\`, a **new sub-folder for every sheet**,
named after the dish in English (`burgers\`, `sushi\`, ...). **Only sprite PNGs** go there: no review
sheets, no sources, no old attempts, because the user cleans it themselves. Put review sheets and sheet copies in the scratchpad.
Never make a sprite twice: run with `--out textures_for_Food\<dish> --check textures_for_Food` (plus the mod's `textures/item`).
`downscale` then skips names that already exist anywhere in the library (searched recursively) and pictures identical to an
existing sprite. Report what was skipped. `--overwrite` only on request.
Also judge **similar items by meaning** (onion_bulb is the same as onion): `downscale` prints `CHECK:` for sprites that
look like a library sprite (shape IoU >= 0.8 and colour diff < 90). It can't see meaning, so read the names yourself too.
For a real repeat, **reuse the old sprite instead of cutting a new one**: `--reuse onion_bulb=onion` copies the old file
(old name) into the new dish folder. Tell the user which items were reused.
2. Look at the review sheet (8×, names under each tile). Then compare `carve` with `uniform` for the weak ones and
   touch up single pixels by hand if needed. `slice` saves the cropped references and a palette per cell; `sheet DIR` rebuilds the review sheet.
3. Name the files exactly after the caption. If the item exists in the mod, write it to `assets/mod_template/textures/item/`;
   otherwise write it to `Desktop\textures_for_Food\`. Don't register new items unless asked.
Rules for 16×16 items: no semi-transparent pixels and no blur or anti-aliasing. Keep the colours clean (no noisy dithering), light from the top-left,
and a silhouette that fills the tile and reads at 1×.
