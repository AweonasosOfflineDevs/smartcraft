# Colores de los sectores del anillo

Versión 18 del anillo (2026-12-22). Regla del usuario: **por fuera todo el anillo se ve igual** (piedra morada oscura) y
**por dentro cada sector tiene su color**, con una capa de bloques en las paredes y su propio ambiente. El rojo se queda
como hilo común: marcos de puertas, tuberías y el camino principal.

| Sector | Color | Ambiente | Estado |
|---|---|---|---|
| 1 Hangar | Ámbar | Polvo dorado, chispas | Hecho |
| 2 Planta | Turquesa | Gris y apagada; gana color y vapor con cada válvula | Hecho |
| 3 Prisión | Blanco azulado frío | Neblina baja, ceniza; el pozo se vuelve rojo al bajar | Hecho |
| 4 Laboratorios | Verde tóxico | Esporas, gas en el suelo, la luz baja a ratos | Hecho (v19) |
| 5 Fábrica de guardianes | Naranja fuego (más rojo que el ámbar) | Brasas, ceniza, llamas sueltas | Hecho (v20) |
| 6 Contención fracturada | Violeta | Polvo y chispas que suben | Hecho (v21) |
| 7 Archivo del Offline | Azul noche y dorado | Polvo dorado y letras que flotan, sin sonido | Hecho (v22) |
| 8 Centro de mando | Rojo puro | Neblina y polvo rojos, chispas; en el puente, aire limpio para ver el Cubo | Hecho (v23) |

## Bloques

Cuatro por color: `smart_<amber|turquoise|frost|toxic|ember|violet|night|scarlet>_<stone|bricks|pavement|resonator>` (Darkgolith, Darkbricks, Darkcreto y
Darksonance de color). Receta: 8 del bloque normal alrededor de un tinte (naranja, cian, azul claro, lima, morado, azul, rojo; el ígneo, polvo de blaze) dan 8.

## Cómo funciona

- `worldgen/SmartMonumentPalette.dress` repasa cada chunk ya construido: la mampostería de 5 o más de alto es pared y
  cambia a la del sector. Pisos, columnas y muebles quedan oscuros. De las murallas solo cambia la capa interior.
- Pone una luz cada 12 bloques en las paredes. En la planta son lámparas apagadas que encienden las válvulas
  (`SmartMonumentSectorTwo.circuits` las incluye).
- Las paredes que caían justo sobre la línea de junta de la cuadrícula salían lisas y oscuras: ahora llevan su dibujo.
- `client/SmartSectorAmbience`: niebla, partículas y sonido; cambia poco a poco al cruzar de un sector a otro. El servidor
  avisa de las válvulas con `network/SmartSectorNetwork`.
- La luz del juego amarillea los azules y turquesas: elegir tonos más azules de lo que se quiere ver.
- Mundos existentes: `LegacySmartMonumentV17`. Las luces de la planta ya encendidas toman el color nuevo
  (`SmartMonumentPalette.relight`). Tests: `SmartSectorColourGameTests`.

## Agregar un color

1. `tools/sector-palettes.cjs`: el color y su tinte; ejecutarlo.
2. `block/SectorColour.java`: en el orden de los sectores.
3. Nombres en los dos `lang` y los 4 bloques en `mineable/pickaxe.json`.
4. `SmartMonumentPalette.sector` (y `lined`) y el aire en `SmartSectorAmbience`.
