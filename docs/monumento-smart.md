# Monumento Smart gigante (versión 24)

El centro del cubo está en **(1280,1536,-1792)** de smartcraft:smart. En la versión 11 todo el
monumento, junto con la capa de nubes y su niebla, volvió a su altura original: entre las
versiones 7 y 10 estuvo 400 bloques más abajo (Y=1136), y al alejarse la proyección se veía baja.
El anillo tiene radio exterior 768 (≈1537 bloques de diámetro) y **96 bloques de
ancho**. La plataforma central está en Y=1272 y su aguja inferior baja hasta
Y≈1140, dentro del mar de nubes. Las torres (con su aguja) llegan hasta Y≈1855.
El cubo renderizado tiene 288 bloques de lado, antes de aplicar su rotación.

La altura construible de esta dimensión es de -64 a 1983. El terreno natural
conserva sus ajustes de ruido de 384 bloques. El Overworld no cambia.

Para visitar la plataforma central:

```mcfunction
/execute in smartcraft:smart run tp @s 1280 1275 -1792
```

Para visitar el tramo oriental del anillo:

```mcfunction
/execute in smartcraft:smart run tp @s 2000 1660 -1792
```

## Diseño

- **Círculo pixelado** (versión 10): la planta del anillo está hecha de píxeles de 24×24
  (2×2 bloques gigantes de 12, constante `STEP`), en una retícula centrada en el anillo. Una celda forma parte
  de la banda si su centro cae dentro de ella. Todas las caras son rectas y alineadas a
  los ejes, y el contorno avanza escalón a escalón, como un círculo hecho en Minecraft.
  Dentro de la banda, las posiciones se miden con la distancia (Chebyshev) a ese contorno
  escalonado, así los muros de 4 bloques, las terrazas de la quilla, las luces y el canal
  central siguen los escalones. Las juntas, ventanales (uno por salón cada 8 bloques
  gigantes), almenas, pilares, estalactitas y los tramos rotos se alinean con la misma
  retícula, y las torres se centran en un bloque gigante. La pendiente de ~9° sigue
  siendo continua por columna, para que los salones se puedan recorrer.
- **Cubierta de cubos gigantes**: la cubierta es la cara superior de los bloques gigantes,
  con las juntas oscuras de la retícula de 12 y la textura de pixel art de cada bloque
  (leída como (x, z)). Desde arriba el anillo parece un mosaico de cubos enormes. Las
  terrazas elevadas conservan sus runas, también cruzadas por las juntas.
- **Materiales** (versión 6): ladrillos antiguos Smart, piedra pulida, pavimento
  antiguo y pilares Smart. No queda mampostería de pizarra de Minecraft.
- **Ilusión de bloques gigantes** (pixel art ampliado, versión 8): toda la mampostería de la banda sigue una
  retícula de 12 bloques (a lo largo del anillo, a lo ancho y en altura), marcada
  con juntas de 1 bloque de piedra Smart (el mismo morado, más oscuro; método
  `joint()`). Cada bloque gigante lleva una textura de 12×12 diseñada a mano
  (`TEXTURES` en `SmartMonumentShape`), con un bloque Smart por píxel, como una
  textura de Minecraft ampliada:
  - Liso (6/20), panel en relieve (4/20), ladrillos en dos hiladas (4/20), cuatro
    losas (3/20), agrietado con brasas de piedra fracturada (2/20; la mitad
    reflejada) y rúnico con un rombo de ladrillos rúnicos luminosos (1/20).
  - Paleta por brillo de textura: junta de piedra Smart (32), surcos y argamasa de
    tierra fracturada (36), piedra pulida (40), ladrillo antiguo (43), pavimento
    antiguo (46) y pavimento roto (47). El dibujo se hace con los tonos oscuros, que
    son los que más contrastan en esta paleta morada tan estrecha.
  - Cada bloque gigante se desplaza un tono más oscuro o más claro, y la base se
    salpica un tono hacia arriba o hacia abajo, para que los vecinos se distingan.
  - Fila superior y columna izquierda claras, fila inferior y columna derecha
    oscuras (bisel). Las caras laterales leen la textura como (arco, altura) y la
    cara inferior de la quilla como (arco, ancho).
  - La proyección lejana no puede dibujar píxeles: conserva juntas anchas y un
    bisel de tres franjas por bloque. Las juntas
  a lo ancho quedan del lado que mira al centro, así las caras de los escalones de
  la quilla siempre muestran bloques gigantes. La quilla baja en escalones enteros de 12
  (-120, -144, -156, -168) y algunos bloques gigantes cuelgan 12 más. De lejos, el
  anillo parece hecho de pocas decenas de bloques enormes, como en las imágenes de
  referencia.
- **Luces con Conducto Smart**: tuberías unidas de varios bloques de ancho, para
  que no se vean como una línea diminuta a distancia:
  - Una sola franja gruesa en el medio de ambas caras: una hilada entera de bloques
    gigantes (-48..-38, 11 de alto), continua alrededor de todo el anillo. Pocas luces
    pero gruesas, como en el arte conceptual. Las tuberías siempre son continuas:
    pasan por encima de las juntas de los bloques gigantes, nunca se cortan.
  - Los ventanales llevan marco de piedra pulida, sin luz.
  - Canal central de 5 de ancho en la cubierta.
  - Tres líneas de 3 de ancho bajo la quilla, visibles desde abajo.
  - Anillos en los pilares de los salones, bordes de las rampas y de la plataforma.
  - En la proyección lejana, las tuberías se dibujan con la textura neón teñida de
    rojo brillante, y las caras luminosas se vuelven a dibujar encima del velo de
    lejanía: las luces atraviesan la niebla, como en el Nether. Como la proyección toma una columna cada 4 bloques, ahí las
    bandas, franjas y anillos de tubería ocupan todo el grosor del muro o de la
    torre, para que ninguna muestra se las salte. Las juntas se dibujan como ladrillo
    sombreado (una celda de 4 bloques no puede mostrar una línea de 1) y el interior
    visto por los ventanales, oscuro.
- **Banda hueca de dos pisos**, 96 de ancho, inclinada ~9°
  (`y = x · 0.16`). Corte, desde la cubierta (0) hacia abajo:
  - Techo/cubierta de -3 a 0: pavimento antiguo, canal central de tubería, terrazas,
    montículos y parapetos almenados (+5) en ambos bordes.
  - **Salón superior** de -43 a -4 (40 de alto).
  - Piso intermedio de -49 a -44.
  - **Salón inferior** de -89 a -50 (40 de alto).
  - Piso de -95 a -90. Muros de 4 bloques de grosor.
  - Quilla escalonada bajo el piso: -120 junto a los muros y -168 bajo el
    centro, con estalactitas colgantes de punta brillante.
  - Alto total: ~125 en los bordes y ~168 en el centro, más estalactitas.
  - En ambos salones: dos hileras de pilares de 5×5 cada 32 bloques, líneas de
    luz en piso y techo (sin zonas oscuras para mobs) y una fila de ventanales de
    14×24 por salón en ambos muros, cada 96 bloques de arco.
- **4 tramos rotos** (~31°, 113°, 210°, 300°) de 9° con bordes dentados y
  desmoronados, y 160 bloques flotantes de escombro. Otros 260 cubos flotan
  alrededor de todo el anillo.
- **8 sectores y 8 torres** (versión 13): las rampas llegan al centro de cuatro sectores (0°, 90°, 180°,
  270°) y las torres se levantan en los **límites entre sectores** (22,5° + 45°·k). Los tramos rotos
  quedan en el centro de los otros cuatro sectores (45°, 135°, 225°, 315°), lejos de las torres.
  Cada torre es la puerta entre dos sectores: dentro de la banda, un mamparo cierra ambos salones a
  cada lado de la torre, así que solo se pasa de un sector al otro por sus portones (14×16 bloques desde la versión 15).
- **Torres** cuadradas de 72×72 (6×6 bloques gigantes, 3×3 píxeles de la planta, centradas en un
  píxel), de 136 a 160 bloques sobre la cubierta, con el perfil escalonado del arte conceptual:
  - **Base** de 72 hasta 52 bloques sobre la cubierta: en cada cara un **cuadrado enorme de luz**
    hundido (marco de 3 bloques de tubería alrededor de un fondo oscuro de 30×30), moldura tallada,
    cuatro placas con resonador en sus esquinas y dos líneas de luz a cada lado.
  - **Cornisa** volada (74–76) y **fuste** de 48 con una línea de luz al medio de cada cara; bajo la
    siguiente cornisa cuelgan estandartes rojos y negros y cadenas.
  - **Campanario** de 54 (56 de alto) con un **hueco cuadrado enorme** (20×20) que atraviesa cada
    cara, enmarcado en luz, con moldura y placas de resonador en las esquinas; cuatro torretas en las
    esquinas (hasta 60 de ancho) con líneas de luz verticales a ambos lados del hueco.
  - **Corona:** cornisa y parapeto con almenas, cuatro pináculos sobre las torretas con farol
    luminoso y punta brillante, y una aguja central escalonada (32 a 2 de ancho) con líneas de luz.
  - **Por dentro** (versión 15, `SmartMonumentTowerHalls`): una escalera cuadrada rodea una columna de luz desde abajo
    hasta el mirador, con una planta en cada parada: sala de máquinas (salón inferior: depósitos, bombas y galería) |
    sala del sector (salón superior: cuatro guardianes colosales) | salón de los héroes (cubierta: bustos y árboles) |
    archivo | cuartel | arsenal (solo en las cuatro torres altas) | mirador en el campanario, y una escalera de mano al techo.
  - **Entre sectores:** dos portones de 14×16 en cada salón, con marco de luz y alfombra. Donde la inclinación deja el
    piso vecino más alto o más bajo, una escalinata ancha salva la diferencia (antes, en cuatro torres, las puertas
    quedaban a seis bloques del suelo). Las otras dos caras llevan ventanales de vidrio rojo.
  - Bajo la quilla, una cornisa y una aguja colgante escalonada de 132 a 180 bloques, con una línea de
    luz por cara y una caja luminosa cerca de la punta brillante.
- **Sector I — Gran Hangar de Despliegue** (rehecho en la versión 15, `SmartMonumentSectorOne`): el interior de la banda
  en el sector este (entre las torres de -22,5° y 22,5°), donde llega la rampa de la arena. Pisos planos, planta
  simétrica y salas amuebladas; el detalle sala por sala está en `docs/sector-1-hangar.md`.
- **Sector II — Planta de Distribución Energética** (versión 16, `SmartMonumentSectorTwo`): el sureste, con cuatro válvulas que
  la encienden por partes. Detalle en `docs/sector-2-planta.md`.
- **Sector III — Prisión** (versión 17, `SmartMonumentSectorThree`): el sur, con un pozo de nueve niveles de celdas y tres
  llaves. Detalle en `docs/sector-3-prision.md`.
- **Sector VI, la Contención fracturada** (versión 21): 21 plantas, la grieta y cuatro anclas, al noroeste. Detalle en
  `docs/sector-6-contencion.md`.
- **Sector VII, el Archivo del Offline** (versión 22): 30 plantas, el Gran Libro y cuatro tomos, al norte. Detalle en
  `docs/sector-7-archivo.md`.
- **Sector VIII, el Centro de mando** (versión 23): 24 plantas y el Puente de mando, tres terminales y el Comandante, al noreste.
  Detalle en `docs/sector-8-mando.md`.
- **Misión del hangar, el último despegue** (versión 24): nave, grúa, puerta de lanzamiento y el caminante que se levanta.
  Detalle en `docs/sector-1-hangar.md`, apartado 6b.
- **Sector V, la Fábrica de guardianes** (versión 20): 30 plantas, el Titán y tres líneas de producción, al oeste. Detalle en
  `docs/sector-5-fabrica.md`.
- **Sector IV, los Laboratorios** (versión 19): 23 plantas y una esfera de contención en el tramo roto. Detalle en
  `docs/sector-4-laboratorios.md`.
- **Colores por sector** (versión 18): por fuera el anillo es igual; por dentro cada sector tiene su color y su ambiente.
  Detalle en `docs/colores-sectores.md`.
  - Arriba: gran hangar con seis naves y máquinas, escalera imperial y guardián colosal, puerta de lanzamiento con
    plataforma al aire libre, control de vuelo, cuarteles, hangar auxiliar, arsenal, dos galerías con jardín, aduana,
    cámara del comandante y dos vestíbulos.
  - Abajo: núcleo de distribución, depósitos, línea de ensamblaje, bombas, fundición, almacenes, zona de carga,
    residuos y cámara de emergencia con habitación secreta.
  - Cofres y parte de los barriles llevan botín. Mobs y mecanismos vendrán después.
- **4 rampas** de 15 de ancho desde la plataforma hasta la banda, con barandas,
  línea central brillante y pilones colgantes cada 64 bloques.
- **Plataforma central: arena de combate** (versión 12, `SmartMonumentArena`), radio 72 a Y=1272,
  casco cónico y aguja de luz de 90 bloques debajo. Zonas concéntricas (las medidas del encargo,
  pensadas para radio 48, se escalaron ×1,5):
  - **Núcleo** (radio 0–7): marca de invocación a ras del suelo: rombo y cuadrado de tubería roja,
    resonador central (el marcador del núcleo), cuatro puntos cardinales de resonador y un bordillo
    de losas (medio bloque) abierto hacia las cuatro líneas radiales. Nada se levanta en el centro.
  - **Arena principal** (8–37): suelo plano sin agujeros ni obstáculos, losetas anulares de pavimento y
    ladrillo en damero con juntas oscuras, algunas baldosas rotas y 14 grietas fijas (piedra
    fracturada, pavimento roto y tramos brillantes), solo en la superficie.
  - **Anillos de energía** en los radios 10, 39 y 63: línea de luz de 1 bloque entre bordes de
    piedra pulida, resonadores a intervalos (cada 45°, 22,5° y 15°) y algunos cortes por deterioro.
    Cuatro líneas radiales de tubería, alineadas con las rampas, los cruzan con un resonador.
  - **Cinturón ceremonial** (40–49): bordes oscuros, línea de luz discontinua y 16 placas de 5×5
    (marco de luz y resonador central) cada 22,5°.
  - **Zona exterior** (50–64): pavimento gastado, montones de escombros y ocho ruinas a radio 56,
    a 22,5° de las rampas: dos arcos ceremoniales con estandartes rojos y cadenas (uno medio
    derrumbado), cuatro obeliscos con conductos de luz y cadenas (uno partido, con su punta caída)
    y dos pilares rotos de alturas distintas.
  - **Perímetro** (65–72): escalón de losas, banco de escaleras y parapeto de 2–3 bloques con
    almenas y pequeños pilares; torres de puerta con conducto de luz y gran resonador junto a cada
    rampa (las entradas quedan abiertas y a ras); por fuera, franja de luz discontinua y ocho
    contrafuertes con conducto vertical, resonador grande arriba y dos estandartes (rojos y negros).

## Núcleo (planeta cúbico)

El cubo de 288 bloques no está hecho de bloques, porque Minecraft no puede rotar
bloques. Es un objeto dibujado con colisión propia (`SmartCore`): una caja
orientada que comparte la misma rotación que el render, así que lo que se ve es
exactamente lo que es sólido.

- Gira alrededor de su eje inclinado (18° en Z, 12° en X) a **0,1625°/tick**,
  un 25 % más rápido que antes: una vuelta cada ~1 min 51 s.
- La cara superior (inclinada ~21,6°) es un suelo: se puede caminar y saltar sin
  resbalar, y el giro arrastra al jugador. Las caras laterales son muros.
- La física corre en el cliente del jugador (el movimiento de los jugadores lo
  decide el cliente). El servidor reinicia su detector de vuelo mientras el
  jugador está apoyado, para que no lo expulse en servidores dedicados.
- **La invocación de Darkgo lo hace explotar** (ver «Invocación en la arena» en `docs/darkgo.md`). No está
  durante la pelea, así que no tiene colisión, y se rearma creciendo en 6 s cuando la pelea termina.
- No se puede picar ni colocar bloques contra él. Mobs, objetos tirados y otras
  entidades lo atraviesan; solo es sólido para los jugadores.

## Generación

Los chunks nuevos reciben el anillo durante la generación normal del mundo, con el
feature `smartcraft:smart_monument` (último paso de decoración de ambos biomas). Un
chunk siempre llega completo; no depende de cuánto tiempo siga cargado.

Para los mundos existentes, `SmartMonumentGeneration` completa cada chunk la
primera vez que se carga. Usa una cola sin duplicados y un presupuesto de 4 ms
por tick. Los chunks de la versión 2 se limpian: solo se retiran los bloques del
anillo antiguo que siguen intactos y que el diseño nuevo no ocupa. Después de esa
pasada, los cambios del jugador se conservan. Se respetan los contenedores.
Los chunks de la versión 18 solo cambian en el Sector IV (`LegacySmartMonumentV18`).
Los chunks de la versión 17 solo cambian en los tres primeros sectores (`LegacySmartMonumentV17`).
Los chunks de la versión 20 solo cambian si tocan el Sector VI (`LegacySmartMonumentV20`, `docs/sector-6-contencion.md`).
Los de la versión 21 cambian en el Sector VII y, en los sectores IV a VI, solo en el primer peldaño de las escaleras
(`LegacySmartMonumentV21`, `docs/sector-7-archivo.md`).
Los chunks de la versión 19 solo cambian si tocan el Sector V, la fábrica (`LegacySmartMonumentV19`, `docs/sector-5-fabrica.md`).
Los chunks de la versión 16 solo cambian si tocan el Sector III (`LegacySmartMonumentV16`).
Los chunks de la versión 15 solo cambian si tocan el Sector II o una torre (`LegacySmartMonumentV15`).
Los chunks de la versión 14 solo cambian si tocan el sector del hangar o una torre (`LegacySmartMonumentV14`); los
muebles que puso el anillo se cambian solo si siguen vacíos.
Los chunks de la versión 13 solo cambian si tocan el sector del hangar (`LegacySmartMonumentV13`).
Los chunks de la versión 12 solo cambian si tocan una torre (vieja o nueva) o un tramo roto (viejo o
nuevo); se actualizan desde `LegacySmartMonumentV12` con el mismo cuidado.
Los chunks de la versión 11 solo cambian si tocan la plataforma central, una torre o un tramo roto: la plataforma
lisa y las torres anteriores (guardadas como `LegacySmartMonumentV11`) pasan a la arena y a las torres
nuevas con el mismo cuidado; el resto no se toca.
Los chunks de la versión 10 (el anillo actual a Y=1136, guardado en `LegacySmartMonumentV10`)
se limpian donde estaba y se reconstruyen a Y=1536, con el mismo cuidado. Los chunks de la versión 9 (escalones de 12 y cubierta lisa, guardada en
`LegacySmartMonumentV9`) y los de las versiones 7 y 8 (círculo liso; caras salpicadas en la 7, pixel art en
la 8, guardado en `LegacySmartMonumentV8`) pasan al círculo pixelado sin deshacer el
trabajo del jugador: los bloques del diseño anterior se cambian o retiran solo si siguen
intactos, y los bloques nuevos se colocan solo donde hay aire.
Los chunks de la versión 6 (el mismo anillo, 400 bloques más arriba) se limpian
donde estaba el anillo viejo y se construyen a la nueva altura. Los chunks de las versiones 3 (banda maciza), 4 (un solo salón) y 5 (dos salones de
pizarra) se limpian del mismo modo al pasar a la versión 6; los bloques que el
diseño nuevo ocupa se reemplazan por los materiales nuevos.

## Renderizado

Desde cualquier altura se ve el anillo en **3D**: una malla simplificada (celdas
de 4×4×4) generada en segundo plano al entrar en la dimensión. Mientras se prepara
(unos instantes), se muestra `ring_structure.png` como sustituto.

La malla se divide en baldosas de 64×64×64, y cada una en **columnas de un chunk**. Cada columna cede a los
bloques reales por su cuenta, en cuanto se dibujan de verdad: su chunk y los cuatro vecinos cargados, generados y
compilados, dentro de la distancia de renderizado (contada en secciones, también en vertical) y del plano lejano.
Así no queda un hueco donde los bloques reales aún no existen.

- **Sobre las nubes** (en el anillo) la proyección se retira hasta donde llegan los bloques reales. Antes solo lo
  hacía hasta unos 100 bloques, donde casi no hay niebla, y más allá se veía **detrás** de los bloques: en los
  cuatro tramos rotos, sin muros que la taparan, parecía otro anillo flotando a lo lejos.
- **Bajo las nubes** sigue mandando también la zona sin niebla (`clearDistance`).
- `ClientLevel.hasChunk` devuelve siempre `true`: para saber si un chunk está, `getChunkSource().hasChunk`.

**Rendimiento** (medido el 2026-12-23): las caras de la malla se calculan en otro hilo y se suben a la tarjeta
gráfica con un tope de 3 ms por fotograma; solo se dibujan las baldosas que mira la cámara. Las cúpulas del cielo, el
resplandor y el mar de nubes son mallas fijas (`SmartSkyMesh`) que se giran o desplazan, en vez de calcularse vértice
a vértice en cada fotograma (era más de la mitad del trabajo). Las tuberías se dibujan con los marcos unidos
(`SmartPipeShape.drawn`), con la misma superficie y menos caras.

**Tamaño de decoración:** a más de 1.500 bloques del centro (`DECOR_DISTANCE`), la
proyección conserva el tamaño aparente que tiene a esa distancia: no se encoge al
alejarse, como una decoración fija en el cielo. Más cerca sigue la perspectiva real y
crece al acercarse. En ese rango nunca hay bloques reales (la distancia supera el
radio más la máxima distancia de renderizado), así que no se nota el cambio.

**Material lejano único:** la proyección no usa las texturas de los bloques. Usa
`smart_ring_far_stone.png` (piedra morada suave, repetible, sin detalle fino, con el
color medio de la mampostería real) y `smart_ring_far_light.png` (luz casi blanca,
teñida de neón para tuberías y de rojo para resonadores). Cada celda conserva un
leve tono según su material, así los bloques gigantes siguen leyéndose. Es igual en
todos los biomas.

**Perspectiva atmosférica:** sobre la proyección se pinta un velo de color fijo
(carmesí malva, `HAZE_COLOUR`, igual en todos los biomas), que crece con la distancia (desde 100 bloques hasta un 80 % a 900;
constantes `HAZE_*` en `SmartMonumentRenderer`). Aplana el detalle y tiñe el anillo
como el aire a lo lejos. Sobre las nubes se reduce a una cuarta parte, porque ahí el
anillo se explora de cerca.

**Velo por bioma (reemplaza al velo carmesí fijo y a la niebla del 90 %):** una capa plana
del color del cielo que rodea al anillo en cada bioma (`FOREST_SKY` rojo oscuro, `FRACTURED_SKY`
rosa), sin los colores de vértice de la malla, para que no copie el dibujo del anillo. Es
semitransparente para que la estructura se siga apreciando: 35 % en el bosque y 55 % en Tierras
Fracturadas (`FOREST_VEIL`, `FRACTURED_VEIL`), con mezcla gradual entre biomas y a una cuarta
parte sobre las nubes. El planeta (núcleo) recibe solo el 30 % de ese velo (`CORE_VEIL`).
En Tierras Fracturadas se suma la nube `ring_niebla.png`, de cara al observador y con bordes
difuminados, dibujada en modo aditivo: su cuerpo oscuro no suma nada y solo brillan sus vetas
rojas (`MIST_CLOUD_OPACITY`).

El resplandor carmesí detrás del planeta, antes exclusivo de Tierras Fracturadas,
ahora se ve en toda la dimensión (fuerza 0,85, constante `PLANET_GLOW` en
`SmartDimensionSky`); en Tierras Fracturadas sigue a fuerza completa.

Por debajo de las nubes se mantiene la bruma del bioma. Al atravesar la capa densa
(Y 980–1120; nubes de Y 880 a 1240), la niebla se despeja hasta el plano lejano para explorar el anillo.

## Verificación

`MonumentRenderDump` (GameTest) dibuja imágenes ortográficas del anillo, con bloques
reales y con la proyección, usando las texturas del mod. Solo actúa si existe la
variable de entorno `SMARTCRAFT_RENDER_DIR`, que indica dónde guardarlas.

El GameTest verifica la altura, la escala, el ancho de la banda, los límites de la
niebla y las nubes, la generación por chunk, los contenedores y la persistencia.
La apariencia en el cliente necesita revisión visual; la compatibilidad con
shaders externos no se ha verificado.
