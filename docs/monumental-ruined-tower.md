# Torre monumental en ruinas — Tierras Fracturadas

## Generación e integración

La fortaleza es una variante poco frecuente de `SmartFracturedIslands`, no una sustitución de las torres terrestres anteriores. Solo se seleccionan islas individuales con ruinas, radio original de al menos 14 y una selección de semilla de 1/13 entre esas candidatas. Únicamente esas islas se amplían a radio 18–20 para soportar la base completa. El resto conserva su tamaño.

Antes de fusionar el plano se comprueba que cada columna exista en la isla y que no haya otro edificio ocupando su volumen. La base integra la corona original, con cimientos y escalinata. Se mantienen el emisor central, las luces existentes, los escombros y las lianas de la isla. La altura libre se comprueba antes de generar.

El plano se calcula una vez, usa una caché limitada a 16 diseños de torre y se coloca mediante el índice por chunk ya existente. Cofres y generadores se configuran solo cuando se coloca por primera vez su bloque; no se mantiene una cola de entidades ni se cargan chunks lejanos.

## Arquitectura y recorrido

- Base octogonal recortada de 19×19, 21×21 o 23×23.
- Cuatro plantas principales separadas por ocho bloques, y una quinta cima en algunas variantes.
- Superestructura de 29–39 bloques sobre su piso de entrada; los cimientos siguen el relieve de la isla.
- Cuatro columnas de 3×3, con alturas y remates rotos diferentes.
- Entrada con arco y escalinata, paredes parciales, plataformas deterioradas, pasarelas y vigas incompletas.
- Escaleras de dos bloques de ancho, con descansos y puentes hacia los pasillos centrales. Se reservan las rutas antes de aplicar desgaste.
- Cristales y detalles rúnicos escasos, lámparas colgantes fuera de las escaleras y pequeñas losas caídas alrededor de la base.

## Encuentros y botín

Se reutilizan bloques de generador de Minecraft. Su radio de aparición es un bloque, sobre plataformas completas de 3×3. Se activan a 12 bloques del jugador y conservan las reglas normales de dificultad. Las reglas de luz explícitas permiten combatir aunque haya decoración luminosa. Son generadores normales que el jugador puede destruir.

| Planta | Encuentro configurado | Cofre |
| --- | --- | --- |
| Entrada | Zombis, 2 por intento, máximo cercano 3 | Común |
| Combate | Esqueletos, 3 por intento, máximo cercano 4 | Común opcional, oculto en un rincón |
| Ruinas intermedias | Zombis, 2 por intento, máximo cercano 3 | Mejorado |
| Cámara superior | Creeper Smart, 1 por intento, máximo cercano 2 | Recompensa principal |
| Cima opcional | Sin generador adicional | Posibilidad de recompensa adicional |

Estos límites son los del generador vanilla, no un contador global de enemigos de toda la torre.

Tablas configurables por datapack, incluidas como recursos reales:

- `smartcraft:chests/fractured_tower_common`
- `smartcraft:chests/fractured_tower_improved`
- `smartcraft:chests/fractured_tower_reward`

Se usan objetos ya registrados: provisiones y materiales de Minecraft, lingotes de smartgorita, Smartcore y un Smartcore inestable poco frecuente en la recompensa. Los cofres generan su contenido al abrirse y conservan una semilla estable.

## Validación

Las 35 pruebas pasaron. Comprueban rutas hasta todos los pisos y cofres en ocho variantes, espacio para abrir las tapas, soportes completos de encuentros, límites del plano, persistencia de tablas y reglas de generadores, rechazo sin escrituras parciales de edificios ocupados y configuración real de cofres/generadores en protochunks nuevos. También se ejecutan las regresiones del bosque, el fracturado, sus islas y puentes.

No se ha realizado inspección visual dentro del cliente. Las estructuras nuevas aparecen en chunks nuevos; las torres ya guardadas no se sustituyen.
