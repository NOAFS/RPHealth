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

On a rest day nothing is a must, and everything you do counts. What the rest pauses is left out of the total.

**To connect:** in Urdimbre, open *Settings*, *Features*, *Connection with a game* and *Connect a game*. Then, in *Village*, tap *Connect to Urdimbre*. Check that both apps show the same code and accept it in both.

> The game connection is still being added to Urdimbre. If you can't find that option, your version doesn't have it yet.

### Crafts

If you share tags from Urdimbre, each one can feed a craft. The game guesses which from its name, in English or Spanish, and you can change it in *Village*. Which names work, and how the meditation one counts, is in [Tags](Guide-Tags.md).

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

## Reading

Everything is in *Settings*, under **Reading**, and off at first. The *Books* tab appears once you turn on any of the three ways.

- **With your tasks.** A reading [tag](Guide-Tags.md) shared from Urdimbre.
- **By hand.** Turn on “Log my books myself” and *Books* will have an “I finished a book” button. See [Books](Guide-Books.md).
- **Hardcover.** Tap “Connect to Hardcover”, then “Open Hardcover”. Sign in to your [Hardcover](https://hardcover.app) account, check that the code is the same and accept it. The game only reads. If you prefer, “I have a personal key” lets you use one created on their website, with `read:me:content` and `read:library` ticked.

## Backups

Both options are in *Settings*. Until you use one, a note there reminds you that the game is only on your phone.

- **In a file.** Save the whole game wherever you like, and bring it back from *Settings* or when starting a new game, on this phone or another.
- **In your own cloud.** With Nextcloud, enter its address and give permission in the browser; the game never sees your password. Any other WebDAV server asks for a user and a password.
  - It is copied automatically while you use the app, at most every 30 minutes, always over https.
  - After giving permission, you choose the folder by tapping it, as in a file browser: you can go in, go back and create a new one. You only type the name of the copy, and one is already suggested.
  - There is one file per day, with the date after the name, such as `save-2026-12-30.rphealth`. Today's is replaced as you go.
  - The last seven days with a copy are kept. The game deletes the older ones, and only those with exactly that name and a date.
  - “Go back to a saved day” lets you choose which one to restore. On a new phone you choose the day too.
  - You can change the folder and the name at any time, and all the copies move there.
  - If there is already another copy with that name, you are asked for its password and which game to keep.

A backup holds the whole game, including your daily health totals for the last ten weeks and your book titles. It is encrypted with a password: the game suggests six words, which you can copy, or you can write your own. **Write it down.** Without it the copy can't be opened, and nobody can recover it.

## Sound

8-bit music and effects, each with its own volume in *Settings*. At the minimum they are off. They only play while the game is open, and if you are already listening to something, the game's music won't interrupt it.

## Look and language

<img src="../docs/img/en/themes.png" alt="The light, AMOLED and e-ink themes" width="760">

Light, dark, follow the system, AMOLED and e-ink. Animations can be turned off in any of them, and start off on e-ink.

If pixel letters are hard for you, turn on *Easy-to-read text* in *Settings*. The text switches to a typeface designed for low vision, in the widgets too, and the titles stay the same.

The game is in English and Spanish.
