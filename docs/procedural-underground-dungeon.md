# La Sapofuerte (dungeon bajo las torres pequeñas)

Minecraft Java 1.20.1, Forge. Código: `worldgen/SmartUndergroundDungeon.java` (plano y geometría),
`worldgen/SmartDungeonGeneration.java` (ubicación y colocación por chunk), `worldgen/SmartDungeonEntrance.java`
(torre guardada). Pruebas: `gametest/SmartDungeonGameTests.java` y `gametest/SapofuerteGameTests.java` (protección,
pisos, dónde aparece Alanreyes).

Es el castillo de la Sapogang y la guarida de **Alanreyes**, el rey oruga. Tiene **cinco pisos fijos** (sin azar en el
número) y el trono siempre está al fondo. La Sapofuerte es **indestructible** (ver *Protección*) y sabe en qué piso está
cada jugador. Alanreyes acecha los laberintos como cambiaformas (agarre, robo, Capullera, forma real) y espera en el trono del Piso 5:
ver `docs/alanreyes.md`.

## Recorrido

Los pisos se cuentan del 1 al 5, como los cuenta el jugador. En el código cada piso es un `level` de 0 a 4
(Piso N = level N−1); `SmartUndergroundDungeon.piso(level)` hace la conversión.

| Piso | level | Nombre | Tamaño | Ambiente |
|---|---|---|---|---|
| 1 | 0 | Las Ruinas | ~87 × 55 | Tranquilo, estilo Undertale: historia en carteles, 2 puzles, sala secreta, 5 cofres, un generador (zombi) |
| 2 | 1 | Laberinto (juguetón) | 141 × 141 | Pasillos de 3, faroles frecuentes, enredaderas. ≥ 22 salones (muchos repetidos, 3 pozos secos de señuelo), cada uno con 3–4 salidas que cierran circuitos para dar vueltas; pasillos casi sin atajos (1,5 % de bucles); el pozo real en cualquier punto a ≥ 85 bloques de la llegada, en una sala de una sola puerta |
| 3 | 2 | **Las Trampas** | 141 × 141 | Pasillos de 3, más callejones sin salida, más barriles y cofres, menos luz; trampas mortales y dos puzles (ver abajo; solo en las Sapofuertes nuevas) |
| 4 | 3 | Laberinto (cacería) | 139 × 139 | Pasillos de 2, muchos bucles para huir, casi a oscuras (faroles de alma), ceniza en el suelo; seda trampa y baldosas ardientes (ver abajo); sin puertas de pistón |
| 5 | 4 | El trono | 141 × 141 | Laberinto oscuro alrededor del gran salón del trono |

1. Se baja la escalera de 3 de ancho de la torre original (no se modifica).
2. **Las Ruinas** (antiguo reino de la Sapogang). Las salas grandes tienen esquinas cortadas (el patio es ovalado);
   en todas cuelgan lianas carmesí y crece musgo al pie de los muros. La luz son bloques de luz invisibles (nivel 9):
   parece luz natural y no aparecen mobs naturales. Recorrido:
   - **Vestíbulo**: columnatas, alfombra roja, cristal en un pedestal, estandartes verdes de la Sapogang, cartel de
     bienvenida y el cartel «Puerta sellada» junto a la salida.
   - **Galería de la Historia** (al este): ocho placas con la historia de la Sapogang (el dictador Mitrox, la rivalidad
     con la Aweonaso Gang, las guerras y los baneos, la caída y las ruinas), velas, runas, estandartes, la estatua
     decapitada de Mitrox, el **Muro de los Baneados** (calaveras) y un atril con el libro *Crónica de la Sapogang*
     (incluye las pistas de los puzles).
   - **Patio del Árbol** (ovalado): árbol carmesí con copa bajo un haz de luz (luz 15), parterres de musgo y brotes,
     caminos de losas, bancos y faroles. A los lados, almacén y sepulcros (generador de zombi).
   - **Sala de las Palancas** — puzle 1: puerta de hierro y tres palancas con cartel («Mitrox el Dictador», «La Aweonaso
     Gang», «El pueblo sapo»). Solo la del Dictador abre; la señal va por una ranura de redstone oculta tras la cornisa.
     En el muro de enfrente, una palanca escondida tras hojas carmesí abre el **Tesoro de Mitrox** (asiento entre oro,
     2 cofres); otro arbusto igual es un señuelo.
   - **Puente de las Runas** — puzle 2: dos rellanos elevados y un estanque de Agua Smart entre ellos con un camino de
     losas sobre columnas. Solo las runas que brillan llegan al otro lado; las ramas de piedra lisa acaban en nada.
     Quien cae solo tiene escaleras de mano de vuelta al inicio.
   - **Sala del Pozo**: torno de madera carmesí y el cartel «No hay vuelta atrás. Abajo reina ALANREYES».
3. **El pozo**: agujero de 3 × 3 sin escalera. Se cae al **Agua Smart** (estanque de 5 × 5 y 4 de profundidad, con la
   superficie a ras del suelo; el fluido anula el daño de caída). No se puede volver a subir. Si el valle obliga a enterrar más los pisos, solo se
   alarga esta primera caída (no se añaden escaleras).
4. **Pisos 2–4**: cada uno es un laberinto de cuadrícula que ocupa todo el piso. Se llega por el estanque de la
   **sala de llegada** y se sale por el **pozo** de otra sala. En el Piso 2 el pozo puede estar en cualquier punto a
   ≥ 85 bloques de la llegada; en los Pisos 3 y 4 está en una esquina lejana (cada piso cambia de esquina).
   Las salas son nodos del laberinto. En el Piso 2 cada salón temático tiene 3–4 puertas y el pozo real solo 1;
   en los Pisos 3 y 4 los salones tienen 2–3 y el pozo 1–2. La sala de llegada tiene como máximo 2. El resto son
   pasillos con giros, cruces, bucles y callejones. Algunos callejones tienen cofre (30 % en el Piso 2, 12 % en el 3,
   22 % en el 4, 12 % en el 5) o una escena pequeña (velas, barril, huesos).
5. **Piso 5**: laberinto hacia el **salón del trono** (41 × 41, hundido 6 bloques, 14 de alto). En las Sapofuertes
   renovadas (ver «Plan renovado») la única entrada está en la pared **este**, justo frente a la gran escalera: se
   entra mirando al trono. Las puertas dan a una
   galería con parapeto que rodea el salón; una gran escalera baja al suelo. Al oeste, una tarima escalonada con el
   trono carmesí, respaldo de runas y oro, resonadores rojos como braseros, alfombra verde (Sapogang) y capullos de
   seda colgando del techo. El centro queda libre para el combate. Dos cofres (recompensa y mejorado).
6. **Salida**: detrás del trono, un pasillo lleva a una escalera de mano que sube hasta la sala sellada de las Ruinas.
   Esa sala da al vestíbulo por una **muralla de metal en ruinas** (`EXIT_WALL_X`): cerrada hasta la primera vez que
   vencen a Alanreyes, rey de la Sapofuerte, en el trono; entonces se hunde como una puerta de pistón y queda abierta
   (`entity/AlanreyesThrone.java`, ver `docs/alanreyes.md`, «Piso 5»).

## Plan renovado (2026-12-20)

Pedido del usuario el 2026-12-20. Solo las Sapofuertes que todavía no tienen ningún chunk generado reciben el plan
nuevo (`SapofuerteVersions.renewed`, guardado con el mundo como `deep`). Las que ya existían lo conservan, para que sus
pisos no queden cortados. `SmartUndergroundDungeon.layout(seed, true)`:

- **Piso 4 con el doble de salones** (18 en la lista: prisiones, tumbas, biblioteca, máquinas, jardín, cristales,
  cuarteles, almacenes, fuente, banquete).
- **Trono con entrada solo por el este:** las puertas del salón solo pueden abrirse desde las celdas del muro este que
  quedan frente a la escalera (`gateOk`).
- **Salón del trono más trabajado** (`royalHall`):
  - postes con faroles de alma a los lados de la escalera y alfombra hasta la puerta;
  - círculo de runas brillantes en el suelo, donde Alan crece;
  - braseros (pilar + resonador) a lo largo de los dos lados;
  - huesos y calaveras al pie de la tarima;
  - pilastras de runas con dintel de oro alrededor de la salida, detrás del trono.

## Trampas del Piso 4

Pedido del usuario el 2026-12-20: trampas, pero **sin cerrar pasillos** como las puertas de pistón del Piso 3. Están en
los pasillos de todas las Sapofuertes con el plan nuevo de Piso 3 (`layout.deep()`), en los chunks que se generan desde
esta versión. Se elige una por celda de pasillo, por hash (`p4Trap`). No hay ninguna a menos de 8 bloques de la sala de
llegada ni del pozo, ni en los callejones sin salida.

- **Seda trampa** (`sapofuerte_snare`, 9 % de las celdas, unos 2/3 de sus bloques). Es seda dibujada plana sobre el
  suelo, como una textura, no una telaraña normal.
  - Quien la pisa queda atrapado: casi no puede moverse ni saltar. Se rompe rápido a mano o con cualquier
    herramienta.
  - Rota en supervivencia no desaparece: queda dormida (invisible) y **vuelve a tejerse** a los 25–50 s, nunca bajo
    los pies de alguien.
  - No atrapa a Alanreyes ni a los mobs.
- **Baldosa ardiente** (`sapofuerte_ember`, 7 % de las celdas, en damero). Es una piedra pulida con grietas que brillan
  un poco y a veces sueltan humo.
  - Pisarla sin agacharse te prende fuego 5 s, con un estallido de llamas.
  - Agachado se cruza sin peligro.
  - Es parte de la dungeon: no se puede romper.

## Morir en la Sapofuerte

Quien muere en los Pisos 2–5 reaparece al **inicio del piso donde murió**: junto al estanque de su sala de llegada, del
lado que da al centro de la sala (`worldgen/SapofuerteRespawn.java`, pedido del usuario el 2026-12-20). Las cosas que
soltó quedan donde murió. En las Ruinas (Piso 1) se reaparece como siempre.

## Protección: la Sapofuerte es indestructible

Código: `worldgen/SapofuerteProtection.java`. En supervivencia, **todo bloque que generó la Sapofuerte** es permanente:
muros, suelos y techos de los laberintos, salas, pozos, la torre de la entrada, el cableado de los puzles, la puerta
sellada, la escalera de salida y el Agua Smart de los estanques. Lo que se bloquea:

- **Picar**: la grieta ni empieza (velocidad 0) y el servidor cancela la rotura.
- **Explosiones**: creepers, TNT, bolas de wither, camas, cristales... Los bloques protegidos se quitan de la lista
  de la explosión (el daño a jugadores y mobs sigue igual).
- **Pistones**: un pistón que empujaría o rompería un bloque protegido no se mueve.
- **Mobs que rompen bloques** (wither): cancelado.
- **Cubos**: no se puede vaciar el Agua Smart de un estanque (el pozo de encima se volvería una caída mortal).
- **Herramientas** (hacha, pala, azada): no se puede alterar un bloque protegido.
- **Fruta coral**: no teletransporta dentro de la Sapofuerte (saltaría los muros del laberinto).

Lo que sí se puede romper son los adornos sueltos: cofres, barriles, generadores, velas, telarañas, enredaderas, musgo,
brotes, pasteles, heno y macetas. Los bloques que pone un jugador nunca están protegidos. En creativo se puede editar todo.

Cómo decide: el servidor compara el bloque con el plano exacto (`SmartUndergroundDungeon.slice` del chunk, en caché).
Si el bloque es el que la dungeon generó en esa posición, está protegido. El cliente no tiene el plano: mientras el
jugador está dentro de un piso, solo pone a 0 la velocidad de minado de los materiales de la carcasa (ladrillos,
piedra pulida, pilares, runas, pavimentos, metal en ruinas, ceniza, suelo fracturado, puerta de hierro, librerías).
Por eso, si un jugador pone uno de esos bloques dentro de la dungeon, no podrá volver a romperlo en supervivencia.

Se descartó la Fatiga Minera III del monumento oceánico, porque también reduce la velocidad de ataque y estorbaría
en las peleas.

## En qué piso está cada jugador

Código: `worldgen/SapofuerteTracker.java`. Cada medio segundo el servidor calcula en qué Sapofuerte y en qué piso está
cada jugador (`SmartUndergroundDungeon.levelAt`). Mientras cae por un pozo o sube por la escalera de salida ya cuenta
como el piso de abajo. La torre de encima de las Ruinas no es ningún piso. Consultas para Alanreyes y futuras mecánicas:

- `SapofuerteTracker.of(player)`: la Sapofuerte y el piso del jugador.
- `playersIn(level, site)`: todos los jugadores de esa Sapofuerte, en cualquier piso (arriba y abajo).
- `onLevel(level, site, level)`: los jugadores de un piso.
- `occupied(level)`: las Sapofuertes con alguien dentro.
- `deepest(player, site)`: el piso más profundo que alcanzó. Se guarda en el jugador y sobrevive a la muerte.

El piso propio también se envía al cliente (canal `smartcraft:sapofuerte`).

Comandos de prueba (nivel 2): `/sapofuerte pisos` (quién está en qué piso), `/sapofuerte protegido` (si el bloque que
miras está protegido), `/sapofuerte alanreyes` y `/sapofuerte alanreyes copia <jugador>` (ver `docs/alanreyes.md`).

## Piso 3: puertas de pistón de Alanreyes (hecho)

En el laberinto del Piso 3 se cierran y abren solas aberturas entre pasillos con paredes de metal que suben como
pistones (ver `docs/alanreyes.md`, «Piso 3: las puertas de pistón»; código `worldgen/SapofuerteDoors.java`).

## Piso 3: la Capullera de Alanreyes (hecho)

Es una cámara sellada de 11 × 11 fuera del laberinto del Piso 3, en coordenadas locales x 74..88 y z 15..29, junto al
borde este. Un túnel de 3 de ancho la une con la última columna de celdas del laberinto, a la altura de la fila 17 (en
esa columna nunca hay salas). Allí despierta, envuelto en un capullo, quien pierde el forcejeo con Alanreyes en el Piso 3.
Tiene cuatro spawners irrompibles, una palanca escondida en uno de seis huecos con telaraña y una pared de metal que
la palanca abre. Detalles en `docs/alanreyes.md` («Piso 3: el capullo y la Capullera»); código en
`worldgen/SapofuerteCocoonChamber.java`. Forma parte del plano (`slice`) y `levelAt` la cuenta como Piso 3. No gasta
números del generador aleatorio del plano, así que no cambia el resto de la dungeon. Las Sapofuertes que ya existían
la construyen la primera vez que hace falta.

## Piso 3: Las Trampas (hecho)

Decidido con el usuario el 2026-12-17 y construido el 2026-12-20. El Piso 3 es el piso que **mata**: se mantiene el
laberinto (pasillos de 3, poca luz), pero sus pasillos y salones esconden trampas y dos puzles difíciles. Código:
`worldgen/SapofuerteTraps.java` (plano y funcionamiento), `worldgen/SapofuerteVersions.java` (qué Sapofuertes las
tienen). Pruebas: `gametest/SapofuerteTrapGameTests.java`.

**Diferencia con el diseño:** nada usa cableado de redstone; el servidor mueve las trampas (como las puertas de pistón
de Alanreyes), así no se desarman ni fallan. Todo es indestructible como el resto, también las cabezas de los
pistones. Las trampas se planean con su propio azar a partir de la semilla de la Sapofuerte: no cambian el resto del
plano.

### Solo en las Sapofuertes nuevas

Las fosas y la arena no caben en los 10 bloques que separaban el Piso 3 del 4, así que **los Pisos 4 y 5 bajan 14
bloques** (`DEEP_DROP`) en las Sapofuertes nuevas: el pozo del Piso 3 y la escalera de salida del trono se alargan
solos. Cambiar la altura cortaría las Sapofuertes que ya existen, así que la primera vez que el servidor planea una
Sapofuerte mira los archivos de región: si algún chunk de su huella ya estaba guardado, **conserva el plano viejo**
(sin trampas); si no, recibe el nuevo. La decisión se guarda con el mundo (`smartcraft_sapofuerte_versions`) y no
cambia nunca. Por eso, en un mundo ya explorado, las Sapofuertes que ya visitaste siguen igual:
`/sapofuerte nueva` lleva a la entrada de la más cercana con trampas.

### Trampas

| Trampa | Cuántas | Cómo funciona |
|---|---|---|
| **Fosa de Darkgocum** | 6 | En un pasillo recto, **una** baldosa (igual a las demás) abre el suelo de 3 × 3 de la celda. Se cae a un pozo con **2 de Darkgocum** (sin daño de caída, ahoga, y dentro de la Sapofuerte da **Wither II** en vez de I). El suelo se cierra a los 3 s. La única salida es una **escalera de mano al fondo**, a 6 bloques, bajo una trampilla del pasillo. Pisando las otras baldosas no pasa nada. |
| **Puente de los Pistones** | 1 | Una pasarela de metal de 1 de ancho y 9 de largo sobre una sima de Darkgocum. **Seis pistones** en las paredes (alternando lados) disparan en ola cada 3,6 s y lanzan fuera del puente a quien está a su lado. Hay que cruzar con el ritmo. Elige el tramo que deja detrás una rama del laberinto, y al fondo de esa rama hay un **cofre de recompensa**. Escaleras de mano en las dos puntas de la sima. |
| **Cofre mímico** | ~45 % de los cofres de callejón, mínimo 2 | Cofre trampa: al abrirlo **explota** (fuerza 3, daña pero no rompe nada) y después se abre como un cofre normal. La pista: una **baldosa rota delante**. A los cofres normales del Piso 3 nunca les toca baldosa rota delante. Un cartel en la sala de llegada del Piso 2 lo avisa: «Abajo, un cofre con la baldosa rota delante no es un cofre». No se pueden romper para esquivarlos. |
| **Pasillo de Flechas** | 3 | Un hilo trampa de lado a lado a la altura de los tobillos y **4 dispensadores** en las paredes: al tocarlo, 12 flechas (3 de daño cada una) hacia quien lo tocó. Se puede saltar si se ve. |
| **El Foso de la Sapogang** | 1 (en un salón de 17 × 21 o más) | Un cofre de **recompensa** sobre un pedestal en el centro, rodeado de un mosaico de 9 × 9 con borde de runas. Al pisar el mosaico se abre y se cae (paja abajo) a una **arena sellada** de 13 × 13 y 8 de alto bajo el Piso 3. Llegan **3 oleadas** (zombis; esqueletos y zombis; creepers, esqueletos y zombis; más con más jugadores). Al morir la última, se hunde una **muralla de metal**: detrás, un **cofre mejorado** y una escalera de mano que **sube** a una trampilla de hierro del salón (se abre sola al ganar: la arena no sirve de atajo). Si todos salen o mueren, se reinicia a los 10 s. |

### Puzles

- **Cerradura de las Cuatro Runas**: las puertas del salón del pozo del Piso 3 están tapadas con **muralla de metal**.
  En cuatro salones lejanos entre sí hay una **palanca** en una pared con 1, 2, 3 o 4 **estandartes verdes** al lado.
  Hay que bajarlas **de menos a más estandartes**. Una equivocada **las apaga todas** y le llueven 6 flechas a quien la
  bajó. Con las cuatro, la muralla se hunde (si después alguien apaga una, se cierra otra vez). Un cartel en la sala
  de llegada del Piso 3 da la pista: «El pozo duerme bajo 4 runas: de menos a más estandartes». Las palancas guardan
  su estado: lo resuelto sigue resuelto al reiniciar el servidor.
- **Sala del Eco**: cuatro **campanas** (cada una con su tono) y cuatro **placas de presión** delante. Al entrar,
  las campanas tocan **5 notas**; luego hay que pisar las placas en el mismo orden (30 s). Bien: se hunde una **jaula
  de metal** con un **cofre mejorado**. Mal: **se abre el suelo** bajo las placas a una fosa de Darkgocum (salida por
  escalera bajo una trampilla) y vuelve a empezar en 5 s. Un cartel: «Escucha las campanas y repítelas. No falles».

### Pisos y protección

- Las fosas, la sima y la arena cuentan como **Piso 3** (`levelAt`), aunque estén debajo: Alanreyes, la neblina y
  el rastreo las tratan como Piso 3.
- Darkgocum más fuerte: dentro de cualquier piso de la Sapofuerte da Wither II (`SmartCraft.java`).
- La ruta principal se puede hacer sin caer en nada: el disparador de cada fosa es una sola baldosa, el puente se
  cruza, y el mosaico del Foso deja 3 bloques libres alrededor.

### Para probarlo

- `/sapofuerte nueva`: a la entrada de la Sapofuerte con trampas más cercana.
- `/sapofuerte trampas`: lista las trampas de la Sapofuerte en la que estás, con coordenadas.
- `/sapofuerte trampas fosa|puente|flechas|mimico|foso|runas|eco`: te lleva a la primera de ese tipo.

## Neblina por piso

Código: `client/SapofuerteFog.java`. Dentro de la Sapofuerte, el fondo de cada pasillo se pierde en una neblina que se
espesa a cada piso que bajas. Al cambiar de piso pasa de una a otra poco a poco.

| Piso | Empieza a | Lo tapa todo a | Color |
|---|---|---|---|
| 1 (Ruinas) | 22 bloques | 78 bloques | gris polvoriento |
| 2 | 10 | 50 | gris frío |
| 3 | 5 | 34 | gris verdoso oscuro |
| 4 | 1 | 23 | casi negro |
| 5 (trono) | 2 | 28 | rojo apagado |

Se aplica después de la niebla del bioma fracturado. Nunca aclara una niebla más cerrada: con ceguera u oscuridad (el
desmayo, el apagón de Alanreyes) la vista sigue negra. Dentro del agua no se aplica.

## Salas temáticas

Cada piso elige de su propio grupo: comedor (mesa larga, sillas, velas, pasteles, candelabros), jardín carmesí,
biblioteca-laberinto, fuente de Agua Smart con surtidor de conducto, barracones, sala de máquinas (conductos Smart,
metal en ruinas, núcleo resonador), almacén, gruta de cristales, sepulcros, prisión (piso 3) y sala monumental (piso 4).
Las puertas, los estanques y los pozos reservan su espacio: la decoración nunca bloquea el paso.

## Botín y enemigos

Botín diferido con semilla estable por cofre. Desde el 2026-12-20 (pedido: «mejora los loots de los cofres en los
pisos») la Sapofuerte tiene **sus propias tablas**, mejores cuanto más abajo, en `loot_tables/chests/sapofuerte/`.
Se generan con `node tools/sapofuerte-loot.cjs src/main/resources/data/smartcraft/loot_tables/chests/sapofuerte`
(editar el script, no los JSON). En el código: `worldgen/SapofuerteLoot.java`. La Torre Monumental sigue con las
`fractured_tower_*`.

| Tabla | Dónde | Lo que trae (además de lo básico) | Equipo encantado | Materiales de personaje |
|---|---|---|---|---|
| `piso_1` | Ruinas: cofres normales | comida, antorchas, flechas, hierro, oro, lapislázuli, smartgorita, curación | hierro, nivel 5–15 (35 %) | 2 % |
| `piso_1_tesoro` | Ruinas: sepulcros y un cofre especial | manzana dorada, perlas, algún diamante, libro encantado, aweonanium raro | hierro, nivel 10–20 (60 %) | 3,5 % |
| `piso_2` | Piso 2: salas y callejones | zanahorias doradas, redstone, perlas, pociones de curación y velocidad | hierro, nivel 10–20 (50 %) | 3 % |
| `piso_2_tesoro` | Piso 2: 15 % de las salas | diamantes, manzanas doradas, aweonanium, smartcore, libros, curación II | diamante, nivel 10–20 (50 %) | 5 % |
| `piso_3` | Piso 3: salas y cofres mímicos | flechas espectrales, diamantes, pociones de caída lenta, resistencia al fuego y curación arrojadiza | diamante, nivel 15–25 (50 %) | 4 % |
| `piso_3_tesoro` | Piso 3: 30 % de las salas, callejones y premios de puzle | manzana de Notch rara, darkgonita, smartcore, libros 20–30, frascos de experiencia, fuerza II | diamante, nivel 20–30 (80 %) | 6 % |
| `piso_4` | Piso 4: salas | esmeraldas, darkgonita en bruto, libros 20–30, experiencia, fuerza II | diamante, nivel 20–30 (60 %) | 6 % |
| `piso_4_tesoro` | Piso 4: 50 % de las salas y callejones; segundo cofre del trono | fragmentos de netherite, tótem raro, manzana de Notch rara, smartcore inestable, libros con tesoros | diamante, nivel 25–30 con tesoros (siempre) | 8 % |
| `gran_premio` | Piso 3: el Foso, el Puente de los Pistones y el pedestal | como `piso_4_tesoro`, más concentrado | diamante, nivel 25–30 con tesoros (siempre) | 10 % |
| `trono` | Piso 5: el cofre de recompensa del trono | 4–8 diamantes, netherite (a veces un lingote), tótem, manzana de Notch, mucho aweonanium y darkgonita | diamante, nivel 30 con tesoros (siempre) | 11 % |

Los materiales de personaje (Malla de Frog, Queso Blindado, Pelota 100 FPS, Nota Perfecta) suben con la profundidad;
en la Torre Monumental siguen en 2/4/8 %. La elección entre la tabla común y la de tesoro de cada sala usa su propio
hash: no cambia el sorteo de la distribución, así que las dungeons ya empezadas siguen encajando. Los cofres ya
generados conservan su botín viejo. Prueba: `charactersMaterialsAreRareChestLoot` (`gametest/SmartHostileGameTests.java`).

**Cofres extra** (`Builder.extraChests`): además de su cofre de siempre, cada sala de los Pisos 2–4 (no la de llegada,
el pozo ni el trono) tiene un cofre extra con un 70 % de probabilidad y, si lo tiene, un segundo con un 35 %. Van en
otras esquinas o en el centro de una pared, cada uno con su propia tabla (común o tesoro, con la misma probabilidad
de la sala). Se reparten con su propio hash y al final de todo, para no mover nada en las dungeons ya empezadas; en
esas, solo los chunks que aún no se habían generado reciben los cofres nuevos. El Piso 3 no sube sus cofres de
callejón, porque de esos sorteos salen los mímicos.

Generadores rompibles por piso: zombis (0–1), esqueletos (1–4), creepers (2–4).
Los pasillos oscuros también permiten la aparición natural de mobs del bioma.

## Ubicación y rendimiento

- Celdas de 224 bloques, mismos sorteos que antes. Nada del complejo queda a más de 92 bloques de la entrada en ningún
  eje, así que dos complejos vecinos nunca se cruzan (224 − 28 > 2 × 92).
- Se exige bioma fracturado en toda la huella y techo suficiente sobre las Ruinas (muestreo de ruido, sin cargar chunks).
- El plano (salas, laberintos en `BitSet`, puertas, pozos) se guarda en caché; cada chunk escribe solo su porción.
- Las menas de smartgorita, aweonanium y darkgonita se pueden excavar. Los muros no usan piedra fracturada, porque las
  menas se generan después y la reemplazarían.
- Solo afecta a chunks nuevos: si ya habías explorado una dungeon antigua, en el borde con terreno nuevo puede quedar
  cortada.

Comandos: `/smartcraft locate dungeon`, `/smartcraft tp dungeon` (alias `torre_antigua`).

## Verificación

```powershell
.\gradlew.bat -I scripts/dungeon-tests.init.gradle runGameTestServer --offline -PdungeonOnly=true
```

Las pruebas recorren a pie cada piso (seis variantes con rotación y distintas profundidades): todas las salas y cofres
alcanzables, cada pozo abierto hasta el agua, el siguiente pozo alcanzable, laberintos grandes (≥ 40 callejones),
el suelo del salón del trono accesible por la escalera, la escalera de mano continua y la sala de salida inaccesible
desde las Ruinas. En las Ruinas, el puente, el pozo y el tesoro solo son alcanzables con las puertas-puzle abiertas,
y sus palancas sí. Otra prueba construye cada puerta-puzle y acciona las palancas de verdad: los señuelos no hacen
nada y la palanca correcta abre y vuelve a cerrar. También comprueban la generación natural en chunks nuevos (con el
texto de los carteles y el libro en el atril), el determinismo por semilla y que el orden de los chunks no cambie
nada. Falta una revisión visual en el juego.

El mundo de prueba se guarda entre ejecuciones; si la prueba natural dice que no queda dungeon fresca, hay que
ejecutarla con otra carpeta de trabajo (mundo nuevo).
