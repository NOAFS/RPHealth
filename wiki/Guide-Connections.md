🇪🇸 [Leer en español](Guia-Conexiones.md)

# Connections

All of this is optional and off until you turn it on. Exactly what is read and where it goes is in [Data and privacy](Docs-Data-and-Privacy.md).

<img src="../docs/img/en/settings.png" alt="Settings" width="300">

## Tasks: Urdimbre

[Urdimbre](https://github.com/NOAFS/gtd-app) is a free task app for Android. Once connected, the village grows with the tasks you complete. The two apps talk inside the phone, encrypted and without internet.

| Task level | Gives per day | If one is left undone |
| --- | --- | --- |
| Essential | Up to 6 | The village doesn't grow that day |
| Important | Up to 3 | Gives the part you did |
| Optional | Up to 1 | Gives the part you did |

You can change the amounts, and which level is a must, in *Village*. If you want some slack, turn on the margin of error of a must-do level and set how much can be missing. It rounds in your favor: with 10% and 6 tasks, 5 will do. At least half must always be done, and if there is only one, that one.

On a rest day the village simply stays as it is.

**To connect:** in Urdimbre, open *Settings*, *Features*, *Connection with a game* and *Connect a game*. Then, in *Village*, tap *Connect to Urdimbre*. Check that both apps show the same code and accept it in both.

> The game connection is still being added to Urdimbre. If you can't find that option, your version doesn't have it yet.

### Crafts

If you share tags from Urdimbre, each one can feed a craft. The game guesses which from the tag's name, and you can change it in *Village*.

| Craft |  | Per level |
| --- | --- | --- |
| **Meditation** | Calm: raises intelligence and shortens resting. | resting time −1% |
| **Reading** | Counts as pages read. Every 300 are worth a book, if you don't connect your library. | — |
| **Music** | Songs by the fire: more healing between fights. | healing +2% |
| **Cooking** | Eats better and uses less energy. | energy use −0.8% |
| **Languages** | Haggles in any market: more gold. | gold +3% |
| **Drawing** | Draws maps and finds more loot. | loot +3% |
| **Handicrafts** | Skilled hands: forging costs less. | forging cost −1.5% |
| **Study** | Knows the weak spots: more critical hits. | critical hits +2% |

## Reading: Hardcover

In *Books*, enter a personal key from your [Hardcover](https://hardcover.app) account. When you create it, tick `read:me:content` and `read:library`. The game only reads.

## Backups

Both options are in *Settings*.

- **In a file.** Save the whole game wherever you like, and bring it back from *Settings* or when starting a new game, on this phone or another.
- **In your own cloud.** With Nextcloud, enter its address and give permission in the browser; the game never sees your password. Any other WebDAV server asks for a user and a password.
  - It is copied automatically while you use the app, at most every 30 minutes, always over https.
  - It goes to a folder of its own. You can choose another, and the copy moves there.
  - If there is another copy in that folder, you are asked for its password and which game to keep.

A backup holds the whole game, including your daily health totals for the last month and your book titles. It is encrypted with a password: the game suggests six words, which you can copy, or you can write your own. **Write it down.** Without it the copy can't be opened, and nobody can recover it.

## Look and language

<img src="../docs/img/en/themes.png" alt="The light, AMOLED and e-ink themes" width="760">

Light, dark, follow the system, AMOLED and e-ink. Animations can be turned off in any of them, and start off on e-ink. The game is in English and Spanish.
