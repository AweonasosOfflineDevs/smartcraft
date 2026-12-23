# Sector IV — Laboratorios de experimentación

Versión 19 del anillo (2026-12-22). Está al **suroeste**, entre la torre 2 (la de la prisión) y la torre 3, en el tramo
roto a 135°. Aquí empezó la Fractura. Color: verde tóxico (`docs/colores-sectores.md`).

Pedido del usuario: subpisos entre los pisos. Hay **23 plantas** en seis salas, varias con galería a media altura, y una
**esfera de contención** de 52 bloques flotando en el hueco, con tres cubiertas y cuatro puentes.

## La misión: tres muestras

Clic derecho en un expositor da su frasco; si se pierde, se puede coger otro. Se llevan al **Sintetizador**, en la cubierta
central de la esfera, en cualquier orden. Cada entrega acaba con su peligro.

| Muestra | Sala | Coordenadas del mundo | Peligro | Al entregarla |
|---|---|---|---|---|
| Darkgocum | Foso | 845 1387 -1233 | Isla en una piscina de Darkgocum; se llega saltando por losas | Se vacía el foso; se encienden las lámparas de la mitad A |
| Gas | Cámara de gas | 704 1361 -1408 | Veneno mientras se respira (no mata por sí solo) | Se va el gas; se encienden las lámparas de la mitad B |
| Mutante | Sala de mutantes | 657 1342 -1456 | Al cogerla salen 4 cabezas araña (en pacífico no) | Nada más por sí sola |

Con las tres, a los 3 segundos cae la jaula del **núcleo de la esfera** (cubierta de abajo): 4 cofres de tesoro.

## Salas

| | Junto a la torre | En medio | Junto al vacío |
|---|---|---|---|
| **A** (torre 2) | Recepción y descontaminación, taquillas, archivo, almacén biológico | Laboratorio principal, cultivos, terrarios, contención | Mirador, criogenia, foso de Darkgocum |
| **B** (torre 3) | Cámara de transformación, quirófanos, dormitorios, mutantes | Colisionador, control, cámara de gas, residuos | Zona cero, esclusa, jaulas, vía de escape |

Las plantas de una sala se unen por escaleras y las salas entre sí por puertas en casi todos los niveles. Los puentes salen
del mirador, el foso, la zona cero y la esclusa.

Para verlo: `/execute in smartcraft:smart run tp @s 950 1448 -1132` (recepción).

## Implementación

- `worldgen/SmartMonumentSectorFour`: toda la obra. Usa el marco de la planta visto en un espejo (`X = -1 - x`): `u` va de
  la torre al vacío y `v` de dentro afuera. Tabla `ROOMS` con las plantas; `links()` con puertas y escaleras.
- Circuitos (`SmartCircuits`): 0 Darkgocum y lámparas de A, 1 lámparas de B, 2 vacío, 3 jaula del núcleo.
- `dimension/SmartLabs`: gas, mutantes y entregas (`smartcraft_labs`). Los mutantes entran al anillo con `SmartPrison.release`.
- `block/custom/SmartSampleBlock` y `SmartSynthesizerBlock`. Texturas y modelos: `tools/labs-textures.cjs`.
- Mundos existentes: `LegacySmartMonumentV18`. Tests: `SmartLabsGameTests`.

Si se cambia algo del sector hay que subir `SmartMonumentGeneration.VERSION` y congelar esta versión en una clase Legacy.
