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

En [Actions, «Firmar una versión»](https://github.com/NOAFS/healthConnect-game/actions/workflows/firmar.yml), pulsar «Run workflow» en `main`.
Pasa las pruebas, compila la versión de publicar, la firma y deja dos archivos: el `.apk`, para instalar, y el `.aab`, para Google Play.

La versión de publicar y la de pruebas son dos apps distintas para Android. La partida se pasa de una a otra con la copia de Ajustes.
