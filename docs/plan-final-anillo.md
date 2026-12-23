# Plan del final del anillo

Aprobado por el usuario el 2026-12-22. **Orden pedido: primero terminar los 8 sectores; el bloqueo de Darkgo va al final.** Los 8
sectores están construidos (2026-12-23); queda lo demás.

1. Cada misión de los sectores 1 a 7 da un **Fragmento de acceso**. La misión del hangar ya está hecha (v24). En mundos donde
   una misión ya se completó hay que darlo también: el estado está en los `SmartCircuits` de cada sector.
2. **Sector 8, Centro de mando (hecho, `docs/sector-8-mando.md`):** consola con 7 ranuras, ventanal hacia el Cubo Smart y el
   Comandante. Falta que las ranuras pidan los fragmentos: hoy se encienden solas si la misión de su sector está completada
   (`SmartCommand.done`).
3. Con los 7 fragmentos se enciende la arena del centro y **recién ahí se puede invocar a Darkgo**, el jefe final
   (`entity/DarkgoSummoning`). El huevo de aparición sigue funcionando.
4. Premio único por vencerlo así.
