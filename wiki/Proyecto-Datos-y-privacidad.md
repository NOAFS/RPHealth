🇬🇧 [Read in English](Docs-Data-and-Privacy.md)

# Datos y privacidad

Sin conectar nada, el juego solo lee Health Connect y nunca usa internet. Esta página es un resumen. El texto completo es la [política de privacidad](https://github.com/NOAFS/healthConnect-game/blob/main/PRIVACY.md), que también está en la app, al final de *Ajustes*.

## Health Connect

Tres permisos de lectura y tres opcionales. El juego funciona aunque falte alguno.

| Permiso | Qué se lee | Qué hace |
| --- | --- | --- |
| Pasos | Total de cada día | Energía |
| Ejercicio | Tipo y duración | Fuerza, Agilidad e Inteligencia |
| Sueño | Duración | La vida del héroe ese día |
| Meditación, opcional | Duración | Inteligencia |
| Guardar tu meditación, opcional | Nada: guarda en Health Connect la que haces en el juego | Que la vean tus otras apps |
| Leer en segundo plano, opcional | Lo mismo, con el juego cerrado | Tener al día los [widgets](Guia-Widgets.md) |

Los totales diarios se borran a las diez semanas, más o menos. Después solo queda cómo iban el nivel y las stats de tu héroe, y cuántos días en total has hecho cada cosa. En Health Connect solo se escribe, si lo permites, la meditación hecha en el juego.

## Conexiones opcionales

| Conexión | El juego lee | El juego envía |
| --- | --- | --- |
| **Urdimbre**, dentro del teléfono | Cuántas tareas tocaban y cuántas se hicieron, por nivel, si era día de descanso y las etiquetas que compartas. Nunca los nombres de las tareas | El nombre, el nivel y el progreso del héroe, y el tamaño del poblado. Nunca datos de salud |
| **Hardcover**, por internet | Libros leídos o empezados, página y fecha de fin | Nada sobre ti ni tu partida |
| **Tu nube**, por internet | Tu copia | Tu copia |

- **Urdimbre.** Se emparejan con un acuerdo de claves ECDH en P-256, con un compromiso previo, y un código de 6 cifras que comparas en las dos apps. Los mensajes van cifrados con AES-GCM, y en cada llamada se comprueban el nombre, la firma y el usuario de Android de la otra app.
- **Nube.** Solo https, y no se siguen redirecciones. Con Nextcloud el permiso se da en el navegador, así que el juego nunca ve tu contraseña, y ese permiso se devuelve al desconectar.
- Las claves y contraseñas de cada conexión se guardan cifradas en el teléfono y nunca van en una copia.

## Las copias van cifradas

Una copia lleva la partida entera, los totales diarios de salud de las últimas diez semanas y los títulos de tus libros. Se cifra en el teléfono con una contraseña que no se guarda en ningún sitio, así que ni tu servidor ni quien consiga el archivo pueden leerla. Nadie puede recuperar esa contraseña: apúntala.

Usa el formato abierto [age](https://age-encryption.org/v1), así que también se puede abrir sin el juego: [aquí se explica cómo](https://github.com/NOAFS/healthConnect-game/blob/main/docs/datos-y-conexiones.md#abrirla-sin-el-juego).

## Lo que no hay

Ni cuentas, ni anuncios, ni estadísticas, ni rastreadores. Tampoco acceso a la ubicación, los contactos, la cámara o los avisos.
