# Agua Smart: configuración actual

Se reutilizan el tipo de fluido, las variantes fuente/fluyente, el bloque y la cubeta existentes. No se registra otro líquido.

## Superficie animada

Recurso activo: `src/main/resources/assets/smartcraft/textures/block/smart_water_still.png`.

- PNG de **32 × 512** con 16 fotogramas cuadrados de 32 × 32, en columna.
- Los 16 fotogramas tienen hashes distintos; el cambio no equivale a una simple traslación global de la imagen.
- Alfa del PNG de superficie actualizado: 255/255 (opaco); se aplica translucidez mediante el tinte del renderizado.
- Alfa del PNG de corriente actualizado: 189/255, aproximadamente 74 % de opacidad antes del tinte.
- Se conservan las imágenes y sus fotogramas; el ajuste de transparencia se realiza en `SmartWaterType`.

`smart_water_still.png.mcmeta` reproduce explícitamente los cuadros 0–15 en orden, con `frametime: 3`, `interpolate: true`, `width: 32` y `height: 32`. El bucle dura 48 ticks, aproximadamente 2,4 segundos.

La tira proporcionada como `smart_water_still_frames.png` se integró con el nombre canónico, evitando duplicar sprites. La imagen estática anterior y la vista previa se conservan fuera de los recursos del juego, en `art/texture_sources/water/`.

## Color, transparencia y luz

`SmartWaterType` aplica un tinte uniforme blanco rosado: RGB `#FFF0F6`.

- El tinte de superficie usa alfa 179/255: aproximadamente 70 % de opacidad final.
- La corriente usa alfa 241/255 multiplicado por el alfa 189/255 de su PNG: aproximadamente 70 % de opacidad final. También se detectan fuentes con corriente horizontal que utilizan el sprite flow.
- Ambas variantes siguen usando `RenderType.translucent()`.
- La luz física del agua es **14**, mediante `ModFluids.waterLightLevel()`, compartida por el bloque y el tipo de fluido.
- El degradado por orillas permanece desactivado: `USE_SHORE_WATER_GRADIENT = false`.
- La pasada aditiva permanece desactivada: `USE_ADDITIVE_WATER_GLOW = false`. No se utiliza bloom ni brillo dependiente de la cámara.
- La revisión gradual `smartcraft_forest_water_v9` recalcula la luz del agua y de los cristales existentes cuando sus chunks están cargados.

Los cristales mantienen su configuración independiente: emisión normal 11 y material emisivo horneado, sin pasada aditiva.

## Recursos de corriente

En el ajuste de translucidez se conservaron exactamente los PNG y `.mcmeta` proporcionados de still y flow. No se modificaron velocidad del fluido, propagación, caídas, cubeta, natación ni interacción con lava.

## Regeneración II (pedido del usuario, 2026-12-22)

Estar dentro del Aguabendita (fuente o corriente, en cualquier dimensión) da **Regeneración II** a los jugadores (`fluid/SmartWaterHealing.java`): medio corazón cada 1,25 s, sin partículas; al salir dura como mucho 5 s más. No quita una regeneración más fuerte. Los mobs no la reciben, para que los jefes no se curen en ella.

## Generación existente

El Bosque carmesí conserva su red de lagos, ríos profundos y riachuelos estrechos, con enlaces y bifurcaciones entre chunks. El agua tiene prioridad sobre árboles y cristales. Las cascadas requieren un lago receptor y las lagunas de islas pueden completarse cuando sus vecinos ya están cargados. La lava del bosque se convierte en agua Smart; Tierras fracturadas conserva su lava.

Los cauces se generan en terreno nuevo. Las revisiones de islas e iluminación existentes se reparten entre ticks sin forzar la carga de chunks vecinos.

## Verificación de esta integración

Se comprobaron dimensiones, cuadros únicos, variación entre cuadros, continuidad estadística del bucle, alfa, JSON de animación, registro de sprites, renderizado translúcido, integridad de los archivos de corriente y compilación.

Los informes están en `build/water-animation-check/`. La apariencia, la fluidez percibida y la transparencia final deben revisarse en el cliente de Minecraft; compilar no verifica el resultado visual.

Prueba de cubeta: `/give @s smartcraft:smart_water_bucket`.
