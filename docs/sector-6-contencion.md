# Sector VI — Contención fracturada

Versión 21 del anillo (2026-12-22). Está al **noroeste** (225°), partido en dos por el hueco del anillo. La mitad B cuelga de
la torre de la fábrica (Sector V) y la mitad A de la siguiente. Color: violeta (`VIOLET`, `docs/colores-sectores.md`).

Aquí guardaban lo que salió mal. Tiene **21 plantas** en seis salas y, en el vacío entre las mitades, lo que queda de una cámara
de contención con **la Grieta** en medio.

## La misión: cuatro anclas

Se encienden en cualquier orden. Coordenadas del mundo:

| Ancla | Dónde | Prueba | Al encenderla |
|---|---|---|---|
| Isla | 735 1405 -2337 | Saltar por cinco trozos flotantes (huecos de 2 bloques) y las tres roturas de la isla | La isla se une |
| Gravedad | 888 1449 -2431 | 5 s subes, 5 s bajas despacio; dos pisos de vidrio abiertos en extremos opuestos | La sala deja de elevarte |
| Portales | 646 1371 -2193 | Seis celdas; se entra por 674 1370 -2171. El **marco entero** es el camino bueno, el agrietado no | Vuelve la luz a la mitad B |
| Defensa | 943 1379 -2441 | Aguantar 45 s cerca mientras carga; vienen acechadores, hasta 6 a la vez | Vuelve la luz a la mitad A |

- Si nadie queda en la sala del ancla de defensa durante 3 s, pierde la carga. En pacífico carga sin enemigos.
- Con las cuatro, a los 3 segundos la Grieta desaparece, las grietas del suelo se curan, los trozos forman **dos puentes** que unen
  las mitades y se abre la jaula de la isla (4 cofres de tesoro).
- Quien cae al vacío entre las mitades vuelve al muelle más cercano con 4 de daño; eso nunca mata.
- Tocar la Grieta te lanza al borde de la isla con 3 de daño.

Camino correcto de los portales: celdas 0 → 3 → 2 → 5.

## Acechador de la grieta (`rift_stalker`)

34 de vida, 7 de daño. Se pliega 0,8 s y sale a tu espalda; donde va a salir se ven partículas. Herido puede apartarse. Mientras
la Grieta siga abierta sale uno de vez en cuando de las grietas del suelo (hasta 3 cerca). Huevo en la pestaña creativa.

## Salas

| Zona | Plantas, de arriba abajo |
|---|---|
| A, junto a la torre | Esclusa, trajes, estabilizadores, **ancla de defensa** |
| A, en medio | **Sala sin gravedad**, anomalías en cajas, bombas |
| A, junto al vacío | Mirador, muelle, celdas rotas |
| B, junto a la torre | Vestíbulo, dormitorios, taller de anclas, cisterna |
| B, en medio | Biblioteca al revés, **portales**, marcos muertos, derrumbe |
| B, junto al vacío | Muelle, estudio de la Grieta, fondo |

Para verlo: `/execute in smartcraft:smart run tp @s 809 1410 -2329 90 0` (muelle A, frente a la Grieta).

## Implementación

- `worldgen/SmartMonumentSectorSix`: la obra. Es la planta del Sector IV en espejo: `SmartMonumentFrame` acepta ahora `north`
  (usa -1 - z). Los sectores 1 a 5 quedaron idénticos bloque a bloque.
- `dimension/SmartContainment`: anclas, gravedad (levitación y caída lenta), portales, defensa, apariciones y rescate
  (`smartcraft_containment`).
- `entity/RiftStalker`, `client/RiftStalkerRenderer`; bloques `SmartAnchorBlock` y `SmartRiftBlock`. Arte: `tools/containment-textures.cjs`.
- **La malla lejana no lleva la Grieta**: esa malla no cambia nunca y solo cede el paso donde encuentra bloques reales, así que
  nada que una misión borre debe estar en ella.
- **Mobs que se quedan quietos:** con `isImmobile()` en true Minecraft deja de llamar a `customServerAiStep()`. La cuenta atrás va en
  `aiStep()`. (Por eso el guardián acorazado se quedaba con los brazos en alto; corregido aquí.)
- Mundos existentes: `LegacySmartMonumentV20`. Tests: `SmartContainmentGameTests`.
