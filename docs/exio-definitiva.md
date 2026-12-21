# Exio — Definitiva del duelista

Código: `ability/ExioUltimate.java` (servidor), valores en `ability/ExioBalance.java`, canciones en
`ability/ExioSongs.java`, cliente en `client/ability/ExioClient.java` y `client/ability/ExioChallengeScreen.java`.

## Flujo

1. R con el conjunto completo de Exio. El servidor elige una de 5 canciones, nunca la misma que la vez anterior.
2. Se abre el desafío de ritmo (estilo osu!, dibujo propio) y empieza la canción. Duran los primeros 3 s:
   - círculos numerados con círculo de aproximación;
   - se aciertan con clic o Z/X con el cursor encima;
   - puntuación 300/100/✕, combo y barra de progreso.
   Se supera con como máximo 1 fallo. Esc = fallar.
3. El servidor acepta el resultado solo si llega en la ventana de tiempo correcta (ni antes de tiempo ni tarde).
   - Si se falla: no hay definitiva y hay una penalización de 3 s (configurable, 0 = ninguna).
   - Si se supera: comienza el DUELO de 45 s, que se cuentan desde ese momento. La música sigue sin reiniciarse.
4. Perfiles críticos (los da el casco; ver «Piezas»). Durante el duelo:
   - **Antes de la primera muerte:** cada enemigo a 24 bloques tiene sus **4 perfiles** (frente, espalda, izquierda y
     derecha), cada uno se consume por separado. Cuando gasta los 4, recibe otros 4 a los 7 s.
   - **Primera muerte que haga Exio en el duelo** (en cualquier momento, sin límite): todos vuelven a tener **1 perfil**
     (nunca el mismo lado dos veces seguidas), pero la espera por enemigo baja a **1,5 s** hasta el final del duelo, y
     empieza la **Bendición**: un área verde de 4 bloques de radio que sigue a Exio y da **Regeneración III** a él y a
     sus aliados dentro (jugadores de su equipo y sus mascotas; los demás jugadores no). Más muertes no añaden nada.
   - El crítico es **todo ese perfil**, no un punto: un cuarto de la vuelta alrededor del enemigo (45° a cada lado
     de la normal de ese costado). Cualquier golpe que entre en el cuerpo por ese lado es crítico.
   - Se dibuja como un panel luminoso sobre ese costado (alto y ancho del cuerpo, con marco, esquinas rosas y una
     línea de escaneo), que sigue la rotación interpolada del cuerpo. Se vuelve blanco cuando lo apuntas.
   - Tolerancia: 0° en el cliente, 12° en el servidor (lag) y 6° para flechas (`ExioBalance.*PROFILE_MARGIN`).
5. Ataque cuerpo a cuerpo, si el perfil está a 7 bloques o menos y lo apuntas:
   - Exio hace un dash hacia el enemigo y se detiene a 1 bloque de él, sin pegarse. El dash avanza tick a tick hasta
     1,6 bloques por tick y frena al final. Respeta las colisiones, no es un teletransporte, y se corta si choca con
     una pared o pasan 10 ticks.
   - **Si hace el dash, el golpe se consume:** el cliente ya comprobó que apuntabas al perfil. El servidor no vuelve
     a comprobar el perfil exacto, porque con el lag y el propio dash el mob está en otra posición o rotación. Solo
     comprueba que el enemigo tenga perfil, que esté al alcance (7 + 1,5 de margen), que lo estés mirando y que no
     haya una pared en medio. Solo falla si el golpe no puede hacer daño (por ejemplo, un escudo).
   - Si no apuntas al punto, es un golpe normal y no consume nada.
6. Arco o ballesta: solo es crítico si la trayectoria de la flecha cruza el punto; si no, es un impacto normal.
7. Al acertar:
   - Dos golpes, como en el LoL, cada uno con su número:
     1. Golpe normal × 2 (número naranja): tu golpe con la mano o el arma, con encantamientos, siempre como golpe totalmente cargado;
        con arco, el daño de la flecha. La armadura lo reduce como siempre.
     2. Daño verdadero (número blanco, justo después): 6 % de la vida máxima del enemigo, con un tope de 24.
        Ignora armadura, Protección y Resistencia.
   - Cura el 20 % del daño real total del crítico (normal + verdadero, tras armadura), mínimo 1,5 corazones.
   - Los números muestran el daño real que recibió el enemigo (tras armadura; si muere, lo que le quedaba).
   - Velocidad II durante 1 s.
   - Efectos: destello, tajo en cruz y un número blanco de daño.
   - Ese perfil queda gastado (ver el punto 4 para cuándo vuelven).
8. Al terminar, la música baja con un fade-out de 2 s y empieza la recarga de 120 s. También pasa si el duelo se
   interrumpe: en ese caso el fade es de 0,5 s. Son interrupciones morir, desconectarse, cambiar de dimensión,
   quitarse una pieza o `/smartability cancel`.

## Combos del golpe crítico (animación)

Código: `client/ability/ExioMoves.java`. Son solo visuales. Cada golpe cuerpo a cuerpo que acierta un perfil
crítico reproduce uno de 5 movimientos, al azar pero nunca el mismo dos veces seguidas. Los golpes normales
conservan el swing vanilla.

| Sin arma (o con un objeto que no es arma) | Con arma (espada, hacha, tridente…) |
|---|---|
| Gancho | Estocada |
| Patada frontal | Corte ascendente (de abajo hacia arriba) |
| Lluvia de golpes (6 directos alternando brazos) | Corte descendente (de arriba hacia abajo) |
| Gancho con el otro brazo | Corte horizontal |
| Jab | Corte en X (dos diagonales: la marca del Zorro, pero en X) |

- **Tercera persona:** brazos, piernas (patada, paso de la estocada) y **todo el cuerpo**: se inclina, gira, se
  agacha, salta y da un paso hacia el golpe (al estilo Dragon Ball: carga hacia atrás y descarga girando); se oculta
  el swing vanilla.
- **Cuerpo en primera persona:** la cámara sigue un poco la inclinación, el giro y el balanceo del cuerpo.
- **Primera persona:** el objeto o el brazo desnudo hacen el movimiento. El otro brazo (gancho izquierdo, lluvia) y
  la pierna (patada, con la piel del jugador) entran desde abajo de la pantalla.
- **Efecto del impacto:** tiene la forma del movimiento: estallido con líneas de choque para los puños (varios en la
  lluvia), línea perforante en la estocada, tajo vertical u horizontal, y dos tajos que forman una X. El efecto y los
  números de daño esperan al momento en que el movimiento golpea.
- **Red:** el cliente avisa al servidor (`ExioCombo`) y este lo reenvía a quienes ven a Exio (`ExioSwing`), con un
  límite de frecuencia.
- **Ajustes:** cada movimiento son keyframes (`FIST`, `BLADE`): ángulos de tercera persona y desplazamientos de
  primera persona por tick, para ajustarlos fácilmente. El cuerpo entero va en la pista `body` de cada movimiento
  (bloque `static` tras las listas): inclinación, giro, balanceo, altura y paso.

## Canciones

Imprinting, My Sweet Maiden, Re:End of a Dream, true DJ MAG top ranker's song y Weekly Shonen BYE-BYE.
Fuentes en `audio-src/exio/*.ogg` (canciones completas, fuera del .jar). `node tools/convert-exio-songs.cjs` corta de
cada una su parte más intensa (54 s, sin recodificar), detecta su BPM y su primer pulso, y genera
`assets/smartcraft/sounds/exio/exio_song_N.ogg`, `sounds.json` y `ExioSongs.java`. Usa el decodificador del propio
Minecraft (LWJGL stb_vorbis) mediante `tools/OggDecode.java`: no necesita ffmpeg.
La música la oye solo Exio, en la categoría «Tocadiscos/Bloques musicales» del volumen.

## Piezas

`exio_hood`, `exio_coat`, `exio_pants` y `exio_boots`, con los modelos de Blockbench de `textures/models/exio` (convertidos con `node tools/convert-exio-armor.cjs`); los iconos de inventario siguen siendo de cuero.
Las estadísticas vienen del perfil base `CharacterArmorProfile.EXIO`.

### Pasivas de las piezas

Código: `ability/ExioPassives.java` (pechera, pantalones, botas) y `ability/ExioUltimate.java` (casco), cliente en
`client/ability/ExioPassivesClient.java`. Valores en la sección «piece passives» de `ExioBalance`. Medidor a la derecha de la
barra de objetos (como el de los clavos de Kannodi): barra del daño acumulado para el parry (x / 30, «¡LISTO! [N]»,
segundos de guardia), el combo (x3, con una barra de los 3 s que le quedan) y un punto de la voltereta (verde = lista,
gris con segundos = recarga).

- **Casco, «Visión de puntos vitales»:** siempre activa con el casco, sin definitiva. Cada enemigo hostil a 24 bloques
  muestra 1 perfil crítico (el mismo panel, dash y flechas que en el duelo). Al acertarlo: golpe ×1,5 + daño verdadero
  (6 % de la vida máxima, tope 24; en jefes 5 %, tope 20, desde el 2026-12-20) y Velocidad II 1 s, **sin curación**. Ese enemigo espera 7 s a un perfil nuevo; cada
  enemigo tiene su propia espera. Con la definitiva activa cambia a lo descrito en el punto 4 del flujo (golpe ×2 +
  verdadero + curación del 20 % + Velocidad II).
- **Pechera, Parry:** el daño recibido de enemigos (antes de armadura) llena una reserva de 30. Llena, **N** (la misma
  tecla que los clavos de Kannodi: solo se lleva un conjunto a la vez; en Controles se llama «Pasiva de pieza») pone a
  Exio en guardia 2 s. El primer golpe de un enemigo en ese tiempo, cuerpo a cuerpo o flecha, se bloquea entero y el
  50 % vuelve al atacante (o al tirador). Se use o no, la reserva vuelve a 0. La pechera no da perfiles críticos.
- **Pantalones, Combo ascendente:** cada golpe que conecta (cuerpo a cuerpo o proyectil) suma +5 % de daño a los
  siguientes, hasta +30 % (6 golpes). Se pierde tras 3 s sin conectar. Cambiar de objetivo no lo reinicia.
- **Botas, Voltereta aérea:** saltar y volver a pulsar salto en el aire es un **doble salto**: sube unos 2 bloques más y avanza unos 4 hacia donde miras, con un doble mortal. Durante 0,4 s los golpes de enemigos fallan, y no recibe daño de caída hasta aterrizar. Una vez por salto,
  recarga de 3 s. Animación del cuerpo en tercera persona para todos los que lo ven.

Red: `ExioParry` (32) y `ExioFlip` (33), de cliente a servidor; `ExioState` lleva la reserva, la guardia, el combo,
la recarga de la voltereta y la bendición; `ExioPoints` envía una máscara de 4 bits por enemigo; `ExioFx` 2–5 =
bendición, guardia, parry, voltereta.

Tests: `gametest/ExioGameTests.java` (casco, primera muerte y bendición, parry, combo, voltereta).
