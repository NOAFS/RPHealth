🇬🇧 [Read in English](Guide-Connections.md)

# Conexiones

Todo esto es opcional y está apagado hasta que lo actives. Qué se lee exactamente y adónde va está en [Datos y privacidad](Proyecto-Datos-y-privacidad.md).

<img src="../docs/img/es/settings.png" alt="Ajustes" width="300">

## Tareas: Urdimbre

[Urdimbre](https://github.com/NOAFS/gtd-app) es una app libre de tareas para Android. Al conectarla, el poblado crece con las tareas que completas. Las dos apps se hablan dentro del teléfono, con cifrado y sin internet.

| Nivel de la tarea | Da al día | Si queda alguna sin hacer |
| --- | --- | --- |
| Esencial | Hasta 6 | El poblado no crece ese día |
| Importante | Hasta 3 | Da la parte hecha |
| Opcional | Hasta 1 | Da la parte hecha |

Puedes cambiar cuánto da cada nivel, y cuál es imprescindible, en *Poblado*. Si quieres algo de holgura, enciende el margen de error de un nivel imprescindible y pon cuánto puede faltar. Se redondea a tu favor: con un 10 % y 6 tareas, basta con 5. Siempre hay que hacer al menos la mitad y, si solo hay una, esa.

En un día de descanso nada es imprescindible y todo lo que hagas suma. Lo que el descanso deja en pausa no cuenta en el total.

**Para conectar:** en Urdimbre, abre *Ajustes*, *Funciones*, *Conexión con un juego* y *Conectar un juego*. Después, en *Poblado*, pulsa *Conectar con Urdimbre*. Comprueba que las dos apps enseñan el mismo código y acéptalo en ambas.

> La conexión con el juego aún se está añadiendo a Urdimbre. Si no encuentras esa opción, tu versión todavía no la tiene.

### Oficios

Si compartes etiquetas desde Urdimbre, cada una puede alimentar un oficio. El juego lo adivina por su nombre, en español o en inglés, y puedes cambiarlo en *Poblado*. Qué nombres valen y cómo cuenta la de meditar está en [Etiquetas](Guia-Etiquetas.md).

| Oficio |  | Por nivel |
| --- | --- | --- |
| **Meditación** | Calma: sube la inteligencia y acorta el reposo. | reposo −1 % |
| **Lectura** | Cuenta como páginas leídas. Cada 300 valen por un libro, si no conectas tu biblioteca. | — |
| **Música** | Canciones junto al fuego: cura más entre combates. | curación +2 % |
| **Cocina** | Come mejor y gasta menos energía. | gasto de energía −0,8 % |
| **Idiomas** | Regatea en cualquier mercado: más oro. | oro +3 % |
| **Dibujo** | Hace mapas y encuentra más botín. | botín +3 % |
| **Manualidades** | Manos hábiles: la forja cuesta menos. | coste de forja −1,5 % |
| **Estudio** | Conoce los puntos débiles: más críticos. | crítico +2 % |

## Lectura

Todo está en *Ajustes*, en **Lectura**, y apagado al empezar. La pestaña *Libros* aparece al activar cualquiera de las tres vías.

- **Con tus tareas.** Una [etiqueta](Guia-Etiquetas.md) de lectura compartida desde Urdimbre.
- **A mano.** Activa «Apuntar yo mis libros» y en *Libros* saldrá el botón «He terminado un libro». Mira [Libros](Guia-Libros.md).
- **Hardcover.** Pulsa «Conectar con Hardcover» y luego «Abrir Hardcover». Entra en tu cuenta de [Hardcover](https://hardcover.app), comprueba que el código es el mismo y acéptalo. El juego solo lee. Si lo prefieres, «Tengo una clave personal» te deja usar una creada en su web, con `read:me:content` y `read:library` marcados.

## Copias

Las dos opciones están en *Ajustes*. Mientras no uses ninguna, allí mismo se avisa de que la partida solo está en tu teléfono.

- **En un archivo.** Guarda la partida entera donde quieras y recupérala desde *Ajustes* o al empezar una nueva, en este teléfono o en otro.
- **En tu propia nube.** Con Nextcloud, pon la dirección y da permiso en el navegador; el juego nunca ve tu contraseña. Otro servidor WebDAV pide usuario y contraseña.
  - Se copia sola mientras usas la app, cada 30 minutos como mucho y siempre por https.
  - Tras dar permiso eliges la carpeta tocándola, como en un explorador: puedes entrar, volver y crear una nueva. Solo escribes el nombre de la copia, y ya viene uno propuesto.
  - Hay un archivo por día, con la fecha detrás del nombre, como `partida-2026-12-30.rphealth`. El de hoy se va sustituyendo.
  - Se guardan los siete últimos días con copia. El juego borra los más antiguos, y solo los que llevan justo ese nombre y una fecha.
  - Con «Volver a un día guardado» eliges de cuál recuperar la partida. En un teléfono nuevo también se elige el día.
  - Carpeta y nombre se cambian cuando quieras, y todas las copias se mueven allí.
  - Si ya hay otra copia con ese nombre, te pide su contraseña y te pregunta con qué partida te quedas.

La copia lleva la partida entera, con tus totales diarios de salud de las últimas diez semanas y los títulos de tus libros. Va cifrada con una contraseña: el juego propone seis palabras, que puedes copiar, o escribes la tuya. **Apúntala.** Sin ella la copia no se puede abrir, y nadie puede recuperarla.

## Sonido

Música y efectos de 8 bits, cada uno con su volumen en *Ajustes*. Al mínimo quedan apagados. Solo suenan con el juego abierto, y si ya estás oyendo algo, la música del juego no lo interrumpe.

## Aspecto e idioma

<img src="../docs/img/es/themes.png" alt="Los temas claro, AMOLED y tinta electrónica" width="760">

Claro, oscuro, seguir al sistema, AMOLED y tinta electrónica. Las animaciones se pueden quitar en cualquiera, y con tinta electrónica empiezan quitadas.

Si las letras de píxeles te cuestan, enciende *Letra fácil de leer* en *Ajustes*. El texto pasa a una letra pensada para baja visión, también en los widgets, y los títulos siguen igual.

El juego está en español y en inglés.
