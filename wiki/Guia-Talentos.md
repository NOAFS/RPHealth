🇬🇧 [Read in English](Guide-Talents.md)

# Talentos

Un solo mapa para todos, con nueve zonas de diez talentos. No hay clases cerradas: cualquier héroe puede aprenderlo todo.

<img src="../docs/img/es/talents.png" alt="La pestaña Talentos" width="300">

- **Entrenar.** El héroe entrena una zona cada vez. Cada victoria la sube, y cada nivel enseña un talento hasta saber los diez.
- **Tu hábito del día.** Cada zona aprende el doble de rápido los días que haces lo suyo. Los demás días sigue subiendo, a la mitad.

  | Zonas | Lo que piden ese día |
  | --- | --- |
  | Bárbaro, Duelista, Paladín | 20 minutos de ejercicio |
  | Arquero, Pícaro, Monje | 20 minutos corriendo |
  | Umbrío, Druida, Arcanista | 10 minutos de meditación |

  Varias sesiones del mismo día se suman. Da igual la hora: las victorias que el héroe ya llevaba ese día pasan a valer el doble. Si los datos de tu reloj llegan al día siguiente, también. Lo verás en la *Crónica*: «Has corrido 25 minutos. Alba siente tu impulso y repasa los combates de hoy: ahora entiende mejor el arte del Arquero.»
- **Cambiar de zona** es gratis, cuando quieras. Lo aprendido se queda y la zona nueva empieza de cero: su primer talento se gana con unas 10 victorias allí si ese día cumples su hábito, o 20 si no. Solo el de la zona con la que empieza tu héroe viene sabido.
- **Llevar.** Aprender no tiene límite, pero al combate van solo algunos: 3 al principio y uno más cada 8 niveles del héroe, hasta 14.
- **Se ven.** Algunos cambian el aspecto del héroe, sea de la clase que sea: un yelmo, una capa, un escudo, un halcón... Si dos van en el mismo sitio se ve el último que pones, y los dos funcionan.
- **Sirven a cualquiera.** Los que hablan de una barra o de un golpe de su clase tienen también efecto en las demás, y su texto dice cuál.
- **Meta.** Marca un talento y el héroe irá hacia él.
- **Mezclas.** El héroe elige solo los que mejor le van, o guardas tus propias combinaciones y cambias entre ellas.
- **Sin tope.** Desde el nivel 10 la zona sigue subiendo y refuerza sus talentos, cada vez un poco menos. Al completar una zona, el héroe pasa a otra, primero las que usan las stats de su clase.

Cada zona tiene también sus armas, y lo fuertes que son depende del nivel de la zona. Mira [Objetos](Guia-Objetos.md).

## Reiniciar una zona

Si no te gusta lo que el héroe eligió solo, puedes corregirlo en *Talentos*, en la ficha de cada zona.

- **Cuándo.** Mientras acampa o se repone de una derrota. Cada nivel del héroe da un reinicio, y se guardan dos como mucho.
- **Elegir de nuevo.** La zona olvida sus talentos y conserva lo ganado. Eliges otros, siguiendo las líneas del mapa, y los que no elijas los completa el héroe.
- **Pasar lo ganado a otra zona.** Vale entero si las dos tienen la misma stat principal, la mitad si la stat principal de la primera es la segunda de la otra, y si no, no se puede. Lo que no pases se queda.
- **El primer talento de cada zona hay que ganarlo allí.** Hasta entonces no se le puede pasar nada, y la zona de la que sacas siempre conserva su primer nivel.

Con la versión 0.28 los talentos cambiaron. En partidas de antes, cada zona se puede repartir de nuevo una vez, en cualquier momento y sin gastar reinicios.

Nada cambia hasta que pulsas *Reiniciar*. Si la zona baja de nivel, también baja hasta qué arma suya sabe usar.

## Todos los talentos

Los que llevan 👁 se ven en el héroe.

### Bárbaro

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Pura rabia** | Pega hasta un 30 % más cuanto menos vida le queda. | — |
| **Yelmo de cuernos** 👁 | Empieza cada combate con un 25 % de la barra lleno. Ataque +3 %. | Pura rabia |
| **Pellejo duro** | Vida +8 %. | Pura rabia |
| **Cicatrices** 👁 | Cada golpe fuerte que recibe le endurece: un 2,5 % menos de daño hasta el final del combate, y se suma hasta cinco veces. | Pura rabia |
| **Golpe de maza** | El Golpe brutal atraviesa un 50 % de la defensa. En otra clase, su habilidad. Ataque +4 %. | Yelmo de cuernos |
| **Sangre caliente** | El Golpe brutal le cura un 3 % de la vida. En otra clase, su habilidad. | Pellejo duro |
| **Rabia ciega** | Ataque +10 %, defensa −5 %. | Cicatrices |
| **Piel de oso** 👁 | El primer golpe de un jefe le hace un 50 % menos. Vida +3 %. | Golpe de maza o Sangre caliente |
| **Último en pie** | Cada turno que pasa pega un 1,5 % más, hasta diez turnos. | Sangre caliente o Rabia ciega |
| **Terremoto** | Con la Furia al máximo, el Golpe brutal hace perder el turno al enemigo. En otra clase, lo hace su primera habilidad de cada combate. | Piel de oso o Último en pie |

### Duelista

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Reparo** | Desvía un 10 % de los golpes y contesta. El Duelista hace así más reparos perfectos. | — |
| **Daga de vela** 👁 | Otro 4 % de reparos, y cada respuesta suma una puñalada del 35 % de su ataque. | Reparo |
| **Capa** 👁 | Una vez por combate le echa la capa a la cara al enemigo, que falla un golpe fuerte. Esquiva +10 %. | Reparo |
| **Atajo** | Tras la estocada, el enemigo pega un 25 % menos en su turno. En otra clase, tras su habilidad. | Reparo |
| **Ganar los grados al perfil** | Pelea de lado y recibe un 7 % menos de daño. | Daga de vela |
| **Estrechar** | Pega un 14 % más al enemigo que ha perdido media vida. | Capa |
| **Línea en cruz** | La estocada atraviesa otro 50 % de la defensa. En otra clase, su habilidad. Ataque +4 %. | Atajo |
| **Causa sujeta** | El ataque que sigue a un golpe desviado o esquivado pega un 35 % más. Defensa +4 %. | Ganar los grados al perfil o Estrechar |
| **Guarnición de lazo** 👁 | Críticos +50 %, ataque +4 %. | Estrechar o Línea en cruz |
| **Medio de proporción** | Después de gastar su barra conserva un 25 % de lo gastado. Ataque +5 %. | Causa sujeta o Guarnición de lazo |

### Paladín

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Fervor** | Se cura un 12 % del daño que hace. | — |
| **Escudo alto** 👁 | Defensa +18 %. | Fervor |
| **Vela de armas** | Empieza con un 20 % de la barra lleno y recibe un 20 % menos de daño los dos primeros turnos. | Fervor |
| **Juramento** | La primera vez que baja de media vida, gana un 70 % de la barra. Vida +3 %. | Fervor |
| **Muralla** | Los jefes le hacen un 7 % menos de daño. Defensa +8 %. | Escudo alto |
| **Manos de luz** | Luz divina cura otro 4 % de la vida. En otra clase, su habilidad. | Vela de armas |
| **Martillo de luz** | Cada tercer golpe suma un destello del 25 % de su ataque que ignora la defensa. | Juramento |
| **Estandarte** 👁 | Quien le acompaña pega un 50 % más. Ataque +7 %. | Muralla o Manos de luz |
| **Castigo** | Lo que lanza gastando su barra pega un 25 % más. | Manos de luz o Martillo de luz |
| **Halo** 👁 | Después de Luz divina, el siguiente golpe no le hace nada. En otra clase, solo tras su primera habilidad de cada combate. | Estandarte o Castigo |

### Arquero

| Talento | Efecto | Pide |
| --- | --- | --- |
| **A distancia** | El enemigo tarda un turno más en llegar a tocarle, también si es un jefe. | — |
| **Carcaj grande** 👁 | Lleva 2 flechas más. En otra clase, su barra se llena un 20 % más deprisa. Ataque +4 %. | A distancia |
| **Pulso firme** | Cada crítico le devuelve un 8 % de la barra, además de la flecha. Críticos +50 %. | A distancia |
| **Paso atrás** | Cuando le golpean se aparta: esquiva un 12 % más el golpe siguiente. | A distancia |
| **Recarga al vuelo** | El turno en que recarga esquiva un 25 % más. En otra clase, cuando usa su habilidad. Esquiva +30 %. | Carcaj grande |
| **Punta de brea** | El fuego quema un turno más y un 10 % más de su ataque. En otra clase, su habilidad quema. | Pulso firme |
| **Punta de acero** | La flecha perforante rompe otro 30 % de la armadura. En otra clase, lo hace su habilidad. Ataque +4 %. | Paso atrás |
| **Halcón** 👁 | Un halcón ataca con él cada tres turnos: un golpe del 40 % de su ataque. | Recarga al vuelo o Punta de brea |
| **Capucha verde** 👁 | El primer ataque de cada combate es siempre un crítico. Esquiva +15 %. | Punta de brea o Punta de acero |
| **Lluvia de flechas** | La última flecha del carcaj sale por tres: las dos de más hacen un 50 % del daño. En otra clase, uno de cada seis ataques. | Halcón o Capucha verde |

### Pícaro

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Emboscada** | El primer golpe de cada combate hace el doble de daño. | — |
| **Filo fino** | Críticos +80 %. | Emboscada |
| **Pies de gato** | Esquiva +60 %. | Emboscada |
| **Dedos largos** | Una vez por combate le roba un 5 % de fuerza al enemigo: uno pega menos y el otro más. | Emboscada |
| **Punto débil** | Cada crítico llena un 40 % de la barra: dos puntos de Combo. | Filo fino |
| **Niebla** | Cada golpe que esquiva llena un 20 % de la barra: un punto de Combo. Esquiva +40 %. | Pies de gato |
| **Dagas envenenadas** 👁 | Sus golpes envenenan: cada uno, un 1,8 % de su ataque por turno, hasta cinco. | Dedos largos |
| **Máscara** 👁 | Empieza cada combate con un 40 % de la barra lleno: dos puntos de Combo. Críticos +10 %. | Punto débil o Niebla |
| **Cinturón de cuchillos** 👁 | Mientras el enemigo se acerca le lanza un cuchillo cada turno: un golpe del 40 % de su ataque. | Niebla o Dagas envenenadas |
| **Mil cortes** | Al gastar los cinco puntos de Combo recupera dos. En otra clase, después de cada habilidad da dos cortes rápidos del 14 % de su ataque. | Máscara o Cinturón de cuchillos |

### Monje

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Segundo aliento** | Una vez por combate, casi sin vida, recupera un 20 %. | — |
| **Campana de oro** 👁 | Una vez por combate, un golpe que le dejaría por debajo de media vida no le hace nada. | Segundo aliento |
| **Brazo de hierro** 👁 | Para un 15 % de los golpes con los antebrazos y recibe la mitad. | Segundo aliento |
| **Cuerpo ligero** 👁 | Cada golpe que esquiva llena un 15 % de la barra. Esquiva +40 %. | Segundo aliento |
| **Palma de hierro** | El Tigre atraviesa un 40 % de la defensa. En otra clase, su habilidad. Ataque +3 %. | Campana de oro |
| **Garra de águila** | Tras la Grulla, el enemigo pega un 25 % menos en su turno. En otra clase, tras su habilidad. | Brazo de hierro |
| **Correr sobre el agua** | Abre cada combate con otro golpe, del 70 % de su ataque. | Cuerpo ligero |
| **Arte del luohan** | El Leopardo golpea una vez más, y la Serpiente cura otro 2 %. En otra clase, su habilidad hace las dos cosas. | Palma de hierro o Garra de águila |
| **Un dedo de chan** | Cada cinco turnos, un toque del 60 % de su ataque que ignora toda la defensa. | Garra de águila o Correr sobre el agua |
| **Mano del dragón dorado** | Lo que lanza gastando su barra pega un 20 % más, y su habilidad cura otro 3 % de la vida. | Arte del luohan o Un dedo de chan |

### Umbrío

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Séquito** | Levanta a los que vence y pelean a su lado: un golpe extra del 10 % cada turno, que crece con cada uno. Los jefes son sus capitanes. | — |
| **Frío** | El Toque gélido hace que el enemigo pegue un 20 % menos en su turno. En otra clase, su habilidad. | Séquito |
| **Cosecha de almas** | Cada victoria le da un alma, hasta cinco, y cada una le hace pegar un 1,6 % más. Las pierde si cae. | Séquito |
| **Susurros** | Lo que lanza gastando su barra pega un 20 % más. | Séquito |
| **Mortaja** 👁 | Vida +9 %. | Frío |
| **Fuerza prestada** | Se cura un 30 % de lo que pegan su séquito y su aliado. Vida +3 %. | Cosecha de almas |
| **Maldición** | El enemigo recibe un 1,5 % más de daño cada turno que pasa, hasta diez. | Susurros |
| **Filas prietas** 👁 | Su séquito y su aliado pegan un 50 % más. | Mortaja o Fuerza prestada |
| **Hoja de almas** 👁 | Cada golpe que acierta llena un 7 % de la barra. | Fuerza prestada o Maldición |
| **Nadie se queda atrás** | Una vez por combate, un capitán recibe por él el golpe que le dejaría casi sin vida. | Filas prietas o Hoja de almas |

### Druida

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Cambiaformas** | Pelea siempre con el estilo que gana al enemigo. Con la luna llena puede ser también lobo o lechuza. | — |
| **Piel de lince** 👁 | Quien se transforma pasa un turno más en su otra forma. Vida +7 %. | Cambiaformas |
| **Hoz de oro** 👁 | El Muérdago cura otro 3 % de la vida. En otra clase, su habilidad. | Cambiaformas |
| **Pinturas rituales** 👁 | Empieza cada combate con otro 25 % de la barra lleno. Ataque +3 %. | Cambiaformas |
| **Savia** | Se cura un 1 % de la vida cada turno. | Piel de lince |
| **Raíces hondas** | Las Raíces duran un turno más y el enemigo pega otro 15 % menos. En otra clase, lo hace su habilidad. | Hoz de oro |
| **Colmillo** | Sus zarpazos, y lo que lanza gastando su barra, pegan un 20 % más. | Pinturas rituales |
| **Fuego de solsticio** | La Hoguera quema otro 15 % de su ataque cada turno. En otra clase, quema su habilidad. | Savia o Raíces hondas |
| **Ojos en la noche** | Mientras está en su otra forma esquiva un 20 % más. En otra clase, cuando usa su habilidad. | Raíces hondas o Colmillo |
| **Danza hasta el alba** | Al menguar, la luna conserva parte de su luz. En otra clase, empieza cada combate con un 50 % de la barra que le quedó en el anterior. Vida +4 %, ataque +3 %. | Fuego de solsticio o Ojos en la noche |

### Arcanista

| Talento | Efecto | Pide |
| --- | --- | --- |
| **Chispa** | Cada tres turnos lanza un rayo del 80 % de su ataque que ignora la defensa. | — |
| **Tinta viva** 👁 | Lo que lanza gastando su barra pega un 20 % más. | Chispa |
| **Memoria** | Lo que lanza gasta un 20 % menos de barra. | Chispa |
| **Escudo de papel** 👁 | Las páginas que flotan a su alrededor paran un 40 % del primer golpe. | Chispa |
| **Fuego fatuo** 👁 | Le acompaña una llama que hiere cada turno: un 9 % de su ataque que ignora la defensa. | Tinta viva |
| **Concentración** | Críticos +80 %. | Memoria |
| **Círculo de tiza** | Defensa +18 %. | Escudo de papel |
| **Tormenta** | La Chispa cae dos veces: la segunda, del 45 % de su ataque. | Fuego fatuo o Concentración |
| **Reloj de arena** | Una vez por combate lanza dos hechizos o habilidades en el mismo turno. | Concentración o Círculo de tiza |
| **Gran biblioteca** | Cada libro terminado hace que lo que lanza pegue un 2 % más, hasta veinte libros. Quien no lee cuenta como si llevara cinco. Ataque +8 %. | Tormenta o Reloj de arena |
