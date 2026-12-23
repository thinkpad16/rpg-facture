---
name: mod-assets-and-emi
description: >-
  Lang parity, EMI card layout limits, forging-recipe uniqueness and pixel-art texture rules for this
  mod. Use when editing uk_ua/en_us lang JSON, EMI classes in client/compat/emi, recipe JSON or textures.
---

# Lang, EMI, recipes, textures

## Check after every edit (under 1 s)
`python tools/context.py recipes` prints the recipe count per folder and runs `validate_mod.py`. The validator checks:
- UK/EN key and placeholder parity;
- that every literal `translatable("...")` key in `client/compat/emi` exists;
- that forging recipes have no `base`, no smithing templates or upgrade crystals, and no duplicate ingredient multiset.

To look up lang keys without opening the ~2,000-line JSONs:
`python .agents/skills/token-smart-dev/scripts/code_lookup.py lang "key-or-text"`.

## EMI UI
- Every card must be **<= 158px** tall: ForgingPage 134, StageCard 158, FlamesCard <= 154, HeatCard 140, GuideCard 138.
- `getDisplayHeight()` must equal the backdrop height drawn in `addWidgets(...)`.
- Show icons plus 1–2-word values; put explanations in tooltips. No stacked paragraphs.
- EMI stays optional: EMI classes live only in `src/client/.../client/compat/emi/`.

## Textures
- Use 16×16 or 32×32 crisp medieval pixel art: no anti-aliasing, a strong silhouette, rim and specular shading.
- Keep generator scripts in the scratchpad, never in `src/`.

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
