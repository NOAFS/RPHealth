# Andanza

Juego RPG para Android que se juega solo. El héroe avanza por su cuenta, y lo que caminas, entrenas y duermes
(leído de [Health Connect](https://developer.android.com/health-connect)) lo hace más fuerte y le da energía.

*Andanza* y el identificador `io.github.noafs.andanza` son provisionales. El identificador no se puede cambiar
después de publicar en una tienda.

## Cómo funciona

- **Héroes:** nueve, tres por cada stat principal. Deciden el aspecto y por dónde se empieza, nada más. El nombre lo pone quien juega, y también puede cambiar el de aliados y familiares.
- **Idiomas:** español e inglés. Se pregunta al empezar y se cambia en Ajustes.
- **Copia de la partida:** en un archivo, o en Nextcloud u otro WebDAV. Se recupera desde Ajustes o al empezar.
- **Temas:** claro, oscuro, el del sistema, AMOLED y tinta electrónica, con o sin animaciones.
- **Mapa de talentos:** nueve zonas sin clases cerradas. Cada zona tiene su nivel, que sube ganando combates, sus diez talentos y las stats
  con las que pega. Se puede entrenar en cualquiera sin perder lo aprendido, y todas siguen subiendo con mejoras cada vez menores.
- **Combinaciones:** aprender no tiene límite; llevar talentos al combate, sí. El héroe elige solo o se guardan mezclas propias.
- **Armas:** una por zona, limitada por el nivel de esa zona. Con dos zonas entrenadas aparecen armas híbridas.
- **Tres stats:** Fuerza sube con el ejercicio que elijas, Agilidad corriendo e Inteligencia meditando. Nunca bajan y tienen tope diario.
- **Experiencia:** solo sale de combatir. Cada nivel da un punto, que va a la stat de la clase si no se reparte.
- **Cada día:** los pasos dan energía, que se gasta en combatir; sin ella, el héroe acampa y no pierde nada. Lo que duermes decide cuánta vida tiene ese día.
- **Camino:** dieciséis zonas de diez etapas con un jefe al final. Al perder, vuelve al último punto de control, y cada día sin pasar de etapa
  les coge un poco los trucos a los enemigos del tramo. La historia dura unos cuatro meses si te mueves mucho, unos seis a un ritmo normal y cerca de un año si te mueves poco.
- **Solo:** equipo, forja, familiares, encargos y la bajada diaria a la Sima se resuelven sin tocar nada.
- **Recursos:** furia, resistencia, fe, concentración, espíritu o maná según el personaje, y una habilidad propia que lo gasta. Los magos lanzan también con él los hechizos aprendidos.
- **Libros:** cada libro terminado enseña un hechizo o una técnica de clase, a elegir, y hace más fácil identificar objetos.
- **Objetos extraños:** parte del botín sale sin identificar. El héroe lo estudia solo, muy despacio al principio; puede salir bendito o maldito. Cada maldición tiene su efecto y dura hasta que el altar la deshace.
- **Combate a la vista:** entre pelea y pelea el héroe camina. Cada combate se ve turno a turno, y la crónica los resume.
- **Peso:** armadura y botas de tela, cuero o metal, y armas ligeras, medias o pesadas. Cualquiera puede llevar cualquier peso: la tela deja lanzar más hechizos, el metal protege más y cansa.
- **Camino con sorpresas:** trampas y secretos según su percepción, provisiones del huerto para no acampar y ocho aliados que se unen al avanzar.
- **Oficios:** suben con las etiquetas de tareas de Urdimbre (meditar, leer, tocar un instrumento...).
- **Poblado:** crece con tu actividad o, si lo activas, con tus tareas. Sus edificios ayudan al héroe.
- **Profesiones:** trece, cada una en su edificio. Los edificios se descubren al avanzar. Cuando hay uno sin nadie, puede llegar alguien, rara vez, que trabaja solo y sube de nivel. Recogen materiales y hacen equipo, provisiones, pociones, flechas y encantos.

## Cambiar el juego

Héroes, talentos, armas, zonas, monstruos, conversiones, edificios y números están en
[`core/src/main/resources/content.json`](core/src/main/resources/content.json). Después de cambiarlo:

```
./gradlew :core:test
```

Los textos de `content.json` se traducen en [`content-en.json`](core/src/main/resources/content-en.json), que empareja cada
frase en español con la suya en inglés. Los de las pantallas y la crónica se escriben juntos: `tr("Camino", "Road")`.
`LanguageTest` avisa si falta alguno.

`BalanceTest` juega hasta un año con varios perfiles y avisa si la historia dura menos de tres meses, más de un año o se atasca.

## Partes

| Módulo | Qué hace |
| --- | --- |
| `core` | Motor del juego en Kotlin puro. Recibe una partida y devuelve otra; no guarda nada ni lee el reloj |
| `app` | Pantallas, guardado y lectura de Health Connect |

## Conexión con Urdimbre

El poblado puede crecer con las tareas de [Urdimbre](https://github.com/NOAFS/gtd-app), en el mismo teléfono y sin internet.
El contrato es `docs/game.md` de ese repositorio. Aquí, `core/Urdimbre.kt` lee y escribe los mensajes, y el paquete `link` se
ocupa de emparejar, cifrar y comprobar quién llama. Cada día leído sustituye al anterior; no se suma encima.
La versión de pruebas es otra app para Android, así que se empareja aparte.

## Lectura con Hardcover

Cada libro terminado enseña un hechizo o una técnica y facilita identificar objetos. `reading/Hardcover.kt`
entra con el código de dispositivo de [Hardcover](https://docs.hardcover.app/api/oauth) o con una clave personal, y solo lee.
El identificador del juego en Hardcover es `HARDCOVER_CLIENT_ID`, en `app/build.gradle.kts`. Al conectar no cuenta lo ya leído.

## Copia en la nube

`backup/Cloud.kt` guarda un solo archivo, `andanza-partida.json`, en Nextcloud o en otro servidor WebDAV. Con Nextcloud
basta la dirección: el permiso se da en el navegador ([Login Flow v2](https://docs.nextcloud.com/server/latest/developer_manual/client_apis/LoginFlow/index.html#login-flow-v2)).
La copia va a la carpeta `Andanza`, salvo que se elija otra, y al cambiar de carpeta se mueve. Si allí hay una partida que no
subió este teléfono, pregunta cuál se queda. Junto con Hardcover, es lo único que usa internet.

La versión de pruebas apunta cada paso de la conexión en `diagnostico.txt`, sin direcciones ni claves. Se copia desde Ajustes.

## Compilar

Hace falta JDK 21 y el SDK de Android 37.1.

```
./gradlew :app:assembleDebug
```

La versión de pruebas se instala aparte (`.pruebas`) y trae en Ajustes herramientas para inventar datos y adelantar el reloj.
`app/pruebas.keystore` es una clave pública solo para esa versión. La de publicar se firma en GitHub: ver [docs/firma.md](docs/firma.md).

## Privacidad y licencia

Los datos de salud no salen del teléfono, salvo en la copia de la partida que guarde la persona. Internet solo se usa si se conecta
Hardcover o la nube propia. Ver [PRIVACY.md](PRIVACY.md).

GPL-3.0 o posterior. Ver [LICENSE](LICENSE). Las letras son [Press Start 2P](licencias/PressStart2P-OFL.txt) y
[VT323](licencias/VT323-OFL.txt), con licencia SIL OFL 1.1. Los dibujos son propios y están en `ui/Sprites.kt`.
