# Aweonaso Grove

La dimensión distribuye dos biomas mediante `minecraft:multi_noise`:

- `smartcraft:aweonaso_groove` (antes `smart_forest`, ver `docs/aweonaso-grove-nombres.md`): Aweonaso Groove, conserva el paisaje y las islas existentes, añade árboles ramificados y mantiene los grupos de Cownnodi.
- `smartcraft:smart_fractured_lands`: Tierras fracturadas Smart, sin árboles ni aparición natural de Cownnodi; superficie de ceniza con parches de roca fracturada. Conserva los cristales, ruinas e islas actuales como primera base del bioma.

**Mobs del Aweonaso Groove** (2026-12-20): los pacíficos (Cownnodi, Esocristian, Esocheems y TenkSit) aparecen
más seguido. La probabilidad de criaturas sube de 0,2 a 0,5, y los grupos son más grandes: de 2 a 5–7 según el mob.
Ya no hay endermen. El único hostil natural del bioma es el esqueleto Smart.

Los chunks existentes conservan sus bloques y biomas. Explorar terreno nuevo o crear otro mundo permite ver la nueva distribución. Localización: `/locate biome smartcraft:aweonaso_groove` y `/locate biome smartcraft:smart_fractured_lands`.

## Árbol

Una única especie: árbol carmesí Smart. Usa el generador de troncos ramificados de Minecraft, con altura objetivo de 10–15 bloques y copas más amplias (el tamaño final depende del espacio disponible). Se coloca sobre corteza o ceniza Smart, en superficies de distintas alturas (incluidas las islas), únicamente en el bosque. Los retoños también pueden plantarse en tierra normal y crecer con polvo de hueso. Sus hojas decaen y sueltan retoños; con tijeras o Toque de Seda se obtienen las hojas.

Dentro del mismo bioma aparecen áreas de bosque denso: un ruido espacial de escala 200 bloques selecciona zonas conectadas donde se realizan cuatro veces más intentos de colocación (16 frente a 4 por capa y chunk). El resultado depende del suelo, la pendiente y el espacio entre árboles; las regiones normales conservan claros. No es otro bioma: ambas densidades pertenecen a `smartcraft:smart_forest` y usan la misma especie.

Bloques: `smart_crimson_log`, `smart_crimson_wood`, `stripped_smart_crimson_log`, `stripped_smart_crimson_wood`, `smart_crimson_planks`, `smart_crimson_leaves`, `smart_crimson_sapling`, `smart_crimson_stairs`, `smart_crimson_slab`, `smart_crimson_fence`, `smart_crimson_fence_gate`, `smart_crimson_door`, `smart_crimson_trapdoor`, `smart_crimson_button`, `smart_crimson_pressure_plate`. Los troncos se pelan con hacha; los tablones sirven para las recetas genéricas de madera mediante etiquetas de Minecraft.

## Texturas

Ubicación: `src/main/resources/assets/smartcraft/textures/block/`. Todas son propias (16×16): carmesí oscuro con vetas moradas que brillan, el mismo morado de la piedra Smart. Hasta el 2026-12-19 eran copias de la madera carmesí del Nether.

| Archivo PNG | Uso / diseño |
| --- | --- |
| `smart_crimson_log` | Laterales del tronco y madera: corteza con surcos y vetas moradas. Animada (5 cuadros, `.png.mcmeta`): las vetas laten |
| `smart_crimson_log_top` | Extremos del tronco: anillo de corteza, anillos de madera y núcleo morado |
| `stripped_smart_crimson_log` | Tronco pelado y madera pelada: veta de madera con fibras moradas |
| `stripped_smart_crimson_log_top` | Extremos del tronco pelado: anillos y núcleo morado |
| `smart_crimson_planks` | Tablones, escaleras, losas, vallas, portones, botones y placas: cuatro tablas con clavos morados |
| `smart_crimson_leaves` | Hojas: en escala de grises, el juego las tiñe de `0x9B3048` (`SmartCraft.java`) |
| `smart_crimson_sapling` | Retoño: tallo oscuro con hojas carmesí y brotes morados |
| `smart_crimson_door_top` | Mitad superior de la puerta: marco con cuatro ventanas transparentes |
| `smart_crimson_door_bottom` | Mitad inferior: dos paneles con incrustación morada y manija |
| `smart_crimson_trapdoor` | Trampilla: marco y travesaños con huecos y remaches morados |

El icono de puerta está en `textures/item/smart_crimson_door.png`. Las hojas y el retoño admiten transparencia real. Si el tronco pasa a ser una textura estática, quitar su `.png.mcmeta`.

Los modelos, recetas, tablas de botín y etiquetas usan identificadores propios de SmartCraft; cambiar estas imágenes no requiere cambiar código Java.

Para exportar las cinco siluetas durante GameTest, ejecutar con `SMARTCRAFT_TREE_PREVIEW=1`: se escribe `build/tree-variants-preview.json` con los bloques reales del generador. El follaje provisional usa la transparencia de hojas de roble con tinte carmes? en los manejadores de colores de SmartCraft.

El Aweonaso Grove tiene neblina ambiental suave: empieza a unos 12 bloques y cubre hasta 160, con transicion gradual a la niebla de Tierras Fracturadas (3-88). Conserva su color ambiental y no modifica la niebla de inmersion en fluidos.
