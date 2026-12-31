# Arquitectura

Dos módulos. `core` es el juego, en Kotlin puro y sin nada de Android. `app` son las pantallas, el guardado y las conexiones.

```mermaid
flowchart LR
  HC[Health Connect] --> app
  U[Urdimbre] <--> app
  H[Hardcover] --> app
  N[Nextcloud o WebDAV] <--> app
  app -- partida, datos y hora --> core
  core -- partida nueva --> app
  J[content.json] --> core
  app <--> P[partida.json]
```

## Las ideas que lo sostienen

- **El motor es una función.** `Engine` recibe un `GameState` y devuelve otro. No guarda, no lee el reloj y no sabe que existe Android: la hora le llega como dato.
- **El azar va en la partida.** `Rng` guarda su estado en `GameState`. La misma partida con los mismos datos da siempre el mismo resultado, y por eso se pueden simular meses en una prueba.
- **El contenido no es código.** Clases, talentos, zonas, monstruos, edificios y números están en `content.json`.
- **Nada corre en segundo plano.** Al abrir la app se calcula de golpe el tiempo pasado, hasta 14 días. No hay servicios, alarmas ni avisos.
- **Los datos se sustituyen, no se suman.** Cada día leído reemplaza al mismo día anterior, así que releer no regala nada.

## Qué pasa al abrir la app

1. `GameRepository` lee la partida del disco.
2. `HealthSource` lee los días recientes de Health Connect. Si están conectadas, se leen también las tareas de Urdimbre y los libros de Hardcover.
3. `Engine.catchUp` apunta esos datos (`creditHealth`, `creditTasks`) y avanza hasta la hora actual en tandas de 10 minutos (`advance`). Cada tanda resuelve un combate o un rato de descanso, y con ella el estudio de objetos y el altar.
4. La partida nueva se guarda y las pantallas la pintan. Si hay nube conectada y toca, se sube.

## `core`

| Archivo | Qué hace |
| --- | --- |
| `Engine.kt` | Las reglas: tiempo, combate, botín, poblado, libros y todo lo que se puede elegir |
| `Combat.kt` | Un combate, turno a turno |
| `State.kt` | `GameState`, lo que se guarda. `VERSION` es 6 |
| `Content.kt` | Lee `content.json` y define sus tipos |
| `Stats.kt` | Stats, puntos de nivel y su peso en el daño |
| `Talents.kt` | El mapa de talentos y las mezclas |
| `Reading.kt` | Libros, hechizos y técnicas |
| `Glances.kt` | Lo que cuentan los widgets. No cambia la partida |
| `Evolution.kt` | Cómo ha crecido el héroe, día a día. No cambia la partida |
| `Relics.kt` | Objetos sin identificar, benditos y malditos |
| `Trades.kt` | Vecinos, profesiones, materiales y peso |
| `Sessions.kt` | Convierte sesiones de sueño y ejercicio en minutos por día. Dos que se pisan cuentan una vez |
| `Urdimbre.kt` | Lee y escribe los mensajes de Urdimbre |
| `Language.kt` | `tr("Camino", "Road")` y la traducción del contenido |

## `app`

| Parte | Qué hace |
| --- | --- |
| `GameViewModel.kt` | Une las pantallas con el motor y las conexiones |
| `sound/` | Música y efectos, que se calculan en el teléfono: `Chip.kt` hace las ondas, `Songs.kt` tiene las partituras y `Sound.kt` los mezcla y los saca |
| `Look.kt`, `Words.kt` | Tema y animaciones; idioma |
| `PrivacyActivity.kt` | La pantalla de privacidad que pide Health Connect |
| `data/` | Partida en disco, Health Connect y tareas |
| `link/` | Emparejar con Urdimbre, cifrar y comprobar quién llama |
| `reading/` | Hardcover |
| `backup/` | Copia en archivo, Nextcloud y WebDAV, y su cifrado (`Sealer.kt`) |
| `net/` | Internet y el registro de la versión de pruebas |
| `widget/` | Los widgets: `Widgets.kt` los pone al día y `Face.kt` los dibuja |
| `ui/` | Pestañas Camino, Héroe, Talentos, Libros, Poblado y Crónica. `Sprites.kt` tiene los dibujos, `Valley.kt` pinta el valle y `BuildingSheet.kt` es la ficha de un edificio |

## Archivos en el teléfono

| Archivo | Qué es |
| --- | --- |
| `partida.json` | La partida. Se escribe de forma que un corte a medias no la estropee |
| `partida-anterior.json` | La que había antes de recuperar una copia, para poder volver |
| `partida-ilegible-<hora>.json` | Una partida que no se pudo leer o es de una versión con otro formato. Se aparta, no se borra |
| `diagnostico.txt` | Registro de la conexión con la nube, 300 líneas. Solo en la versión de pruebas |
| `urdimbre`, `hardcover`, `nube` | Claves de cada conexión, cifradas con el almacén de claves de Android y fuera de cualquier copia |
