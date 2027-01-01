🇬🇧 [Read in English](Guide-Getting-Started.md)

# Primeros pasos

## Qué hace falta

- Un teléfono con Android 9 o posterior.
- [Health Connect](https://developer.android.com/health-connect), el servicio de Android que reúne los datos de tu reloj y tus apps de salud. Viene con Android 14 y posteriores. En versiones anteriores es una app que se instala.
- Un reloj o una app que apunte pasos, entrenamientos o sueño en Health Connect. Sin datos el héroe también avanza, muy despacio.

## Instalarlo

RPHealth aún no está en Google Play ni en F-Droid. Mientras se desarrolla, puedes instalarlo desde GitHub:

1. Entra en GitHub con tu cuenta y abre las [últimas compilaciones correctas](https://github.com/NOAFS/healthConnect-game/actions/workflows/ci.yml?query=is%3Asuccess).
2. Abre la más reciente y descarga `rphealth-<versión>.apk`, en *Artifacts*. El que se llama `rphealth-debug` es otra app, para [hacer pruebas](Proyecto-Desarrollo.md).
3. Ábrelo en el teléfono y permite la instalación.

Esta versión y la futura de las tiendas son dos apps distintas para Android. Puedes pasar la partida de una a otra con una [copia](Guia-Conexiones.md#copias).

## Tu primera partida

<img src="../docs/img/es/choose.png" alt="Elegir un héroe" width="300">

1. **Elige idioma**: español o inglés. Se puede cambiar en *Ajustes*, la rueda dentada de arriba.
2. **Elige un héroe.** La clase decide el aspecto, la habilidad y por dónde empieza. No cierra nada: mira [Héroes](Guia-Heroes.md).
3. **Ponle nombre.**
4. **Da permiso en Health Connect.** Cada permiso va aparte, y el juego usa solo lo que permitas. Tus últimos 7 días cuentan desde el principio.

El primer combate empieza enseguida. Después hay uno cada diez minutos, mientras quede energía.

## Las pestañas

| Pestaña | Qué hay |
| --- | --- |
| **Camino** | El héroe andando o peleando, el próximo enemigo, la energía y los retos de hoy |
| **Héroe** | Stats, equipo, objetos extraños, familiares, aliados y consejos. En *Evolución*, cómo ha crecido y qué has hecho tú para que suba |
| **Talentos** | El mapa de las nueve zonas |
| **Libros** | Hechizos, técnicas y lo que estás leyendo. Sale al activar la lectura en *Ajustes* |
| **Poblado** | El valle, la ficha de cada edificio, almacén y tareas |
| **Crónica** | *Historia* es la aventura entera, con lo último arriba, y no se borra nunca. *Evolución* cuenta lo que gana tu héroe, y *Camino*, los combates y lo que pasa entre uno y otro |

## Decisiones que merecen la pena

Ninguna es obligatoria. Si quieres opinar, empieza por estas:

- En *Ajustes*, marca **qué ejercicio sube la Fuerza**. De partida cuentan las pesas.
- En *Talentos*, marca un talento como **meta**. El héroe irá hacia él.
- En *Poblado*, toca un edificio y elige que sea el **próximo en obras**, o dale un **encargo**.
