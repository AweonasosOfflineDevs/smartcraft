# Franco — 100 FPS: La Pulga

Habilidad de Franco (conjunto completo: `franco_head`, `franco_jersey`, `franco_shorts`, `franco_cleats`; piezas
temporales con textura de cuero hasta que existan los modelos). Tecla **J**.

## Flujo

1. **Intro (2,8 s, estilo Itoshi Sae):** Franco queda anclado (el mundo ya va lento). Cámara a la altura del pecho,
   mirando en horizontal:
   - **Giro (1,5 s):** empieza a su lado y acelera dando dos vueltas completas (hasta ~50°/tick) mientras Franco
     concentra energía (aura en espiral cada vez más rápida, insinúa la zancada).
   - **¡Bum! (fin del giro):** la cámara frena en seco, temblor, golpe de FOV, destello, anillos y sonido; Franco
     encaja la pose (zancada baja, pie adelantado sobre la pelota, pierna trasera estirada, brazos abiertos atrás).
   - **Revelación (1 s):** los últimos 26° en cámara lenta (~4°/tick) acercándose hasta su frente.
   - **Pausa (0,3 s)** mirándolo de frente y empieza la carrera de 16 s completa. Sin regates ni disparo en la intro.
   - Tiempos en `PulgaBalance` (`INTRO_SPIN_TICKS` 30, `INTRO_REVEAL_TICKS` 20, `INTRO_HOLD_TICKS` 6); ángulos y distancias
     de cámara en `PulgaClient` (`CAM_*`, `CHEST`).
2. **Activación (J):** Franco +60 % de velocidad durante 16 s. Todo ser vivo y proyectil en 40 bloques (salvo Franco
   y sus propios proyectiles) va al **15 %**. Filtro azul tipo Flash, líneas de velocidad, estelas albicelestes y una
   pelota de energía rodando a sus pies (todo visible para los demás).
3. **Regates manuales:** al acercarse (≤ 3,2 bloques, con línea de visión) a un enemigo válido aparece
   «¡REGATE! [Clic izquierdo]» con barra de tiempo (16 ticks) y un marcador sobre el enemigo. Clic izquierdo dentro
   de la ventana → regate (dash rodeando al enemigo, respeta bloques sólidos), combo +1, +8 HP de poder.
   - Solo una oportunidad abierta a la vez; un enemigo regateado no vuelve a ofrecerse; uno fallado reaparece a los 1,5 s.
   - Cada regate es una jugada distinta (`client/ability/PulgaMoves.java`), en ciclo sin repetir: **Ruleta** (vuelta de
     360° pisando el balón), **Sombrerito** (taco que eleva el balón por encima del rival y lo recoge detrás),
     **Recorte** (amago a un lado, corte con el interior hacia el otro), **Túnel** (balón entre las piernas del rival)
     y **Bicicleta** (dos pasos por encima del balón y arranque). Cada una tiene cuerpo, recorrido y balón propios;
     el texto muestra su nombre («¡SOMBRERITO! +8 HP»).
   - El clic izquierdo solo se convierte en regate mientras hay oportunidad abierta; si no, ataca normal.
4. **Disparo:** J otra vez (opción A, sin regates = 20 HP; opción B, tras regatear), o automático a los 16 s.
   Se detiene, coloca la pelota, carga, patea (pierna animada) y sale el proyectil albiceleste hacia la cabeza
   del enemigo apuntado (rayo de cámara o cono de 7°; si no hay, dirección de cámara). Se detiene en bloques.
   Explosión visual al impactar (no rompe bloques ni hace daño en área).
5. **Descarga:** al patear, cada enemigo regateado recibe el daño acumulado a la vez. El objetivo de la pelota
   queda excluido de la descarga: nadie recibe doble daño.
6. **Fin:** se quitan filtro, cámara lenta y velocidad; empieza la recarga de 90 s (también si se interrumpe).

**Música** (`PulgaMusic`, `sounds/franco/rin.ogg`, elegida por el usuario: «RIN»): empieza con el primer instante de la intro
y dura lo que dure la jugada (20 s como mucho); al acabar, o si se interrumpe, se apaga en 0,6 s. La oyen también los que
estén a menos de 48 bloques, más fuerte cuanto más cerca. Va en el volumen «Bloques musicales». Si suena un duelo de Exio
se calla, y la del libro de Matiasmanco espera debajo. El archivo son los primeros 26 s de la canción:
`node tools/cut-song.cjs RIN.ogg 26 franco/rin`.

## Enemigos válidos

Mobs hostiles (`Enemy`) y jugadores rivales. Nunca: aliados (mismo equipo), mascotas, animales pasivos,
soportes de armadura ni tipos protegidos.

## Valores (todo en `ability/PulgaBalance.java`)

| Valor | |
|---|---|
| Duración carrera | 320 ticks (16 s) |
| Velocidad Franco | +60 % (sprint ~9 bloques/s) |
| Radio / factor de cámara lenta | 40 bloques / 0,15 (15 %) |
| Daño base / por regate / máximo | 20 / 8 / 100 |
| Alcance del disparo | 50 bloques |
| Ventana de regate / reintento | 16 / 30 ticks |
| Recarga | 1800 ticks (90 s) |

## Motor de cámara lenta (`ability/WorldSlowdown.java`)

Minecraft 1.20.1 no tiene escala de tiempo por entidad, así que:

- **Mobs:** el servidor salta ticks (`LivingTickEvent` cancelado) con un acumulador → corren el 15 % de sus ticks (~1 de cada 7).
- **Jugadores:** no se pueden saltar ticks (el cliente simula su movimiento). Reciben modificadores *transitorios*
  de velocidad de movimiento y de ataque, minería y uso de objetos más lentos, y su cliente escala gravedad y salto
  (`client/ability/SlowdownClient.java`). Además ven un viñeteado azul.
- **Proyectiles:** velocidad (y potencia de bolas de fuego) escalada; se restaura al salir.
- Fuentes múltiples: se aplica el factor mínimo; al quitar una fuente se recalcula y se restaura lo que ya no cubre.
- No toca tick rate global, hora del mundo ni temporizadores. Nada se guarda en NBT: un crash no deja a nadie lento.
- Limpieza al terminar, morir, desconectarse, cambiar de dimensión, quitarse una pieza o apagar el servidor.

Límites conocidos: la gravedad de proyectiles, ítems, TNT y bloques que caen no se ralentizan (requeriría Mixin).

## Archivos

- Servidor: `ability/PulgaAbility.java`, `PulgaBalance.java`, `PulgaSounds.java`, `WorldSlowdown.java`, `entity/PulgaBall.java`.
- Red: `network/AbilityNetwork.java` (`PulgaState`, `PulgaVisual`, `PulgaAction`, `SlowVisual`).
- Cliente: `client/ability/PulgaClient.java` (entrada, animaciones, HUD), `PulgaRenderer.java` (pelota, estelas,
  marcador, anillos), `PulgaBallRenderer.java`, `SlowdownClient.java`.
- Tests: `gametest/PulgaGameTests.java` (activación, cámara lenta y restauración, regates manuales, fórmula de daño,
  disparo sin doble daño, final automático, limpieza por muerte/pieza, intro).
