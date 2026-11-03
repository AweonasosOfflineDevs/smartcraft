# Bosque carmesí Smart

La dimensión distribuye dos biomas mediante `minecraft:multi_noise`:

- `smartcraft:smart_forest`: Bosque carmesí Smart, conserva el paisaje y las islas existentes, añade árboles ramificados y mantiene los grupos de Cownnodi.
- `smartcraft:smart_fractured_lands`: Tierras fracturadas Smart, sin árboles ni aparición natural de Cownnodi; superficie de ceniza con parches de roca fracturada. Conserva los cristales, ruinas e islas actuales como primera base del bioma.

Los chunks existentes conservan sus bloques y biomas. Explorar terreno nuevo o crear otro mundo permite ver la nueva distribución. Localización: `/locate biome smartcraft:smart_forest` y `/locate biome smartcraft:smart_fractured_lands`.

## Árbol

Una única especie: árbol carmesí Smart. Usa el generador de troncos ramificados de Minecraft, con altura objetivo de 10–15 bloques y copas más amplias (el tamaño final depende del espacio disponible). Se coloca sobre corteza o ceniza Smart, en superficies de distintas alturas (incluidas las islas), únicamente en el bosque. Los retoños también pueden plantarse en tierra normal y crecer con polvo de hueso. Sus hojas decaen y sueltan retoños; con tijeras o Toque de Seda se obtienen las hojas.

Dentro del mismo bioma aparecen áreas de bosque denso: un ruido espacial de escala 200 bloques selecciona zonas conectadas donde se realizan cuatro veces más intentos de colocación (16 frente a 4 por capa y chunk). El resultado depende del suelo, la pendiente y el espacio entre árboles; las regiones normales conservan claros. No es otro bioma: ambas densidades pertenecen a `smartcraft:smart_forest` y usan la misma especie.

Bloques: `smart_crimson_log`, `smart_crimson_wood`, `stripped_smart_crimson_log`, `stripped_smart_crimson_wood`, `smart_crimson_planks`, `smart_crimson_leaves`, `smart_crimson_sapling`, `smart_crimson_stairs`, `smart_crimson_slab`, `smart_crimson_fence`, `smart_crimson_fence_gate`, `smart_crimson_door`, `smart_crimson_trapdoor`, `smart_crimson_button`, `smart_crimson_pressure_plate`. Los troncos se pelan con hacha; los tablones sirven para las recetas genéricas de madera mediante etiquetas de Minecraft.

## Texturas provisionales reemplazables

Ubicación: `src/main/resources/assets/smartcraft/textures/block/`.

| Archivo PNG | Uso / textura provisional |
| --- | --- |
| `smart_crimson_log` | Laterales del tronco y madera / crimson_stem |
| `smart_crimson_log_top` | Extremos del tronco / crimson_stem_top |
| `stripped_smart_crimson_log` | Tronco pelado y madera pelada / stripped_crimson_stem |
| `stripped_smart_crimson_log_top` | Extremos del tronco pelado / stripped_crimson_stem_top |
| `smart_crimson_planks` | Tablones, escaleras, losas, vallas, portones, botones y placas / crimson_planks |
| `smart_crimson_leaves` | Hojas / oak_leaves con tinte carmes? |
| `smart_crimson_sapling` | Retoño / crimson_fungus |
| `smart_crimson_door_top` | Mitad superior de la puerta / crimson_door_top |
| `smart_crimson_door_bottom` | Mitad inferior / crimson_door_bottom |
| `smart_crimson_trapdoor` | Trampilla / crimson_trapdoor |

El icono de puerta está en `textures/item/smart_crimson_door.png`. Las hojas y el retoño admiten transparencia real. El tronco provisional conserva la animación de la textura del Nether: al sustituirlo por una textura estática, quitar el correspondiente `.png.mcmeta` de animación o adaptar sus fotogramas.

Los modelos, recetas, tablas de botín y etiquetas usan identificadores propios de SmartCraft; cambiar estas imágenes no requiere cambiar código Java.

Para exportar las cinco siluetas durante GameTest, ejecutar con `SMARTCRAFT_TREE_PREVIEW=1`: se escribe `build/tree-variants-preview.json` con los bloques reales del generador. El follaje provisional usa la transparencia de hojas de roble con tinte carmes? en los manejadores de colores de SmartCraft.
