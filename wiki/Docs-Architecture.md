🇪🇸 [Leer en español](Proyecto-Arquitectura.md)

# Architecture

| Module | What it does |
| --- | --- |
| `core` | The game itself, in pure Kotlin. Takes a game and returns another |
| `app` | Jetpack Compose screens, storage, Health Connect and the other connections |

```mermaid
flowchart LR
  HC[Health Connect] --> app
  U[Urdimbre] <--> app
  H[Hardcover] --> app
  N[Nextcloud or WebDAV] <--> app
  J[content.json] --> core
  app -- game, data and time --> core
  core -- new game --> app
  app <--> S[(Saved game)]
```

## Ideas behind it

- **The engine is a function.** `Engine` takes a `GameState` and returns a new one. It stores nothing and never reads the clock: the time is passed in.
- **Chance is part of the saved game.** The random generator keeps its state in `GameState`, so the same game with the same data always gives the same result. That is what lets a test play a whole year.
- **Content isn't code.** See [Changing the game](Docs-Changing-the-Game.md).
- **Nothing runs in the background.** When you open the app, the time that passed is worked out in one go, up to 14 days.
- **Data replaces, it doesn't add up.** Each day read replaces the same day read before, so reading twice gives nothing extra.

## What happens when the app opens

1. `GameRepository` loads the game from disk.
2. `HealthSource` reads the recent days from Health Connect. Tasks and books are read too, if connected.
3. `Engine.catchUp` credits that data and advances to the present in steps of 10 minutes. Each step is a fight or a rest.
4. The new game is saved and the screens show it. If a cloud is connected and it is time, a copy is uploaded.

## Where things are

In `core/src/main`:

| File | What it does |
| --- | --- |
| `Engine.kt` | The rules: time, fights, loot, village, books and every choice |
| `Combat.kt` | One fight, turn by turn, and the random generator |
| `State.kt` | `GameState`: what is saved |
| `Content.kt` | Loads `content.json` |
| `Stats.kt`, `Talents.kt`, `Reading.kt`, `Relics.kt`, `Trades.kt` | Each part of the rules |
| `Glances.kt` | What the widgets say. It never changes the game |
| `Urdimbre.kt` | The messages exchanged with Urdimbre |
| `Language.kt` | Spanish and English |

In `app/src/main`:

| Package | What it does |
| --- | --- |
| `data` | Saved game, Health Connect and tasks |
| `ui` | The screens. `Sprites.kt` holds every drawing, as text |
| `widget` | The home screen widgets: when they update and how they are drawn |
| `sound` | Music and effects. They are worked out on the phone from the scores in `Songs.kt` |
| `link` | Pairing with Urdimbre, encryption and checking who is calling |
| `reading` | Hardcover |
| `backup` | Copies to a file, Nextcloud and WebDAV |
| `net` | Internet access |
