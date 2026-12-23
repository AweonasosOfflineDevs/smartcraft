# Sector II — Planta de Distribución Energética

Versión 16 del anillo (2026-12-22). Está al **sureste**, entre la torre 0 (la del hangar) y la torre 1, en el tramo roto
del anillo. Aquí se repartía la energía y el agua Smart. Está apagada: la misión es volver a encenderla.

Enemigos y jefe: pendientes. La sala del reactor tiene sitio para una pelea.

## La misión: cuatro válvulas

Clic derecho en cada válvula. No se cierran de nuevo ni se pueden romper en supervivencia, y todas están al alcance con la
planta apagada. Cada una enciende las lámparas y el agua de su cuarto del sector, desde la válvula hacia fuera.

| Válvula | Sala | Coordenadas del mundo | Enciende |
|---|---|---|---|
| 0 | Control | 1940 1591 -1422 | Mitad A, salón superior |
| 1 | Depósitos, dentro del túnel de cristal | 1881 1545 -1406 | Mitad A, salón inferior |
| 2 | Turbinas | 1726 1562 -1226 | Mitad B, salón superior |
| 3 | Filtros | 1666 1504 -1191 | Mitad B, salón inferior |

Tres segundos después de la cuarta **arranca el reactor**: se encienden él y el nudo sobre el vacío, y se abre la
**bóveda** de la sala del reactor.

## Salas

Dos mitades en espejo (A junto a la torre 0, B junto a la torre 1), cada una con dos salones de pisos planos.

| | Junto a la torre | En medio | Junto al vacío |
|---|---|---|---|
| **A, arriba** | Recepción | Control | Colectores |
| **A, abajo** | Bombas | Depósitos y túnel de cristal | Acueducto |
| **B, arriba** | Acumuladores | Reactor y bóveda | Turbinas |
| **B, abajo** | Sala contaminada | Filtros | Canales y ruedas de agua |

El centro del sector no existe. Se cruza a pie por encima de tuberías gigantes, dos arriba y dos abajo, que se juntan en
el **nudo**, una columna con dos plataformas.

Para verlo: `/execute in smartcraft:smart run tp @s 1940 1598 -1476` (recepción, junto a la torre 0).

## Implementación

- `worldgen/SmartMonumentSectorTwo`: toda la construcción. `Half` trabaja en `u` (de la torre al vacío) y `v` (de dentro
  afuera), así que cada sala se escribe una vez aunque las mitades estén giradas.
- `SmartMonumentCanvas.power(...)` pinta un bloque apagado y anota cómo queda encendido; `circuits(chunk)` devuelve esa
  lista. Circuitos 0-3 = válvulas, 4 = reactor.
- `dimension/SmartPlant`: guarda las válvulas abiertas (`smartcraft_plant`) y qué circuitos tiene ya cada chunk. Trabaja
  con un tope de unos 3 ms por tick, y los chunks que se cargan después se ponen al día. **Solo cambia un bloque si sigue
  como se construyó**: lo que un jugador rompió o puso se queda.
- `block/custom/SmartValveBlock`: fuera de la planta solo gira. Texturas en `tools/plant-textures.cjs`.
- Mundos existentes: `LegacySmartMonumentV15` quita lo que sobra de la versión 15, solo si nadie lo ha tocado.
- Tests: `SmartPlantGameTests`.

Si se cambia algo del sector hay que subir `SmartMonumentGeneration.VERSION` y congelar esta versión en una clase Legacy.
