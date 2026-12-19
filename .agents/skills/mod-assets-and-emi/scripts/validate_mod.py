"""Fast (<1s) validator for mod_template lang parity, EMI literal keys, and forging recipe integrity."""
from collections import Counter
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[4]
UK_PATH = ROOT / "src/main/resources/assets/mod_template/lang/uk_ua.json"
EN_PATH = ROOT / "src/main/resources/assets/mod_template/lang/en_us.json"
EMI_DIR = ROOT / "src/client/java/com/example/mod_template/client/compat/emi"
FORGING_DIR = ROOT / "src/main/resources/data/mod_template/recipe/forging"

errors: list[str] = []

uk = json.loads(UK_PATH.read_text(encoding="utf-8"))
en = json.loads(EN_PATH.read_text(encoding="utf-8"))

missing_en = sorted(set(uk) - set(en))
missing_uk = sorted(set(en) - set(uk))
if missing_en:
    errors.append(f"Missing in en_us.json ({len(missing_en)}): {missing_en[:8]}")
if missing_uk:
    errors.append(f"Missing in uk_ua.json ({len(missing_uk)}): {missing_uk[:8]}")

ph_re = re.compile(r"%(?:\d+\$)?[sd]")
for k in sorted(set(uk) & set(en)):
    cu = len(ph_re.findall(uk[k]))
    ce = len(ph_re.findall(en[k]))
    if cu != ce:
        errors.append(f"Placeholder mismatch for {k}: UK={cu} EN={ce}")

lit_re = re.compile(r'translatable\(\s*"([a-z0-9_.\-]+)"\s*[,)]')
missing_emi = []
for jf in sorted(EMI_DIR.glob("*.java")):
    txt = jf.read_text(encoding="utf-8")
    for m in lit_re.finditer(txt):
        key = m.group(1)
        if key not in uk:
            missing_emi.append(f"{jf.name}:{key}")
if missing_emi:
    errors.append(f"Missing EMI lang keys ({len(missing_emi)}): {missing_emi[:10]}")

seen_multisets: dict[tuple[tuple[str, int], ...], str] = {}
forging_files = sorted(FORGING_DIR.glob("*.json"))
for rf in forging_files:
    data = json.loads(rf.read_text(encoding="utf-8"))
    if "base" in data:
        errors.append(f"Forbidden 'base' field in {rf.name}")
    bag: Counter[str] = Counter()
    all_parts = []
    if isinstance(data.get("metal"), dict):
        all_parts.append(data["metal"])
    all_parts.extend(data.get("parts", []))
    for part in all_parts:
        item_id = part.get("item") or part.get("tag", "")
        if "smithing_template" in item_id or "upgrade_crystal" in item_id or (
            "template" in item_id and not item_id.startswith("mod_template:")
        ):
            errors.append(f"Forbidden template/crystal '{item_id}' in {rf.name}")
        bag[item_id] += int(part.get("count", 1))
    key = tuple(sorted(bag.items()))
    if key in seen_multisets:
        errors.append(f"Forging recipe collision: {rf.name} == {seen_multisets[key]}")
    else:
        seen_multisets[key] = rf.name

if errors:
    print("VALIDATION FAILED:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print(
    f"OK: {len(uk)} UK/EN lang keys (100% parity), all EMI literal keys valid, "
    f"{len(forging_files)}/{len(forging_files)} unique template-free forging recipes."
)
