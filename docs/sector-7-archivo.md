# Sector VII — Archivo del Offline

Versión 22 del anillo (2026-12-22). Está al **norte**, donde llega la rampa norte de la arena, entre la torre del Sector VI
(247,5°) y la siguiente (292,5°). Color: azul noche con luz dorada (`NIGHT`, `docs/colores-sectores.md`).

Aquí se guarda todo lo que el Offline recuerda. Tiene **30 plantas**: 26 salas y 4 galerías alrededor de un pozo de 94 bloques, con
el **Gran Libro** abierto flotando en medio.

## La misión: cuatro tomos

Al Gran Libro le faltan cuatro tomos. Se recuperan en cualquier orden. Coordenadas del mundo:

| Tomo | Dónde | Prueba |
|---|---|---|
| Constelación | 1381 1517 -2531 (planetario) | En el suelo hay nueve estrellas; se encienden solo las que están unidas en el techo |
| Memoria | 1379 1461 -2513 | Tocar el tomo; cinco estrellas cantan y hay que repetirlo: rondas de 3, 4 y 5 notas. Un fallo empieza otra canción |
| Silencio | 1178 1447 -2515 | Llegar al tomo sin que te oigan los custodios |
| Laberinto | 1169 1485 -2510 (se entra por 1210 1484 -2516) | Tres estantes del camino son falsos: tienen un **libro dorado**; al tocarlo se abren 4 s |

- Cada tomo escribe un cuarto del Gran Libro con letras de luz y enciende las lámparas de sus salas.
- Con los cuatro, a los 3 segundos el Libro despierta: columna de luz, páginas en el aire y se abre la jaula que hay debajo
  (1280 1464 -2513, 4 cofres de tesoro).

## Custodio del silencio (`silent_keeper`)

80 de vida, 11 de daño y Oscuridad. Lleva los ojos vendados y **caza por el oído**:

| Ruido | Se oye a |
|---|---|
| Andar | 11 bloques |
| Correr | 20 |
| Caer de un salto | 16 |
| Romper, poner, comer, abrir cofres, disparar | 18 |
| Explosión | 32 |
| Agachado, o sobre alfombra o lana | Nada |

Al primer ruido va a mirar; si oye otro poco después, te persigue. Te pierde tras 5 s de silencio si no te tiene encima.
Lo que lanzas (una bola de nieve, una flecha) lo atrae a donde cae sin delatarte. Hay tres en el salón; el que muere vuelve a los
10 minutos, y al recuperar el tomo se van. En pacífico no aparecen. Huevo en la pestaña creativa.

## Salas

| Zona, de este a oeste | Plantas, de arriba abajo |
|---|---|
| Junto a la torre de 292,5° | Vestíbulo, catálogo, devoluciones, libros vetados |
| Taller | Scriptorium con un tintero gigante, encuadernación, molino de tinta, papel |
| Estudio | **Planetario**, mapas, cabinas de lectura, **memoria** |
| Pozo | Cuatro galerías, plataforma con la jaula, fondo |
| Prohibido | **Laberinto**, voces grabadas, **silencio**, libros quemados |
| Vivienda | Jardín, dormitorios, reliquias, restauración, pozos de tinta |
| Junto a la torre del Sector VI | Observatorio, vestíbulo, retratos, almacén |

Para verlo: `/execute in smartcraft:smart run tp @s 1280 1543 -2452 180 0` (cubierta; las escaleras bajan a los dos lados).

## Implementación

- `worldgen/SmartMonumentSectorSeven`: la obra, con `SmartMonumentFrame`. El marco luminoso de puertas y máquinas (`pipe()`) se
  puede cambiar por sector: aquí es dorado. Lo que se ve desde fuera sigue siendo rojo.
- `dimension/SmartArchive`: tomos, estrellas, canción, custodios y oído (`VanillaGameEvent`), guardado en `smartcraft_archive`.
- `entity/SilentKeeper`, `client/SilentKeeperRenderer`; bloques `SmartTomeBlock`, `SmartStarBlock`, `SmartSecretShelfBlock`. Arte:
  `tools/archive-textures.cjs`.
- El **estante del archivo** se fabrica (8 librerías alrededor de un lapislázuli dan 8) y sirve para la mesa de encantamientos. El
  sellado y el secreto, los del laberinto, no se rompen.
- Mundos existentes: `LegacySmartMonumentV21`. Tests: `SmartArchiveGameTests`.

## Escaleras de los sectores IV, V y VI (corregido en esta versión)

A todas sus escaleras interiores les faltaba el primer peldaño: se podía bajar, pero no subir. Causa: `box` con el rango al
revés (`low` a `low - 1`) pinta igualmente las dos capas. Los mundos ya generados reciben el peldaño al cargar. La prueba
`oneCanWalkUpFromTheBottomOfEveryRoom` sube desde el fondo de cada sala; las otras solo entraban por arriba y no lo veían.

Al actualizar un chunk ya no se toca lo que no cambió entre las dos versiones, así que un ancla encendida o una válvula abierta
siguen como estaban.
