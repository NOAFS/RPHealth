<div align="center">

<img src="fastlane/metadata/android/es-ES/images/icon.png" alt="Una hoguera en vidriera con un latido que la cruza" width="96">

# RPHealth

**Un RPG para Android que se juega solo con tu vida real.**<br>
Camina, entrena, duerme y lee. Tu héroe hace el resto.

[English](README.md) · **Español**

[![CI](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml)
[![Licencia: GPL-3.0 o posterior](https://img.shields.io/badge/licencia-GPL--3.0%20o%20posterior-blue)](LICENSE)
![Android 9+](https://img.shields.io/badge/Android-9%2B-3ddc84)
![Estado: en desarrollo](https://img.shields.io/badge/estado-en%20desarrollo-f8b500)

<img src="docs/img/es/fight.png" alt="Alba, duelista, en pleno combate" width="24%"> <img src="docs/img/es/hero.png" alt="La pestaña Héroe, con el nivel y las stats" width="24%"> <img src="docs/img/es/talents.png" alt="El mapa de talentos, con sus nueve zonas" width="24%"> <img src="docs/img/es/village.png" alt="El poblado y sus edificios" width="24%">

[Guía del juego](https://github.com/NOAFS/healthConnect-game/wiki/Guia) · [Documentación](https://github.com/NOAFS/healthConnect-game/wiki/Proyecto) · [Probarlo](#probarlo) · [Privacidad](#privacidad)

</div>

> *Los caminos se han cerrado y nadie recuerda por qué. El primero empieza detrás de tu casa.*

Tu héroe recorre solo un camino largo, pelea cada diez minutos y se hace más fuerte con lo que haces en tu día, leído de [Health Connect](https://developer.android.com/health-connect). Asómate cuando te apetezca. Todas las decisiones son opcionales, y un mal día nunca quita lo ganado.

## Tu día es el mando

| Tú | Tu héroe |
| --- | --- |
| 🚶 Caminas | Tiene energía para pelear |
| 😴 Duermes | Se levanta con más vida |
| 🏋️ Entrenas, a tu manera | Gana Fuerza |
| 🏃 Corres | Gana Agilidad |
| 🧘 Meditas | Gana Inteligencia |
| 📖 Terminas un libro | Aprende un hechizo o una técnica |
| ✅ Completas tareas | Ve crecer su poblado |

## Qué trae

- **Una historia de meses, no de días.** Dieciséis zonas, 160 etapas y un jefe al final de cada zona. En nuestras simulaciones dura unos cuatro meses si te mueves mucho, y un año o algo más si te mueves poco. Si te paras, el héroe también.
- **Nueve clases sin muros**, con héroe y heroína. La clase es solo el punto de partida. Todas comparten un mapa de 90 talentos, y los mezclas como quieras.
- **Meditar junto a la hoguera**, sin salir del juego y con la pantalla apagada.
- **Combates por turnos que puedes ver**, o leer después en la crónica.
- **Botín con secretos.** Objetos extraños que identificar, bendiciones y maldiciones que solo deshace un altar.
- **Un poblado que trabaja para ti.** Huerto, forja, mina y más por descubrir en el camino, cada uno con su gente.
- **Compañía en el camino.** Nueve familiares y ocho aliados, y puedes cambiarles el nombre a todos.
- **Widgets para la pantalla de inicio**, con tu héroe, tus hábitos y una frase buena cada día.
- **Estética de 8 bits y cinco temas**, también AMOLED y tinta electrónica. En español y en inglés.

<div align="center">
<img src="docs/img/es/themes.png" alt="Los temas claro, AMOLED y tinta electrónica" width="85%">
</div>

## Probarlo

El juego está en desarrollo y **aún no está en Google Play ni en F-Droid**. Puedes instalar la versión de pruebas en Android 9 o posterior:

1. Con tu cuenta de GitHub, abre las [últimas compilaciones correctas](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml?query=is%3Asuccess).
2. Abre la más reciente y descarga el `.apk` que hay en *Artifacts*.

Después, mira los [Primeros pasos](https://github.com/NOAFS/healthConnect-game/wiki/Guia-Primeros-pasos).

## Privacidad

- Lee **pasos, entrenamientos y sueño**, y nunca escribe en Health Connect.
- Tus datos de salud **se quedan en el teléfono**, salvo que hagas una copia, que va directa al archivo o servidor que elijas.
- Solo usa internet si conectas [Hardcover](https://hardcover.app) o tu propia nube (Nextcloud o WebDAV).
- Sin cuentas, sin anuncios y sin seguimiento.

Lee la [política de privacidad](PRIVACY.md).

## Compilarlo

Hace falta JDK 21 y el SDK de Android 37.1.

```
./gradlew :app:assembleDebug
./gradlew :core:test :app:testDebugUnitTest
```

`core` es el juego en sí, en Kotlin puro. `app` tiene las pantallas en Jetpack Compose y las conexiones. Clases, zonas, monstruos y números están en [`content.json`](core/src/main/resources/content.json), así que puedes cambiar el juego sin tocar el motor: [aquí se explica cómo](https://github.com/NOAFS/healthConnect-game/wiki/Proyecto-Cambiar-el-juego).

Ideas y fallos, en los [avisos](https://github.com/NOAFS/healthConnect-game/issues).

## Licencia

[GPL-3.0 o posterior](LICENSE). Los dibujos son propios. Las letras son [Press Start 2P](licencias/PressStart2P-OFL.txt), [VT323](licencias/VT323-OFL.txt) y [Atkinson Hyperlegible](licencias/AtkinsonHyperlegible-OFL.txt), con licencia SIL OFL 1.1. Las [listas de palabras](licencias/palabras-MIT.txt) para contraseñas llevan licencia MIT.
