# Datos y conexiones

Sin conectar nada, el juego solo lee Health Connect y no usa internet. Todo lo demás está apagado hasta que se activa. La versión para jugadores es [PRIVACY.md](../PRIVACY.md).

## Health Connect

Tres permisos de lectura y dos opcionales, uno de lectura y otro de escritura. El juego funciona aunque falte alguno.

| Permiso | Qué lee | Qué hace en el juego |
| --- | --- | --- |
| Pasos | Total de cada día | Energía |
| Entrenamientos | Tipo y duración | Correr, Agilidad. Respiración guiada, Inteligencia. El ejercicio elegido, Fuerza |
| Sueño | Duración | Vida del héroe ese día |
| Meditación, opcional | Duración de las sesiones de *mindfulness* de otras apps | Inteligencia |
| Guardar la meditación, opcional | Nada: escribe los ratos meditados en el juego, con su principio y su fin | Nada. Es para que los vean tus otras apps |

- Cada vez que se abre relee los últimos 20 días, por si el reloj sincronizó tarde.
- El sueño cuenta para el día en que se despierta.
- La meditación se pide aparte, en Ajustes, y solo si el Health Connect del teléfono la guarda. No darla no deja nada a medias.
- Una meditación cuenta una vez. Si dos registros se pisan, vale el tiempo que cubren entre los dos. Lo que ya cuenta como correr o como ejercicio no cuenta además como meditar. Entre las sesiones y las etiquetas de Urdimbre, ese día vale lo que más minutos tenga.
- Los totales diarios se borran a los 70 días. Hacen falta dos meses para comparar semanas en los widgets. De los días borrados queda en la partida cómo iban el nivel y las stats, y cuántos días en total se hizo cada cosa.
- Con el juego cerrado solo se lee si se da el permiso aparte de segundo plano. Lo piden los widgets, desde Ajustes, y leen lo mismo cada hora, más o menos. Sin él enseñan lo último que se supo.
- Solo escribe la meditación hecha en el juego, y solo si se da ese permiso aparte, en Ajustes. Lo que escribe lo vuelve a leer si puede leer la meditación, y al pisarse con el mismo rato apuntado en la partida cuenta una vez.

## Urdimbre

[Urdimbre](https://github.com/NOAFS/gtd-app) es una app de tareas. Las dos se hablan dentro del teléfono, sin internet. El contrato es `docs/game.md` de su repositorio.

- **El juego lee**, por cada día y nivel, cuántas tareas tocaban y cuántas se hicieron, y si era de descanso. De las etiquetas que se compartan, el nombre y las veces. Nunca el título de una tarea. Los niveles que trae de serie se leen en el idioma del juego; los que se han cambiado de nombre, tal cual.
- **Urdimbre lee** el nombre, el nivel y el progreso del héroe, y el tamaño del poblado. Nunca datos de salud.
- **Emparejar.** Las dos apps muestran el mismo código de 6 cifras y se confirma en ambas.
- **Seguridad.** Las claves se acuerdan con ECDH P-256, con un compromiso previo para que nadie pueda buscar un código que coincida. Los mensajes van con AES-GCM. En cada llamada se comprueban el nombre, la firma y el usuario de Android de la otra app.

## Hardcover

Lee los libros leídos y empezados, la página y la fecha de fin. No envía nada del juego.

- Se entra desde el juego: abre Hardcover en el navegador, se comprueba el código y se acepta (OAuth, Device Authorization Grant). Los permisos son `read:me:content` y `read:library`. El identificador del juego en Hardcover, `HARDCOVER_CLIENT_ID` en `app/build.gradle.kts`, es público.
- También vale una clave personal creada en la web de Hardcover.
- Consulta como mucho cada 15 minutos, al usar la app.
- Lo leído antes de conectar no cuenta.
- Un libro apuntado a mano con el mismo título no se repite. Se comparan sin mayúsculas, tildes ni signos.

## Copia de la partida

En un archivo, o en Nextcloud u otro servidor WebDAV. Lleva la partida entera, los totales de salud de las últimas diez semanas y los títulos de los libros, y va **cifrada con una contraseña** antes de salir del teléfono, igual que las copias de Urdimbre.

- El juego propone seis palabras al azar de una lista de 2.048. Se pueden copiar, pedir otras o escribir una propia de al menos 12 letras variadas.
- La contraseña no se guarda en ningún sitio y nadie puede recuperarla.
- Un archivo por día, `partida-2026-12-30.rphealth`. La carpeta se elige recorriendo las del servidor (`PROPFIND`), y se escribe el nombre: se propone `partida`, o `save` en inglés, y el juego añade la fecha y `.rphealth`. Al cambiar una de las dos cosas se mueven todas, o ninguna si algo falla.
- El de hoy se sustituye. Se quedan los siete últimos días con copia, que no tienen por qué ser seguidos.
- Solo borra lo que lleva justo el nombre elegido, una fecha y `.rphealth` en la carpeta elegida, y solo después de releer la copia nueva y ver que ha llegado bien.
- La copia única sin fecha de las versiones anteriores a la 0.28 pasa a llevar la del día en que se guardó.
- Se sube al usar la app, como mucho cada 30 minutos, y se relee para comprobar que llegó.
- Solo `https`, y no sigue redirecciones.
- Si la copia más reciente no la subió este teléfono, pide su contraseña y pregunta cuál se queda. Se puede elegir también la de otro día. Quien no sepa la contraseña puede quedarse con la suya, que pasa a ser la de hoy.
- En cualquier momento se puede volver a la partida de otro día guardado.
- Con Nextcloud basta la dirección. El permiso se da en el navegador, el juego nunca ve la contraseña y lo devuelve al desconectar.
- Al recuperar una copia, la partida anterior se guarda para poder volver.
- Sin nube conectada y sin haber guardado nunca un archivo, Ajustes avisa de que la partida solo está en el teléfono. No hay notificaciones.

### Abrirla sin el juego

Usa el formato [age](https://age-encryption.org/v1). La que se guarda en un archivo depende solo de la contraseña:

```sh
age -d rphealth-2027-01-01.rphealth | gunzip
```

La de la nube se hace sin pedir la contraseña, así que es un zip con la clave que la abre, cifrada con esa contraseña. La clave es híbrida, ML-KEM-768 con X25519:

```sh
unzip partida-2027-01-01.rphealth    # key.age y copy.age
age -d -o key.txt key.age        # pide la contraseña
age -d -i key.txt copy.age | gunzip
```

El teléfono guarda `key.age` y la mitad pública de la clave, que solo sirve para cifrar. Probar cada contraseña cuesta 64 MB de memoria. Una propuesta queda fuera de alcance; una elegida a mano puede que no.

La copia de seguridad de Android no incluye la partida. Pasar los datos directamente de un teléfono a otro, sí.

## Permisos de Android

| Permiso | Para qué |
| --- | --- |
| `INTERNET` | Hardcover y la nube propia, si se conectan |
| `health.READ_STEPS`, `READ_EXERCISE`, `READ_SLEEP` | Lo de arriba |
| `health.READ_MINDFULNESS` | La meditación de otras apps, si se permite |
| `health.WRITE_MINDFULNESS` | Guardar en Health Connect la meditación del juego, si se permite |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `WAKE_LOCK` | Que la meditación del juego siga y suene el cuenco con la pantalla apagada. Solo mientras dura |
| `VIBRATE` | Marcar la respiración al meditar, si se activa |
| `health.READ_HEALTH_DATA_IN_BACKGROUND` | Poner al día los widgets con el juego cerrado, si se permite |

Ni ubicación, ni contactos, ni cámara, ni avisos.

### Para la ficha de Google Play

- **Declaración de salud.** Lee pasos, ejercicio y sueño para el juego. Aparte y opcional, lee la meditación de otras apps (`READ_MINDFULNESS`) y guarda la que se hace en el juego (`WRITE_MINDFULNESS`), para que la persona la tenga junto a la demás.
- **Servicio en primer plano, `specialUse`.** Es un temporizador de meditación que la persona empieza a mano y puede terminar cuando quiera. Tiene que seguir con la pantalla apagada para tocar el cuenco del final a su hora. Ninguno de los otros tipos sirve: no reproduce contenido, no usa sensores y no transfiere datos.
