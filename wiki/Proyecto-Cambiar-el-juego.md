🇬🇧 [Read in English](Docs-Changing-the-Game.md)

# Cambiar el juego

Casi todo se cambia en [`content.json`](https://github.com/NOAFS/healthConnect-game/blob/main/core/src/main/resources/content.json), sin tocar el motor.

| Para cambiar | Se edita |
| --- | --- |
| Un número: energía, costes, probabilidades | `rules` |
| Cuánto sube una stat al entrenar | `conversions` |
| Una clase, su habilidad o sus técnicas | `heroes`, y sus talentos y armas en `regions` |
| Una zona, sus monstruos, su jefe o su historia | `zones` |
| Edificios, profesiones y quién trabaja en ellos | `buildings`, `materials` y `neighbors` |
| Familiares y aliados | `familiars` y `allies` |
| Hechizos, oficios y encargos | `spells`, `crafts` y `missions` |
| Un dibujo | `Sprites.kt`, en `app` |
| La música o un efecto | `sound/Songs.kt`, en `app` |

Después, pasa las pruebas:

```
./gradlew :core:test
```

## Equilibrio

`BalanceTest` juega la historia entera con las nueve clases y cuatro ritmos de vida. Falla si la historia termina fuera de estos márgenes o si alguien pasa más de 28 días en una etapa sin que sea por moverse poco.

| Ritmo | Pasos al día | Días para terminar |
| --- | --- | --- |
| Todos los topes diarios | 20.000 y mucho deporte | 85 a 130 |
| Activo | 13.000 y deporte | 100 a 150 |
| Normal | 8.000 y algo de deporte | 120 a 200 |
| Poco | 3.000, sin deporte | 330 a 440 |

## Dos idiomas

Todo texto existe en español y en inglés.

- `content.json` se escribe en español. [`content-en.json`](https://github.com/NOAFS/healthConnect-game/blob/main/core/src/main/resources/content-en.json) empareja cada frase con la suya en inglés.
- Los textos del código se escriben juntos: `tr("Camino", "Road")`. Siempre se calculan los dos, así que dentro no puede ir nada que gaste azar.
- `LanguageTest` falla si falta alguna traducción del contenido.

## Partidas guardadas

Da un valor por defecto a cada campo nuevo de `GameState` y las partidas existentes se seguirán abriendo. Si un cambio lo hace imposible, sube `GameState.VERSION`: el juego aparta las partidas de otra versión, sin borrarlas, y no las convierte.

## Cambiar el nombre del juego

«Andanza» es un nombre provisional. En esta wiki y en la portada solo aparece como texto, nunca en la dirección de una página ni en una imagen, así que una orden lo cambia en todas partes:

```
git grep -lz Andanza -- README.md README.es.md wiki | xargs -0 sed -i 's/Andanza/NombreNuevo/g'
```

El nombre y el identificador de la app se cambian aparte, en `app`.
