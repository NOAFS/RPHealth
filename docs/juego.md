# El juego

Un héroe recorre un camino, pelea y mejora sin que nadie toque nada. Lo que haces en tu día decide cuánto avanza. Todas las gestiones son opcionales.

Los números son los de la 0.27.1 y salen de [`content.json`](../core/src/main/resources/content.json).

## Tu día en el juego

| Lo que haces | Lo que da | Cuentas |
| --- | --- | --- |
| Caminar | Energía para combatir | 1 por cada 100 pasos, hasta 15.000. Sin andar solo hay 9 al día, y se acumula la de tres días |
| Dormir | La vida del héroe ese día | 4 h, 50 %; 5 h, 65 %; 6 h, 80 %; 7 h 30, 100 %. Sin dato, 50 %, o lo que se elija en Ajustes |
| El ejercicio que elijas | Fuerza | 2,5 puntos por minuto, hasta 90 minutos al día |
| Correr | Agilidad | 2,5 puntos por minuto, hasta 90 minutos |
| Meditar | Inteligencia | 4 puntos por minuto, hasta 45 minutos |
| Terminar un libro | Un hechizo o una técnica | Con Hardcover, apuntándolo a mano, o 300 páginas apuntadas en Urdimbre |
| Cumplir tareas | El poblado crece | Esenciales 6, importantes 3, opcionales 1 al día |

- Las stats nunca bajan, y cada nivel cuesta más que el anterior: 20 · nivel^1,5 puntos.
- Al empezar una partida cuentan los siete días anteriores.
- Hasta que llega el sueño de hoy vale el de anoche.
- Sin energía, el héroe acampa. No pierde nada.

## El héroe

La clase decide el aspecto y por dónde se empieza. Cambiarla no pierde nada.

| Clase | Stats | Estilo | Recurso | Habilidad | Ropa suya | Arma |
| --- | --- | --- | --- | --- | --- | --- |
| Bárbaro | Fuerza | cuerpo a cuerpo | Furia | Golpe brutal | metal | pesada |
| Duelista | Fuerza y Agilidad | cuerpo a cuerpo | Resistencia | Estocada | cuero | pesada |
| Paladín | Fuerza e Inteligencia | cuerpo a cuerpo | Fe | Escudo de luz | metal | media |
| Arquero | Agilidad y Fuerza | distancia | Concentración | Tiro certero | cuero | pesada |
| Pícaro | Agilidad | cuerpo a cuerpo | Concentración | Puñalada | cuero | ligera |
| Monje | Agilidad e Inteligencia | cuerpo a cuerpo | Espíritu | Palma serena | tela | media |
| Umbrío | Inteligencia y Fuerza | magia | Maná | Toque gélido | tela | media |
| Druida | Inteligencia y Agilidad | magia | Espíritu | Brote | cuero | ligera |
| Arcanista | Inteligencia | magia | Maná | Proyectil arcano | tela | ligera |

- **Experiencia.** Sale solo de los combates: 10 más 0,2 por etapa, y el triple con un jefe. Cada nivel da un punto, que va a la stat de la clase si no se reparte.
- **Daño.** Las clases puras pegan con su stat. Las mixtas, con dos partes de la principal y una de la segunda, por 1,2.
- **Para todos.** La Fuerza da algo de defensa. La Agilidad, críticos, esquiva y percepción. La Inteligencia, curación y velocidad al identificar.
- **Estilos.** Cuerpo a cuerpo gana a distancia, distancia a magia y magia a cuerpo a cuerpo: un 15 % más o menos de daño.
- **Recurso.** Se llena durante el combate y paga la habilidad. Nadie lanza sin tener bastante. Los que usan maná lanzan también con él los hechizos de los libros; a los demás no les gastan nada.
- **Posturas.** Equilibrada; prudente, con un 20 % más de defensa y un 12 % menos de ataque; audaz, con un 15 % más de ataque y un 20 % menos de defensa.

### Cómo pelea cada clase

Cada clase tiene combates buenos y malos, y se equilibra el conjunto del camino. Está en `fighting`, en `content.json`.

| Clase | Ataque | Vida | Turnos sin que le toque un enemigo normal | Golpes de un jefe |
| --- | --- | --- | --- | --- |
| Bárbaro | −5 % | — | — | −20 % |
| Duelista | — | — | — | −15 % |
| Paladín | −17 % | — | — | −30 % |
| Arquero | +12 % | −35 % | 2 | — |
| Pícaro | +25 % | −35 % | 2 | — |
| Monje | — | — | — | −15 % |
| Umbrío | +10 % | −35 % | 2 | — |
| Druida | −3 % | — | — | −10 % |
| Arcanista | +30 % | −64 % | 3 | — |

Un jefe llega en el primer turno. El talento *A distancia* retrasa un turno más a cualquiera. Medido con 24 historias completas por clase y una vida de 8.000 pasos: duran de 163 a 183 días. El Arcanista gana el 95 % de los combates normales y el 1 % de los intentos contra jefes; el Paladín, el 64 % y el 12 %.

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

Aprender no tiene límite. Al combate se llevan 3 talentos, uno más cada 8 niveles del héroe, hasta 14. Al completar una zona, el héroe sigue por otra, primero las que usan las stats de su clase. Desde el nivel 10, la zona sigue mejorando cada vez más despacio, sin tope.

### El Umbrío

A veces levanta a los que vence (35 %), y a los jefes, siempre. Un jefe levantado es un capitán con otro nombre. Todos pelean a la vez, y cuantos más son, más fuerte es su golpe.

## El camino

Dieciséis zonas de diez etapas: 160 en total. La décima es el jefe, y hay un punto de control cada cinco. Al terminar, el camino vuelve a empezar, más difícil.

| Etapas | Zona | Jefe | Como capitán | Familiar |
| --- | --- | --- | --- | --- |
| 1 a 10 | La Linde | El Tocón Viejo | Raigambre | Erizo Púas |
| 11 a 20 | Molinos Quietos | La Molinera Hueca | Tolva | Lechuza Nana |
| 21 a 30 | Robledal Hondo | El Roble que Escucha | Cinta Roja | Ardilla Trueno |
| 31 a 40 | La Turbera | La Madre del Cieno | Ciénaga | Sapo Doblón |
| 41 a 50 | Las Salinas | La Marea que se Fue | Salobre | Cangrejo Remiendo |
| 51 a 60 | Cantera Rota | El Último Cantero | Buril | Topo Candil |
| 61 a 70 | Valle de las Campanas | El Campanero Sordo | Tañido | Gato Vísperas |
| 71 a 80 | Pinar Ceniciento | El Rescoldo | Pavesa | Zorro Brasa |
| 81 a 90 | El Acueducto | La Fontanera del Cielo | Sillar |  |
| 91 a 100 | Puerto Alto | La Dama del Puerto | Cellisca |  |
| 101 a 110 | Lago del Revés | Quien Camina Debajo | Remanso |  |
| 111 a 120 | Los Telares | La Tejedora de Atajos | Hebra |  |
| 121 a 130 | Ciudad sin Puertas | El Portero | Aldaba |  |
| 131 a 140 | Biblioteca Hundida | El Índice | Colofón | Corneja Tinta |
| 141 a 150 | Mar de Niebla | El Faro Apagado | Bruma |  |
| 151 a 160 | El Confín | El Olvido | Nadie |  |

- Hay un combate cada 10 minutos, y cada uno gasta 3 de energía. Entre dos peleas recupera un cuarto de la vida.
- Esa recuperación se ve (`Playback`, en `ui/Battle.kt`): poción antes de pelear, barras que suben poco a poco y auras. La del recurso sube antes de actuar y baja al lanzar (`Turn.ready` y `Turn.left`). Solo es dibujo: los números se deciden en `Engine.kt`. La animación espera a que la partida esté al día y a que acabe la anterior.
- Al perder, descansa dos horas y vuelve al último punto de control.
- Los enemigos no se ablandan con el tiempo: si te paras, el héroe se para. Lo ganado no se pierde. Tras dos días sin llegar más lejos, *Camino* dice qué le ayudaría más: andar, hacer ejercicio, correr, meditar o dormir.
- **Trampas y secretos.** Tras el 5 % de las victorias hay una trampa y tras el 4 %, un secreto. Verlos depende de la percepción.
- **La Sima.** Desde el primer jefe, una bajada automática al día, de hasta 25 pisos, con un objeto cada cinco.
- **Retos.** Tres al día, que se cobran solos, y uno siempre de pasos (`missions` en `content.json`, `Missions.kt`). Se eligen al empezar el día según las últimas cuatro semanas: solo de lo hecho en los últimos 7 días, y en la cantidad habitual o, una de cada tres veces, la siguiente. Lo que lleva de 8 a 28 días sin hacerse vuelve con un reto pequeño. Los tres días seguidos solo salen si hoy se pueden acabar, y los de tareas, si hay tareas de esas. Si falta alguno, se completa con dormir 7 horas o 10 minutos de ejercicio.
- **Aliados.** Se unen al llegar a una etapa: Lía, la molinera (12), Bruno, el caminero (26), Nela, la cantera (46), Íker, el pregonero (66), Sabela, la arquera (86), Tomás, el del faro (106), Olmo, el campanero (124), Vera, la bibliotecaria (142). Va uno cada vez, y también un familiar.

La historia dura de 3 a 4 meses para quien se mueve mucho, de 5 a 6 con unos 8.000 pasos al día y algo de deporte, y de 12 a 14 con 3.000 y sin deporte. Quien no hace nada no pasa de las primeras zonas. Son cuentas de partidas simuladas.

## Objetos

Hay arma, armadura, botas y amuleto, con cinco rarezas. Suelta algo el 12 % de los enemigos corrientes, y siempre un jefe. El héroe se pone lo mejor y deshace el resto. La forja gasta sola el oro y el hierro en mejorar.

- **Armas.** Una por zona de talentos, limitada por el nivel de esa zona. Con dos zonas a nivel 5 aparecen híbridas, un 15 % mejores.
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
| Forja | el principio | Abarata la forja | Herrero. Hace armaduras y botas de metal, espadas, hachas y dagas. |
| Posada | el principio | Acorta el descanso tras perder | Cocinero. Con pescado y grano prepara provisiones. |
| Botica | el principio | Mejora la curación | Alquimista. Con hierbas hace pociones, que el héroe bebe cuando va malherido. |
| Ermita | el principio | Más vida | Nadie |
| Atalaya | el principio | Más ataque | Nadie |
| Altar | el principio | Deshace maldiciones | Nadie |
| Aserradero | 5 | Solo el trabajo | Leñador. Trae madera. |
| Mina | 10 | Solo el trabajo | Minero. Saca mineral y, desde el principio aunque no se vea, alguna gema. |
| Establo | 16 | Solo el trabajo | Ganadero. Da pieles y plumas. |
| Sastrería | 22 | Solo el trabajo | Sastre. Con lino hace armaduras y botas de tela. |
| Peletería | 28 | Solo el trabajo | Peletero. Con pieles hace armaduras y botas de cuero. |
| Flechería | 34 | Solo el trabajo | Flechero. Talla arcos, bastones y varitas. Sus flechas hacen que los arcos peguen más. |
| Embarcadero | 42 | Solo el trabajo | Pescador. Trae pescado. |
| Joyería | 95 | Solo el trabajo | Joyero. Con gemas hace amuletos. |
| Torre de encantar | 115 | Solo el trabajo | Encantador. Con gemas y hierbas encanta el equipo. El encanto es del hueco: no se pierde al cambiar de objeto. |

- **Vecinos.** Trece, uno por profesión. Llegan rara vez, y solo si hay un edificio construido y vacío. Se colocan solos o se eligen. En su oficio aprenden un 50 % más deprisa.
- **Trabajo.** El huerto y los vecinos trabajan según lo que hiciste el día antes, y con medio día de movimiento o de tareas ya rinden todo. Si te paras, paran. Recogen materiales y fabrican primero lo que mejora al héroe. Lo que sobra se vende.
- **Provisiones.** Cada una da 10 de energía, y se comen antes de acampar.
- **Oficios.** Ocho, que suben con las etiquetas de Urdimbre: meditación, lectura, música, cocina, idiomas, dibujo, manualidades y estudio. Se asignan solas por el nombre, en español o en inglés (`hints` en `content.json`), y se cambian en Poblado. Cada vez que se completa algo de meditación son 10 minutos y, de lectura, 10 páginas, ajustables de 5 a 60.
- **El valle.** Cada edificio tiene un sitio fijo. Lo no descubierto se ve como monte o bosque. Hay una casa por vecino, y un edificio gana flores desde el nivel 4 y bandera desde el 8. Al tocarlo sale su ficha, y también desde una lista.
- **Encargos.** Qué hacer primero en cada edificio (`orders` en `content.json`). El primero de la lista es lo de siempre. Cambian en qué se trabaja, nunca cuánto. La ficha explica cada uno al tocarlo y avisa si aún falta quien use el material, quien lo traiga o si al héroe no le sirve (`Trades.lacks` y `Trades.unfit`). Con el altar de una en una, la peor maldición va el doble de rápido y las demás esperan: con dos se tarda lo mismo de media, con más, algo más. `BalanceTest` comprueba que la historia dura lo mismo con encargos que sin ellos.
- **Secretos.** La joyería y la torre (`secret` en `content.json`) no se nombran en el juego hasta descubrirlas. Hasta entonces no salen sus encargos ni las gemas (`needs`), las fichas callan lo que las nombra (`later`), no cuentan entre los edificios por descubrir y no llega nadie de su profesión. La mina guarda gemas desde el principio, así que al descubrir la joyería ya hay algunas. Un edificio con un solo encargo no da a elegir.
- **Obras.** El edificio en marcha lleva andamios, y el que se termina los conserva hasta el día siguiente. Es solo aspecto: ya ayuda desde el momento.

### Tareas

Si queda una esencial sin hacer, el poblado no crece ese día. En Poblado se puede encender un margen de error, de 1 a 50 %: lo que puede faltar se redondea hacia arriba, así que con un 10 % y 6 esenciales basta con 5. Siempre hay que hacer al menos la mitad y, si solo hay una, esa. Lo que falte no suma. Los días de descanso no exigen nada y lo hecho suma, también para los retos de tareas. Lo que un descanso deja en pausa no cuenta en el total. El valor de cada nivel se cambia en Poblado.

## La historia y la crónica

Los caminos se han cerrado y nadie recuerda por qué. Cada zona cuenta un trozo. La crónica guarda los últimos 150 sucesos y 120 combates.
