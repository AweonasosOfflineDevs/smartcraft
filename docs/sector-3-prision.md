# Sector III — Prisión

Versión 17 del anillo (2026-12-22). Está al **sur**, entre la torre 1 (la de la planta) y la torre 2, donde llega la rampa
sur de la arena. Jefe de la celda máxima: **pendiente** (por ahora hay dos cofres, cadenas rotas y un agujero en la pared).

Los dos salones altos del anillo ya no existen aquí: el sector está relleno y vuelto a excavar en **muchos pisos bajos**
(pedido del usuario: "dividir un piso en dos más pequeños para darle complejidad").

Para verlo: `/execute in smartcraft:smart run tp @s 1510 1537 -1132` (control de ingreso) o
`/execute in smartcraft:smart run tp @s 1330 1502 -1057` (primer balcón del pozo).

## Salas

Alturas = primer bloque libre, relativo al centro del anillo (Y 1536).

| Zona (x) | Pisos |
|---|---|
| Ingreso 194..239 | 1 control con arcos y archivo en el altillo · -22 objetos confiscados · -45 registro |
| Guardias 144..191 | 1 sala de guardias · -14 visitas · -32 celdas de paso · -45 jaulas |
| Patio 62..141 | -20 patio con galería alrededor (-8) y torretas · -38 comedor · -56 talleres |
| **Pozo** -60..59 | 9 niveles de celdas (-34 a -106, cada 9), torre de vigilancia, puentes y jaulas colgantes |
| Aislamiento -142..-63 | -52 enfermería · -70 pasillos de celdas · -88 corte del carcelero · -106 fosas |
| Sótanos -192..-145 | -70 interrogatorio · -88 cuartel · -106 calderas · -120 túneles · -134 cisterna |
| Salida -240..-195 | -88 vestíbulo con altillo (-70) · -112 traslados · -134 puerta inferior |
| **Celda máxima** | -134, dentro de la quilla, bajo el pozo |

**Atajo secreto:** detrás de unas cajas en una esquina de la enfermería, un túnel baja a una celda de aislamiento.

## La misión: tres llaves

| Carcelero | Dónde | Llave | Cerradura | Abre |
|---|---|---|---|---|
| Guneitor (120 de vida) | Patio | del Patio | Nivel -61 del pozo | Primera reja |
| DavidSleepo (90) | Torre de vigilancia, nivel -70 | del Pozo | Nivel -88 del pozo | Segunda reja y puertas de aislamiento |
| AngelWD (110) | Corte, -88 de aislamiento | de Aislamiento | Fondo del pozo | Con las otras dos, la celda máxima |

- Aparecen cuando alguien se acerca a 32 bloques y mientras su cerradura siga cerrada. No aparecen en pacífico.
- Si la llave se pierde, el carcelero vuelve a los 10 minutos.
- La cerradura se queda con la llave. Cerraduras y rejas selladas no se pueden romper en supervivencia.
- Celdas: selladas con su preso, abiertas a la fuerza, con cofre o barril, u **ocupadas** (al abrirlas sale un enemigo).
- Los carteles llevan nombres y delitos inventados (`SmartPrisonerSigns`). Los presos son cabezas Smart.

## Implementación

- `worldgen/SmartMonumentSectorThree`: toda la construcción. `ROOMS` es la lista de salas; `links` las puertas.
- `SmartMonumentCanvas.clip(true)` impide escribir en las murallas del anillo (en las esquinas de la banda las salas
  rectangulares las atravesaban).
- `dimension/SmartCircuits`: lo común entre la planta y la prisión (interruptores, circuitos por chunk, guardado).
- `dimension/SmartPrison`: carceleros, llaves y presos. **El anillo no deja aparecer ningún mob** salvo Darkgo y los suyos
  (`DarkgoSummonEvents.join`): los de la prisión pasan por `SmartPrison.belongs`. Cualquier enemigo nuevo del anillo
  necesita su excepción ahí.
- Bloques: `smart_bars`, `smart_cell_door`, `smart_sealed_bars`, `smart_sealed_metal`, `smart_lock`. Texturas en
  `tools/prison-textures.cjs`.
- Mundos existentes: `LegacySmartMonumentV16`. Tests: `SmartPrisonGameTests`.
