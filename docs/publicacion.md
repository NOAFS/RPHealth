# Publicación

El juego no está publicado en ninguna tienda. Requisitos consultados el 28 de diciembre de 2026; conviene repasarlos antes de enviar nada, porque cambian.

## Antes de cualquier tienda

- [ ] Elegir el nombre definitivo y comprobar que no lo usa nadie.
- [ ] Fijar el identificador. Después de publicar no se puede cambiar ([D-01](decisiones.md#crítica)).
- [ ] Revisar las [decisiones críticas](decisiones.md#crítica).
- [x] Unir la 0.15.0.
- [ ] Crear la clave y ponerla en GitHub, según [firma.md](firma.md), y sacar una versión firmada.
- [ ] Jugar esa versión en un móvil real durante unos días.
- [ ] Ficha en inglés. En `fastlane/metadata/android` solo está la española.
- [ ] Repasar las capturas de la ficha con la versión definitiva.

## Google Play

- Se sube el `.aab`.
- A las cuentas personales nuevas les pide una prueba cerrada con 12 personas durante 14 días seguidos antes de publicar.
- Pide una dirección pública con la política de privacidad. Sirve [PRIVACY.md](../PRIVACY.md).
- En «Seguridad de los datos» hay que declarar lo que se lee y a dónde puede ir.
- Los datos de salud llevan una declaración propia, con el motivo de cada permiso:

  | Permiso | Motivo |
  | --- | --- |
  | Pasos | Dan la energía con la que el héroe combate |
  | Entrenamientos | Suben la Fuerza, la Agilidad y la Inteligencia |
  | Sueño | Decide la vida del héroe ese día |

## F-Droid

- Pide que el código y las dependencias sean libres. El juego es GPL-3.0 o posterior, y no usa servicios de Google.
- Compila el juego por su cuenta. Las letras y los dibujos están en el repositorio con su licencia.
- Es probable que ponga el aviso de servicio no libre por Hardcover, que es opcional.

## Fuera de las tiendas

Android va a pedir que quien desarrolla una app se identifique también para instalarla por otros medios. Está previsto en todo el mundo para 2027.
