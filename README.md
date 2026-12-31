<div align="center">

<img src="fastlane/metadata/android/en-US/images/icon.png" alt="A campfire in stained glass with a heartbeat across it" width="96">

# RPHealth

**An idle RPG for Android that runs on your real life.**<br>
Walk, train, sleep and read. Your hero does the rest.

**English** · [Español](README.es.md)

[![CI](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/license-GPL--3.0--or--later-blue)](LICENSE)
![Android 9+](https://img.shields.io/badge/Android-9%2B-3ddc84)
![Status: in development](https://img.shields.io/badge/status-in%20development-f8b500)

<img src="docs/img/en/fight.png" alt="Alba the duelist in the middle of a fight" width="24%"> <img src="docs/img/en/hero.png" alt="The Hero tab, with level and stats" width="24%"> <img src="docs/img/en/talents.png" alt="The talent map, with its nine regions" width="24%"> <img src="docs/img/en/village.png" alt="The village and its buildings" width="24%">

[Game guide](https://github.com/NOAFS/healthConnect-game/wiki/Guide) · [Project docs](https://github.com/NOAFS/healthConnect-game/wiki/Docs) · [Try it](#try-it) · [Privacy](#privacy)

</div>

> *The roads have closed and no one remembers why. The first one starts behind your house.*

Your hero walks a long road alone, fights every ten minutes and gets stronger with what you do in your day, read from [Health Connect](https://developer.android.com/health-connect). Look in when you feel like it. Every choice is optional, and a bad day never takes away what you have earned.

## Your day is the controller

| You | Your hero |
| --- | --- |
| 🚶 Walk | Gets energy to fight |
| 😴 Sleep | Wakes up with more health |
| 🏋️ Train, your way | Gains Strength |
| 🏃 Run | Gains Agility |
| 🧘 Meditate | Gains Intelligence |
| 📖 Finish a book | Learns a spell or a technique |
| ✅ Complete tasks | Sees their village grow |

## What's inside

- **A story of months, not days.** Sixteen zones, 160 stages and a boss at the end of each zone. In our simulations it lasts about four months if you move a lot, and a year or slightly more if you move little. If you stop, so does the hero.
- **Nine classes, no walls**, each with a hero and a heroine. The class is only a starting point. All of them share one map of 90 talents, and you can mix them as you like.
- **Meditate by the fire**, without leaving the game and with the screen off.
- **Turn-based fights you can watch**, or read about later in the log.
- **Loot with secrets.** Strange items to identify, blessings, and curses that only an altar can break.
- **A village that works for you.** An orchard, a forge, a mine and more to discover along the road, each with its own people.
- **Company on the road.** Nine familiars and eight allies, and you can rename them all.
- **Home screen widgets** with your hero, your habits and a good word every day.
- **8-bit looks and five themes**, including AMOLED and e-ink. In English and Spanish.

<div align="center">
<img src="docs/img/en/themes.png" alt="The light, AMOLED and e-ink themes" width="85%">
</div>

## Try it

The game is in development and **isn't on Google Play or F-Droid yet**. You can install it from here on Android 9 or later:

1. Signed in to GitHub, open the [latest successful builds](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml?query=is%3Asuccess).
2. Open the most recent one and download `rphealth-<version>.apk` under *Artifacts*. The one named `rphealth-debug` is another app, with [test tools](https://github.com/NOAFS/healthConnect-game/wiki/Docs-Development).

Then see [Getting started](https://github.com/NOAFS/healthConnect-game/wiki/Guide-Getting-Started).

## Privacy

- It reads **steps, workouts and sleep**, and never writes to Health Connect.
- Your health data **stays on your phone**, unless you make a backup, which goes straight to the file or server you choose.
- It uses the internet only if you connect [Hardcover](https://hardcover.app) or your own cloud (Nextcloud or WebDAV).
- No accounts, no ads, no tracking.

Read the [privacy policy](PRIVACY.md).

## Build it

You need JDK 21 and the Android SDK 37.1.

```
./gradlew :app:assembleDebug
./gradlew :core:test :app:testDebugUnitTest
```

`core` is the game itself, in pure Kotlin. `app` has the Jetpack Compose screens and the connections. Classes, zones, monsters and numbers are in [`content.json`](core/src/main/resources/content.json), so you can change the game without touching the engine: [here's how](https://github.com/NOAFS/healthConnect-game/wiki/Docs-Changing-the-Game).

Ideas and bugs are welcome in [Issues](https://github.com/NOAFS/healthConnect-game/issues).

## License

[GPL-3.0 or later](LICENSE). The drawings are original. The fonts are [Press Start 2P](licencias/PressStart2P-OFL.txt), [VT323](licencias/VT323-OFL.txt) and [Atkinson Hyperlegible](licencias/AtkinsonHyperlegible-OFL.txt), under the SIL OFL 1.1. The password [word lists](licencias/palabras-MIT.txt) are under the MIT license.
