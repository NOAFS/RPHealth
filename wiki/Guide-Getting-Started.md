🇪🇸 [Leer en español](Guia-Primeros-pasos.md)

# Getting started

## What you need

- A phone with Android 9 or later.
- [Health Connect](https://developer.android.com/health-connect), the Android service that gathers data from your watch and your fitness apps. It comes with Android 14 and later. On older versions it is an app you install.
- A watch or an app that writes steps, workouts or sleep to Health Connect. Without any data the hero still advances, very slowly.

## Installing

RPHealth isn't on Google Play or F-Droid yet. While it is in development you can install it from GitHub:

1. Sign in to GitHub and open the [latest successful builds](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml?query=is%3Asuccess).
2. Open the most recent one and download `rphealth-<version>.apk` under *Artifacts*. The one named `rphealth-debug` is another app, for [testing](Docs-Development.md).
3. Open it on your phone and allow the installation.

This version and the future store one are two separate apps for Android. You can move your game from one to the other with a [backup](Guide-Connections.md#backups).

## Your first game

<img src="../docs/img/en/choose.png" alt="Choosing a hero" width="300">

1. **Pick a language**: English or Spanish. You can change it later in *Settings*, the gear at the top.
2. **Pick a hero.** The class sets the look, the skill and where they start. It doesn't lock anything: see [Heroes](Guide-Heroes.md).
3. **Give them a name.**
4. **Allow Health Connect.** Each permission is separate, and the game uses only what you allow. Your last 7 days count from the start.

The first fight begins right away. After that there is one every ten minutes while there is energy.

## The tabs

| Tab | What's there |
| --- | --- |
| **Road** | The hero walking or fighting, the next enemy, energy and today's challenges |
| **Hero** | Stats, gear, strange items, familiars, allies and advice. Under *Progress*, how they have grown and what you did to raise them |
| **Talents** | The map of the nine regions |
| **Books** | Spells, techniques and what you are reading. It appears once you turn on reading in *Settings* |
| **Village** | The valley, the details of each building, storehouse and tasks |
| **Log** | *Story* is the whole adventure from the start, and is never deleted. *Progress* tells what your hero gains, and *Road*, the fights and what happens between them |

## Choices worth making

None is required. If you want to have a say, start with these:

- In *Settings*, tick **which exercise raises Strength**. Strength training is the default.
- In *Talents*, set a talent as your **goal**. The hero will head for it.
- In *Village*, tap a building and make it the **next to be built**, or give it **orders**.
