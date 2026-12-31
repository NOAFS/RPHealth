# Firmar las versiones

Android solo actualiza una app con otra firmada con la misma clave. Quien la pierde no puede volver a actualizarla, y quien se
la lleva puede hacer pasar una app suya por esta. Por eso la guarda una sola persona, en su ordenador y en los secretos de
GitHub: ni el repositorio ni quien escribe el código, tampoco una IA, la ven nunca.

## Una sola vez

1. Crear la clave en el ordenador de quien publica: `juego.p12`, con el alias `juego`, y la misma clave como texto en `for-github.txt`.
2. Guardar `juego.p12` en dos sitios y la contraseña en un gestor de contraseñas.
3. En GitHub, [Settings, Environments](https://github.com/NOAFS/healthConnect-game/settings/environments), crear el entorno `release`:
   - En «Deployment branches and tags», permitir solo `main`.
   - Antes de publicar, marcarse como «Required reviewer», para que la clave no se use sin permiso.
   - En «Environment secrets», añadir estos dos:

     | Nombre | Qué se pega |
     | --- | --- |
     | `SIGNING_KEY` | Todo el contenido de `for-github.txt`, copiado desde un editor de texto |
     | `SIGNING_PASSWORD` | La contraseña de la clave |
4. Borrar `for-github.txt`.

## Cada versión

1. Unir los cambios en `main` y esperar a que [CI](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml) acabe bien. Compila la versión de publicar, la guarda sin firmar y comprueba en teléfonos virtuales que abre, empieza una partida y la conserva al actualizar.
2. Copiar el número de esa ejecución: es el que va detrás de `/actions/runs/` en su dirección.
3. En [Actions, «Firmar una versión»](https://github.com/NOAFS/healthConnect-game/actions/workflows/firmar.yml), pulsar «Run workflow» en `main` y pegar el número.

El flujo comprueba que ese APK salió de `main` en este repositorio, lo firma sin volver a compilarlo y lo deja en
[Releases](https://github.com/NOAFS/healthConnect-game/releases) como versión de prueba, con sus notas en los dos idiomas y su huella SHA-256.
Las notas salen de `fastlane/metadata/android/<idioma>/changelogs/<versionCode>.txt`.

Si firma pero no publica, con un error 403, es que ese commit tiene otros flujos que los de `main`: GitHub no deja que un flujo
cree ahí una versión. Hay que repetir con la ejecución de CI del último commit de `main`.

F-Droid podrá ofrecer el juego con esta misma firma si, al compilarlo, le sale idéntico.

## Para Google Play

Google Play pide otro archivo, un `.aab`. Con la versión ya publicada, lanzar
[«Archivo para Google Play»](https://github.com/NOAFS/healthConnect-game/actions/workflows/google-play.yml) en `main` y poner su número, como `0.17.0`.
Lo compila a partir de esa versión, lo firma y lo añade a la misma página de Releases.

## Cómo se protege la clave

- Solo la ven los pasos de firmar, que no ejecutan nada del repositorio. Los que publican van aparte y no la tienen.
- Las piezas de terceros de los flujos están fijadas por su commit, para que nadie pueda cambiarlas sin que se note.

La versión de publicar y la que se instala desde GitHub son dos apps distintas para Android. La partida se pasa de una a otra con la copia de Ajustes.
