# Conducto Smart Adaptativo — smart_pipe

Modelo de diseño realizado con el MCP de Blockbench a partir de la referencia suministrada. Paleta interpretada de la imagen: piedra negra/violeta, cristal rojizo transparente y líquido rojo con corriente brillante. Sin símbolos, círculos ni cruces.

## Abrir y revisar

- [Proyecto editable principal](./smart_pipe.bbmodel): Java Block/Item; 16×16×16, grosor estructural de 2 unidades y coordenadas enteras.
- [Galería editable](./previews/galeria_fusiones.bbmodel): individual, horizontal 3×1×1, vertical 1×3×1 y volumen 2×2×2.
- [Captura de las fusiones](./previews/galeria_fusiones.png) y [captura del bloque individual](./previews/smart_pipe.png), renderizadas en Blockbench.
- También hay proyectos individuales de cada fusión en `previews/`.
- Las previsualizaciones usan Generic Model porque sus dimensiones superan los límites de un JSON de bloque individual; son estudios de la envolvente exterior, no bloques gigantes para registrar en Minecraft.

## Piezas

El proyecto contiene exactamente 6 paneles, 12 aristas, 8 esquinas, 1 núcleo de fluido y 1 tapa opcional: 28 cubos en los grupos `panels`, `edges`, `corners`, `fluid`, `cap`. La tapa está oculta y excluida de la exportación normal. Para usarla, activar visibilidad/exportación del cubo y ocultar `panel_north`. El JSON `smart_pipe_capped` ya aplica esa sustitución.

Los nombres de paneles y esquinas usan direcciones Minecraft, no izquierda/derecha de la cámara. En `edge_x_min_max`, el eje es X y los extremos restantes se refieren a Y y Z, en ese orden; para Y son X/Z y para Z son X/Y. Todas las piezas se pueden seleccionar y transformar por separado.

## Texturas

Cuatro PNG independientes de 64×64 en [textures/block](./assets/tierras_fracturadas/textures/block/):

- `smart_pipe_frame.png`: piedra oscura con variaciones violetas.
- `smart_pipe_glass.png`: alfa parcial, reflejos rojizos tenues, sin contorno blanco.
- `smart_pipe_fluid.png`: rojo saturado con corriente clara escalonada.
- `smart_pipe_cap.png`: piedra oscura para el cierre.

Las texturas también están incrustadas en los proyectos para que se abran sin rutas externas. La corriente es una representación estática; no se incluye flipbook. El líquido se ve full-bright en Blockbench. El aspecto luminoso en el juego necesita configurar emisión/full-bright en el render del mod; un PNG y un JSON vanilla por sí solos no producen iluminación ambiental ni bloom.

## JSON e integración futura

No se encontró el repositorio del mod en este workspace. Se entrega el formato estándar Java `models/block`, sin extensiones de un loader concreto. `tierras_fracturadas` es un namespace provisional: reemplazarlo por el modid real en rutas y referencias. No se proporcionan registros, blockstates dinámicos ni lógica Java.

- `smart_pipe.json`: bloque individual completo, sin tapa.
- `smart_pipe_capped.json`: bloque con cierre norte.
- `smart_pipe_parts/`: un JSON por cada pieza base.
- `glass_patches/`: 54 parches reutilizables (rejilla 3×3 por cara).
- `edge_joins/`: 24 prolongaciones de aristas para rellenar extremos de las barras.
- `fluid_variants/`: 64 geometrías del líquido según seis contactos; cada conexión extiende el volumen hasta el borde de la celda y elimina su cara de contacto.

El índice de bits de `mask_N` es west=1, east=2, down=4, up=8, north=16, south=32. Son recursos estáticos de geometría, no una implementación de conexiones. El futuro código debe escoger y combinar piezas; los JSON no se conectan solos.

Para cristal con alfa parcial se necesita un render layer translúcido y la ordenación adecuada de sólido/cristal/fluido. Los JSON de piezas permiten renderizar por material. El modelo combinado es una referencia estática; el comportamiento exacto depende de la versión de Minecraft y del loader del mod, aún no facilitados ni probados.

## Fusión sin divisiones internas

Ocultar solamente los paneles en contacto NO basta: hay que quitar los postes que pasan a ser interiores, completar el cristal exterior donde había marco y prolongar las barras que continúan. Los parches y prolongaciones están incluidos para eso. Las previsualizaciones muestran la envolvente continua final sin postes entre celdas.

En el interior de una unión no debe quedar ninguna cara de cristal ni de fluido. Conservar piedra únicamente en aristas/esquinas del contorno exterior. Las fusiones volumétricas necesitan información del contorno y vecinos diagonales, además de los seis vecinos directos. Los ejemplos muestran cuboides; uniones irregulares/T requieren seleccionar la frontera de cada celda en el futuro código Java. No se ha implementado esa lógica en esta entrega.

## Validación

[validation.json](./validation.json) recoge la validación de 172 JSON: límites de 0 a 16, UV normalizadas de 0 a 16 y referencias de texturas resueltas. Se comprobaron 28 piezas y cuatro PNG. Los paneles tienen una sola cara exterior activa; el comprobador genérico de MCP marca sus 30 caras desactivadas como `no_texture`. Esas caras se omiten intencionadamente del JSON, no son texturas faltantes. Los ejemplos de fusión se inspeccionaron visualmente en Blockbench. No se ha ejecutado Minecraft.

`package-assets.mjs` regenera los PNG, JSON, índices y previsualizaciones desde el proyecto principal: `node smart_pipe/package-assets.mjs` desde la raíz del workspace. No altera el modelo fuente.
