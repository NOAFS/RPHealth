# Decisiones

Cada decisión del proyecto tiene un código que no cambia nunca. Hay tres apartados:

- **[Tomadas por Claude, por revisar](#tomadas-por-claude-por-revisar).** Las eligió Claude al proponer o al programar, y NOAFS aún no les ha dado el visto bueno. Que no las comentara no cuenta como aceptarlas. Van de más a menos críticas.
- **[Aceptadas](#aceptadas).** Las pidió o las aprobó NOAFS con sus palabras.
- **[Rechazadas](#rechazadas).** Las tomó Claude y NOAFS no las quiere.

Todas describen la versión 0.15.0, donde ya están aplicadas salvo que se diga lo contrario.

## Cómo se revisan

1. NOAFS nombra el código: «OK a D-07», «OK de la D-27 a la D-31» o «D-12: mejor 20 de energía fija».
2. Con el visto bueno, la decisión pasa a [Aceptadas](#aceptadas) con el mismo código y la fecha. Con un cambio, primero se cambia el juego. Si la rechaza, pasa a [Rechazadas](#rechazadas).
3. Una decisión nueva de Claude entra con el siguiente número libre, en el grupo que le toque por criticidad.

| Criticidad | Qué significa | Cuántas |
| --- | --- | --- |
| [Crítica](#crítica) | No se puede deshacer después de publicar, o afecta a datos de salud, a la firma o a lo legal | 6 |
| [Alta](#alta) | Cambia cómo se vive el juego entero, puede hacer perder datos o deja a gente fuera | 17 |
| [Media](#media) | Reglas y números de una parte del juego. Se cambian en una versión | 23 |
| [Baja](#baja) | Detalles de aspecto, nombres y herramientas | 12 |

## Tomadas por Claude, por revisar

### Crítica

Conviene revisarlas antes de publicar en una tienda.

**D-01 · Nombre e identificador provisionales.** El juego se llama «Andanza» y su identificador es `io.github.noafs.andanza`.
- Por qué: hacía falta alguno para poder instalarlo.
- Ojo: el identificador no se puede cambiar después de publicar. Quien lo tuviera instalado tendría otra app distinta.

**D-02 · Licencia GPL-3.0 o posterior.** Cualquiera puede usar, cambiar y redistribuir el juego, si comparte sus cambios con la misma licencia.
- Por qué: F-Droid pide código libre, y es la licencia de Urdimbre.
- Ojo: lo ya publicado con esta licencia no se puede retirar a quien lo tenga.

**D-03 · Compromisos de privacidad.** Solo tres permisos de salud (pasos, entrenamientos y sueño), solo para leer. Sin cuentas propias, anuncios ni estadísticas de uso. Internet solo se usa si se conecta Hardcover o la nube propia. Los totales diarios se borran a los 35 días.
- Por qué: es lo mínimo que necesita el juego, y las tiendas piden justificar cada dato.
- Ojo: [PRIVACY.md](../PRIVACY.md) lo promete por escrito. Añadir anuncios, estadísticas u otro dato obliga a cambiarla y a declararlo en Google Play.

**D-04 · La copia de la partida lleva datos de salud y se puede leer.** Es un archivo de texto con la partida entera, los totales diarios del último mes y los títulos de los libros. Viaja cifrada a la nube (https), pero el archivo en sí no lleva contraseña.
- Por qué: así se recupera en cualquier teléfono, sin una contraseña que perder.
- Alternativa: cifrarla con una contraseña, o quitar los datos de salud y perder los días recientes al recuperarla.

**D-05 · La versión publicable se firma en GitHub.** La clave está en los secretos del entorno `release`. La firma se lanza a mano, solo desde `main`, en un paso que no ejecuta código del repositorio. Ver [firma.md](firma.md).
- Por qué: no hace falta preparar un ordenador para cada versión, y nadie más ve la clave.
- Alternativa: firmar siempre en el ordenador de quien publica. La clave no saldría de allí, a cambio de más pasos.
- Estado: probada con una clave desechable, todavía no en GitHub.

**D-06 · Las inspiraciones dan ideas de juego, nunca nombres, textos ni dibujos.** El Umbrío levanta a los vencidos, pero con nombre, aspecto y frases propios.
- Por qué: un personaje reconocible de otra obra puede acabar en una reclamación o en la retirada de la tienda.
- Ojo: NOAFS pidió un parecido mayor para esta clase. Es la decisión que más se aparta de lo pedido.

### Alta

**D-07 · Nada en línea entre jugadores.** No hay gremios, arena ni clasificaciones.
- Por qué: pedirían un servidor, cuentas y enviar datos fuera del teléfono.

**D-08 · El juego no trabaja en segundo plano ni envía avisos.** Al abrirlo, juega de golpe el tiempo pasado, hasta 14 días. Lo que pase de ahí se pierde.
- Por qué: no gasta batería ni pide más permisos.
- Alternativa: un aviso diario opcional, o un límite mayor.

**D-09 · Reparto de la duración.** De 3 a 4 meses para quien se mueve mucho, de 5 a 6 con 8.000 pasos al día y de 10 a 12 con 3.000 pasos y sin deporte. Son partidas simuladas, no medidas en gente real.
- Por qué: NOAFS fijó entre 3 meses y 1 año (A-41); cómo se reparte según la actividad lo eligió Claude.
- Estado: las cuentas cambiarán al quitar la D-10 y bajar la energía fija.

**D-11 · Lo ganado no se pierde.** Stats, niveles, talentos y edificios nunca bajan. Un mal día solo frena.
- Por qué: es un juego sobre hábitos, y castigar lo ya hecho desanima.

**D-12 · Cuentas de la energía.** 32 fijas al día, más 1 por cada 100 pasos hasta 15.000. Cada combate gasta 3. Se acumula la de tres días.
- Consecuencia: sin dar un paso, el héroe aún pelea unas 10 veces al día.
- Estado: NOAFS ha aceptado bajar la energía fija. La cifra nueva llegará en la próxima versión y se revisará aquí.

**D-13 · Cuentas del sueño.** La vida del día va del 50 % con 4 horas o menos al 100 % con 7 horas y media. Pasa por el 65 % con 5 horas y el 80 % con 6. Sin dato, 80 %. Dormir de más no suma. Hasta que llega el sueño de hoy vale el de anoche.
- Por qué: una mala noche se nota, pero no arruina la semana, y no se castiga a quien duerme sin reloj.

**D-14 · Cuánto sube cada stat.** 10 minutos dan 25 puntos de Fuerza o Agilidad y 40 de Inteligencia. Cuentan hasta 90 minutos al día de ejercicio, 90 de carrera y 45 de meditación. Cada nivel cuesta más que el anterior. Al empezar cuentan los 7 días anteriores.
- Por qué: el tope evita premiar los excesos, y meditar suele durar menos.

**D-15 · Cómo pesan las stats.** Las clases mixtas suman dos partes de su stat principal y una de la segunda, por 1,2. A todos, la Fuerza les da algo de defensa; la Agilidad, críticos, esquiva y percepción; la Inteligencia, curación y velocidad al identificar.

**D-16 · De dónde sale la meditación.** De las sesiones de respiración guiada de Health Connect y de las etiquetas de Urdimbre. No se lee el dato de «mindfulness», que pediría otro permiso.
- Consecuencia: a quien no use ninguna de las dos cosas la Inteligencia solo le sube con los puntos de nivel.

**D-17 · Las zonas de talentos suben combatiendo.** Da igual qué ejercicio se haga: se entrena la zona elegida con cada victoria.
- Alternativa: que cada zona suba con un hábito, como al principio.

**D-18 · Cuánto valen las tareas.** Un día completo de esenciales da 6 de crecimiento; de importantes, 3; de opcionales, 1. Si queda una esencial, el poblado no crece ese día. Los días de descanso no suman ni restan. Se puede cambiar en Poblado. Sin tareas conectadas, crece con el movimiento, hasta 5 al día.
- Por qué: NOAFS pidió que un día sin cumplir parase la evolución (A-07); que solo la paren las esenciales es de Claude.

**D-19 · Cómo se guarda en la nube.** Un solo archivo, al abrir el juego y como mucho cada 30 minutos, solo por https. Si allí hay una partida que no subió este teléfono, pregunta cuál se queda.
- Ojo: no hay copias antiguas a las que volver, salvo las que guarde el propio servidor.

**D-20 · La partida no va a la copia de seguridad de Android en la nube.** Sí pasa al cambiar de teléfono directamente.
- Por qué: lleva datos de salud.
- Consecuencia: quien pierda el móvil sin haber guardado una copia pierde la partida.

**D-21 · Cómo se protege la puerta con Urdimbre.** El juego tiene un acceso abierto a otras apps que comprueba el nombre y la firma de quien llama. Solo contesta a la Urdimbre emparejada, y solo con el nombre, el nivel y el progreso del héroe y el tamaño del poblado.
- Por qué: las dos apps pueden venir de tiendas distintas, con firmas distintas, y Android no ofrece un permiso para ese caso.

**D-22 · Cómo se entra en Hardcover.** Con una clave personal creada en su web. El botón de entrar está programado, pero apagado hasta registrar el juego allí. Solo cuenta lo leído desde que se conecta.
- Ojo: es probable que F-Droid ponga el aviso de servicio no libre.

**D-23 · Android 9 o posterior.** Por debajo no se puede instalar.

**D-24 · La versión de pruebas es otra app, con una clave pública.** Se instala aparte (`.pruebas`) y la partida se pasa con una copia. Su clave está en el repositorio, así que cualquiera podría firmar una versión que la sustituyera.
- Por qué: permite actualizar sin perder la partida mientras se prueba.
- Ojo: instala versiones de pruebas solo desde el GitHub del proyecto.

### Media

**D-25 · El contenido va separado del motor.** Clases, zonas, monstruos y números están en `content.json`. El motor no lee el reloj ni guarda nada, y la misma partida da siempre el mismo resultado. Ver [arquitectura.md](arquitectura.md).

**D-26 · Se convierten las partidas anteriores a la 0.14.0.** `OldSaves.kt` es el único sitio que nombra las clases antiguas.
- Ojo: NOAFS pidió no dejar restos de lo antiguo al cambiar Sombra por Pícaro (A-30). Aquí se conservó para no perder partidas. Se puede borrar cuando no quede ninguna copia vieja.

**D-27 · Triángulo de estilos.** Cuerpo a cuerpo gana a distancia, distancia a magia y magia a cuerpo a cuerpo, con un 15 % más o menos de daño. Un talento del Druida le da siempre la ventaja.

**D-28 · Límites del mapa de talentos.** Diez talentos por zona. Se llevan 3 al combate y uno más cada 8 niveles del héroe, hasta 14. Al completar una zona, el héroe pasa solo a la siguiente. Con dos zonas a nivel 5 aparecen armas híbridas, un 15 % mejores.

**D-29 · Recurso y habilidad de cada clase.** Duelista, resistencia; Paladín, fe; Arquero y Pícaro, concentración; Monje y Druida, espíritu; Umbrío y Arcanista, maná. Cada clase tiene una habilidad propia que lo gasta. La furia del Bárbaro y el maná de los magos son de NOAFS (A-25).

**D-30 · Técnicas de los libros.** Hay tres por clase, en orden fijo. Cada libro de más las mejora un 8 %. Si no se elige, los magos aprenden hechizos y los demás, técnicas. Se puede cambiar cuando se quiera.

**D-31 · Hechizos.** Son doce, siempre en el mismo orden. Después, cada libro da uno propio, «Eco de» y su título, más fuerte cuanto más largo es el libro. Se llevan de 2 a 5 a la vez.

**D-32 · Leer sin Hardcover.** Cada 300 páginas apuntadas con una etiqueta de Urdimbre valen por un libro. Cada vez que se cumple la etiqueta son 10 páginas, si no se cambia, y cuentan hasta 200 al día. En los audiolibros de Hardcover, dos minutos son una página.

**D-33 · Cuentas de identificar.** El 40 % del botín sale sin identificar y se guardan 8 objetos. Sin haber leído nada, estudiar uno común lleva 8 horas y uno legendario, 6 días. El 20 % sale bendito (15 % mejor) y el 15 %, maldito (30 % peor).

**D-34 · Cómo son las maldiciones.** Hay seis, cada una con su efecto. Al estudiar un objeto maldito se pega 3 de cada 4 veces al principio, y menos con práctica y libros. Solo se va con el altar, en unos 9 días a nivel 1. NOAFS pidió que fueran más duras (A-26); el cómo es de Claude.

**D-35 · Séquito del Umbrío.** Un monstruo vencido se levanta el 35 % de las veces, y un jefe, siempre, como capitán con otro nombre. Todos juntos dan un golpe extra por turno. Se conservan al cambiar de clase.

**D-36 · Forma del camino.** Dieciséis zonas de diez etapas, con un jefe al final y un punto de control cada cinco. Hay un combate cada 10 minutos y dos horas de descanso tras perder. Al terminar, el camino se repite más difícil.

**D-37 · Encargos, Sima, forja y posturas.** Tres encargos diarios que se cobran solos, siempre uno de pasos. Una bajada automática al día a la Sima, desde el primer jefe. La forja gasta sola el oro y el hierro. Tres posturas opcionales: prudente, equilibrada y audaz.

**D-38 · Trampas, secretos y provisiones.** Tras el 5 % de las victorias hay una trampa: si no la ve, pierde un cuarto de la vida, pero nunca cae por ella. Tras el 4 % hay un secreto, que solo se encuentra si lo ve. El huerto da provisiones y quedarse sin ellas no castiga.

**D-39 · Aliados y familiares.** Ocho aliados que se unen en etapas fijas y nueve familiares que se ganan venciendo jefes. Va uno de cada a la vez. Los cuatro familiares y los dos aliados de la 0.15.0 se añadieron para llenar las zonas nuevas.

**D-40 · Los edificios se descubren al avanzar.** Siete están desde el principio. Los demás aparecen entre la etapa 5 y la 115; Joyería y Torre de encantar son los últimos.

**D-41 · Tres edificios sin gente.** Ermita, Atalaya y Altar ayudan al héroe, pero nadie trabaja en ellos.

**D-42 · Cómo llegan y se colocan los vecinos.** Con un edificio libre, cada victoria tiene un 0,2 % de probabilidad de traer a alguien, que sube mientras no llegue nadie. Se colocan solos si nadie los coloca. Aprenden su profesión un 50 % más deprisa. Son distintos de los aliados: unos trabajan y otros pelean.

**D-43 · Cómo se trabaja en el poblado.** Hay un mínimo de trabajo cada día y más cuanto más crece el poblado. Primero se hace lo que mejora al héroe; lo que sobra se vende. También salen pociones, flechas y encantos.

**D-44 · Cuentas del peso.** Cualquier clase puede llevar cualquier ropa. La tela protege un 13 % menos, esquiva más y abarata los hechizos; el metal protege un 14 % más y gasta más energía. Las armas ligeras dan tres golpes cada dos turnos y las pesadas, dos cada tres. El peso del arma depende de la zona, no se elige.

**D-45 · Oficios por etiquetas.** Son ocho: meditación, lectura, música, cocina, idiomas, dibujo, manualidades y estudio. El juego adivina cuál por el nombre de la etiqueta y se puede cambiar. Si dos etiquetas van al mismo oficio cuenta la mayor. Si una se deja de compartir, lo ganado se queda.

**D-46 · Qué cuenta como ejercicio.** Se elige entre pesas y fuerza (marcado de serie), yoga y estiramientos, caminatas, bici, natación y otros deportes. Correr va siempre a Agilidad. Dos registros que se pisan cuentan una sola vez.

**D-58 · La wiki se escribe en el repositorio.** Está en `wiki/` y se copia sola a la wiki de GitHub cuando cambia en `main`. Llega con la [PR 16](https://github.com/NOAFS/healthConnect-game/pull/16).
- Por qué: así se revisa igual que el código y sus tablas salen de `content.json`.
- Ojo: lo que se edite a mano en la wiki de GitHub se sobrescribe, y el flujo que la copia tiene permiso para escribir en el repositorio.

### Baja

**D-47 · Nombre inglés del Umbrío:** «Umbral».

**D-48 · Quién hace cada arma.** El Flechero hace también bastones y varitas. La Forja hace las espadas del Umbrío.

**D-49 · Historia, nombres y tono.** Zonas, jefes, vecinos, objetos y frases son inventados para el juego, con humor seco.

**D-50 · Detalles de los dibujos.** Héroes de 20×24 píxeles. El Pícaro lleva capucha, capa corta y dos dagas; el Umbrío es una persona pálida con túnica oscura; el Paladín, una sobreveste azul sobre la cota.

**D-51 · Letras.** Press Start 2P en los títulos y VT323 en el resto, las dos libres.

**D-52 · Tema oscuro de serie.** Al elegir tinta electrónica se quitan las animaciones, y se pueden volver a poner.

**D-53 · Carpeta «Andanza» en la nube.** Es la que se propone si no se elige otra. El archivo se llama `andanza-partida.json`.

**D-54 · Herramientas de prueba.** Datos inventados, adelantar el reloj, tareas a mano y el registro de la conexión solo están en la versión de pruebas.

**D-55 · Límites de la crónica.** Guarda 150 sucesos y 120 combates. Lo rutinario se olvida antes que la historia. Lo ya escrito no cambia al cambiar de idioma.

**D-56 · Cómo se comprueba cada versión.** Con pruebas del motor, meses de juego simulados y teléfonos virtuales con Android 11 y 14.

**D-57 · OkHttp para internet.** El cliente de Android no permite crear carpetas ni mover archivos en WebDAV.

**D-59 · La guía cuenta la historia y los jefes.** Avisa antes de que la destripa. También llega con la PR 16.

## Aceptadas

Las que empiezan por A nacieron ya aceptadas. Las que empiezan por D vienen del apartado anterior. Todas las fechas son de diciembre de 2026.

### Idea y proyecto

| Código | Decisión | Fecha |
| --- | --- | --- |
| A-01 | Un juego de Android que lee Health Connect, en GitHub, F-Droid y Google Play | 27 |
| A-02 | Se juega solo. Las gestiones son opcionales y, sin ellas, el juego continúa | 27 |
| A-03 | Se eligen tipos de héroe, con una pasiva y ventajas propias | 27 |
| A-04 | El héroe avanza hasta que un monstruo le puede; entonces vuelve al último punto de control | 27 |
| A-05 | Unos datos de salud suben atributos para siempre y otros son el mantenimiento para avanzar | 27 |
| A-06 | Hay poblado, sin defensa de torres | 27 |
| A-07 | Complemento opcional con Urdimbre: las tareas, por niveles, hacen crecer el poblado, y un día sin cumplir para su evolución | 27 |
| A-08 | Las dos apps se leen entre sí de forma cifrada. Lo de Urdimbre se hace en su propio proyecto | 27 |
| A-09 | Inspirado en Fitscape, con sus opciones, pero pasivo | 27 |
| A-10 | Las versiones de pruebas se entregan con un enlace de GitHub al `.apk`, sin zip ni versiones ligeras | 27 |

### Clases, talentos y stats

| Código | Decisión | Fecha |
| --- | --- | --- |
| A-11 | Un solo mapa de talentos: la clase es el punto de partida y se puede cruzar a cualquier zona | 27 |
| A-12 | Cambiar de zona o de clase no pierde nada, y lo nuevo empieza de cero | 27 |
| A-13 | Se puede aprender todo, pero los talentos activos tienen un límite que crece. Las zonas suben sin tope, con mejoras cada vez menores | 27 |
| A-14 | Las armas son cada vez mejores según evoluciona el personaje | 27 |
| A-15 | Cinco datos: pasos, sueño, ejercicio a elegir, correr y meditación. Urdimbre y Hardcover van aparte | 28 |
| A-16 | Tres stats: Fuerza con el ejercicio, Agilidad corriendo e Inteligencia meditando | 28 |
| A-17 | Los pasos dan energía | 28 |
| A-18 | El sueño decide la vida del héroe ese día | 28 |
| A-19 | La experiencia sale solo de los combates, y cada nivel da un punto libre | 28 |
| A-20 | Nueve clases, con stat principal y segunda: de Fuerza, Bárbaro, Duelista (con Agilidad) y Paladín (con Inteligencia); de Agilidad, Pícaro, Arquero (con Fuerza) y Monje (con Inteligencia); de Inteligencia, Arcanista, Umbrío (con Fuerza) y Druida (con Agilidad) | 28 |
| A-21 | El Umbrío levanta a los que vence y pelean a su lado | 28 |
| A-22 | La ascensión de clase, por la propia línea o mezclando, queda para una expansión | 28 |

### Combate, objetos y libros

| Código | Decisión | Fecha |
| --- | --- | --- |
| A-23 | Sistemas inspirados en Barony: identificar objetos, benditos y malditos, altar, trampas y secretos, comida del huerto y aliados | 27 |
| A-24 | El combate se ve animado, con la vida del enemigo, y la crónica resume cada uno | 27 |
| A-25 | Una barra de recurso según la clase: furia para el Bárbaro y maná para los magos, que lanzan hechizos. Algunas la comparten | 27 |
| A-26 | Las maldiciones tienen que ser más negativas | 27 |
| A-27 | Leer enseña, desde Hardcover, y se ve el avance de la lectura. Con etiquetas de Urdimbre para lo demás, también la meditación | 27 |
| A-28 | Un libro, un aprendizaje: hechizo o técnica, a elegir, nunca stat | 27 y 28 |
| A-29 | Leer facilita identificar, que al principio debe ser bastante difícil | 28 |
| A-30 | Pícaro en lugar de Sombra, sin restos del nombre antiguo en el código | 28 |
| A-31 | El primer combate empieza enseguida, también al cambiar de clase. Sin combate no se ve al enemigo: el héroe camina | 28 |

### Poblado

| Código | Decisión | Fecha |
| --- | --- | --- |
| A-32 | Trece profesiones, cada una en su edificio, con personas que se encuentran por el camino y suben de nivel. Joyero y Encantador, al final | 28 |
| A-33 | Ropa de tela, cuero o metal, y armas ligeras, medias o pesadas | 28 |
| A-34 | Los vecinos llegan rara vez, y nunca antes de que haya un edificio libre | 28 |
| A-35 | «Forja», no «Fragua» | 27 |

### Aspecto, idioma y copia

| Código | Decisión | Fecha |
| --- | --- | --- |
| A-36 | Aspecto de 8 bits | 27 |
| A-37 | Español e inglés, a elegir al empezar. El nombre del héroe lo pone quien juega; aliados y familiares traen uno que se puede cambiar | 27 |
| A-38 | Cinco temas: claro, oscuro, el del sistema, AMOLED y tinta electrónica, con opción de quitar las animaciones | 27 |
| A-39 | La partida se guarda en un archivo o en Nextcloud o WebDAV. Con Nextcloud basta la dirección, y la carpeta se puede elegir y mover | 27 y 28 |
| A-40 | Umbrío con espada, Pícaro más oscuro que el Arquero, Paladín con cota de mallas. El Duelista no se toca | 28 |

### Ritmo y publicación

| Código | Decisión | Fecha |
| --- | --- | --- |
| A-41 | La historia dura entre 3 meses y 1 año, con más contenido y sensación de avance diario | 28 |
| A-45 | El juego anima a hacer ejercicio, correr y meditar. No se hace fácil solo: si la persona se atasca, el héroe también | 28 |
| A-42 | Clave de firma propia para el juego, creada con el script de Urdimbre adaptado | 28 |
| A-43 | Un registro para averiguar fallos de conexión mientras el juego está en construcción | 28 |
| A-44 | Este registro: decisiones de Claude por criticidad, que pasan a aceptadas con el visto bueno de NOAFS | 28 |

## Rechazadas

| Código | Decisión | Qué se hace en su lugar | Fecha |
| --- | --- | --- | --- |
| D-10 | Si el héroe se atascaba, los enemigos aflojaban un 6 % cada día, hasta un 60 % | Se quita en la próxima versión, por A-45. La 0.15.0 todavía lo hace | 28 |

## Sin decidir

No están en el juego y nadie las ha cerrado:

- El nombre definitivo (ver D-01).
- Cómo será la ascensión de clase (A-22).
- Otras conexiones que se estudiaron y no se eligieron: AnkiDroid, ListenBrainz y el tiempo de Open-Meteo.
