# Darkgo — jefe

Código: `entity/Darkgo.java` (jefe y habilidades, servidor), valores en `entity/DarkgoBalance.java`, invocados en
`entity/DarkgoSummonEvents.java`, cliente en `client/DarkgoRenderer.java`. Modelo: `textures/models/darkgo/Darkgo.bbmodel`,
convertido con `node tools/convert-darkgo.cjs` a `client/DarkgoGeometry.java` (con los huesos del proyecto: root,
hips, spine, chest, neck, head, hombros, brazos y piernas con codos y rodillas), `client/DarkgoAnimations.java` (todas
las animaciones del proyecto), `entity/DarkgoAnim.java` (la lista con sus duraciones, para que el servidor mida los
tiempos) y `textures/entity/darkgo.png`. La imagen de referencia `yo.jpg` del proyecto no se exporta. Tras cambiar el
.bbmodel, vuelve a ejecutar el conversor.

**Animaciones:** el servidor indica cuál suena (sincronizada) y el cliente la reproduce sobre los huesos; al cambiar
de una a otra se funden en 0,15 s. Sin animación (el resto de habilidades, la canalización, la esquiva…) usa las
poses de código de siempre. Golpes sueltos: `jab`, `cross`, `hook`, `uppercut`, `liver_punch`, `front_kick`,
`roundhouse`, `knee_strike`. Los combos (`combo_dbz`, `combo_ground`, `combo_breaker`, `combo_air`, `finisher`)
se usan en el combo de cerca (ver «Pelea normal»); los golpes sueltos, en el Duelo de Teclas.

Por ahora aparece con su **huevo** (pestaña creativa) o con `/summon smartcraft:darkgo`. No desaparece por distancia,
es inmune al fuego y a la caída, no cambia de dimensión y CheemsFroger lo trata como jefe (`ability_bosses`).

## Fase 3 — Desconexión total (después de El Cubo)

Decidido con el usuario el 2026-12-20 («me gustó la fase 3, hazla»). Código: `entity/DarkgoPhaseThree.java` (todo),
`entity/DarkgoGhost.java` (sus copias, entidad `smartcraft:darkgo_ghost`), `entity/DarkgoPhaseThreeEvents.java` (la
caída del Kick); cliente: `client/DarkgoGhostRenderer.java`, `client/ability/DarkgoPhaseThreeClient.java` (pantalla
azul, cuadros seguros, lag, apagado) y las poses nuevas en `client/DarkgoRenderer.java`. Valores en la sección
«PHASE 3» de `DarkgoBalance`. Como la fase 2, **no cambia ningún bloque**.

Sigue peleando como en la fase 2 (cacería, combos, sus habilidades de la fase 2 incluido el Tajo) y suma seis:

| Habilidad | Recarga |
|---|---|
| Rollback | 26 s (sale primera en cuanto puede) |
| Lag | 18 s |
| Copias corruptas | 16 s |
| Pantalla azul | 24 s |
| Kick | 22 s |
| La Fuerza | 26 s |

- **Rollback (su momento débil):** levanta la mano y guarda un **punto de control**: deja una **copia roja,
  transparente y congelada** donde estaba (con una cuenta atrás de 10 s y los golpes que le quedan encima) y se aparta
  3 bloques. Si los jugadores le dan **5 golpes** a la copia (flechas o cuerpo a cuerpo, cualquier daño, de jugadores),
  se rompe en píxeles y Darkgo se cuelga: **«DARKGO (Sin respuesta)»**, 8 s quieto, torcido y medio blanco, con la barra
  en blanco: **recibe todo el daño**. Si no la rompen a tiempo: **ROLLBACK**, vuelve a donde estaba la copia con la vida
  que tenía entonces. Solo una copia a la vez.
- **Lag:** marca a todos los jugadores a 40 bloques (pantalla con franjas rojas y cian, «ping» falso, fatiga de minería
  III 5 s: sus golpes salen lentos) y **2 s después devuelve a cada uno a donde estaba 2 s antes**.
- **Copias corruptas:** él y **2 copias idénticas** aparecen alrededor de un jugador (a 6 bloques, en triángulo),
  esperan 1,2 s en guardia, se lanzan a la vez y hacen **el mismo combo**. Solo los golpes del real hacen daño (14). Una
  copia se rompe con un golpe. La pista: **solo el real tiene sombra** (el aura se apaga mientras tanto para que se vean
  iguales).
- **Pantalla azul:** sube 4 bloques con los brazos abiertos; a todos los jugadores a 40 bloques la pantalla se les pone
  **azul semitransparente** con el mensaje de error («:( Tu servidor tuvo un problema…», % completado,
  DARKGO_SERVER_EXCEPTION) y aparecen **cuadros azules de 3×3** en el suelo (uno más que los jugadores, de 2 a 4). A los
  4 s, quien no esté dentro de uno recibe **40**.
- **Kick:** aparece frente a un jugador a 16 bloques y **lo levanta en el aire** («EXPULSADO DEL SERVIDOR»). Si entre
  todos (también el agarrado) le dan **3 golpes** en 3 s, lo suelta y se tambalea 1,5 s. Si no, lo **lanza hacia
  arriba**: al caer recibe **30** en vez del daño de caída, **nunca el último corazón**.
- **La Fuerza** (pedida el 2026-12-20; cliente `client/ability/DarkgoForceClient.java`): alza la mano hacia un jugador a
  18 bloques. Primero una fuerza invisible le **barre las piernas**: cae de espaldas (0,5 s; la cámara se va al cielo y
  se ladea). Luego lo **arrastra por el suelo de los pies** hasta él (1,5 s; polvo del bloque y ruido de arrastre) mientras
  su vista es **forzada a girar y mirar a Darkgo** (en tercera persona: tumbado boca arriba, los pies hacia él, los brazos
  arañando el suelo por encima de la cabeza). Darkgo tira hacia sí con la mano temblando. Después lo **levanta** (1 s)
  hasta dejarlo **flotando** frente a él (3 s en total, `FORCE_TRIP/DRAG/RISE_TICKS`); el jugador se lleva **las manos
  al cuello** y patalea, y Darkgo **cierra el puño de golpe** (el brazo da un tirón hacia arriba y tiembla con fuerza). Ahogo: 2 de daño por segundo (nunca el último corazón). Abajo
  sale una **barra con una zona verde y una línea que va y viene**: hay que pulsar **ESPACIO** cuando la línea está en lo
  verde, **6 veces**; cada acierto achica la zona (30 % → 10 % de la barra) y acelera la línea. Cada fallo: 4 de daño;
  **3 fallos** o 20 s sin soltarse → **lo estampa contra el suelo (22)**. Si se suelta, Darkgo se tambalea **5,5 s
  recibiendo el 80 % del daño**. El acierto se calcula en el cliente con la misma zona y velocidad que el servidor
  (`DarkgoBalance.forceZone/forceSpeed/forceZoneCentre`; mensaje `AbilityNetwork.DarkgoForce`, id 36).
- **Ataques pasivos (toda la fase 3, no solo en sus habilidades):** cada **6 s** cae un rayo avisado (cuadro 1,2 s antes)
  cerca de **cada** jugador, a ≤3 bloques (10 de daño; no al que tiene agarrado con la Fuerza); cada **25 s** salen
  zombis y esqueletos Smart (2 + uno por jugador, máx. 8 vivos) **repartidos por igual en un anillo a 20 bloques** del
  centro de la arena (donde empezó la fase 3), así que alejarse no sirve y no le toca a uno solo. Se pausan en el
  Apagado final; al morir o reiniciarse desaparecen sus mobs.
- **Apagado final (al 10 % de vida):** lo corta todo y se queda quieto con los brazos arriba, temblando, 17 s
  («APAGADO FINAL», cuenta atrás, pantalla oscureciéndose con borde rojo). **Recibe el 80 % del daño**: si lo matan, muere.
  Si no: explosión que deja a todos los jugadores a 40 bloques con el **10 % de su vida** (nunca los mata) y él se cura
  el 10 % (300). Vuelve a pasar cada vez que baja otra vez del 10 %.
- **Muerte:** no cae de lado: tiembla cada vez más, parpadea y se deshace en **píxeles rojos y negros** durante 3 s;
  al final, estallido y desaparece.
- **Recompensa:** su **cabeza** (el bloque Darkgo), 6–10 lingotes de Darkgonita (+ botín), 1–2 manzanas de Notch y 1000
  de experiencia.
- **Animaciones:** las poses nuevas (punto de control, colgado, lag, pantalla azul, agarre, tambaleo, apagado, muerte)
  son procedurales; las copias usan las animaciones del .bbmodel (guardia, correr y los combos).
- **Para probarlo** (operador, el Darkgo más cercano): `/darkgo fase3` lo pasa a la fase 3 sin El Cubo;
  `/darkgo fase3 rollback|lag|copias|pantalla|kick|apagado|fuerza` además usa esa habilidad ya.
- Pruebas: `gametest/DarkgoPhaseThreeGameTests.java` (incluye el arrastre de La Fuerza y la sombra del arena).

## No se puede huir del arena (todas las fases)

Pedido el 2026-12-20. Código: `entity/DarkgoArena.java`; la sombra es un `DarkgoGhost` de tipo `SHADOW` (silueta negra
semitransparente, no se le puede pegar). Valores al principio de `DarkgoBalance`.

- **El arena:** en el monumento, la plataforma (72 bloques del centro; caerse más de 14 bloques por debajo también es
  salir). En cualquier otro sitio, 48 bloques alrededor del propio Darkgo: el centro de la pelea es donde está él.
- Un jugador (supervivencia o aventura) que **ya estuvo dentro** y pasa **1,5 s fuera** recibe una **sombra de Darkgo**
  justo detrás de él, del lado contrario al centro: aparece con humo y «NO PUEDES ESCAPAR». Lo sigue 0,6 s preparando
  un gancho y **lo golpea** (6 de daño, nunca el último corazón): sale volando en un arco y **cae cerca del centro** (de 4 a
  9 bloques, del lado por el que se fue), **sin daño de caída**. La sombra se deshace en humo.
- No cuenta si lo movió el propio Darkgo con un agarre (La Fuerza, Kick, Forcejeo). Después de volver tiene 3 s de
  margen. Si se teletransporta a más de 220 bloques, no lo sigue (el combate se reinicia a los 10 s sin jugadores, como
  siempre). Si Darkgo muere o se reinicia a mitad del vuelo, el jugador aparece donde iba a caer.

## Estadísticas

| Vida | Armadura | Dureza | Daño cuerpo a cuerpo | Velocidad | Resistencia al empuje |
|---|---|---|---|---|---|
| 3000 | 12 | 6 | 20 | 0,3 | total |

**3000 de vida**, por encima del tope vanilla de 1024 para la vida máxima (`Darkgo.raiseHealthCap()` sube ese tope al
cargar el mod; solo lo nota una entidad que pida más de 1024).

**Reduce el 80 % del daño** (`DAMAGE_REDUCTION`; antes del 2026-12-20, el 70 %) de todo golpe que le llega (cuerpo a cuerpo, flechas, magia,
habilidades), después de sus esquivas y bloqueos, **salvo cuando está debilitado**: caído con el escudo roto
(`VULNERABLE`), agotado tras perder a sus guardianas (`RIFT_BROKEN`, que además recibe ×1,5), o lanzado hacia atrás
por quien ganó el Forcejeo (`GRAPPLE_FLUNG`: el golpe ganador entra entero), y en la fase 3 colgado «Sin respuesta»
(`HUNG`), con La Fuerza rota (`FORCE_BROKEN`) o durante el Apagado final (`SHUTDOWN`). **Debilitado no pierde toda la
defensa: sigue reduciendo el 20 %** (`WEAKENED_DAMAGE_REDUCTION`), y cada ventana de debilidad dura **2 s más** que antes
(`WEAKENED_EXTRA_TICKS`). Fuera de esas ventanas, la vida efectiva es de unas 15 000.

Daño de 20 por golpe (contra un jugador, Minecraft lo reduce en Fácil y lo aumenta en Difícil): con netherite completa
pasan ~7,2 (3,5 corazones); con el set de CheemsFroger ~4,8; con el de Kannodi ~3,2.

## Fases

Tres fases por tercios de vida: **1** (100–67 %), **2** (67–33 %) y **3** (33–0 %). La barra de jefe siempre dice
«Darkgo»: morada en la fase 1, roja desde la 2. La fase se guarda con la entidad (al recargar no repite la transición).
Al pasar de la 1 a la 2 hay una **transición** (ver «Fase 2»); en cualquier otro cambio se cancela la habilidad en
curso. Al entrar en la fase 3, lo primero es **El Cubo** (ver «Fase 3»); después, **Desconexión total** (ver «Fase 3 —
Desconexión total»).
### Cuándo usa cada habilidad

Con un jugador como objetivo a 24 bloques o menos, la primera habilidad llega a los 5 s y cada una de las siguientes,
4 s después de que termine la anterior (en medio pelea normal, ver abajo). Elige al azar entre las que no estén en
recarga, sin repetir la última. En la fase 1 la Legión va primero siempre que esté lista.

**Se altera al perder vida:** en la fase 1, cuanto menos vida tiene, más cortas son sus esperas entre decisiones
(lineal: nada al 100 %, al máximo desde el 67 %, el paso a la fase 2, y así se queda). La espera antes de la
siguiente habilidad baja de 4 s a 1,2 s (30 %); sus pausas al caminar y las esperas antes de otro combo bajan al 40 %.
Valores: `AGITATED_ABILITY_SHARE` y `AGITATED_PAUSE_SHARE` en `DarkgoBalance`.

| Habilidad | Fases | Recarga |
|---|---|---|
| Legión del Offline | 1 | 25 s |
| Duelo de Teclas | todas | 15 s |
| Tajo Fantasma | todas | 8 s |
| Caída del Servidor | todas | 10 s |
| Tormenta del Servidor | todas | 18 s |

Además, en todas las fases se **defiende** de los golpes cuerpo a cuerpo (ver abajo).

### Pelea normal: camina a lo suyo

**No persigue ni mira fijamente a nadie.** Camina solo:
- Va a un sitio al azar a hasta 10 bloques, lento, con `aura_walk_left` o `aura_walk_right` (una al azar cada vez).
- Luego se detiene y mira alrededor 0,75–2 s, y vuelve a caminar.
- **Al terminar cualquier acción** (habilidad, combo, vuelo, aterrizaje) arranca a caminar **de frente** al instante,
  hacia donde mira (o un poco a un lado si está bloqueado), sin pararse a pensar.

**Combo de cerca:** si un jugador (supervivencia o aventura) se le acerca a **3 bloques** o menos:
1. **Dash** hacia él hasta quedar a **1 bloque**. Si un escalón o una pared lo frena, recorre el resto en un parpadeo.
2. Lanza **uno de sus combos** al azar: `combo_dbz`, `combo_ground`, `combo_breaker`, `combo_air` o `finisher`. Solo
   combos, nunca golpes sueltos.
   - Cada golpe entra en el momento en que el combo golpea: el conversor lo calcula del movimiento de brazos y
     piernas, 3 o 4 golpes por combo.
   - Daña si sigues a 3,2 bloques o menos: 7 por golpe y 11 el último, que además empuja.
   - Es un golpe normal de mob, así que **un escudo levantado a tiempo lo bloquea**.
   - Si retrocedes un poco, te sigue; si huyes, los golpes fallan.
3. **Se queda quieto 0,7 s** (sin pose de cansado; no esquiva ni saca escudo: los golpes entran) y vuelve a caminar.
4. No vuelve a hacer un combo hasta 1,5 s después, ni hasta 2 s después de terminar cualquier habilidad.
   Así el jugador del duelo, o el que tiene al lado tras la Caída, puede apartarse.

**Cámara:** solo mientras hace un **dash** hacia un jugador (el del combo o el del Duelo de Teclas), la cámara de ese
jugador gira hacia su cara durante 0,5 s. El resto del tiempo no se toca la cámara.

**Elytra:** si su objetivo se aleja a más de **16 bloques**, se pone una elytra:
1. Sale disparado hacia arriba (~8 bloques, con fuegos artificiales).
2. Planea tumbado hacia el jugador a 6 bloques de altura (1,1 bloques/tick; sube por encima de paredes).
3. Se lanza en picado a 3 bloques del jugador (en un sitio libre).
4. Se quita la elytra y hace el **aterrizaje de superhéroe**.

**Aterrizaje de superhéroe:** siempre que baja del cielo (elytra, fin de la Legión, fin de la Tormenta) cae cada vez
más rápido (de 0,2 hasta 1,6 bloques/tick) y aterriza con una rodilla en el suelo, el puño derecho apoyado y la cabeza
baja, con onda de polvo y estruendo. Se levanta en 0,7 s y sigue caminando.

**Nunca queda atrapado:** cada 1,5 s mientras camina comprueba que puede ir a algún sitio (a su objetivo o a alguno de
8 puntos caminables al azar a 4+ bloques). Si dos comprobaciones seguidas dicen que no:
- **Cielo abierto encima** (pozo, corral): sube como un jugador: salta y pone **piedra** bajo sus pies, una y otra vez
  (máximo 24). En cuanto puede saltar por encima del borde, salta fuera (hacia su objetivo si puede).
- **Techo encima**, o la torre no lo saca: **se enoja** como la Euforia de Kannodi: ruge, se hincha y tiembla 1,5 s y
  **explota**: rompe todo a 5 bloques, menos los bloques irrompibles (bedrock, barreras...), **sin soltar ítems**, y
  daña (hasta 24) y empuja a quien esté cerca.
- Con `mobGriefing` desactivado no pone ni rompe nada: se teletransporta junto a su objetivo (o arriba del hoyo).

No recibe daño de caída. Si el objetivo desaparece en pleno vuelo, simplemente cae. Mientras vuela no usa habilidades.
La elytra nunca se suelta.

## Fase 2 — Berserker + duelista (67 % de vida o menos)

Código: `entity/DarkgoPhaseTwo.java` (transición, presión cuerpo a cuerpo, Danza de las Sombras, Ruptura del Offline),
`entity/DarkgoChaseGoal.java` (la persecución), los cambios por fase de `Darkgo` y `DarkgoAttacks`; en el cliente,
`client/ability/DarkgoAuraRenderer.java` (aura) y `client/ability/DarkgoFxClient.java` (sombras, grietas y columnas).
Valores en la sección «PHASE 2» de `DarkgoBalance`. **No cambia ningún bloque**: grietas, columnas, ondas y sombras son
efectos del cliente que desaparecen solos; en fase 2, si queda encerrado, se teletransporta (no pone piedra ni explota).

**Estadísticas:** daño cuerpo a cuerpo 24 y velocidad 0,36 (modificadores temporales sobre los de base). La vida (3000),
armadura (12), dureza (6) y las inmunidades no cambian.

**Aura (estilo Super Saiyan, pero negra):** lenguas de llama negra que suben desde los pies hasta por encima de la cabeza,
con un borde rojizo tenue, y **rayitos rojos** de SSJ2 chisporroteando sobre el cuerpo. Además suelta brasas negras y
alguna chispa roja (partículas solo del cliente, pocas por tick).

### Transición (~4,5 s)

1. Cancela lo que esté haciendo (la Legión, un vuelo…); **los invocados se quedan**. Si está en el aire, primero cae.
2. **Se arrodilla con una mano en el suelo** (1,5 s), temblando; se abren **grietas rojas y negras** a su alrededor y el
   aura aparece débil.
3. `phase2_roar`: se encoge y **ruge**; el aura estalla, y una **onda** empuja lejos a todos a 9 bloques (sin daño).
4. Se levanta y empieza la fase 2: primera habilidad a los 4 s.

Durante toda la transición no recibe daño ni hace nada más.

### El ritmo: cacería y habilidad

La fase 2 va por rondas:

1. **Elige un jugador al azar** y lo persigue corriendo (`darkgo_run`) **a la velocidad de un jugador corriendo**, sin
   dash. Así, quien sigue corriendo no es alcanzado. Solo cambia de jugador si el suyo muere o sale de la arena (o si le
   contraataca a otro tras una esquiva). Si se aleja más de 16 bloques, vuela con la elytra como en la fase 1.
2. Si llega a **3 bloques**, lanza **una secuencia** de golpes. Al terminarla, haya dado o no, se recupera 0,4 s.
3. Después de esa secuencia, o si en **5 s** no consiguió alcanzarlo, usa **una habilidad**.
4. Al acabar la habilidad, elige otra vez a un jugador y vuelve a empezar.

- **Secuencias** (al azar, nunca la misma dos veces seguidas): cada uno de los 5 combos del modelo, **tres golpes sueltos
  encadenados** (dos puñetazos y una patada, en orden variable) o **jab + cross que enlazan con un combo**. Cada golpe
  entra en su momento de impacto. 9 de daño por golpe y 14 el último (que empuja). En `combo_air`, el uppercut inicial
  lanza al jugador hacia arriba. Son golpes de mob: el escudo los bloquea.
- **Defensa:** el 50 % de los golpes cuerpo a cuerpo falla (mitad esquiva de 2,6 bloques, mitad escudo 0,8 s), también
  durante la recuperación. Tras una esquiva **contraataca** al que le pegó. Flechas y magia no activan la defensa.

### Habilidades

Al azar entre las que no estén en recarga, sin repetir la última; nunca dos a la vez. **La Legión ya no se usa.**

| Habilidad | Recarga |
|---|---|
| Duelo de Teclas — Sobrecarga | 14 s |
| Tajo Fantasma — Danza de las Sombras | 7 s |
| Caída del Servidor — Colapso | 9 s |
| Tormenta del Servidor — Apagón | 16 s |
| Ruptura del Offline | 20 s |
| Forcejeo | 18 s |
| Tajo de la Realidad | 40 s y al menos 3 habilidades distintas entre medias (la primera vez, no antes de 30 s tras la transición); tiene prioridad cuando toca; nunca más una vez rotas las 4 sombras |

- **Duelo — Sobrecarga:** como el de la fase 1, pero **5 palabras en 3,5 s**; cada fallo hace **11** y el último **17** (y
  lanza). El puño lento se ajusta a los 3,5 s.
- **Danza de las Sombras:**
  1. Saca la espada a dos manos, punta abajo (`shadow_stance`, 1,3 s), y aparecen **4 sombras en cruz** a su alrededor
     (norte, sur, este y oeste). Son casi negras y translúcidas, con una **hoja de sombra** negra de filo rojo (que no se
     ve a través de los bloques).
  2. Cada sombra tiene su **Tajo Fantasma de la fase 1** hacia afuera, avisado con su franja y su medio círculo. La
     franja es **muy ancha** (3,5 bloques a cada lado, frente a 1,4 la de Darkgo) y el medio círculo **grande** (8
     bloques, frente a 5,5). **Solo las esquinas entre los brazos de la cruz son seguras**: hay ~1,7 s para llegar.
  3. Cuando su `shadow_slash` impacta, las cuatro salen a la vez a la velocidad del dash (16 bloques, dejando imágenes
     detrás): cortan la franja y rematan con el medio círculo. **16** de daño, **una sola vez por danza** aunque te
     crucen varias. Él se queda en el centro.
  4. Las sombras se quedan **3 s** donde pararon, disparando **flechas oscuras** a los jugadores que ven (una por segundo
     cada una): **6** de daño y **Wither 2 s**; no se pueden recoger y desaparecen a los 5 s. Luego se deshacen en polvo.
- **Colapso:** la misma Caída con círculo de **4** bloques, impacto **18** y **6 anillos** de pinchos de energía hasta
  **12** bloques (8 cada uno, avisados con grietas). Baja con `sword_slam`, que golpea justo al aterrizar.
- **Apagón:** sube **8** bloques y lanza **6 oleadas**: los 5 patrones en orden al azar y, al final, **concentración en el
  centro** (cuadrados pegados hasta 7 bloques del centro). Avisos de **0,9 s**; **12** de daño, **16** la última.
- **Ruptura del Offline** (solo fase 2):
  1. `offline_break`: levanta el brazo y carga **2 s**; se abren grietas donde saldrán las columnas (3 anillos a su
     alrededor y **una bajo cada jugador**), cada una con su círculo de aviso.
  2. Golpea el suelo: salen **columnas oscuras** (negro con núcleo rojo): **16** a quien esté en una.
  3. Se **teletransporta** junto a su objetivo, saca la espada y la baja (`sword_slam`, con círculo de aviso de 2,6
     bloques delante): **20**.
- **Forcejeo** (solo fase 2; `entity/DarkgoGrapple.java`, cliente en `client/ability/DarkgoGrappleClient.java`; valores en la
  sección «Forcejeo» de `DarkgoBalance`):
  1. Elige **un jugador al azar** a 24 bloques o menos, carga el puño (0,6 s) y se lanza hacia él como en el Duelo; se
     planta a 1,35 bloques.
  2. Le tira un **puñetazo con el brazo derecho** y el jugador **se lo agarra con la mano izquierda**; tira **el izquierdo**
     y se lo agarra con la derecha. Quedan **con las manos trabadas** (1,1 s en total). El jugador no se puede mover ni
     atacar, y su cámara mira a Darkgo.
  3. **Forcejeo (hasta 8 s):** hay que **machacar ESPACIO** (no salta). En pantalla, una barra de fuerza (Darkgo en rojo a la
     izquierda, tú en dorado a la derecha), «¡MACHACA ESPACIO!» y una tecla de espacio que se hunde con cada pulsación.
     Cada pulsación empuja (+0,07); él empuja cada tick, y cada vez más fuerte. Con ~7 pulsaciones por segundo se gana al
     límite; con 10, en unos 3 s. Si se acaba el tiempo, gana quien vaya adelante.
     - **Animación:** los dos con los brazos estirados hacia las manos del otro, un pie adelante con la rodilla doblada y
       el otro clavado atrás, temblando del esfuerzo. Quien va ganando se inclina hacia delante y empuja al otro hacia
       atrás (los dos se deslizan un poco); a Darkgo, si pierde, se le doblan los codos. Polvo bajo los pies y chispas en
       las manos.
     - **El aura y las brasas de la fase 2 se apagan** mientras traban las manos, para que se vea claro; vuelven al terminar.
  4. **Si gana el jugador:** Darkgo pierde el equilibrio 3 s («¡GOLPÉALO!»), sin defenderse. El **primer golpe cuerpo a
     cuerpo del ganador** hace **+16** de daño y **lo manda volando hacia atrás** (~8 bloques); cae de espaldas, se queda
     ~2,9 s en el suelo (debilitado) y se levanta. Los demás también le pueden pegar mientras tanto. Si el ganador no le pega en 3 s, se recupera.
  5. **Si gana Darkgo:** suelta las manos y le da un **cross**: **16** de daño y el jugador sale volando hacia atrás y cae
     al suelo.

  Se cancela como el Duelo (el jugador muere, se va o pasa a creativo; cambio de fase, muerte, reinicio). Para probarlo:
  **`/darkgo forcejeo`** (operador).
- **Tajo de la Realidad** (solo fase 2; el golpe mortal):
  1. Sube **12 bloques** al cielo. Aparecen **4 sombras guardianas en cruz** a **20 bloques** de él (en el suelo, norte,
     sur, este y oeste).
  2. En el cielo, muy por detrás y por encima de él:
     - una **raya fina y recta de luz** cruza el cielo de lado a lado (160 bloques); al abrirse es una lente de unos 54 de alto en el centro y en punta en los extremos;
     - la raya brilla cada vez más y se **agrieta**: grietas de luz roja y blanca salen de ella y se alargan (0,6 s, con un zumbido de cristal);
     - **la realidad se rompe**: destello a lo largo de la raya, un estallido de **rayos de luz** y **140 fragmentos** como de vidrio (borde de luz y relleno rojo tenue, algunos oscuros) que salen disparados desde la raya, algunos hacia los jugadores, girando, frenando y apagándose en 3 s; suena a cristal roto y a explosión. Debajo del destello el portal **se abre de golpe** (0,3 s) con los bordes desgarrados, que enseguida se asientan: no se ve crecer, se ve cómo se rompe. La raya y la galaxia son **rectas** (sin zigzag en el centro);
     - queda abierto como un portal: bordes con **púas negras** que se abren como alas hacia las puntas, un humo fino pegado
       al borde (**no tiene parte trasera**: desde detrás se ve igual que de frente, con la galaxia, el borde y las púas mirando hacia quien lo mira), y dentro una **galaxia opaca** (no se ve nada detrás, ni las nubes): **una galaxia espiral**: oscura y poco saturada: dos brazos rojo oscuro que giran alrededor de un centro tenue (sin punto negro), miles de estrellas pálidas que titilan, nebulosas rojo apagado, polvo y **corrientes de energía roja oscura** que fluyen hacia el núcleo. Gira despacio; el centro más rápido que los bordes y las estrellas del fondo más lento (da profundidad), y se acelera al acercarse el corte. Solo negro y rojos: nada de azul ni violeta. El borde es **negro y de neblina**, sin cantos duros: una banda negra gruesa, sobre todo hacia dentro (hasta ~4,6 bloques en el centro, menos en las puntas), que se funde con la galaxia en un degradado; hacia afuera es **nube**: bultos en capas (negro denso pegado al borde, luego negro semitransparente, luego más tenue y más grande) que hierven y se mueven despacio. En vez de púas sólidas, **jirones de neblina negra**: bocanadas que salen a lo largo de cada púa (densas en la base, más finas y abiertas hacia la punta), fluyen hacia afuera y se mecen todo el tiempo; y por dentro, **neblina que se mete sobre el borde de la galaxia**, avanza hacia el centro y se desvanece. Por ahora **no hay neblina roja en el borde** (quitada hasta rehacerla); los fragmentos son **cubos negros estilo voxel**, con aristas rojas, que flotan y giran alrededor y bajan hacia los jugadores. Alrededor del portal: una **onda** roja al abrirse, **anillos de energía roja** que lo orbitan y **grietas rojas** en el cielo. Mientras está abierto, **el cielo y la niebla se oscurecen a carmesí** y, en el Overworld, **se hace de noche**: cae **mientras Darkgo se eleva** (1,5 s, el sol baja suave), así que ya es de noche cuando se abre el portal; es la hora del servidor (como `/time set midnight`: de día avanza hasta medianoche; si ya es pasada la medianoche retrocede un poco hasta ella, para que no pase un día entero en 1,5 s) y se queda de noche.
  3. Cada guardiana suelta cada 2 s una **onda de electricidad oscura** que se expande por el suelo hasta 22 bloques:
     **6** de daño y lentitud a quien esté **en el suelo** cuando pasa. **Se esquiva saltando.**
  4. Las guardianas **se pueden matar** (30 de vida; espadas, flechas, todo vale; por dentro son un husk invisible que
     no suelta nada). Al morir una, deja una **cúpula de protección** de radio 4 (8 de diámetro, 4 de alto) en su sitio.
  5. A 5,5 s del final, **sale del portal** (siempre por el lado del portal desde el que lo mira cada jugador, y nada de él ni del brillo de la espada se ve detrás del plano: va asomando, primero la
     mano y la espada, el puño por delante y el brazo detrás, saliendo recto desde el centro, y un cuadrado de luz roja marca por dónde lo atraviesa), rodeado de **cintas de luz que giran**, un **brazo como el de Steve**: cuadrado, con brazo y antebrazo y un **codo que
     se dobla**. Es de energía oscura con un aura roja y lleva una **espada de energía con forma de espada de Minecraft** (pixelada: pomo, empuñadura, guarda y hoja con punta escalonada), de 62 bloques (brazo y espada **opacos**: las nubes no se ven a través de ellos). En **un solo movimiento continuo, sin saltos** (la mano sigue un arco y la espada gira con ella; el codo siempre se dobla hacia abajo y atrás), levanta la
     espada por encima del hombro y la echa hacia un lado, la sostiene temblando, y tras el golpe sigue un poco de largo, mientras **caen rayos por todo el cielo**.
  6. Al llegar a 0, **¡PUM!**: alza la espada, la sostiene un instante a punto de cortar y corta de lado a lado **muy rápido**, en 0,15 s (`RIFT_SWING_TICKS`) y deja una
     **raya de luz roja deforme**. **Todo jugador a 90 bloques que no esté bajo una cúpula** queda marcado en ese momento
     y **muere cuando su vidrio se rompe** (unos 2,4 s después del corte, `RIFT_KILL_DELAY_TICKS`; 1000 de daño, solo un
     tótem lo salva): la pantalla de muerte sale después del vidrio, nunca antes. El portal se cierra.
  7. **En la pantalla** de todos los alcanzados (también de los que están en las cúpulas):
     - 0,3 s después del corte (`RIFT_FREEZE_DELAY_TICKS`, ya con la raya roja hecha) la imagen se congela y una **barra de luz gruesa y recta**, roja con núcleo blanco, la cruza de lado a lado
       (~0,95 s);
     - la barra **se aplasta verticalmente** (como una tele vieja al apagarse) y deja ver la imagen **partida en dos vidrios** con un hueco recto: en medio, la **galaxia negra**;
       las grietas **corren como en un vidrio**, **algo imperfectas**: con leves quiebres y, de vez en cuando, una grietita corta que sale de lado; cada una avanza por su camino desde el tajo hacia afuera con una chispa blanca en la punta, en ~0,2 s, unas más adelantadas que otras, y **emiten luz** (halo rojo, núcleo blanco) durante 1 s; cuando la grieta pasa, **algunos pedazos se vuelven opacos** (vidrio ahumado más oscuro, con la imagen un poco desplazada);
     - **¡PUM!**, como un golpe en el centro del vidrio: un estallido de luz con rayos, y la pantalla **se rompe hacia afuera**, como si Darkgo la rompiera desde dentro del PC: los pedazos saltan **hacia ti** (crecen rápido), **dan vueltas** (se aplanan al quedar de canto), unos se quedan colgando un instante antes de soltarse, y todos **caen** por el borde de abajo como si cayeran al mundo real, con **astillas y polvo de vidrio** que brillan al girar, y después, **de la parte de arriba de la pantalla se siguen soltando pedazos** (pocos: 13, uno tras otro durante ~2 s): cada uno tiembla un instante colgando del borde de arriba y cae por encima de la pantalla (casi transparente, bordes brillantes, girando y destellando al quedar de frente); con un **reflejo** que se mueve al girar y un fantasma rojo y otro cian; detrás vuelve el
       juego. En total son unos 5 s.

     Después él baja con el aterrizaje de superhéroe.
  8. **Si matan las 4 guardianas antes del corte**, el portal se deshace en humo negro: **no hay corte** y las cúpulas
     desaparecen. Darkgo cae al suelo **debilitado**: durante **9 s** desde que toca el suelo no hace nada (ni
     esquiva ni bloquea), su armadura y dureza bajan un 20 % y **recibe un 50 % más de daño**. Después vuelve a la
     pelea.

  Mientras carga, todos ven en pantalla **«¡ACABA CON LAS 4 SOMBRAS!»** y en la barra de acción las sombras
  muertas y los segundos que quedan; al romperlas, **«¡DARKGO ESTÁ DEBILITADO!»**. Si no las matan todas, el Tajo
  **vuelve** (nunca seguido: tras 3 habilidades distintas y 40 s) hasta que lo consigan; una vez roto no lo usa más
  (se guarda con la entidad).

  En gráficos Rápidos la grieta dibuja la mitad de estrellas y rayos; con partículas al mínimo no suelta humo.

  Para probarla: **`/darkgo ulti`** (operador). El Darkgo más cercano, a menos de 96 bloques, la lanza en ese momento,
  aunque esté haciendo otra cosa o siga en la fase 1. Hace falta un jugador en supervivencia o aventura a menos de 90
  bloques de él.

## Fase 1 — Legión del Offline

1. **Ascensión (1 s):** deja de pelear, sube 5 bloques y levanta el **escudo blanco** (una esfera de celdas brillantes
   que gira). Brazos en alto, piernas colgando.
2. **Canalización (30 s):** queda suspendido mirando al jugador más cercano. Se abren **grietas** en el suelo, a entre
   5 y 23 bloques de donde subió (partículas del bloque del suelo, humo y polvo oscuro). De cada grieta sale un mob
   0,8 s después.
3. **Final**, según el resultado:

| | Escudo destruido | Canalización completa |
|---|---|---|
| Invocados | **Se quedan** | **Se quedan** |
| Darkgo | Cae al suelo, agotado | **Lluvia de rayos 8 s** y luego baja (aterrizaje de superhéroe) |
| Después | **Vulnerable 7 s**: no ataca ni usa habilidades, −20 % de armadura y dureza | Vuelve a pelear normal, sin penalización |

### Lluvia de rayos (si nadie rompe el escudo en 30 s)

Con el escudo aún arriba, durante **8 s** caen rayos **sin aviso**, sin patrón: cada 2 ticks caen 1 o 2, en sitios al
azar de la arena (hasta 23 bloques), y el 40 % de ellos cerca (a 3 bloques o menos) de un jugador al azar. Cada uno
golpea un cuadrado de 3×3 por **16** de daño (los de la Tormenta hacen 10). No dañan a Darkgo ni a sus invocados, pero
sí a cualquier otro mob. El escudo todavía se puede romper: eso corta la lluvia y lo deja vulnerable.

### Invocados

- Mobs existentes: `smartcraft:smart_zombie` (65 %) y `smartcraft:smart_skeleton` (35 %, con su arco). El creeper
  queda fuera: sus explosiones romperían la arena y dañarían a los demás invocados.
- **Como máximo 30 vivos.** La primera oleada llena hasta 30 (una grieta cada 2 ticks). Cuando quedan **15 o menos**,
  empieza otra oleada que repone hasta 30. Solo hay una oleada a la vez: no empieza otra mientras queden grietas abiertas
  o pendientes. Así, vivos + grietas + pendientes nunca pasan de 30.
- **No desaparecen al terminar la Legión** (escudo roto o canalización completa): siguen peleando hasta que los maten.
  Los que quedan cuentan para el límite de 30 en la siguiente Legión.
- Persiguen al jugador más cercano (que no esté en creativo) y tienen Resistencia al fuego permanente para no quemarse
  al sol.
- Cada uno lleva la marca del combate (`smartcraft_darkgo_cast`, una por combate, no por lanzamiento). **Solo se
  eliminan mobs con esa marca**, y solo cuando el combate termina: muerte o eliminación de Darkgo, o reinicio por no
  haber jugadores. Los demás mobs del mundo nunca se tocan.
- No se hacen daño entre ellos ni a Darkgo, y no sueltan botín ni experiencia (para que no se puedan farmear).

### Escudo

- Resistencia propia de **40**, con su propia barra blanca debajo de la de vida.
- **Solo lo dañan flechas disparadas por jugadores** (no tridentes). Resta el daño de la flecha que calcula Minecraft,
  antes de armadura. Cada flecha cuenta una sola vez (se guarda su id) y se consume al chocar, así que no rebota para
  golpear otra vez.
- Golpes cuerpo a cuerpo, magia, explosiones y cualquier otro daño no lo dañan ni hieren a Darkgo (`/kill` sí).
- Al recibir daño se agrieta: las celdas más débiles parpadean y se caen. Al romperse: estallido blanco, sonido de
  cristal, y empieza la vulnerabilidad.

### Defensa reducida

Mientras está vulnerable se aplican modificadores temporales de −20 % (`MULTIPLY_TOTAL`) a la armadura y la dureza
(12 → 9,6 y 6 → 4,8). Se quitan al terminar y no se guardan: sus estadísticas base no cambian nunca.

### Limpieza

- **Muerte o eliminación de Darkgo:** se cancela todo (invocados, escudo, vuelo, modificadores).
- **Cambio de fase:** se cancela la habilidad en curso (escudo, vuelo...), pero los invocados se quedan.
- **Sin jugadores en 90 bloques:** la canalización termina como completada. Si pasan 10 s sin jugadores, el combate se
  **reinicia**: se cancela todo y Darkgo recupera toda la vida.
- **Recarga del mundo o descarga del chunk:** los estados de habilidad no se guardan (Darkgo carga en el suelo y en
  reposo). Los invocados que se carguen después sin su lanzamiento activo se eliminan solos.

## Todas las fases — Duelo de Teclas

1. **Preparación (0,6 s):** elige **un jugador al azar** entre los que estén a 24 bloques o menos (vivos, en
   supervivencia o aventura). Echa el puño atrás para cargar (`charge_approach`, ajustada a estos 0,6 s).
2. **Dash:** sale disparado hacia él, inclinado hacia adelante con el puño atrás, a 2,2 bloques por tick y dejando
   imágenes residuales. Si una pared lo frena, termina el camino en un parpadeo. Se planta a 1 bloque, con una onda
   de aire.
3. **Tecleo (4 s):** al jugador le aparece **una palabra grande**; al completarla (o fallarla) desaparece y aparece
   la siguiente al instante, con un destello verde o rojo, hasta **4 palabras** (de una lista de palabras cortas en
   minúsculas: lag, ping, ban, kick…). Escribe cada una; con una letra equivocada (o espacio) esa palabra queda fallada
   y pasa a la siguiente; al completarla bien, también pasa. Las que no alcance a escribir en 4 s cuentan como falladas.
   Mientras tanto el jugador no puede moverse y Darkgo carga **el puño lento** (`slow_punch`): recoge el puño y lo
   acerca lentamente. Sus primeros 3,9 s se estiran a los 4 s del tecleo, así que el puño llega casi al final justo
   cuando se acaba el tiempo. Escape no cierra la pantalla.
   El servidor juzga cada palabra (el cliente solo envía lo escrito) y espera 0,5 s extra por la latencia.
4. **Intercambio:** un golpe por palabra.
   - **Si se acabó el tiempo** con palabras sin escribir, el primer golpe es el puño lento, que termina a velocidad
     normal (3 veces más rápido) y entra (cuenta por la primera palabra sin responder).
   - Los demás golpes son **golpes sueltos al azar** de las animaciones del modelo, sin repetirse y nunca combos. Cada
     uno entra al final de su animación (0,15–0,34 s) y se mantiene un momento (al menos 0,4 s por golpe). En cada uno
     Darkgo desaparece y reaparece en otro lado del jugador (a lo Dragon Ball, con imágenes residuales). **Palabra acertada:** el jugador **bloquea** con los antebrazos
   cruzados (se ve en primera y tercera persona; chispas y sonido de bloqueo, sin daño). **Palabra fallada:** el golpe
   **entra**: 9 de daño (14 el último), antes de la armadura.
   - El último golpe, si entra, empuja lejos (el uppercut lanza hacia arriba).
5. Después vuelve a pelear normal y suelta al jugador.

Se cancela si el jugador muere, se desconecta, cambia de dimensión, se aleja más de 90 bloques o pasa a creativo, y
si Darkgo cambia de fase, muere o se reinicia el combate.

## Todas las fases — Tajo Fantasma

1. **Desenvaina (0,7 s):** quieto, mirando a un jugador al azar a 20 bloques o menos; lleva la mano a la cadera y
   saca una **espada de netherite** (aparece en su mano).
2. **Apunta (1,3 s):** postura de iaido, agachado, con el torso girado y temblando cada vez más. En el suelo aparece
   una **franja roja** de 15 bloques (o hasta una pared) que se va llenando desde él hacia la punta y destella en
   blanco justo antes del corte. Al final de la franja se marca también un **medio círculo** de 5,5 bloques. El corte
   ya no sigue a nadie.
3. **Dash:** recorre la franja a 3 bloques por tick con la espada echada atrás y golpea a todo lo que esté a 1,4
   bloques de la línea: **16 de daño** y empuje hacia el costado.
4. **Tajo grande:** donde termina el dash, gira todo el cuerpo en un corte horizontal enorme: **medio círculo de 5,5
   bloques al frente**, 16 de daño y empuje hacia afuera, con una media luna blanca y morada. Esquivar la línea no
   basta si te quedas delante del final. Nadie recibe los dos golpes.
5. **Remate (0,9 s):** queda en la postura final del tajo y guarda la espada.

## Todas las fases — Caída del Servidor

1. **Se agacha (0,8 s)** temblando, con los brazos atrás. Elige un jugador al azar a 24 bloques o menos y un punto a
   2,5 bloques o menos de él: ahí aparece un **círculo rojo** de 3,5 bloques que se llena hasta el impacto.
   A mitad del agachado **saca la espada**.
2. **Salto (1,1 s):** sube unos 9 bloques con una **voltereta** en el aire y baja con la espada sobre la cabeza,
   agarrada con las dos manos.
3. **Clava la espada:** cae de rodillas **clavando la espada en el suelo** delante de él. Quien esté en el círculo
   recibe **14 de daño** y sale despedido.
4. **Pinchos:** salen **4 anillos de pinchos** del suelo alrededor de la espada (a 2,5, 4,7, 6,9 y 9,1 bloques), uno cada
   0,2 s. Cada pincho primero **agrieta el suelo** (0,4 s de aviso), luego brota y se hunde. **8 de daño** y te
   levanta. Al final arranca la espada del suelo y la guarda. Textura propia de los pinchos: `textures/entity/darkgo_spike.png` (generada con `node tools/darkgo-spike-texture.cjs`).

## Todas las fases — Tormenta del Servidor

1. **Se eleva 6 bloques** (como en la Legión, pero sin escudo), con los brazos en alto y chispas.
2. **5 oleadas de rayos**, una cada 1,2 s. Cada marca aparece primero como un **cuadrado rojo de 3×3 bloques**,
   alineado con los bloques, que se llena durante 1,1 s y destella en blanco; luego cae el rayo (morado y blanco):
   **10 de daño** a todo lo que pise ese cuadrado. Un brazo
   apunta al cielo y el otro lanza cada oleada contra el suelo, alternando.
3. Cada oleada es un **patrón** distinto, en orden aleatorio (al estilo Undertale):
   - **Dispersos:** 14 rayos al azar en 20 bloques.
   - **Apuntados:** uno exactamente donde está cada jugador y dos cerca: hay que moverse.
   - **Anillo:** un círculo de rayos (dentro o fuera estás a salvo).
   - **Cruz:** cuatro brazos de rayos desde él, girados al azar.
   - **Cuadrícula:** rayos cada 6 bloques, con pasillos seguros entre ellos.
4. Baja en picado (aterrizaje de superhéroe) y vuelve a pelear.

### Avisos en el suelo

Todos los avisos (franja y medio círculo del tajo, círculo de la caída, cuadrados de los rayos) son una **losa de luz
roja de 0,3 bloques de alto**, con paredes translúcidas, un borde brillante y una parte interior que se va llenando
hasta el golpe; destellan en blanco justo antes. Se colocan encima de la nieve, las alfombras y las placas de
presión, y por su altura no quedan tapados por ellas ni por suelos irregulares.

## Defensa: esquiva y escudo

Mientras pelea normal (no durante sus habilidades, ni cuando está vulnerable, ni en la pausa tras un combo), **el 70 % de los golpes cuerpo a cuerpo
fallan**. Mitad y mitad:

- **Esquiva:** se desliza 2,6 bloques hacia un costado (y algo hacia atrás), inclinándose, con imágenes residuales.
- **Escudo:** saca un **escudo** de la espalda y lo pone delante, empujando al atacante. Durante 0,8 s bloquea
  todos los golpes y flechas; luego lo guarda.

Las flechas, la magia y los golpes críticos de Exio no se esquivan. Ni la espada ni el escudo se sueltan al morir.

## Fase 3: El Cubo

Al bajar del 33 % de vida (en cuanto haya alguien a 64 bloques), Darkgo sube 26 bloques sobre la arena, levanta la mano
derecha y, temblando, carga **un cubo de energía negra** sobre la palma. Empieza diminuto y crece durante 75 s, cada vez
más rápido (`CUBE_GROWTH`), hasta **40 bloques** justo antes de explotar (a mitad de la carga mide unos 12). Si le rompen
los núcleos, el cubo descontrolado conserva el tamaño que tenía. Por dentro es negro y **totalmente opaco** (no se ve el cielo ni nada a través de él), como si se tragara la luz; sus aristas brillan rojo-blanco con energía recorriéndolas, y
de él salen anillos de distorsión y partículas que absorbe. Mientras dura **Darkgo no recibe daño**.

En pantalla: **«¡DESTRUYE LOS 4 NÚCLEOS!»**, y en la barra de acción los núcleos rotos, el % de carga y cuándo hay
uno expuesto.

- **Núcleos:** uno en cada cara lateral (N, S, E, O), protegidos por energía oscura. El cubo hace **3 ataques** (cada
  2,5 s) y después **abre un núcleo 6 s** (blanco, latiendo, con un anillo girando). Solo lo dañan las **flechas de
  jugadores** (también tridentes): 3 impactos para romperlo, +1 por cada jugador extra (máx. 6). Si no lo rompen, se
  cierra entero y vuelve otra ronda. Cada núcleo roto deja grietas rojas en su cara y las aristas brillan menos. Las
  flechas que dan en otra parte del cubo se las traga. La carga no se detiene nunca: jugando perfecto se tarda ~54 s.
- **Ataques del cubo** (alterna, nunca el mismo dos veces seguidas en una ronda):
  - **Orbes:** 6 bolas de energía negra caen en arco sobre los jugadores (círculo de aviso, 1,5 s): 10 de daño en radio 3.
  - **Rayos:** franjas de aviso desde debajo del cubo hacia hasta 2 jugadores (1,1 s); luego una hoja de luz las barre: 14.
  - **Ondas:** dos anillos por el suelo desde debajo de él: 8 de daño y lentitud; **se saltan**.
- **Si rompen los 4:** **«¡EL CUBO SE DESCONTROLA!»**. El cubo tiembla, sus aristas parpadean, se agrieta entero y
  pierde energía; Darkgo lo agarra **con las dos manos**, temblando cada vez más, y a los 3,5 s **explota frente a él**
  (destello en pantalla, empuja a los jugadores cercanos, sin daño). Darkgo cae a la arena sin control, aterriza y
  sigue la fase 3.
- **Si la carga llega al 100 %:** **«DEMASIADO TARDE»**. El cubo, temblando, se hincha de 40 a **90 bloques**
  (`CUBE_THROW_SIZE`, 1,5 s); luego baja el brazo hacia la arena y lo suelta, y cae como un meteorito. Al impactar
  estalla **como una bomba nuclear**: la pantalla se queda **en blanco** ~1,5 s y se desvanece pasando por naranja y
  rojo (también encima de la pantalla de muerte), una bola de fuego blanca que se vuelve roja sube sobre una columna de
  humo negro y forma un **hongo**, y un anillo de luz con una cúpula de aire barre el suelo hasta ~176 bloques. El
  estruendo y el **terremoto de cámara** llegan a cada jugador cuando le alcanza la onda. Todos los jugadores que estaban
  a 80 bloques al impactar **mueren cuando la onda los alcanza** (80 bloques en 25 ticks; no se puede huir de ella): es
  una ejecución del mismo tipo que `/kill`, así que ni armadura, ni resistencia, ni tótems, ni la Euforia de Kannodi la
  evitan. La nube dura 12 s; él baja a la arena a los 8 s del lanzamiento.
- Una vez ganado o perdido, El Cubo no se repite (se guarda con la entidad; si la pelea se reinicia, vuelve).
- No rompe bloques ni crea entidades: el cubo, los núcleos, los orbes y los rayos son datos del servidor y dibujo del
  cliente.
- **Para probarlo:** `/darkgo cubo` (operador): el Darkgo más cercano pasa directo a la fase 3 y empieza a cargarlo.
- Las poses (brazo arriba, dos manos, lanzamiento, caída) son procedurales, no animaciones del .bbmodel. No hay cámara
  cinemática: todo se ve desde la vista normal del jugador.

## El anillo Smart es suyo

En el anillo del monumento Smart (dimensión smartcraft:smart, a menos de 824 bloques del centro del monumento y desde
Y=1100 hacia arriba) **no aparece ningún mob** salvo Darkgo, los invocados de su Legión y los cuerpos de sus guardianas:
ni los que aparecen solos, ni los de spawners, ni los de huevos. Los mobs que ya estaban guardados en el mundo no se
tocan. Código: `DarkgoSummonEvents.join`.

## Pruebas

`gametest/DarkgoGameTests.java` (cada arena empieza limpiando restos de pruebas anteriores):

1. Escudo destruido: solo las flechas de jugadores cuentan, una vez cada una; los invocados se quedan, y también un
   zombi ajeno; queda vulnerable con −20 % de armadura y sin atacar; a los 7 s vuelve a la normalidad.
2. Canalización completa (30 s): lluvia de rayos con el escudo arriba (un rayo hace 16, más que los de la Tormenta);
   luego baja sin penalización y los invocados se quedan.
3. Reposición: la primera oleada llena hasta el tope; al dejar 6 vivos llega otra oleada; nunca hay más de 30.
5. Duelo: solo elige jugadores en supervivencia; se planta delante y sujeta al jugador; ignora respuestas fuera de
   orden, de otro jugador o de otro duelo; con 2 acertadas, 1 fallada y 1 sin responder bloquea 2 y pega 2 (el jugador
   pierde vida); carga con `charge_approach`, teclea con `slow_punch`; como se acabó el tiempo, el primer golpe es el
   puño lento y luego 3 golpes sueltos distintos; al terminar lo suelta y quita la animación.
6. Duelo: si el jugador se va a mitad del tecleo, Darkgo vuelve a la normalidad.
7. Tajo: saca la espada, no daña mientras apunta, corta al jugador de la línea, alcanza con el medio círculo a un
   zombi fuera de la línea pero delante del final, no toca a uno lejos, y guarda la espada.
8. Caída: salta alto con la espada, aterriza junto al jugador, el impacto daña, la espada queda clavada (no en su
   mano), salen más de 20 pinchos, y al final la guarda.
9. Tormenta: se eleva, avisa antes de golpear, el patrón apuntado alcanza al jugador quieto, y baja.
10. Defensa: en 24 golpes, al menos 10 fallan; hay esquivas y bloqueos con escudo; las flechas sí dañan.
4. Armaduras: el set de CheemsFroger deja pasar exactamente el daño de la netherite dividido entre 2,2.
11. Pelea normal: camina con la caminata de aura y también se para a mirar alrededor; se mueve más de 2 bloques; no
    usa habilidades ni vuela (jugador a 14 bloques).
12. Elytra: con el jugador a 22 bloques, se pone la elytra, sube, vuela, aterriza a menos de 5 bloques de él, y se la
    quita (vuelve la gravedad).
13. Combo: un jugador a 2,6 bloques provoca un dash hasta 1 bloque y uno de los combos; varios golpes dañan; luego se
    queda quieto, recibe 3 golpes seguidos sin esquivar y vuelve a caminar.
14. Corral abierto de 4 de alto: pone piedra, sube y sale saltando; el corral sigue en pie.
15. Caja de obsidiana con techo: se enoja y explota; se rompe la obsidiana, la bedrock queda, no cae ningún ítem y el
    jugador al lado recibe daño.
16. Se altera: agitación 0 con toda la vida, 0,5 a mitad de la fase 1, 1 desde el 67 %.
17. Transición: a mitad de la Legión baja al 60 %: cae, no recibe daño, los invocados se quedan, la onda aleja a un
    cerdo, queda con velocidad 0,36 y daño 24, y ya no puede usar la Legión; no se rompe ningún bloque.
18. Fase 2: corre hacia un jugador a 12 bloques (nunca más rápido que un jugador corriendo), le lanza secuencias y se
    queda encima de él.
19. Danza de las Sombras: 4 sombras en cruz; nada corta mientras apuntan; el jugador en el brazo este recibe un solo
    corte; los zombis en las esquinas, ninguno; disparan flechas con Wither; luego desaparecen, y sus flechas también;
    ningún bloque roto.
20. Ruptura del Offline: carga con `offline_break`, la columna bajo el jugador le hace 16, aparece a su lado y la espada
    le da; ningún bloque roto.
21. Ronda de la fase 2: primero una secuencia contra el jugador, y solo después una habilidad.
22. Ronda de la fase 2: si no puede golpear, a los 5 s de cacería usa una habilidad igualmente.
23. Tajo de la Realidad: sube, 4 guardianas en cruz a 20 bloques; matar una deja una cúpula; las ondas dañan al que está
    en el suelo y no al que está en el aire; el corte mata a todos menos al de la cúpula; los cuerpos desaparecen,
    ningún bloque cambia y él vuelve a bajar.
24. Tajo de la Realidad roto: al matar las 4 guardianas nadie recibe el corte; cae y se queda 9 s quieto en el suelo,
    con menos armadura y recibiendo 1,5 veces el daño; luego vuelve a la pelea con la armadura normal.
25. El Cubo ganado: en la fase 3 carga el cubo; las flechas rompen los 4 núcleos; explota, cae y sigue en fase 3; nadie muere.
26. El Cubo perdido: termina la carga, lo lanza y el jugador muere aunque tenga un tótem en la mano.

Sin probar en el juego: todo lo visual (modelo, animaciones del .bbmodel y su orientación, objetos en la mano siguiendo el antebrazo, vuelo con elytra y giro de cámara, poses, escudo, grietas, pantalla de tecleo, golpes, bloqueo del
jugador, avisos en el suelo, rayos, pinchos, espada y escudo en sus manos).

---

# Protección de las armaduras de personaje y de Aweonaso

`item/custom/CharacterArmorProtection.java` (`setFactor`).

Con las **4 ranuras** ocupadas por piezas de Aweonaso o de personaje (se pueden mezclar), el paso de armadura de un
golpe deja pasar lo que dejaría pasar un set de netherite completo (20 de armadura, 12 de dureza), dividido entre la
defensa total de las 4 piezas / 20. Desde el 2026-12-19 cada punto cuenta (antes eran factores fijos por personaje:
1,5× / 1,75× / 2,25×):

| Set | Defensa | Protección |
|---|---|---|
| Aweonaso | 36 | 1,8× la netherite |
| CheemsFroger | 44 | 2,2× |
| Franco | 47 | 2,35× |
| Matiasmanco | 49 | 2,45× |
| Exio | 52 | 2,6× |
| Kannodi (tanque) | 61 | 3,05× |

Los encantamientos de Protección, Resistencia y la absorción se aplican encima, como siempre. El daño que ignora la
armadura no cambia. Con un set incompleto, cuentan los puntos de armadura de cada pieza como antes. Se hizo así porque
el atributo de armadura de Minecraft tiene un tope de 30 y deja de servir a partir de 20, así que subir las cifras no
habría escalado.

---

# Invocación en la arena del monumento

Decidido por el usuario el 2026-12-20. Código: `entity/DarkgoSummoning.java` (servidor y estado guardado),
`network/DarkgoSummonNetwork.java`, `client/DarkgoSummonClient.java` (rayo, temblor y pedazos), y el planeta en
`client/SmartMonumentRenderer.renderCore`. Prueba: `gametest/DarkgoSummoningGameTests.java`.

Darkgo se invoca de dos formas: con el **huevo** (en cualquier lado, como siempre) o con el **ritual de la arena**.

1. En la arena del centro del monumento, se pone una **cabeza de Darkgo** (el bloque `darkgo`, que sale del
   Smartizador) sobre el **resonador del centro** (1280 1272 -1792), la marca de invocación.
2. **Rayo (4 s):** un rayo rojo sube desde la cabeza hasta el planeta cúbico que gira arriba (264 bloques). Termina
   donde entra en el cubo (no en su centro), lleva un núcleo opaco con caras sombreadas y se dibuja después del
   planeta (`AFTER_PARTICLES`), para que el planeta no lo tape ni se vea plano, igual que los rayos de las islas.
3. **El planeta se calienta (2 s):** el rayo se engrosa, el planeta tiembla cada vez más y se pone rojo.
4. **Explota:** destello, rayos sin daño en la arena y pedazos del planeta que salen girando y caen durante 5 s. La
   cabeza se gasta.
5. **Darkgo baja** desde donde estaba el centro del planeta, a 1,6 bloques por tick (unos 8 s), girando y dejando
   humo y llamas. Mientras baja es invulnerable y no ataca.
6. **Aterriza** en el centro con una onda que empuja a los jugadores cercanos (sin daño ni bloques rotos), y **empieza
   la pelea**.
7. El planeta no vuelve en toda la pelea. Cuando Darkgo muere o desaparece, **se rearma** creciendo durante 6 s, y
   entonces se puede invocar de nuevo.

Reglas:
- Hay una sola invocación a la vez. Si se intenta poner otra cabeza durante la invocación, la pelea o el rearmado, la
  cabeza no se pone y sale un aviso.
- Si se quita la cabeza antes de que el planeta explote, el ritual se cancela.
- El estado se guarda con el mundo, así que un reinicio a mitad del ritual sigue donde iba.
- Si la arena está cargada y Darkgo no aparece durante 30 s sin haber muerto a la vista, también se rearma el planeta.

Comandos (nivel 2): `/darkgo invocar` empieza el ritual desde cualquier lado. `/darkgo planeta` deja el planeta
entero y sin invocación (no toca a Darkgo si ya está).
Tiempos en `DarkgoSummoning` (`BEAM_TICKS`, `EXPLODE_TICK`, `APPEAR_TICK`, `DESCENT_SPEED`, `REFORM_TICKS`).
