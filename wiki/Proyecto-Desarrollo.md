🇬🇧 [Read in English](Docs-Development.md)

# Desarrollo

## Compilar

Hace falta JDK 21 y el SDK de Android 37.1.

```
git clone https://github.com/NOAFS/healthConnect-game.git
cd healthConnect-game
./gradlew :app:assembleDebug
```

La app funciona en Android 9 (API 28) o posterior. Está escrita en Kotlin con Jetpack Compose. Las versiones exactas están en [`libs.versions.toml`](https://github.com/NOAFS/healthConnect-game/blob/main/gradle/libs.versions.toml).

Ese APK es RPHealth Debug: se instala junto a RPHealth, con su propia partida, y se distingue por el nombre y el rótulo del icono. En *Ajustes* trae herramientas para inventar datos de salud, adelantar horas y probar tareas a mano. Sus copias en la nube acaban en `.rphealth-debug`, así que no toca las de RPHealth ni en la misma carpeta. Urdimbre se conecta con un solo juego: conectar RPHealth Debug desconecta RPHealth.

## Probar

```
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug
```

- `core` prueba las reglas, el equilibrio y las traducciones.
- `app` recorre la app entera con Robolectric y deja capturas en `app/build/capturas`.
- GitHub prueba además la conexión con Urdimbre en teléfonos virtuales con Android 9, 11, 14 y 16.

## Colaborar

- Los [avisos](https://github.com/NOAFS/healthConnect-game/issues) y las propuestas de cambios contra `main` son bienvenidos.
- Los comentarios del código, los nombres de las pruebas y los commits van en español. Los nombres de las pruebas, sin tildes: con ellas, Gradle puede fallar al escribir el informe.
- Todo texto que vea quien juega va en los dos idiomas.
- La política de privacidad está en `PRIVACY.md` y también dentro de la app. Se cambian a la vez.
- Lo que aportes se publica con licencia GPL-3.0 o posterior.

## Sacar una versión

1. Sube `versionCode` y `versionName` en `app/build.gradle.kts`.
2. Pon al día la documentación y esta wiki.
3. Escribe las notas de la versión en `fastlane/metadata/android/{es-ES,en-US}/changelogs/<versionCode>.txt`.
4. Une los cambios en `main`, espera a CI y lanza el flujo *Firmar una versión* con el número de esa ejecución. La clave solo existe en los secretos de GitHub: mira [firma.md](https://github.com/NOAFS/healthConnect-game/blob/main/docs/firma.md).
