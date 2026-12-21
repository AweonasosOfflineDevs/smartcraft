# Bloques con relieve

`smart_floating_stone`, `smart_resonator` y `smart_rune_bricks` usan modelos 3D con
relieve, convertidos desde `textures/models/<bloque>.bbmodel` con `tools/bb2block.js`.
Las texturas se extraen a `textures/block/relief/`. Las texturas planas anteriores
siguen en `textures/block/` (las usa la imagen de prueba del monumento).

Para reconvertir después de editar un modelo en Blockbench (desde
`src/main/resources/assets/smartcraft`):

```sh
CUTOUT=1 node ../../../../../tools/bb2block.js "$(pwd -W)" smart_floating_stone 2,3 1,2
node ../../../../../tools/bb2block.js "$(pwd -W)" smart_resonator 1 ""
node ../../../../../tools/bb2block.js "$(pwd -W)" smart_rune_bricks 2,3 1,3
```

Argumentos: modelo, índices de textura que brillan (brillo completo) e índices de
textura con transparencia (no tapan lo que hay detrás). `CUTOUT=1` cuando alguna
textura usada tiene huecos.

El convertidor optimiza:
- quita caras tapadas por piezas opacas;
- recorta caras coplanares superpuestas que dibujarían píxeles distintos (parpadeo);
- asigna a cada cara el lado cuyo vecino sólido la oculta, así un bloque enterrado
  no dibuja nada.

Caras por lado expuesto: piedra flotante ~27–39, resonador ~44–76, ladrillos
rúnicos ~63–93 (antes, 1).

## Sin rayos X

El relieve está hundido respecto a las caras del bloque, así que el modelo no cubre
todo el borde (entre 38 % y 86 % abierto). Si el bloque ocultara las caras de sus
vecinos como un cubo normal, por las hendiduras se vería a través del mundo.

- `SmartReliefBlock`: forma de oclusión vacía, así los vecinos siempre dibujan la
  cara que lo toca. Sus propias caras se ocultan contra bloques sólidos y contra otros
  bloques con relieve (enterrado no dibuja nada). Sigue bloqueando la luz.
- `SmartReliefModel` (cliente): entre dos bloques con relieve queda una ranura. En cada
  cara expuesta añade una tira plana a lo largo del borde compartido, del ancho de la
  hendidura (2 px piedra flotante y resonador, 1,5 px ladrillos rúnicos).
- `SmartReliefGameTests` verifica las reglas de caras y luz.
