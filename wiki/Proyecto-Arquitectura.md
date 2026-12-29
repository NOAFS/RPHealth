🇬🇧 [Read in English](Docs-Architecture.md)

# Arquitectura

| Módulo | Qué hace |
| --- | --- |
| `core` | El juego en sí, en Kotlin puro. Recibe una partida y devuelve otra |
| `app` | Pantallas en Jetpack Compose, guardado, Health Connect y las demás conexiones |

```mermaid
flowchart LR
  HC[Health Connect] --> app
  U[Urdimbre] <--> app
  H[Hardcover] --> app
  N[Nextcloud o WebDAV] <--> app
  J[content.json] --> core
  app -- partida, datos y hora --> core
  core -- partida nueva --> app
  app <--> S[(Partida guardada)]
```

## Las ideas que lo sostienen

- **El motor es una función.** `Engine` recibe un `GameState` y devuelve otro nuevo. No guarda nada ni lee el reloj: la hora se le pasa.
- **El azar va en la partida.** El generador guarda su estado en `GameState`, así que la misma partida con los mismos datos da siempre el mismo resultado. Por eso una prueba puede jugar un año entero.
- **El contenido no es código.** Mira [Cambiar el juego](Proyecto-Cambiar-el-juego.md).
- **Nada corre en segundo plano.** Al abrir la app se calcula de golpe el tiempo pasado, hasta 14 días.
- **Los datos se sustituyen, no se suman.** Cada día leído reemplaza al mismo día leído antes, así que releer no regala nada.

## Qué pasa al abrir la app

1. `GameRepository` carga la partida del disco.
2. `HealthSource` lee los días recientes de Health Connect. Si están conectados, se leen también las tareas y los libros.
3. `Engine.catchUp` apunta esos datos y avanza hasta el presente en tandas de 10 minutos. Cada tanda es un combate o un descanso.
4. La partida nueva se guarda y las pantallas la enseñan. Si hay una nube conectada y toca, se sube una copia.

## Dónde está cada cosa

En `core/src/main`:

| Archivo | Qué hace |
| --- | --- |
| `Engine.kt` | Las reglas: tiempo, combates, botín, poblado, libros y todo lo que se elige |
| `Combat.kt` | Un combate, turno a turno, y el generador de azar |
| `State.kt` | `GameState`: lo que se guarda |
| `Content.kt` | Carga `content.json` |
| `Stats.kt`, `Talents.kt`, `Reading.kt`, `Relics.kt`, `Trades.kt` | Cada parte de las reglas |
| `Glances.kt` | Lo que cuentan los widgets. Nunca cambia la partida |
| `Urdimbre.kt` | Los mensajes con Urdimbre |
| `Language.kt` | Español e inglés |

En `app/src/main`:

| Paquete | Qué hace |
| --- | --- |
| `data` | Partida guardada, Health Connect y tareas |
| `ui` | Las pantallas. `Sprites.kt` tiene todos los dibujos, como texto |
| `widget` | Los widgets: cuándo se ponen al día y cómo se dibujan |
| `sound` | Música y efectos. Se calculan en el teléfono a partir de las partituras de `Songs.kt` |
| `link` | Emparejar con Urdimbre, cifrar y comprobar quién llama |
| `reading` | Hardcover |
| `backup` | Copias en archivo, Nextcloud y WebDAV |
| `net` | Acceso a internet |
