🇪🇸 [Leer en español](Proyecto-Cambiar-el-juego.md)

# Changing the game

Almost everything can be changed in [`content.json`](https://github.com/NOAFS/healthConnect-game/blob/main/core/src/main/resources/content.json), without touching the engine.

| To change | Edit |
| --- | --- |
| A number: energy, costs, chances | `rules` |
| How much training raises a stat | `conversions` |
| A class, its skill or its techniques | `heroes`, and its talents and weapons in `regions` |
| A zone, its monsters, boss or story | `zones` |
| Buildings, professions and who works in them | `buildings`, `materials` and `neighbors` |
| Familiars and allies | `familiars` and `allies` |
| Spells, crafts and challenges | `spells`, `crafts` and `missions` |
| A drawing | `Sprites.kt`, in `app` |
| Music or a sound effect | `sound/Songs.kt`, in `app` |

Then run the tests:

```
./gradlew :core:test
```

## Balance

`BalanceTest` plays the whole story with the nine classes and four ways of living. It fails if the story ends outside these ranges, or if someone is stuck on a stage for more than 28 days, unless they hardly move.

| Pace | Steps a day | Days to finish |
| --- | --- | --- |
| At every daily limit | 20,000, and a lot of exercise | 85 to 130 |
| Active | 13,000, and exercise | 100 to 150 |
| Average | 8,000, and a little exercise | 120 to 200 |
| Little | 3,000, no exercise | 330 to 440 |

## Two languages

Every text exists in Spanish and English.

- `content.json` is written in Spanish. [`content-en.json`](https://github.com/NOAFS/healthConnect-game/blob/main/core/src/main/resources/content-en.json) pairs each phrase with its English version.
- Texts in the code are written together: `tr("Camino", "Road")`. Both sides are always evaluated, so nothing that uses up randomness can go inside.
- `LanguageTest` fails if a translation of the content is missing.

## Saved games

Give every new field in `GameState` a default value, and existing games will still open. If a change makes that impossible, raise `GameState.VERSION`: the game sets aside saves from another version, without deleting them, and doesn't convert them.

## Renaming the game

“Andanza” is a working title. In this wiki and the front page it only appears as plain text, never in a page address or an image, so one command changes it everywhere:

```
git grep -lz Andanza -- README.md README.es.md wiki | xargs -0 sed -i 's/Andanza/NewName/g'
```

The app's name and identifier are changed separately, in `app`.
