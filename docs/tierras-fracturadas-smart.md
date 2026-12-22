# Offline Banned Lands

Se desarrolla el bioma existente `smartcraft:smart_fractured_lands`. La dimensión conserva sus dos biomas y no registra `smart_core_ruins`.

## Terreno y materiales

Una etapa de generación exclusiva de sus columnas crea mesetas onduladas, cañones, fallas y acantilados mediante ruido continuo con coordenadas deformadas. Se eliminaron los escalones de 14 bloques: los cañones tienen pendientes más amplias y las grietas secundarias son menos profundas. El relieve también se suaviza cerca de los límites con otros biomas. Solo trabaja durante la generación de chunks nuevos; no transforma chunks ya explorados.

El perfil interior suele ocupar cotas aproximadas de Y=35 a Y=110, con variaciones continuas de altura. La capa superficial de 1 a 3 bloques combina únicamente `smart_fractured_soil`, `smart_ancient_pavement`, `smart_broken_pavement` y, solo en la cara superior, `smart_ruined_metal`. Las fallas superficiales y los pequeños afloramientos de los cristales usan pavimento roto. Se eliminan la ceniza, la corteza y la roca fracturada de esta mezcla superficial, y este bioma deja de añadir vetas de roca fracturada. La roca Smart profunda se conserva como subsuelo geológico.

Los cuatro materiales se intercalan bloque a bloque según una selección determinista por semilla y coordenadas, con proporciones aproximadas de 40 % suelo fracturado, 30 % pavimento roto, 20 % pavimento ancestral y 10 % metal ruinoso. Un ruido de escala pequeña altera ligeramente las proporciones locales sin separar el suelo en grandes zonas de un solo material. Las fallas no fuerzan franjas uniformes en la cara superficial. Se usan en el terreno principal; las islas tienen su propia `smart_floating_stone`, incluidas las coronas, el cuerpo y los fragmentos rocosos. Sus cornisas y ruinas conservan sus materiales arquitectónicos.

| Bloque nuevo | Recurso visual inicial | Función |
| --- | --- | --- |
| `smart_fractured_soil` | `smart_fractured_soil.png`, copia inicial de `smart_burned_stone.png` | Suelo rocoso oscuro propio |
| `smart_ancient_pavement` | `smart_ancient_pavement.png`, copia provisional de la piedra pulida | Restos de suelo construido por la civilización antigua |
| `smart_broken_pavement` | `smart_broken_pavement.png`, copia provisional de los ladrillos antiguos | El mismo pavimento deteriorado, roto y parcialmente deshecho |
| `smart_floating_stone` | `smart_floating_stone.png`, textura aportada sin modificar | Roca exclusiva de las islas de Tierras Fracturadas y sus fragmentos |
| `smart_ancient_bricks` | `smart_ancient_bricks.png`, textura propia aportada | Arcos, puentes y plataformas |
| `smart_polished_stone` | `smart_polished_stone.png`, textura propia aportada | Cimientos, pisos y acabados |
| `smart_rune_bricks` | `smart_rune_bricks.png`, textura propia aportada | Símbolos luminosos; luz de bloque 9 |
| `smart_crimson_sprouts` | Copia de raíces carmesí, en un modelo pequeño | Vegetación roja baja y poco frecuente |

Los recursos originales de `smart_stone` y `smart_fractured_stone` no se sustituyen. Las texturas copiadas tienen nombres propios y pueden reemplazarse después. Los tres bloques arquitectónicos tienen recetas; el suelo y los brotes se obtienen del bioma o del inventario creativo.

## Decoración y ruinas

Los cristales conservan sus seis variantes existentes. Se agrupan en conjuntos separados, con algunas puntas sobre pequeños afloramientos de roca fracturada. No se añaden árboles al bioma.

Las ruinas del suelo se seleccionan de forma determinista en celdas de 112 bloques, con una probabilidad inicial del 55 %, sujeta a bioma y pendiente. Entre las candidatas se reparten arcos rotos (38 %), torres resonadoras (26 %), puentes partidos (22 %) y plazas monumentales (4 %); el 10 % restante queda vacío tras trasladar la arquitectura suspendida al generador de islas. Cada chunk construye únicamente su propia porción, para conservar continuidad sin forzar la carga de chunks vecinos.

- Arcos: dos columnas y una corona parcialmente destruida, unos 13 bloques de alto.
- Torres: entre 20 y 28 bloques, con pisos incompletos, pilares, resonadores y bandas rúnicas.
- Puentes: 25 bloques de largo, dos mitades sostenidas por pilares y un hueco central.
- Ruinas monumentales: plaza de unos 21 bloques con ocho columnas de distintas alturas.
- Fragmentos suspendidos: islas compactas con pequeñas plataformas, columnas rotas y partes de arcos, generadas por el sistema descrito a continuación.

El gran cubo dimensional y su anillo conservan su implementación anterior; esta etapa no incorpora otra estructura de ese tipo.

## Islas compactas de Tierras Fracturadas

`SmartFracturedIslands` sustituye las islas grandes únicamente en este bioma. El Bosque carmesí conserva su generador, sus materiales y sus lagunas.

La roca natural de estas islas usa exclusivamente `smartcraft:smart_floating_stone`, con modelo cúbico, drop propio, minería con pico e inventario creativo. No sustituye el suelo fracturado ni los pavimentos del terreno principal. Los brotes y cristales admiten esta piedra como soporte y la recuperación de emisores reconoce tanto el material nuevo como los suelos de versiones anteriores. Las islas guardadas no se reconstruyen: el nuevo material del cuerpo aparece en chunks nuevos o en la isla del comando de prueba.

- Diámetro nominal de 12 a 28 bloques, con contornos de cinco a ocho lados, bordes mellados y orientación variable.
- Cuerpo de roca de 5 a 12 bloques de grosor total, corona irregular y parte inferior estrechándose hacia una punta. Las esquirlas desprendidas no forman parte de esta medida.
- Celdas de 96 bloques, con espacios vacíos, islas aisladas y pequeños grupos de dos o tres. Los contornos quedan separados tanto dentro del grupo como entre celdas.
- Altura ajustada al relieve local: el cuerpo principal queda aproximadamente a 9–17 bloques sobre la cota más alta de su entorno, para parecer sostenido por la luz central. Sobre un lago se mide desde la superficie del Darkgocum (Y=67), no desde el fondo. Los fragmentos inferiores pueden quedar más cerca del suelo.
- Aproximadamente el 58 % incorpora una pequeña plataforma incompleta y columnas o restos de arcos, usando los ladrillos antiguos, piedra pulida, pilares y ladrillos rúnicos existentes.
- Fragmentos de roca junto al borde y, en algunas islas, pequeñas esquirlas flotando debajo.
- Todas las islas compactas contienen un emisor dimensional: un solo haz central carmesí de grosor medio, con luz propia y minibloques de roca flotando alrededor. El efecto no usa textura de beacon ni tiene colisión. Véase [rayos dimensionales](rayos-dimensionales-smart.md), incluida la isla de prueba actualizada.

La forma es determinista por semilla y se construye por porciones de chunk. No modifica el terreno principal ni reconstruye las islas que ya estaban guardadas en chunks antiguos. La actualización arquitectónica utiliza la lámina detallada de referencia aportada posteriormente.

### Arquitectura basada en la lámina de referencia

La actualización arquitectónica integra los seis PNG aportados, incluido `smart_rune_bricks.png`. Las islas nuevas tienen una cornisa siguiendo el borde poligonal, escaleras invertidas, losas, parapetos rotos, paneles rúnicos y siete contrafuertes inferiores de distintas longitudes. La roca añade tres lóbulos para evitar que todas las bases tengan forma de cono único.

Se registran `smart_ancient_stairs`, `smart_ancient_slab` y `smart_ancient_wall`, con recetas, drops e inventario creativo. Comparten `smart_ancient_bricks.png` y no requieren texturas adicionales. Las losas dobles entregan dos losas.

Las islas con ruinas alternan patio con varias columnas, torre resonadora y arco parcialmente destruido, con bases anchas, capiteles, muros estrechos, cristales y brotes. Las otras conservan composiciones sencillas con cornisa y decoración. El renderizado dibuja un aro carmesí bajo la punta central y un segundo aro fragmentado, conservando un solo haz grueso y los fragmentos flotantes.

La construcción completa aparece en chunks nuevos o mediante `/smartcraft energy_island_test`; las islas ya guardadas no se reconstruyen. El aro y las nuevas texturas también pueden verse en emisores y bloques existentes tras actualizar el cliente. La apariencia y la comparación final con la referencia requieren revisión dentro de Minecraft.

## Verificación en el juego

El cielo del bioma utiliza `textures/sky/smart_sky_ruins.png`, con transición espacial y temporal al cruzar sus límites. Su atmósfera y la iluminación visual del terreno son más claras que en el Bosque carmesí. El ajuste se aplica en el cliente por bioma, sin cambiar la luz global de la dimensión ni las reglas de aparición de criaturas. La capa adicional de nubes del bosque se desvanece al entrar en Tierras Fracturadas para dejar visible el nuevo panorama.

1. Iniciar con la versión actualizada del mod y entrar en la Dimensión Smart.
2. Usar `/locate biome smartcraft:smart_fractured_lands` y desplazarse a una zona sin explorar previamente. El comando puede localizar un área antigua: en ese caso continuar hacia chunks nuevos.
3. Revisar mesetas, cañones, cambios de material y ruinas en una extensión amplia. Las ruinas monumentales son deliberadamente poco frecuentes.
4. Volver al Bosque carmesí y comprobar sus árboles y cursos de agua.

Las pruebas de servidor cubren el perfil de terreno, los cimientos de las ruinas, la generación de suelo en un chunk real de la dimensión y la ausencia de modificaciones al aplicar la etapa de relieve sobre un chunk de bosque. La apariencia final requiere revisión en el cliente de Minecraft.

El nivel de generacion del fluido superficial Darkgocum sube cuatro bloques: de Y=63 a Y=67. Las comprobaciones de terreno seco para vegetacion y estructuras usan este mismo nivel. El cambio afecta chunks nuevos.

La niebla ambiental de Tierras Fracturadas toma el violeta del cielo (#2B1B36), con alcance maximo de 96 bloques y entrada gradual al cambiar de bioma. La niebla de inmersion en fluidos y las nubes del monumento conservan sus efectos propios. El musgo superficial reduce otro 30% su probabilidad: de 7,68% a 5,376% en zonas aptas; cristales y brotes mantienen su frecuencia.

Ajuste visual posterior: niebla desde cerca del jugador hasta 64 bloques (antes 96). Se agrega un resplandor solar difuso ambar en direccion al monumento, dibujado detras del anillo y de las siluetas PNG, sin disco solar vanilla. Es un efecto de cielo; no cambia la luz de bloques. Pendiente de revision visual en cliente.

Refinamiento de atmosfera: niebla mas suave, desde unos 3 bloques hasta 88, conservando presencia cercana. El resplandor detras del anillo ahora es rojo. Las particulas ambientales se sustituyen por polvo tenue gris violaceo de escala 0,2 y probabilidad 0,006, para crear motas diminutas suspendidas en el aire.

Curva de niebla personalizada: 1 bloque=10%, 10=15%, 25=31%, 44=59%, 64=85%, 88=100%. Interpolacion continua por tramos entre puntos. Se integra mediante assets/minecraft/shaders/include/fog.glsl, activada unicamente por el marcador de niebla del bioma; el resto conserva el calculo vanilla. Los shaders externos que reemplacen ese include pueden ignorar la curva. Valores y monotonia verificados; pendiente inspeccion en Minecraft.

Curva vigente: 1 bloque=20%, 10=30%, 25=40%, 44=59%, 64=75%, 88=90%. Sustituye la tabla anterior; a partir de 88 bloques permanece al 90%. Interpolacion continua por tramos. Valores y monotonia verificados.
