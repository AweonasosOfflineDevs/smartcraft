# Tres texturas del suelo de Tierras Fracturadas

Ubicación: `src/main/resources/assets/smartcraft/textures/block/`.

| PNG | Aspecto previsto |
| --- | --- |
| `smart_fractured_soil.png` | Material oscuro fragmentado y compacto, morado grisáceo, que ha recuperado el terreno entre las ruinas. |
| `smart_ancient_pavement.png` | Pavimento tecnológico antiguo: losas oscuras con juntas geométricas, desgaste y marcas discretas de una civilización olvidada. |
| `smart_broken_pavement.png` | Versión rota del mismo pavimento: mismas proporciones y paleta, con grietas, piezas erosionadas y huecos rellenos de material oscuro. |

Son tres bloques independientes, no variantes de un bloque del bosque. Los dos pavimentos están registrados y tienen modelos, items, drops y entrada en creativo. Sus texturas iniciales son provisionales y se pueden reemplazar directamente. No se modificaron las texturas originales usadas como punto de partida.

Preparar PNG cuadrados, preferiblemente de 32 × 32, opacos, sin perspectiva ni sombras externas, con estilo Minecraft y bordes que permitan repetición. Los dos pavimentos deben parecer versiones del mismo suelo. La distribución intercala estos tres materiales y metal ruinoso (`smart_ruined_metal`) de manera aleatoria pero reproducible bloque a bloque: aproximadamente 40 % suelo, 30 % pavimento roto, 20 % pavimento ancestral y 10 % metal ruinoso, con variaciones locales pequeñas. Ocupa las primeras capas de los chunks nuevos; debajo se mantiene la roca Smart de la dimensión. Las zonas ya exploradas no se repintan.
