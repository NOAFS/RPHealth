# El juego

Un héroe recorre un camino, pelea y mejora sin que nadie toque nada. Lo que haces en tu día decide cuánto avanza. Todas las gestiones son opcionales.

Los números son los de la 0.28.0 y salen de [`content.json`](../core/src/main/resources/content.json).

## Tu día en el juego

| Lo que haces | Lo que da | Cuentas |
| --- | --- | --- |
| Caminar | Energía para combatir | 1 por cada 100 pasos, hasta 15.000. Sin andar solo hay 9 al día, y se acumula la de tres días |
| Dormir | La vida del héroe ese día | 4 h, 50 %; 5 h, 65 %; 6 h, 80 %; 7 h 30, 100 %. Sin dato, 50 %, o lo que se elija en Ajustes |
| El ejercicio que elijas | Fuerza | 2,5 puntos por minuto, hasta 90 minutos al día |
| Correr | Agilidad | 2,5 puntos por minuto, hasta 90 minutos |
| Meditar, en el juego o con otra app | Inteligencia | 4 puntos por minuto, hasta 45 minutos |
| Terminar un libro | Un hechizo o una técnica | Con Hardcover, apuntándolo a mano, o 300 páginas apuntadas en Urdimbre |
| Cumplir tareas | El poblado crece | Esenciales 6, importantes 3, opcionales 1 al día |

- Las stats nunca bajan, y cada nivel cuesta más que el anterior: 20 · nivel^1,5 puntos.
- Al empezar una partida cuentan los siete días anteriores.
- Hasta que llega el sueño de hoy vale el de anoche.
- Sin energía, el héroe acampa. No pierde nada.

## El héroe

La clase decide el aspecto y por dónde se empieza. Cambiarla no pierde nada. De cada una hay un héroe y una heroína (`Figure`, `heroine` en `content.json`): solo cambian el dibujo y las palabras, y se elige al empezar o en *Héroe*, gratis y cuando se quiera.

| Clase | Stats | Estilo | Recurso | Habilidad | Ropa suya | Arma |
| --- | --- | --- | --- | --- | --- | --- |
| Bárbaro | Fuerza | cuerpo a cuerpo | Furia | Golpe brutal | metal | pesada |
| Duelista | Fuerza y Agilidad | cuerpo a cuerpo | Destreza | Estocada de cuarto de círculo | cuero | pesada |
| Paladín | Fuerza e Inteligencia | cuerpo a cuerpo | Fe | Luz divina | metal | media |
| Arquero | Agilidad y Fuerza | distancia | Carcaj | Tiro certero | cuero | pesada |
| Pícaro | Agilidad | cuerpo a cuerpo | Combo | Puñalada | cuero | ligera |
| Monje | Agilidad e Inteligencia | cuerpo a cuerpo | Qi | Dragón | tela | media |
| Umbrío | Inteligencia y Fuerza | magia | Maná | Toque gélido | tela | media |
| Druida | Inteligencia y Agilidad | magia | Luna | Danza de la luna | cuero | ligera |
| Arcanista | Inteligencia | magia | Maná | Proyectil arcano | tela | ligera |

- **Experiencia.** Sale solo de los combates: 10 más 0,2 por etapa, y el triple con un jefe. Cada nivel da un punto.
- **Reparto.** Solo, todos los puntos de nivel van a la stat de la clase. En *Héroe* se pueden pasar a las otras dos (`Stats.share`), y lo que no se mueva se queda en la de la clase. Los puntos nuevos siguen siempre esa proporción, sin tocar nada. Se cambia o se vuelve a automático cuando se quiera, gratis.
- **Daño.** Las clases puras pegan con su stat. Las mixtas, con dos partes de la principal y una de la segunda, por 1,2.
- **Para todos.** La Fuerza da algo de defensa. La Agilidad, críticos, esquiva y percepción. La Inteligencia, curación y velocidad al identificar.
- **Estilos.** Cuerpo a cuerpo gana a distancia, distancia a magia y magia a cuerpo a cuerpo: un 15 % más o menos de daño.
- **Recurso.** Cada clase tiene su barra, con sus reglas (`resources` en `content.json`, `Combat.kt`). Nadie lanza sin tener bastante. Los que usan maná lanzan también con él los hechizos de los libros; a los demás no les gastan nada.
- **Técnicas.** Con Destreza, Fe, Qi y Luna, la barra entera es para la habilidad, y las técnicas de los libros salen gratis, por turno, cuando llega a la mitad (`halfway`). Con las demás se alternan con la habilidad y también gastan.
- **Golpes.** El Duelista, el Monje y el Druida tienen varios (`moves`) y usan el primero que pide el momento. El Druida se convierte tres turnos en otra cosa con la luna llena (`forms`), y el Arquero tiene seis flechas especiales al día (`rare`).
- **Posturas.** Equilibrada; prudente, con un 20 % más de defensa y un 12 % menos de ataque; audaz, con un 15 % más de ataque y un 20 % menos de defensa.

### Cómo pelea cada clase

Cada clase tiene combates buenos y malos, y se equilibra el conjunto del camino. Está en `fighting`, en `content.json`.

| Clase | Ataque | Vida | Turnos sin que le toque un enemigo normal | Golpes de un jefe |
| --- | --- | --- | --- | --- |
| Bárbaro | −5 % | — | — | −20 % |
| Duelista | −17 % | — | — | −8 % |
| Paladín | −25 % | −4 % | — | −24 % |
| Arquero | +12 % | −35 % | 2 | — |
| Pícaro | +29 % | −35 % | 2 | — |
| Monje | −4 % | — | — | −15 % |
| Umbrío | +20 % | −32 % | 2 | — |
| Druida | −3 % | — | — | −10 % |
| Arcanista | +30 % | −61,5 % | 3 | — |

Un jefe llega en el primer turno. El talento *A distancia* retrasa un turno más a cualquiera. Medido con 24 historias completas por clase y una vida de 8.000 pasos: duran de 163 a 180 días, 172 de media. El Arcanista sigue ganando casi todos los combates normales y solo un 1 o 2 % de los intentos contra jefes.

### Talentos

Un solo mapa con nueve zonas, una por clase, y diez talentos en cada una. La zona que se entrena sube con cada victoria y enseña sus talentos. Se puede entrenar cualquiera y no se olvida nada. El héroe empieza sabiendo el primer talento de su zona; en las demás hay que ganarlo con unas 10 victorias de las que valen el doble, o 20 de las otras.

Una victoria vale 8 puntos (el triple con un jefe) si ese día se cumple el hábito de la stat principal de la zona, y la mitad si no (`practicePerWin` y `practiceIdle`):

| Zonas | Hábito del día |
| --- | --- |
| Bárbaro, Duelista, Paladín | 20 minutos de ejercicio |
| Arquero, Pícaro, Monje | 20 minutos corriendo |
| Umbrío, Druida, Arcanista | 10 minutos de meditación |

- Las sesiones del mismo día se suman. Cada día cuenta solo para sí mismo, sin excepciones: tampoco por los descansos de Urdimbre. Sin datos, vale la mitad.
- Si el hábito se cumple después de pelear, o sus datos llegan al día siguiente, las victorias de esa fecha reciben la mitad que les faltaba, cada una en la zona donde se ganó (`DayLedger.owed`). Se cobra una sola vez, y la crónica lo cuenta.
- Medido con 12 historias por clase y 8.000 pasos: de 174 a 205 días solo andando, de 163 a 181 con el hábito tres días por semana y de 150 a 165 a diario.

Una zona se puede **reiniciar** mientras el héroe acampa o se repone (`Talents.reset`). Cada nivel del héroe da un reinicio y se guardan dos. La zona olvida sus talentos, conserva los puntos y se eligen otros; los que falten los completa el héroe. Los puntos se pueden llevar a otra zona que ya tenga ganado su primer talento: enteros si comparten la stat principal, la mitad si es la segunda de la otra, y si no, nada. Sin esa condición, repartir una zona avanzada daría por muy poco el primer talento de otras, que es el que más se nota: en partidas simuladas, hasta un 35 % más de camino. Con ella, como mucho un 6 %, y casi siempre nada.

Lo que hace cada talento está en `specials` y `effects`. Los que dependen de una barra o de un golpe de su clase tienen también efecto en las demás, y no hay reglas que impidan mezclarlos. Medido con 12 historias por clase y mezclas pensadas para abusar, el camino se acorta lo mismo que con los talentos de antes. Los que llevan `isSeen` se dibujan en cualquier héroe (`ui/Dress.kt`): si dos van en el mismo sitio, se ve el último que se ha puesto.

Al cambiar los talentos (`talentEdition`), cada zona empezada se puede repartir de nuevo una vez, en cualquier momento y sin gastar reinicios.

Aprender no tiene límite. Al combate se llevan 3 talentos, uno más cada 8 niveles del héroe, hasta 14. Al completar una zona, el héroe sigue por otra, primero las que usan las stats de su clase. Desde el nivel 10, la zona sigue mejorando cada vez más despacio, sin tope.

### El Umbrío

A veces levanta a los que vence (35 %), y a los jefes, siempre. Un jefe levantado es un capitán con otro nombre. Todos pelean a la vez, y cuantos más son, más fuerte es su golpe.

## El camino

Dieciséis zonas de diez etapas: 160 en total. La décima es el jefe, y hay un punto de control cada cinco. Al terminar, el camino vuelve a empezar, más difícil.

Los nombres de zonas, jefes, capitanes, familiares y aliados no se cuentan aquí para no destripar la historia. Están en `content.json`.

- Hay un combate cada 10 minutos, y cada uno gasta 3 de energía. Entre dos peleas recupera un cuarto de la vida.
- Esa recuperación se ve (`Playback`, en `ui/Battle.kt`): poción antes de pelear, barras que suben poco a poco y auras. La del recurso sube antes de actuar y baja al lanzar (`Turn.ready` y `Turn.left`). Solo es dibujo: los números se deciden en `Engine.kt`. La animación espera a que la partida esté al día y a que acabe la anterior.
- Al perder, descansa dos horas y vuelve al último punto de control.
- Los enemigos no se ablandan con el tiempo: si te paras, el héroe se para. Lo ganado no se pierde. Tras dos días sin llegar más lejos, *Camino* dice qué le ayudaría más: andar, hacer ejercicio, correr, meditar o dormir.
- **Trampas y secretos.** Tras el 5 % de las victorias hay una trampa y tras el 4 %, un secreto. Verlos depende de la percepción.
- **La Sima.** Desde el primer jefe, una bajada automática al día, de hasta 25 pisos, con un objeto cada cinco.
- **Retos.** Tres al día, que se cobran solos, y uno siempre de pasos (`missions` en `content.json`, `Missions.kt`). Se eligen al empezar el día según las últimas cuatro semanas: solo de lo hecho en los últimos 7 días, y en la cantidad habitual o, una de cada tres veces, la siguiente. Lo que lleva de 8 a 28 días sin hacerse vuelve con un reto pequeño. Los tres días seguidos solo salen si hoy se pueden acabar, y los de tareas, si hay tareas de esas. Si falta alguno, se completa con dormir 7 horas o 10 minutos de ejercicio.
- **Aliados.** Ocho, que se unen al llegar a una etapa. Va uno cada vez, y también un familiar, de los nueve que se unen al vencer a algunos jefes.

La historia dura de 3 a 4 meses para quien se mueve mucho, de 5 a 6 con unos 8.000 pasos al día y algo de deporte, y de 12 a 14 con 3.000 y sin deporte. Quien no hace nada no pasa de las primeras zonas. Son cuentas de partidas simuladas.

## Objetos

Hay arma, armadura, botas y amuleto, con cinco rarezas. Suelta algo el 12 % de los enemigos corrientes, y siempre un jefe. El héroe se pone lo mejor y deshace el resto. La forja gasta sola el oro y el hierro en mejorar.

- **Armas.** Una por zona de talentos, y puede salir cualquiera: la mitad, de las zonas que conoce, y la otra mitad, de todas. Las de metal (`metal` en cada zona) las hace la forja, y las demás, el taller. Con dos zonas a nivel 5 aparecen híbridas, un 15 % mejores.
- **La primera.** Se empieza con la más básica de la clase (`Engine.arm`). Quien no tenga ninguna de su clase, también al cambiar de una a otra, la recibe.
- **Ropa.** Se guarda la mejor armadura y las mejores botas de cada peso. En *Héroe* se ven al tocar las puestas, con la vida, la defensa y la esquiva que darían, y se puede pedir que lleve siempre una (`keeps`). Otra mejor del mismo peso ocupa su sitio, y el poblado y el botín la tienen en cuenta.
- **Sin identificar.** El 40 % del botín. El héroe lo estudia solo: al principio, 8 horas uno común y 6 días uno legendario. Los libros, la práctica y la Inteligencia lo aceleran. También se puede poner sin mirar.
- **Benditos y malditos.** El 20 % de los no identificados es bendito, un 15 % mejor. El 15 %, maldito, un 30 % peor.
- **Maldiciones.** Hay seis, cada una con su efecto, y el objeto no se puede quitar. Solo las deshace el altar, en unos 9 días a nivel 1.

### Peso

| Ropa | Protección | Además |
| --- | --- | --- |
| Tela | −13 % | Esquiva más, los hechizos cuestan menos y gasta menos energía |
| Cuero | Normal | Esquiva un poco más |
| Metal | +14 % | Esquiva menos, los hechizos cuestan más y gasta más energía |

Las armas ligeras dan tres golpes cada dos turnos, con más críticos. Las medias, uno por turno. Las pesadas, dos cada tres, más fuertes, y atraviesan parte de la defensa. Cualquier clase puede llevar cualquier ropa.

### Afinidad con las armas

El héroe puede usar cualquier arma. Lo bien que la maneja sale de sus stats y no de su clase. Se comparan las stats del arma con el nivel del héroe. Si el arma usa dos, cuentan dos partes de la principal y una de la segunda.

| Stats del arma | Su golpe |
| --- | --- |
| Menos de la mitad del nivel | −15 % |
| Desde la mitad | Normal |
| Desde 1,25 veces el nivel | +10 % |

De una híbrida cuenta la clase que mejor se le dé. El héroe elige arma contando la afinidad, y en *Héroe* se ve qué falta para el rango siguiente. Los números son `affinityFrom`, `affinityHigh`, `affinityLoss` y `affinityGain`.

### Elegir el arma

De serie es automático: contra cada enemigo usa la que más conviene. En *Héroe*, al tocar un arma se puede pedir que la lleve siempre (`Engine.wield`). Con una maldita pegada no se puede cambiar hasta que el altar la deshaga. El héroe se dibuja con el arma que lleva, también si es de otra clase.

### A dos manos

La gran hacha, el arco, el bastón, el cayado, las dagas gemelas, los puños y las garras ocupan las dos manos (`WeaponKind.twoHands`). Los talentos que van en la otra mano, la daga de vela y el escudo (`isOffhand`), no hacen con ellas lo suyo: a cambio, el arma pega un 10 % más (`twoHandGain`). No se acumula. La daga se ve al cinto y el escudo, a la espalda. Al elegir arma en automático se tiene en cuenta.

## Libros

Cada libro terminado enseña un hechizo o una técnica, a elegir, y ayuda a identificar. Si no se elige, los magos aprenden hechizos y los demás, técnicas.

- **Técnicas.** Tres por clase. Después, cada libro las mejora un 8 %.
- **De dónde salen.** Se elige en Ajustes, en «Lectura»: Hardcover, una etiqueta de Urdimbre o a mano. Todo está apagado al empezar, y la pestaña Libros solo sale con alguna vía activada o con libros ya terminados.
- **A mano.** Título y páginas, un libro cada 3 días como mucho. Se puede borrar, y con él lo que enseñó. El mismo título no cuenta dos veces, tampoco si llega por Hardcover. Con los libros a mano o con Hardcover, las páginas de las etiquetas no forman libros sin título.
- **Hechizos.** Doce, en este orden: Ascua, Aliento, Velo, Desgana, Centella, Savia, Muralla de aire, Mal de ojo, Cometa, Manantial, Eclipse, Nombre verdadero. Después, cada libro da uno propio, «Eco de» y su título. Se llevan de 2 a 5 a la vez.

## Widgets

Cinco, para la pantalla de inicio. Cada uno enseña una sola frase a la vez.

| Widget | Qué enseña |
| --- | --- |
| El héroe | Su dibujo, lo ganado hoy y los últimos 7 días en barras: un color por hábito (pasos, ejercicio, carrera, calma y lectura), el mismo que en su icono. Una estrella señala los días en que subió de nivel, cayó un jefe o aprendió de un libro. Más alto, también las últimas 4 semanas |
| Hoy puedes | Los hábitos de hoy en iconos, y una frase con el reto más cercano. Si hace de 4 a 14 días que no se hace algo que antes sí, propone eso, salvo que falte menos de un 20 % para un reto |
| Bien hecho | Una frase que cambia cada 4 horas: si la última semana mejora a las de antes, o lo conseguido hoy. Si no hay nada de eso, lo que se lleva hecho desde el principio. Nunca dice que se ha ido a peor |
| El grande | El héroe con lo de hoy, los iconos y la frase de «Bien hecho» |
| El día | «El héroe» con sus barras y «Hoy puedes», en uno. Más alto, también las últimas 4 semanas |

En las barras, un hábito llena su parte con 15.000 pasos, 40 minutos o 40 páginas. El sueño no sale, porque no se gana: da vida. En tinta electrónica no hay colores, y cada hábito parte sus bloques en un número distinto de trozos.

## El poblado

Crece con las tareas de Urdimbre o, si no está conectada, con el movimiento. Cada nivel de un edificio cuesta 8 por el nivel siguiente, y el máximo es 10. Si no se elige qué construir, decide el juego.

| Edificio | Desde la etapa | Ayuda al héroe | Quién trabaja |
| --- | --- | --- | --- |
| Huerto | el principio | Da provisiones | Granjero. Cultiva grano, lino y hierbas. |
| Forja | el principio | Abarata la forja | Herrero. Hace armaduras, botas y armas de metal. |
| Posada | el principio | Acorta el descanso tras perder | Cocinero. Con pescado y grano prepara provisiones. |
| Botica | el principio | Mejora la curación | Alquimista. Con hierbas hace pociones para cuando queda poca vida. |
| Ermita | el principio | Más vida | Nadie |
| Atalaya | el principio | Más ataque | Nadie |
| Altar | el principio | Deshace maldiciones | Nadie |
| Aserradero | 5 | Solo el trabajo | Leñador. Trae madera. |
| Mina | 10 | Solo el trabajo | Minero. Saca mineral. |
| Establo | 16 | Solo el trabajo | Ganadero. Da pieles y plumas. |
| Sastrería | 22 | Solo el trabajo | Sastre. Con lino hace armaduras y botas de tela. |
| Peletería | 28 | Solo el trabajo | Peletero. Con pieles hace armaduras y botas de cuero. |
| Taller | 34 | Solo el trabajo | Artesano. Hace las armas que no son de metal. Con él trabajando no se acaban las flechas especiales, y cada mejora, hasta 10, da un 2 % más de daño a los arcos. |
| Embarcadero | 42 | Solo el trabajo | Pescador. Trae pescado. |

- **Vecinos.** Uno por profesión. Llegan rara vez, y solo si hay un edificio construido y vacío. Se colocan solos o se eligen. En su oficio aprenden un 50 % más deprisa.
- **Trabajo.** El huerto y los vecinos trabajan según lo que hiciste el día antes, y con medio día de movimiento o de tareas ya rinden todo. Si te paras, paran. Recogen materiales y fabrican primero lo que mejora al héroe. Lo que sobra se vende.
- **Provisiones.** Cada una da 10 de energía, y se comen antes de acampar.
- **Oficios.** Ocho, que suben con las etiquetas de Urdimbre: meditación, lectura, música, cocina, idiomas, dibujo, manualidades y estudio. Se asignan solas por el nombre, en español o en inglés (`hints` en `content.json`), y se cambian en Poblado. Cada vez que se completa algo de meditación son 10 minutos y, de lectura, 10 páginas, ajustables de 5 a 60. El de Meditación sube igual con cualquier forma de meditar: un paso por cada 10 minutos de los que cuentan ese día.
- **El valle.** Cada edificio tiene un sitio fijo. Lo no descubierto se ve como monte o bosque. Hay una casa por vecino, y un edificio gana flores desde el nivel 4 y bandera desde el 8. Al tocarlo sale su ficha, y también desde una lista.
- **Encargos.** Qué hacer primero en cada edificio (`orders` en `content.json`). El primero de la lista es lo de siempre. Cambian en qué se trabaja, nunca cuánto. La ficha explica cada uno al tocarlo y avisa si aún falta quien use el material, quien lo traiga o si al héroe no le sirve (`Trades.lacks` y `Trades.unfit`). Con el altar de una en una, la peor maldición va el doble de rápido y las demás esperan: con dos se tarda lo mismo de media, con más, algo más. `BalanceTest` comprueba que la historia dura lo mismo con encargos que sin ellos.
- **Secretos.** Los edificios con `secret` en `content.json` no se nombran en el juego, ni aquí, hasta descubrirlos. Hasta entonces no salen sus encargos ni sus materiales (`needs`), las fichas callan lo que los nombra (`later`), no cuentan entre los edificios por descubrir y no llega nadie de su profesión. Un edificio con un solo encargo no da a elegir.
- **Obras.** El edificio en marcha lleva andamios, y el que se termina los conserva hasta el día siguiente. Es solo aspecto: ya ayuda desde el momento.

### Tareas

Si queda una esencial sin hacer, el poblado no crece ese día. En Poblado se puede encender un margen de error, de 1 a 50 %: lo que puede faltar se redondea hacia arriba, así que con un 10 % y 6 esenciales basta con 5. Siempre hay que hacer al menos la mitad y, si solo hay una, esa. Lo que falte no suma. Los días de descanso no exigen nada y lo hecho suma, también para los retos de tareas. Lo que un descanso deja en pausa no cuenta en el total. El valor de cada nivel se cambia en Poblado.

**Desmarcar** una tarea devuelve lo que dio: poblado, stat, oficio, páginas, hábito del día y los retos que cumplía, con su oro y su hierro. El oro y el hierro nunca bajan de cero, y si ya se han gastado, no se deben. Los combates ganados no se deshacen, y lo que midió otra app se queda. Una etiqueta que deja de compartirse o un fallo de conexión no quitan nada. Al marcarla otra vez vuelve todo, una sola vez.

### Meditar en el juego

En *Camino*, junto a la hoguera: de 5 a 60 minutos con un deslizador de ocho paradas, o tiempo libre, hasta dos horas. Recuerda la última elección, y avisa si se pasa de lo que cuenta al día. Suena un cuenco al empezar y al acabar, también con la pantalla apagada (`calm/`). Si se corta, cuenta lo hecho desde el primer minuto, aunque Android cierre el juego a la mitad.

Si se quiere, un corro de doce llamas guía la respiración: se encienden una a una en los cuatro segundos de tomar aire y se apagan en los seis de soltarlo. Las puntas del fuego cambian con ellas: del color de la vida al inspirar y del recurso de la clase al espirar. Debajo va la cuenta atrás. En tinta electrónica o sin animaciones quedan la palabra y el número. El teléfono puede vibrar en cada cambio, un toque al inspirar y dos al espirar, también con la pantalla apagada. Viene apagado.

Vale lo mismo que meditar con otra app o con una etiqueta. Los ratos distintos se suman, los que se pisan cuentan una vez, y entre lo medido y las etiquetas vale lo que más minutos tenga ese día.

## La historia y la crónica

Los caminos se han cerrado y nadie recuerda por qué. Cada zona cuenta un trozo. La crónica guarda para siempre la historia, los jefes vencidos y a quienes se unen por el camino o llegan al poblado . Se lee en tres partes (`Event.page`), siempre con lo más nuevo arriba:

- **Historia**: lo que cuenta cada zona, entera.
- **Evolución**: niveles, stats, talentos, hechizos, equipo, retos y poblado. Los niveles, los talentos, los hechizos y el equipo nuevo tampoco se borran (`Event.isMilestone`).
- **Camino**: combates, trampas, secretos, mazmorra y acampadas.

De lo que se borra quedan los últimos 150 sucesos de Evolución, los últimos 150 de Camino y 120 combates. Cada parte olvida solo lo suyo.

## Evolución

En Héroe, *Evolución* enseña una semana, un mes o todo el viaje (`Evolution.kt`): el nivel en escalones, cuánto ha subido cada stat entrenando y los días que se ha hecho lo que la sube, y los hitos con su fecha. Lo entrenado sale de lo que se ganó cada día, así que un dato que llega tarde cuenta en su fecha. Los puntos de nivel no entran en esas barras.
