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
