# Fallen Eden — Прогрес доопрацювання професій (`mod_template`)

## Базовий стан (Етап 0)
- **Ревізія:** `e7daad9` (`main`)
- **Наявні локальні зміни (збережено):** `LilyCommand.java`, `ReedCommand.java`, `TestGroundCommand.java`, `SeedBreeding.java`, `ForgeAnvilBlock.java`, `docs/PROFESSIONS_RELEASE_PLAN_UK.md`
- **Тести (baseline → фінал):** `95/95` → **`105/105` JUnit** (`0` failures, `0` errors, `0` skipped)
- **Рецепти (baseline → фінал):** `727` → `725` (видалено `herbarium.json` та `seismoprobe.json`), **`477/477` унікальних безшаблонних рецептів ковки**
- **Локалізація (baseline → фінал):** `2297` → **`2339` UK/EN ключів** (`100%` паритет, усі EMI-ключі валідні)
- **Ключові JAR у `libs/pack-rpg`:**
  - `emi-1.1.24+1.21.1+fabric.jar`
  - `jewelry-fabric-2.5.1+1.21.1.jar`, `additional_rpg_jewelry-fabric-2.4.0+1.21.1.jar`
  - `spell_power-fabric-1.6.0+1.21.1.jar`, `mrpg-lib-fabric-2.8.4+1.21.1.jar`
  - `letsdo-herbalbrews-fabric-1.1.4.jar`, `loot_n_explore-fabric-1.1.1+1.21.1.jar`
  - `bettercombat-fabric-2.4.0+1.21.1.jar`, `bards_rpg-1.2.2`, `berserker_rpg-3.2.1`, `elemental_wizards_rpg-3.2.3`, `forcemaster_rpg-3.2.1`

## Узгоджені економічні рішення (підтверджено власником)
1. **Сумка насіння (Етап 8):** до **32 різних варіантів насіння** (кожен до природної межі стосу 64); масове зберігання — необмежена Шафа.
2. **Дикороси Збирача (Етап 1.2):** типовий максимум за тиром + винятковий шанс `PRISTINE` за ідеальну серію без промахів (I `5%` / II `4%` / III `3%` / IV `2%` / V `1%`), без гарантованих піднять талантами/погодою/зіллям.
3. **Броня Коваля (Етап 7.3):** прибрано бойові бафи коваля й змащення з броні, **залишено якість (зірки)** (контролює гнізда самоцвітів і майбутні стати), базовий захист, штатні RPG-властивості, чари й вставлені самоцвіти.
4. **Подвійні гнізда (Етап 6):** збережено шлях Ювеліра + додано шанс отримати 2 відкритих гнізда при першому крафті — від **2% базово** до **макс 10%** (залежно від прокачки й якості).

## Стан етапів (0–10)
| Етап | Назва | Статус | Ключові зміни та перевірка |
|---|---|---|---|
| 0 | Відтворення, baseline, правила | ✅ Виконано | Знято baseline build/tests/recipes/JARs, узгоджено 4 економічні рішення власника |
| 1 | Збирач: попадання, синхронізація, баланс і 1% насіння | ✅ Виконано | `GatherBalance.java` (100-бальна оцінка, 3–7 дій, вікна 100–80%, винятковий `PRISTINE` 5%..1%, таймер моху 1.4–1.0 с, точний 1% насіння кущів, 3-тактова компенсація затримки, +10% запас влучання), оновлено всі 7 видів (`Herb`/`Moss`/`Bamboo`/`Lily`/`Reed`/`Resin`/`Vitality`), `Gathering`, `Reed`/`Resin` клієнт; 7 тестів `GatherBalanceTest` (100k симуляцій 4σ) |
| 2 | Зірки рослин/листя, EMI «Де знайти», видалення Гербарію | ✅ Виконано | `FarmerRules`, `PickHarvest` (гарантія мінімум ★ на стиглих ручних культурах, захист декору/листя/палиць і `HerbQuality`); `EmiGatherWhere.java` (126 px, 29 видів + 5 насінин); повністю видалено `Herbarium`, `HerbariumScreen`, рецепт і талант |
| 3 | Сушарка (1/гачок + потемніння), Ступка, Алхімія | ✅ Виконано | `DryingRackBlockEntity` (рівно 1 предмет/гачок), `DryingRackRenderer` (компактний масштаб + поступове потемніння), `ClientGather` (темний відтінок сушених предметів у руці/інвентарі/EMI), `AlchemyStationBlock` (фікс hitbox ступки `4..12, 0..6, 4..12`), `EmiCircle.java` (114 px), `WeaponOil.java` (реальні RPG-атрибути `spell_power:fire`/`frost`/`healing`, `critical_strike:damage`/`chance`, виключено броню) |
| 4 | Їжа, чай, сила й тривалість (FloraFare / LNE / HerbalBrews) | ✅ Виконано | `FloraFareStars` (єдина таблиця 0★–4★: 10–100% сили / 20–100% тривалості), `BrewedDrinks` (масштабування напоїв LNE, напр. `Fruit Icewater`), `StationHand` (фікс розблокування чаю на 100 лвл Кухаря), `CookRules` (обов'язкова «Печать Легенди» для ★★★★) |
| 5 | Шахтар: плавильня з 5 лвл + піч ★★, лоток, видалення Сейсмощупа | ✅ Виконано | `CrucibleRecipes` (доступ від `max(5, tier)`, +20% економії палива, звичайна/доменна піч знову плавить метали з обмеженням `★★`), `GoldPan` (`GRAINS = 24`, вдвічі довший активний процес); повністю видалено `Seismoprobe`, рецепт, модель і посилання |
| 6 | Ювелір: рубіни, гравіювання, 2 гнізда | ✅ Виконано | Додано `flaming_ruby` (`spell_power:fire`, «Полум'яний рубін», 46 огранок, перегенеровано JSON і lang); `CraftGameScreen` (білий слід `0xFFF2F2F2`, підказка «Повернись на лінію!», коридор −5%); `SmithPerks.bake` (2%→10% шанс 2 відкритих гнізд при першому крафті, збережено шлях Ювеліра) |
| 7 | Коваль: точний вибір на ковадлі, заточка/олива, броня | ✅ Виконано | `ForgeAnvilBlock` + `AnvilWork.pickMaterialByHit` (точний вибір стосу за координатами кліку, порожнє місце нічого не забирає); `SmithWorld` + `SmithCombat` (заточка `+2/+3/+4%`, стеля `+5%`, миттєвий `broadcastChanges()`); `ForgeWork` + `SmithOil` + `SmithCombat` (броня не вимагає оливи й не має ковальських бойових бафів, але зберігає зірки якості, гнізда, RPG-стати й чари) |
| 8 | Фермер: динамічна Сумка (32) та необмежена Шафа насіння | ✅ Виконано | `Satchel` (`SEED_BAG_MAX = 32`, динамічні 1–4 рядки, legacy-слоти 33..36 у режимі take-only); `SeedStorage` + `SeedVaultLogic` (необмежена шафа зі сторінками по 45 слотів, фільтр ★, сортування, міграція старих 54-слотових збережень, безпечне пакування при зламі >54 стосів); 3 тести `SeedStorageTest` |
| 9 | Інтерфейс EMI/HUD та паритет локалізації | ✅ Виконано | Усі нові/змінені EMI-картки `<= 158px` (`EmiGatherWhere` 126px, `EmiCircle` 114px, `EmiMortar` 82px), `2339` UK/EN ключів (100% паритет), 0 мертвих посилань на `Herbarium`/`Seismoprobe` |
| 10 | Фінальна перевірка, збірка з RPG-модпаком, звіт | ✅ Виконано | `code_lookup.py build -- -PdevMods=libs/pack-rpg` — `BUILD SUCCESSFUL`; `context.py recipes` — OK; `git diff --check` — чисто |

## Команди верифікації
- `python .agents/skills/token-smart-dev/scripts/code_lookup.py build -- -PdevMods=libs/pack-rpg` → `BUILD SUCCESSFUL in 56.4s`
- `python tools/context.py recipes` → `OK: 2339 UK/EN lang keys (100% parity), all EMI literal keys valid, 477/477 unique template-free forging recipes.`
- `git diff --check` → exit 0 (без помилок форматування)
- Prism Launcher (`FallenEdenTest`) та `run/saves/Poligon` не змінювались; `git push` і деплой не виконувались (відповідно до правил безпеки).
