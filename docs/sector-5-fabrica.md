# Sector V — Fábrica de guardianes

Versión 20 del anillo (2026-12-22). Está al **oeste**, entre la torre 3 (la de los laboratorios) y la torre 4; la rampa
oeste de la arena llega a su centro. Color: naranja fuego (`EMBER`, `docs/colores-sectores.md`).

Tiene **30 plantas** en siete salas y dos galerías alrededor de la sala central, donde está **el Titán**: un guardián de 60
bloques que nunca terminaron (le falta el brazo derecho, que cuelga de una grúa).

## La misión: apagar tres líneas

Mientras haya alguien en la sala de una línea, salen guardianes de sus compuertas: uno cada 8 s, hasta 4 vivos por línea. Al
bajar su **interruptor** la línea se para para siempre y sus guardianes se desarman.

| Línea | Sala | Interruptor (mundo) | Obstáculo | Al pararla |
|---|---|---|---|---|
| Fundición | Sur, planta -151 | 559 1386 -1687 | Isla en un lago de metal; quemadores que se turnan en la pasarela | El metal se enfría y se puede pisar |
| Montaje | Norte, planta -151 | 541 1386 -1930 | Túnel con una cinta que empuja hacia fuera (hay que correr) | Se paran las cintas |
| Armería | Norte, planta -197 | 613 1340 -1961 | No se mueve hasta vencer al guardián acorazado | Nada más |

En cada línea, la mitad de las lámparas pasan a rojo de emergencia. Con las tres, a los 3 segundos **el Titán abre los ojos y
el pecho**: dentro hay 4 cofres de tesoro. Se entra por el puente de la galería baja. En pacífico no salen guardianes y el
interruptor de la armería está libre.

## Enemigos

- **Guardián Smart** (`smart_guardian`): 50 de vida, 8 de daño, inmune al fuego. Huevo en la pestaña creativa.
- **Guardián acorazado:** el mismo, más grande: 160 de vida, 13 de daño y un golpe al suelo (12 de daño a 5,5 bloques, solo a
  quien esté en el suelo; levanta los brazos 1,1 s antes). Una vez vencido no vuelve.

## Salas

| Zona (z relativa) | Plantas, de arriba abajo |
|---|---|
| Junto a la torre 3 (194..239) | Entrada, vestuarios, comedor, almacén de mineral, carboneras |
| 144..191 | Oficina de diseño, moldes, lingotes, calderas, escoria |
| 62..141 | **Fundición**, colada, laminado, hornos |
| Centro (-60..59) | Sala del Titán con dos galerías; debajo, los engranajes |
| -142..-63 | **Montaje**, brazos y piernas, arena de pruebas, chatarra |
| -192..-145 | Cabezas, pintura, baterías, **armería**, núcleos |
| Junto a la torre 4 (-240..-195) | Despacho, control de calidad, dormitorios, filas de guardianes, reparación |

Para verlo: `/execute in smartcraft:smart run tp @s 590 1387 -1792 90 0` (galería alta, frente al Titán).

## Implementación

- `worldgen/SmartMonumentSectorFive`: toda la obra (u = z, v = -1 - x). Comparte muebles, puertas y escaleras con el Sector IV
  en `SmartMonumentFrame`: **cambiar algo ahí cambia los dos sectores** y necesita versión nueva.
- `dimension/SmartFactory`: producción, acorazado, quemadores e interruptores (`smartcraft_factory`, `smartcraft_factory_guard`).
- `entity/SmartGuardian`, `client/SmartGuardianRenderer`; bloques `SmartBreakerBlock` y `SmartConveyorBlock` (la cinta se
  puede fabricar; la redstone la para). Texturas y modelos: `tools/factory-textures.cjs`.
- **Lava:** `AweonasoGrooveWaterMigration` convierte en agua Smart la lava de los biomas Groove de la dimensión. La fábrica está
  exenta (`SmartMonumentSectorFive.melts`). Cualquier sector futuro con lava necesita lo mismo.
- Mundos existentes: `LegacySmartMonumentV19`. Tests: `SmartFactoryGameTests`.
