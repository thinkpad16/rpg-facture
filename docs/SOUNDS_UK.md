# Записи для звуків майстерні

Мод має 36 власних звукових подій (`registry/ModSounds.java`, `assets/mod_template/sounds.json`). 9 із них грають справжні записи, решта — звуки самої гри.

## Що стоїть у моді

Записи взято з BigSoundBank 26.12.2026. На кожній сторінці стоїть «CC0 (public domain): Free and royalty-free»: їх можна змінювати й поширювати, зазначати автора не обов'язково.

| Подія | Файли | Запис | Автор |
|---|---|---|---|
| `forge.strike` | `forge/strike1–5` | [Anvil #1](https://bigsoundbank.com/anvil-1-s3589.html) | Pablo Bergel |
| `forge.temper` | `forge/temper1–3` | [Anvil #2](https://bigsoundbank.com/anvil-2-s3590.html) | Pablo Bergel |
| `forge.quench` | `forge/quench` | [Quenching, cooling #5](https://bigsoundbank.com/quenching-cooling-5-s1698.html) | Joseph Sardin |
| `forge.sharpen` | `forge/sharpen1–4` | [Whetstone](https://bigsoundbank.com/whetstone-s0832.html) | Joseph Sardin |
| `craft.stir` | `craft/stir1–3` | [Big broth in a pot](https://bigsoundbank.com/big-broth-in-a-pot-s0491.html) | Joseph Sardin |
| `craft.splash`, `mining.pan` | `craft/splash1–2`, `mining/pan1–2` | [Hot Water in Mug #2](https://bigsoundbank.com/hot-water-in-mug-2-s3312.html) | Joseph Sardin |
| `seal.spark` | `seal/spark1–2` | [Clink of glass, Toast #3](https://bigsoundbank.com/clink-of-glass-toast-3-s2888.html) | Joseph Sardin |
| `seal.won` | `seal/won` | [Bronze bell #1](https://bigsoundbank.com/bronze-bell-1-s2703.html) | Pierre Sibanarco |

З записів вирізано окремі звуки, зведено в один канал, додано м'який початок і кінець. Гучність (`volume` у `sounds.json`) підібрано за звуками гри, які стояли раніше. Автора й ліцензію записано в самих файлах.

## Чого бракує

Міхи, ступка, огранка каменя, затискання зубців, втирання оливи, промах молотом і невдача. На BigSoundBank нічого доброго немає.

Кандидати — набори Kenney [Impact Sounds](https://kenney.nl/assets/impact-sounds) і [RPG Audio](https://kenney.nl/assets/rpg-audio). За результатами пошуку вони теж CC0, але самі сторінки не відкрилися, тому ліцензію й перелік файлів ще треба перевірити.

Не підходять: [smithing sound](https://opengameart.org/content/smithing-sound) (не CC0, треба зазначати автора) та Artlist, Soundstripe, Zapsplat (власні ліцензії).

## Як змінити запис

1. Зроби `.ogg` (Vorbis, моно: інакше звук не слабшає з відстанню) і поклади в `assets/mod_template/sounds/`.
2. У `sounds.json` впиши в потрібну подію `{"name": "mod_template:<тека>/<файл>", "volume": 0.6}` без `type`.
3. Запусти `.\gradlew.bat test`: `ModSoundsTest` перевірить, що файл є, він моно і його щось грає.
