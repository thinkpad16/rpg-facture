# Fallen Eden — Журнал виправлень прокачки та 181 таланту (`PROGRESSION_FIX_PROGRESS`)

Доповнює `docs/PROFESSIONS_PROGRESS.md` та `docs/PLAYER_UX_PROGRESS.md`. Усі раніше видалені механіки (Гербарій, Сейсмощуп, ковальські бойові бафи на броні) не повертались.

## Погоджені з власником рішення (до правок економіки)
1. **Бронник Коваля (`A1`):** 6 талантів (`shield_oath`, `dense_weave`, `fireproof`, `heavy_plate`, `spikes`, `unbreakable`) перероблено на ремісничі/утилітарні бонуси (міцність броні, повільніший перегрів, економія металу, +4% шансу 2-го гнізда в межах ліміту 10%, незламність на 1 од. міцності).
2. **Лозошукач Шахтаря (`A2`):** `dowsing_rod` (30/60) переприв'язано до «Відлуння кайла» (`VeinGlow.echo`: радіус `5 → 12 / 20` бл., перезарядка `15 с → 11 / 7 с`).
3. **Перерозподіл талантів (`A3`):** додано окреме скидання талантів без забування професії за ціною **−1 рівень професії** (`PlayerProfessions.respecTalents`, `ProfessionActionPayload.RESPEC`).
4. **Дитя Лісу Збирача (`A4`):** на 100 рівні прибрано марний `×2 XP` кожного 10-го збору, замінено на **+20% швидкості відростання рослин поруч + мирні дикі звірі**.

## Журнал виправлених проблем (Етапи A–E)

| Етап | Проблема (спостереження) | Факт / Причина в коді | Виправлення | Тест / Статус |
|---|---|---|---|---|
| A / B | **Зсув рівнів лівої гілки Збирача після видалення Гербарію** | `ProfessionTrees.Builder.withSlotLevel` перезаписував `ranks[0]` індексом слота, зсунувши `flower_tongue` (40→30), `night_harvest` (50→40), `dew_freshness` (60→50), `rare_find` (75→60), `sap_of_life` (90→75), `heart_of_grove` (100→90) | `Builder.slotForLevel` визначає слот зигзагу за явним `ranks[0]` без перезапису рівнів | ✅ `ProgressionAuditTest.allSevenTreesHaveValidPerksAndZeroLevelShift` |
| A / B | **Алхімік міг купити неактивні таланти Кола/Куба** (`equivalent_exchange`, `magnum_opus` без `transmuter_seal`, `elixir_of_eternity` без `distillation`) | `PlayerProfessions.learnOne` перевіряв лише `sideRivals` того самого поверху, не перевіряючи передумову | Додано `ProfessionPerk.requiresPerk` + серверна перевірка в `PlayerProfessions.learnOne`/`invalidTalents` + клієнтська в `ProfessionProgress.requiresMissing` та `ProfessionScreen` | ✅ `ProgressionAuditTest.alchemistPrerequisitePreventsUnusableDeadPurchases` + `legacyInvalidPrerequisiteRefundsCleanlyWithoutLosingLevel` |
| B | **Випадкова втрата до 4000 MC XP на Колі трансмутації** | `Shift+ПКМ` по порожньому колу одразу списував XP одразу після забирання предмета | `CircleBlockEntity`: 1-секундний захист після забирання (`lastTakeTick`) + 2-крокове підтвердження з точним прогнозом (`-X MC XP → +Y Алхімік XP`, денний ліміт, 5 с вікно) | ✅ `CircleBlockEntity` + `message.mod_template.circle.exchange_confirm` |
| B | **Відсутність скидання талантів без втрати 58% XP** | Існував лише `forget` (−25% рівня) | Додано `PlayerProfessions.respecTalents` (−1 рівень) і дію `ProfessionActionPayload.RESPEC` у `ProfessionService` | ✅ `ProgressionAuditTest.respecTalentsCostsExactlyOneLevelAndKeepsProfession` |
| B / D | **Мертвий талант Шахтаря «Лозошукач» (`dowsing_rod`)** | Після видалення Сейсмощупа талант нічого не робив | Переприв'язано до `VeinGlow.echo` (`12/20` бл., `11/7 с`) + оновлено UK/EN описи | ✅ `VeinGlow.echo` + build |
| B / D | **Мертві бойові таланти Бронника Коваля** | Бойові бафи на броні вимкнено за A3, але 6 талантів ще обіцяли захист/шипи/ауру | Реалізовано ремісничі бонуси в `SmithPerks.bake` (міцність +15% / +10..30%, шанс 2-го гнізда +4% у межах 10%), незламність у `SmithCombat.spareBreak`, оновлено `ProfessionTrees` та UK/EN | ✅ `SmithPerks` + `SmithCombat` + build |
| B / D | **Марний `×2 XP` у `child_of_forest` (Збирач 100 лвл)** | На 100 рівні XP уже не потрібен | Прибрано `xp *= 2` у `Gathering.harvested`, додано `+20%` до `grove` у `GatherWorld.tick` + оновлено UK/EN | ✅ `Gathering` + `GatherWorld` + build |
| C / D | **Кущі V рівня не мали власної ставки XP; `ProfessionXp.award` повертав лише рівні** | `GATHER_BY_TIER` мав 4 елементи (клампив тир V до IV); `award` не давав дельту XP | Додано 5-ту ставку `1450` у `GATHER_BY_TIER` та метод `ProfessionXp.awardDelta` (чесна дельта `cumulativeXp` з урахуванням максимуму) | ✅ `ProgressionAuditTest.gathererTierFiveHasDedicatedXpRate` |
| D / E | **Абуз дроблення партії у Ступці (`8×1` давало 8 порошків і 48 XP проти 4 порошків і 8 XP за `1×8`)** | `Math.max(1, ...)` форсував 1 порошок із 0.5 та фіксований базовий XP за дію | Чесне імовірнісне округлення без форсованого `Math.max(1)` при `n < 1f` + лінійний XP за кількістю перетертих рослин | ✅ `MortarBlockEntity` + build |

## Підсумок верифікації
- **181 талант** у 7 професіях перевірено автоматичним тестом `ProgressionAuditTest`: 0 дублікатів ID, 0 зсувів рівнів, 0 невалідних передумов, 100% UK/EN паритет (`2365` ключів).
- **Що лишилося для живого серверного тестування:**
  - Прогон у живому клієнті з EMI та без EMI, а також на виділеному сервері з двома гравцями (перевірка затримки та одночасної роботи біля станцій).
  - Живі хронометражі XP/год на рівнях 20/35/50/75/90/95/100 у Survival.
