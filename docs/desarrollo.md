# Desarrollo

## Compilar

Hace falta JDK 21 y el SDK de Android 37.1.

```
./gradlew :app:assembleDebug
```

| | |
| --- | --- |
| Android | 9 o posterior (`minSdk` 28, `targetSdk` 36) |
| Lenguaje y pantallas | Kotlin 2.5.0 y Jetpack Compose |
| Datos de salud | Health Connect 1.1.0 |
| Guardado | kotlinx-serialization 1.13.0 |
| Internet | OkHttp 5.5.1 |
| Cifrado de las copias | kage 0.8.0, que escribe el formato [age](https://age-encryption.org/v1), y Bouncy Castle 1.86 |
| Pruebas | JUnit 4, Robolectric y teléfonos virtuales de Gradle |

Las versiones exactas están en [`gradle/libs.versions.toml`](../gradle/libs.versions.toml).

Hay tres versiones, y cada una es una app distinta para Android:

| Versión | Identificador | Para qué |
| --- | --- | --- |
| `release` | `io.github.noafs.rphealth` | La que se publica, firmada con la clave del juego |
| `previa` | La misma con `.pruebas` | La que se instala desde GitHub hasta entonces. Igual que la de publicar, firmada con la clave de pruebas |
| `debug` | La misma con `.debug` | RPHealth Debug, con su nombre, un rótulo en el icono y herramientas en Ajustes para inventar datos de salud, adelantar el reloj, apuntar tareas y copiar el registro de la conexión |

RPHealth Debug tiene su propia partida. Sus copias en la nube acaban en `.rphealth-debug` y se proponen en otra carpeta, así que no ve, pisa ni borra las de RPHealth. Una copia en un archivo sí pasa de una a otra; al abrirla en RPHealth se quitan los datos inventados y el reloj adelantado. Urdimbre se conecta con un solo juego: conectar RPHealth Debug desconecta RPHealth.

## Probar

```
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

GitHub lo pasa en cada PR y, además, prueba en teléfonos virtuales con Android 9, 11, 14 y 16 la conexión con Urdimbre y que el APK de publicar abre y conserva la partida. Los APK de `previa` y `debug` quedan en la ejecución, sin zip.

Dos pruebas vigilan el juego entero:

- **`BalanceTest`** juega la historia con las nueve clases y cuatro ritmos de vida, tres veces cada uno. Falla si la media se sale de estos días, si quien entrena pasa más de 28 en la misma etapa, si el héroe sigue avanzando cuando la persona se para o si un peso de ropa deja a una clase más de un 20 % atrás.

  | Ritmo | Pasos al día | Días para terminar |
  | --- | --- | --- |
  | Todos los topes | 20.000 y mucho deporte | 85 a 130 |
  | Activo | 13.000 y deporte | 100 a 150 |
  | Normal | 8.000 y algo de deporte | 120 a 200 |
  | Poco | 3.000, sin deporte | 330 a 440 |

- **`LanguageTest`** falla si falta una traducción.

Los nombres de las pruebas van sin tildes: con ellas, Gradle puede fallar al escribir el informe.

## Cambiar el juego

| Para | Se toca |
| --- | --- |
| Un número | `rules` en `content.json` |
| Una zona, un monstruo o un jefe | `zones` |
| Una clase o sus técnicas | `heroes`, y su zona de talentos en `regions` |
| Un edificio, vecino o receta | `buildings` y `neighbors` |
| Cuánto sube una stat | `conversions` |
| Un dibujo | `ui/Sprites.kt` |
| La música o un efecto | `sound/Songs.kt`. `SoundTest` los deja en `app/build/sonidos` para oírlos |

Después de cualquiera, pasa `./gradlew :core:test`.

Todo texto va en los dos idiomas. El del contenido se empareja en `content-en.json`; el del código se escribe junto, `tr("Camino", "Road")`. `tr` calcula siempre los dos textos, así que dentro no puede ir nada que gaste azar.

Si cambia lo que se guarda, una partida existente tiene que seguir abriéndose. Los campos nuevos llevan un valor por defecto. `Engine.fit` quita de la partida lo que ya no existe en el contenido.

La política de privacidad está en `PRIVACY.md` y también dentro de la app (`PrivacyText`, en `ui/OtherScreens.kt`): se cambian a la vez.

## Sacar una versión

1. Subir `versionCode` y `versionName` en `app/build.gradle.kts`.
2. Poner al día estos documentos y la [tabla de versiones](README.md#historia-de-las-versiones).
3. Escribir las notas de la versión en `fastlane/metadata/android/{es-ES,en-US}/changelogs/<versionCode>.txt`. Sin ellas falla CI.
4. Abrir la PR contra `main` y esperar a que GitHub la dé por buena.
5. Para publicar, [firmarla](firma.md) después de unirla.
