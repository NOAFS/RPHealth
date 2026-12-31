🇪🇸 [Leer en español](Proyecto-Datos-y-privacidad.md)

# Data and privacy

With nothing connected, the game only reads Health Connect and never uses the internet. This page is a summary. The full text is the [privacy policy](https://github.com/NOAFS/healthConnect-game/blob/main/PRIVACY.md), also in the app, at the end of *Settings*.

## Health Connect

Three read permissions and three optional ones. The game works with any of them missing.

| Permission | What is read | What it does |
| --- | --- | --- |
| Steps | Daily total | Energy |
| Exercise | Type and duration | Strength, Agility and Intelligence |
| Sleep | Duration | The hero's health that day |
| Meditation, optional | Duration | Intelligence |
| Saving your meditation, optional | Nothing: it saves in Health Connect what you do in the game | Lets your other apps see it |
| Reading in the background, optional | The same data, while the game is closed | Keeps the [widgets](Guide-Widgets.md) up to date |

Daily totals are deleted after about ten weeks. After that, only your hero's level and stats over time remain, and how many days in all you did each thing. The only thing written to Health Connect, if you allow it, is the meditation done in the game.

## Optional connections

| Connection | The game reads | The game sends |
| --- | --- | --- |
| **Urdimbre**, inside the phone | How many tasks were due and done, by level, whether it was a rest day, and the tags you share. Never task names | The hero's name, level and progress, and the size of the village. Never health data |
| **Hardcover**, over the internet | Books read or in progress, page and finish date | Nothing about you or your game |
| **Your cloud**, over the internet | Your backup | Your backup |

- **Urdimbre.** Pairing uses an ECDH key agreement on P-256 with a prior commitment, and a 6-digit code you compare in both apps. Messages are encrypted with AES-GCM, and the other app's name, signature and Android user are checked on every call.
- **Cloud.** Only https, and redirects are not followed. With Nextcloud, permission is given in the browser, so the game never sees your password, and that permission is handed back when you disconnect.
- The keys and passwords of each connection are stored encrypted on the phone and never go into a backup.

## Backups are encrypted

A backup holds the whole game, the last ten weeks' daily health totals and your book titles. It is encrypted on the phone with a password that is not stored anywhere, so neither your server nor anyone who gets the file can read it. Nobody can recover that password, so write it down.

It uses the open [age](https://age-encryption.org/v1) format, so you can also open it without the game: [here's how](https://github.com/NOAFS/healthConnect-game/blob/main/docs/datos-y-conexiones.md#abrirla-sin-el-juego) (in Spanish).

## What there isn't

No accounts, ads, analytics or trackers. No access to location, contacts, camera or notifications.
