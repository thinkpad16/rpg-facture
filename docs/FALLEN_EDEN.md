# Fallen Eden і професії

Локальний знімок для наступних етапів. Корінь збірки у Windows — `%LOCALAPPDATA%\ua.com.minestar.launcher\packs\falleneden`. У `mods` знайдено 266 JAR-файлів верхнього рівня. Це склад клієнта на диску. Активні моди й налаштування сервера потребують окремої перевірки.

## RPG Series та суміжні моди

Версії для Minecraft 1.21.1 скорочено до номера релізу. У таблиці використано ідентифікатори Fabric. Наявність мода в збірці сама по собі не гарантує інтеграції з професіями.

| Система | Моди збірки |
|---|---|
| Базові класи | `archers`, `paladins` (також жерці), `rogues` (також воїни), `wizards` — усі 3.1.3 |
| Додаткові класи й зброя | `archers_expansion` 2.2.2+1.21.1.falleneden.1, `bards_rpg` 1.2.2, `berserker_rpg` і `forcemaster_rpg` 3.2.1, `elemental_wizards_rpg` 3.2.3, `mrpg_lib` 2.8.4 |
| Спорядження | `armory_rpgs` 1.5.2, `arsenal` 1.5.0, `jewelry` 2.5.1, `additional_rpg_jewelry` 2.4.0, `trinkets` 3.10.0, `relics_rpgs` і `more_relics` 1.4.0 |
| Магія й бій | `spell_engine` 1.10.9, `spell_power` 1.6.0, `runes` 1.3.2, `bettercombat` 2.4.0, `ranged_weapon_api` 3.0.0, `combat_roll` 2.0.6, `critical_strike` 1.0.4 |
| Здобич і світ | `loot_n_explore` 1.1.1, `lne_archers`, `lne_paladins`, `lne_rogues` 1.3.1, `lne_wizards` 1.3.2, `gazebo` 2.2.0, `village_taverns` 1.3.0, `dungeon_difficulty` 3.9.2, `loot_stage` 1.2.0 |
| Дерева навичок | `skill_tree_rpgs` 1.6.1, `mrpgc_skill_tree` 1.3.1, `puffish_skills` 0.19.2, `puffish_skills_additions` 1.0.0 |

Також враховувати локальні моди Attributes_LD 1.2.0, SpellEngineExpansion_LD 0.3.10, Eden_LD 1.3.173, Foods_LD 0.3.0. **Potions_LD 1.10.2** є окремим JAR у збірці. У проєкті `fabric.mod.json` уже оголошує `provides: potions_ld` і власні точки входу Potions_LD. Перед спільним запуском перевірити ризик подвійної реєстрації.

## Як пов’язані професії

Сім професій мають власний прогрес до 100 рівня. Серверна логіка й синхронізація проходять через `ProfessionService`. Для планування див. [дизайн](PROFESSIONS_DESIGN.md) і [дорожню карту](ROADMAP.md). Якщо старий опис суперечить актуальним правилам проєкту, керуватися AGENTS.md.

- [Шахтар](MINER.md) постачає метал [ковалю](BLACKSMITH.md) і самоцвіти [ювеліру](JEWELER.md). У `data/mod_template/recipe/forging` 477 рецептів (282 одиниці зброї, 178 броні, 17 щитів), включно з Eternal Starlight. У `recipe/jewelcraft` 158 рецептів (35 посохів, 20 паличок, 46 кілець, 43 намиста, 2 корони, 12 інструментів барда). Перетинів за ID результату між каталогами немає. Вимога унікальних наборів без шаблонів і поля `base` стосується `forging`. У `jewelcraft` є покращення з `base`.
- [Збирач](GATHERER.md) постачає трави [алхіміку](ALCHEMIST.md). Перевіряти джерела рослин, рецепти Potions_LD, ефекти й олії. Ковальська олія має ключ `mod_template_forge_oil`, олія зброї — `mod_template_oil`.
- [Фермер](FARMER.md) постачає врожай [кухарю](COOK.md). Перевіряти Croptopia, Farmer’s Delight і доповнення, Brewin’ and Chewin’, Vinery, HerbalBrews, FloraFare, Tide, Naturalist та автоматизацію Create. `UnlockBuilder` враховує серверні рецепти, ефекти й перевизначення датапаків.

## Що перевіряти перед змінами

1. Звірити ID предметів, теги й рецепти із JAR та конфігами конкретного класу. Переглянути `config/rpg_series`, `config/jewelry`, `config/spell_engine` і `global_packs/required_data`. Пакети `falleneden_trinkets`, `falleneden_food`, `falleneden_bosses` і `falleneden_fishing` містять додаткові дані. Зокрема, слоти прикрас описані в `falleneden_trinkets/data/trinkets`.
2. Розрізняти рівень професії, якість і силу предмета. Матеріали задають межу якості, майстерність у мінігрі визначає результат у цих межах. Звичайні ванільні матеріали дають максимум ★★. Для ★★★ і ★★★★ потрібна відповідна сировина.
3. Для спорядження перевірити `ItemLevels` (атрибут `loot_stage:loot_stage`, масштабування Dungeon Difficulty, ключ `dd.rsf`) та `DungeonRescaleMixin`. Після зміни рівня бонуси зірок, перків і каменів мають зберігатися й застосовуватися один раз. Для прикрас звірити `GemKind`, `TrinketBridge`, `JewelryStarsMixin`, атрибути `spell_power` і `ranged_weapon:damage`.
4. Розрізняти середовища. Проєкт використовує Fabric API 0.116.17, у збірці 0.116.18. `libs/rpg-series` доступний під час компіляції. Звичайний запуск із `-PdevMods=libs/pack-rpg` використовує скорочений набір із 67 JAR, окремо підключає FloraFare та `libs/pack-runtime`. У самій папці `pack-rpg` відсутні, зокрема, Additional RPG Jewelry, Relics, Skill Tree, Attributes_LD і SpellEngineExpansion_LD. Перевіряти потрібні моди за журналом запуску. Старий `run/mod_template/gear_dump.txt` описує лише середовище, у якому його створили.
5. Зберігати роботу без необов’язкових модів. Для EMI дотримуватися клієнтської ізоляції та висоти карток до 158 px. Звіряти українські й англійські ключі та параметри. Після змін перевіряти [тести](TESTING.md) і відповідну професію в грі.
