# Fallen Eden: Ремесла

Мод професій для збірки **Fallen Eden** (Minecraft 1.21.1, Fabric). Сім ремесел із власними рівнями, талантами й мінііграми: гравці самі добувають, кують, гранять, варять і готують, а кращі руки дають кращу річ.

*Seven crafting professions with levels, talents and hands-on minigames for the Fallen Eden modpack. The game text is in Ukrainian and English.*

## Що в моді

| Професія | Що робить | Докладно |
|---|---|---|
| Збирач | рослини, гриби, смоли, очерет; сушіння й гербарій | [GATHERER.md](docs/GATHERER.md) |
| Фермер | урожай зі зірками, добрива, худоба, насіння | [FARMER.md](docs/FARMER.md) |
| Шахтар | жили й кристали, лоток, плавильня, шліфування | [MINER.md](docs/MINER.md) |
| Ювелір | огранка, прикраси, гнізда для самоцвітів | [JEWELER.md](docs/JEWELER.md) |
| Кухар | страви зі зірками, Печать кухаря | [COOK.md](docs/COOK.md) |
| Коваль | горно, ковадло, гарт, заточка, олива | [BLACKSMITH.md](docs/BLACKSMITH.md) |
| Алхімік | зілля, порошки, перегін, перетворення, досліди | [ALCHEMIST.md](docs/ALCHEMIST.md) |

- 100 рівнів у кожній професії, 181 талант і 14 класів, далі — п'ять знаків майстерності.
- Чотири рівні якості, від ★ до ★★★★. Вищий рівень потребує і відповідних матеріалів, і точної роботи.
- Дошка замовлень, королівські матеріали, стіл майстра й зорепад: [MASTERS_UK.md](docs/MASTERS_UK.md).
- Зброя й щити у стилі RPG Series: [WEAPONS_UK.md](docs/WEAPONS_UK.md).
- Досягнення й лічильники, які можуть брати квести збірки: [DEEDS_UK.md](docs/DEEDS_UK.md).

Меню професій відкриває клавіша **O**, довідку про кування — **H**. Обидві можна змінити в налаштуваннях.

## Що потрібно

- Minecraft `1.21.1`, Java `21`
- Fabric Loader `0.20.1` або новіший
- Fabric API `0.116.17+1.21.1`

Решта — за бажанням, мод працює й без цього:

| Мод | Що додає |
|---|---|
| Spell Engine та RPG Series | зброя, щити й посохи мода |
| EMI, Truly Enough Items або JEI | картки рецептів |
| Player Animation Lib | інші гравці бачать роботу майстра |
| Farmer's Delight, FloraFare | страви Кухаря та їхні ефекти |
| Jade | підказки біля блоків |
| DataRewriter | редагування рецептів у грі |
| Dungeon Difficulty | рівень виготовлених речей |

## Для власників збірок

- Рецепти, рідкісні знахідки й відкриття за рівнями — це звичайні датапаки: [FORGING_DATAPACKS.md](docs/FORGING_DATAPACKS.md), [UNLOCKS.md](docs/UNLOCKS.md).
- Налаштування руди: `config/mod_template.json` або `data/<простір>/rpg_ores/`. Перечитати: `/orevein reload`.
- Внутрішня назва мода — `mod_template`. Її не змінюють, бо на ній тримаються світи гравців.

## Збірка

Для компіляції потрібна тека `libs/` з модами збірки. У сховищі її немає, бо це чужі файли.

```powershell
.\gradlew.bat runClient              # гра з модами з libs/pack-rpg
.\gradlew.bat runClient -PbareMods   # лише цей мод і Fabric API
.\gradlew.bat test                   # тести
.\scripts\release.ps1                # файл для гравців у build\release
.\scripts\deploy-prism.ps1           # файл із /testground у тестову збірку Prism
```

Файл для гравців збирається без самоперевірок і `/testground` (перелік: `gradle/dev-classes.txt`). З `-PdevTools` вони лишаються, а в назві файлу з'являється `-devtools`.

На GitHub кожна зміна перевіряється автоматично: `.github/workflows/build.yml`. Тексти й рецепти — завжди. Файл мода — лише якщо в секреті `MOD_LIBS_URL` є приватне посилання на архів із текою `libs/`.

Зміни за версіями: [CHANGELOG.md](CHANGELOG.md). Правила для розробки: [AGENTS.md](AGENTS.md).

## Ліцензія

Усі права захищено, див. [LICENSE.txt](LICENSE.txt).
