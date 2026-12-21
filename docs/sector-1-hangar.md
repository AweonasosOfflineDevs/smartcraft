# Sector I — Gran Hangar de Despliegue Smart

Documento de referencia del primer sector-dungeon del Monumento Smart: la idea completa (lore, salas,
mobs, jefes, recompensas), lo que **ya está construido** en el código y lo que **falta**. Léelo antes de
tocar el sector o de diseñar los otros siete.

Ver también `docs/monumento-smart.md` (el anillo completo).

---

## 1. Idea general: el anillo como megadungeon

- El Monumento Smart se convierte en una **megadungeon** inspirada en una nave de control (al estilo de
  una nave nodriza de ciencia ficción), pero con **arquitectura ancestral** y bloques Smart. Es original,
  no una copia de ninguna nave concreta.
- El anillo se divide en **8 sectores independientes**, cada uno casi una dungeon propia, con su
  arquitectura, enemigos, recompensas y mecánicas. Las **8 torres** son las puertas entre sectores, y la
  **arena central** es el destino final (batalla contra el jefe final).
- **Progresión global:** el jugador recorre los sectores, recupera **8 núcleos de autorización** (uno por
  sector) y activa las torres para desbloquear la arena central.
- **Lore:** el monumento guarda los recuerdos, acontecimientos y personajes del **Offline** (el iceberg
  del Offline es la fuente del lore de Smartcraft). Cada sector conserva una parte de esa historia. Aún no
  hay que asignar acontecimientos concretos del iceberg a cada sala hasta conocer su contexto original.
- **Sensaciones buscadas:** monumentalidad, abandono y peligro. El jugador empieza creyendo que explora
  una fortaleza antigua, descubre que es una gigantesca instalación tecnológica y termina entendiendo que
  el monumento **nunca dejó de funcionar del todo**.
- **Regla de diseño:** las salas no son pisos uniformes que recorren todo el anillo. Hay salas de
  distintas alturas, balcones, entrepisos locales, escaleras monumentales, pozos y conductos.

### Los 8 sectores (plan)

Las rampas desde la arena llegan al **centro** de 4 sectores (0°, 90°, 180°, 270°). Las torres están en
los **límites** (22,5° + 45°·k). Los tramos rotos del anillo están en el centro de los otros 4 sectores
(45°, 135°, 225°, 315°). Ángulos medidos desde +X (este) hacia +Z (sur).

| # | Sector | Idea |
|---|---|---|
| 01 | **Gran Hangar** (este, 0°) | Este documento. **Construido (arquitectura).** |
| 02 | Planta de distribución energética | Depósitos de agua Smart, tuberías adaptativas, válvulas; restablecer el suministro. |
| 03 | Complejo penitenciario | Prisión vertical, celdas en niveles, aislamiento, criaturas encerradas; personajes del iceberg. |
| 04 | Laboratorios de experimentación | Cápsulas de contención, Darkgocum, cámaras de transformación; origen de la fractura. |
| 05 | Fábrica de guardianes | Cadenas de ensamblaje, hornos, brazos mecánicos; enemigos que se generan hasta apagar la maquinaria. |
| 06 | Archivo del Offline | Biblioteca ancestral con registros, artefactos y referencias al iceberg; cámaras secretas. |
| 07 | Sector de contención fracturado | Devastado por el Darkgocum, pisos rotos, mutantes, caminos por el exterior de la muralla. |
| 08 | Centro de mando | Ventanales hacia el Cubo Smart, mapas, terminales; el mecanismo que abre la batalla final. |

(El diagrama del usuario ponía Hangar arriba, luego Energía, Prisión, Laboratorios, Fábrica, Archivos,
Contención y Mando en sentido horario; el orden exacto de los sectores 2–8 aún no está fijado en el
código.)

---

## 2. Datos técnicos del anillo (no cambiar)

- Centro del anillo: **X 1280, Y 1536, Z -1792** (dimensión `smartcraft:smart`).
- Radio exterior **768**, interior **672** → banda de **96** de ancho; muros de 4 → **88** útiles.
- **Inclinación ~9°:** la cubierta sube **0,16 bloques por bloque en X** (`base = floor(x * 0.16)`, x
  relativo al centro). Todo lo de la banda se mide relativo a la altura de cubierta de **su propia
  columna**, así que las salas siguen la pendiente. En el sector este la pendiente va **a lo ancho** de la
  banda (radial), casi nada a lo largo.
- Planta pixelada en cuadros de 24×24 (2×2 bloques gigantes de 12×12×12).
- Corte (relativo a la cubierta, `dy`): cubierta 0..-3 · **salón superior -4..-43 (40 de alto)** · piso
  intermedio -44..-49 (6) · **salón inferior -50..-89 (40)** · piso inferior -90..-95 (6) · quilla hasta -168.
- Plataforma de la arena: radio 72, Y 1272. Rampas de 15 de ancho. Nubes Y 880–1240.
- Torres: 72×72, 136/160 de alto sobre la cubierta, puertas de 7×8 en los 4 lados a nivel de cubierta y
  de cada salón; un mamparo cierra los salones a cada lado de cada torre.

---

## 3. El Sector I en el mundo

- **Ubicación:** sector este, entre la torre de 337,5° (torre A, al norte, z≈-276) y la de 22,5° (torre
  B, al sur, z≈+276). En coordenadas relativas al centro: **x > 0, z de -240 a 239**.
- **Accesos:** las puertas de ambas torres (a nivel de cubierta y de cada salón) y la **gran escalera**
  desde la rampa de la arena (z = 0).
- **Superficie útil:** ≈ 99 600 bloques² entre los dos salones (≈ 565 de largo medio × 88).
- Teletransporte (con el anillo en Y 1536):
  - Gran hangar: `/execute in smartcraft:smart run tp @s 2000 1608 -1792`
  - Salón inferior: `/execute in smartcraft:smart run tp @s 2000 1562 -1792`

---

## 4. Salas — salón superior (despliegue)

Distribución a lo largo de z (de la torre A, z -240, a la torre B, z 239). Las salas "divididas" tienen
un pasillo central (techo a 14 de alto) con una sala a cada lado: **interior** (hacia el centro del anillo)
y **exterior** (hacia fuera). Entre salas hay muros de 2 con puertas de 13×14 en el eje del pasillo.

| z | Sala | Estado |
|---|---|---|
| -240..-181 | **01 Aduana ancestral** (completa) | Construida |
| -180..-131 | **02 Control de vuelo** (interior) · **03 Cuarteles** (exterior) | Construidas |
| -130..69 | **04 Gran Hangar** (completo, 200 de largo) | Construido |
| 70..134 | **05 Hangar auxiliar** (interior) · **06 Arsenal superior** (exterior) | Construidas |
| 135..239 | **07 Cámara del comandante** (completa) — jefe principal | Construida |

### 01 Aduana ancestral
- **Idea:** primera sala al entrar desde una torre; transmitir que es una instalación restringida.
  Barreras de seguridad, puertas monumentales, cabinas elevadas, conductos, terminales apagadas,
  guardianes inmóviles, almacenes laterales. Al entrar, guardianes que se activan con luces y alarma.
- **Construido:** barrera a lo ancho (z -206..-205) con 3 puertas escáner (central de 9×10, laterales de
  5×8) enmarcadas en luz y una fila de luces de aviso encima · 4 terminales apagadas (z -209) · 2 cabinas
  de guardia elevadas sobre pilares (z -200..-188, piso a k 14, ventanas, techo) con escalera desde el
  salón · casilleros a lo largo de ambos muros.
- **Pendiente:** guardianes inmóviles que se activan, alarma, terminal que active mecanismos, escáneres
  que detecten al jugador, cofres en las cabinas.

### 02 Control de vuelo (interior)
- **Idea:** sala elevada desde la que se observaba el hangar: ventanal enorme, estaciones de control,
  mapas de la dimensión, asientos, terminales, mesa holográfica del monumento; libros/registros sobre la
  función del hangar; mecanismo para abrir las puertas de despliegue y caminos alternativos.
- **Construido:** piso elevado a k 18 con escalera · **ventanal** al gran hangar en el muro de z -130
  (u 60..88, k 21..33) · consolas frente al ventanal · mesa holográfica 5×5 con un holograma de
  resonadores en forma de rombo · almacén de cajas debajo.
- **Pendiente:** libros/registros, mapas, mecanismo de las puertas de despliegue.

### 03 Cuarteles de guardianes (exterior)
- **Idea:** más funcional que monumental: dormitorios, armarios, comedores, depósitos, entrenamiento,
  vigilancia; referencias humorísticas del Offline (objetos personales, carteles, diarios).
- **Construido:** celdas-litera en dos niveles a lo largo del muro exterior · mesa de comedor con bancos
  · puesto de vigilancia elevado.
- **Pendiente:** objetos personales, carteles, diarios, zona de entrenamiento.

### 04 El Gran Hangar
- **Idea:** la sala más importante del sector, toda la anchura y los 40 de alto. Seis plataformas de
  despliegue en dos filas a ambos lados de un corredor central; unas vacías, otras con máquinas
  abandonadas, otras con unidades activas. Grúas, pasarelas, columnas, balcones, puertas al exterior.
  Eventos: alarmas, puertas que se cierran y unidades que despiertan.
- **Qué almacena (vehículos/entidades propios):** drones de reconocimiento, guardianes pesados,
  transportadores Smart (plataformas flotantes), unidades de asedio. Algunos decorativos (bloques) y otros
  entidades reales (Blockbench).
- **Construido:**
  - 6 plataformas de 24×24 con borde luminoso, centros en (u, z) = (28 | 66, -90 | -30 | 35):
    0 y 5 **unidades de despliegue** (nave plana en flecha con cabina luminosa), 1 y 3 **guardianes** de 26
    de alto (el 3 incompleto), 2 vacía, 4 destrozada.
  - Columnas de 5×5 cada 24 bloques junto a ambos muros, con anillo de luz a la altura de las pasarelas.
  - **Pasarelas** a media altura (k 22) a lo largo de ambos muros, con barandilla y escalera (z -127..-105).
  - **Riel de grúa** por el centro (k 34–35) con dos carros y ganchos colgando de cadenas; dos **pórticos**
    de lado a lado (z -66..-64 y 36..38).
  - **Puerta al cielo** de 36×29 en la muralla exterior (z -48..-13, k 8..36), con marco de luz por fuera;
    queda encima de la franja roja del anillo, que sigue continua.
  - **Gran escalera** desde la rampa de la arena: 7 de ancho (|z| ≤ 3), de x 676 a 713, baja un bloque por
    bloque desde la cubierta (y 108 sobre el centro) por una abertura en la cubierta, con barandillas.
- **Pendiente:** unidades activas (entidades), drones, transportadores, unidades de asedio, eventos de
  alarma, balcones de observación de 8 de ancho (hoy están las pasarelas).

### 05 Hangar auxiliar (interior)
- **Idea:** más deteriorado, para unidades pequeñas: plataformas destruidas, depósitos de piezas,
  vehículos incompletos, tuberías rotas, acceso exterior de mantenimiento. Parte del suelo derrumbado
  permite bajar al salón inferior por los restos. **Aquí aparece el Minijefe I.**
- **Construido:** **suelo hundido** (elipse irregular centrada en x 686, z 110, de 10×14) que atraviesa
  el piso intermedio, con escombros apilados abajo · **escalera de mano** en el borde (pilar en x 686,
  z 94) desde el salón inferior · tuberías rotas colgando del techo · escombros alrededor del agujero.
- **Pendiente:** plataformas destruidas, vehículos incompletos, Minijefe I, acceso exterior.

### 06 Arsenal superior (exterior)
- **Idea:** armamento ancestral, cofres de equipo, munición energética, cristales Smart, materiales; lo
  más valioso en cámaras blindadas que requieren llaves o autorización.
- **Construido:** cámaras blindadas a lo largo del muro exterior (cada 10 bloques, con puerta de 3×4 y
  soportes de armas con luz) · cajas en la sala.
- **Pendiente:** cofres con botín, cerraduras/llaves.

### 07 Cámara del comandante (jefe principal)
- **Idea:** gran puerta blindada, cuatro estaciones de energía, balcones laterales, plataforma de
  activación y suelo completamente transitable. Sin obstáculos: la arquitectura sirve a las mecánicas.
- **Construido:** **puerta blindada** de 17×20 con doble marco (luz por el lado de llegada) · 4
  **estaciones de energía** de 5×5 en (u, z) = (20 | 76, 160 | 214) · **balcones** a k 18 en ambos muros
  con escaleras · **plataforma de activación** de 13×13 en el centro con anillo de luz · suelo libre.
- **Pendiente:** el jefe, la mecánica de las estaciones, la plataforma de activación.

---

## 5. Salas — salón inferior (mantenimiento)

Más industrial y claustrofóbico. Pasillo central con techo a 12; puertas de 13×12 entre salas.

| z | Sala | Estado |
|---|---|---|
| -240..-171 | **08 Almacenes** (interior) · **09 Zona de carga** (exterior) | Construidas |
| -170..-91 | **10 Depósitos de agua Smart** (completa) | Construida |
| -90..9 | **11 Talleres** (interior) · **12 Cámara de reparación** (exterior) | Construidas |
| 10..109 | **13 Núcleo de distribución** (completa) — Minijefe II | Construida |
| 110..239 | **14 Tratamiento de residuos** (interior) · **15 Cámara de emergencia** (exterior) | Construidas |

### 08 Almacenes de suministros (interior)
- **Idea:** estanterías de hasta 25 de alto, cajas, pasarelas, plataformas elevadoras; explorar en
  vertical para encontrar los mejores cofres; estanterías derrumbadas como caminos improvisados.
- **Construido:** filas de estanterías de 25 (montantes cada 6, baldas cada 5, cajas al azar), con un
  pasillo transversal; algunas derrumbadas (5 de alto con escombros).
- **Pendiente:** cofres, pasarelas entre estanterías, plataformas elevadoras.

### 09 Zona de carga (exterior)
- **Idea:** conecta ambos pisos con grandes elevadores industriales (atravesando solo localmente el piso
  intermedio); grúas, plataformas de transporte, descarga, maquinaria.
- **Construido:** muelles a lo largo del muro exterior · cajas · viga de grúa · **pozo de elevador** de
  11×11 (x 712..722, z -236..-226, coordenadas relativas al centro) que sube hasta la aduana, con postes en
  las esquinas, marco, plataforma con luz y **escalera de mano** (pilar en x 710, z -231).
- **Pendiente:** elevador funcional, grúas con movimiento.

### 10 Depósitos de agua Smart
- **Idea:** 4–6 depósitos de ~13×13 y 26 de alto unidos por tuberías fusionables (los conductos
  adaptativos del mod); unos llenos, otros vacíos, otros dañados. Recuperar agua Smart, restablecer el
  suministro y abrir zonas bloqueadas.
- **Construido:** 4 depósitos de 13×13 y 26 de alto (vidrio tintado, pilares en las esquinas, tapa,
  válvula con luz) en (u, z) = (26 | 70, -145 | -115): dos **llenos**, uno **a medias**, uno **roto y
  vacío**; tuberías altas entre ellos.
- **Pendiente:** mecánica de suministro, usar las tuberías adaptativas reales.

### 11 Talleres mecánicos (interior)
- **Idea:** talleres interconectados con mesas, piezas de guardianes, herramientas, hornos, estaciones;
  divisiones internas, pasillos pequeños, entrepisos con escaleras; planos de componentes Smart.
- **Construido:** cuadrícula de celdas de 12×13 con puertas, mesas de trabajo, hornos, yunques y mesas
  de herrería; techo de las celdas como **entrepiso** (k 10) con escalera.
- **Pendiente:** piezas de guardianes, planos.

### 12 Cámara de reparación (exterior)
- **Idea:** altura completa; guardianes enormes sujetos con cadenas y mecanismos; algunos incompletos;
  uno aparentemente decorativo que se vuelve enemigo al acercarse.
- **Construido:** 3 **guardianes gigantes** (26 de alto) colgados de cadenas en z -70, -40, -10 (el del
  medio sin cabeza ni un brazo) · pasarela de mantenimiento a k 28 colgada de cadenas.
- **Pendiente:** el guardián que despierta, estaciones de mantenimiento.

### 13 Núcleo de distribución (Minijefe II)
- **Idea:** controla solo la energía del hangar: núcleo central de agua Smart, cuatro condensadores,
  tuberías gruesas, válvulas, plataformas de mantenimiento.
- **Construido:** **columna de vidrio** con agua Smart (radio 6, 32 de alto) en (u 48, z 60), con base,
  tapa y alimentador al techo · dos **anillos de pasarela** (k 12 y 24) · 4 **condensadores** de 5×5 en
  (u, z) = (20 | 76, 28 | 92) · **conductos** de 3×3 por el suelo hacia los condensadores, con pasos cada 12.
- **Pendiente:** Minijefe II y la mecánica de los condensadores.

### 14 Tratamiento de residuos (interior)
- **Idea:** zona deteriorada con Darkgocum, parcialmente inundada de líquido negro; conductos averiados,
  caminos elevados, residuos, criaturas corrompidas; iluminación tenue y enemigos menos mecánicos.
- **Construido:** **piscina de Darkgocum** de 2 de profundidad con borde, pasarelas transversales cada
  18 y una central · luces de techo apagadas · tuberías rotas colgando · recibe los escombros del agujero
  del hangar auxiliar.
- **Pendiente:** criaturas corrompidas.

### 15 Cámara de emergencia (exterior)
- **Idea:** refugio sellado: suministros, registros históricos, aislamiento, **habitación secreta** y un
  **acceso alternativo hacia la segunda torre**; pistas sobre lo que ocurrió en la fractura.
- **Construido:** estantes de suministros, literas, atriles (registros) y una **habitación secreta**
  cerrada (z e-14..e-3 junto al muro exterior), con un atril y una luz, a la que se entra rompiendo un
  bloque de pavimento roto en su pared.
- **Pendiente:** el acceso alternativo a la torre B (necesita una puerta extra en la torre), contenido de
  los registros.

---

## 6. Progresión de la dungeon (plan)

1. Entrada desde una torre o desde la arena (piso superior).
2. Exploración del gran hangar.
3. **Minijefe I — Unidad de asedio** (hangar auxiliar).
4. Descenso al mantenimiento (por el suelo hundido o el pozo del elevador).
5. Recuperar el suministro (depósitos y talleres).
6. **Minijefe II — Supervisor de mantenimiento** (núcleo de distribución).
7. **Jefe — Comandante Smart** (cámara del comandante).
8. **Núcleo de autorización I** → sector completado.

No debe poderse correr por el piso superior directo al jefe: recorrido obligatorio combinado con atajos
desbloqueables, rutas secundarias y salas opcionales.

---

## 7. Mobs del sector (pendientes, aún no implementados)

| Mob | Tipo | Comportamiento | Salud |
|---|---|---|---|
| Dron centinela | Común, volador | Patrulla pasarelas, dispara proyectiles de energía, activa alarmas si no muere rápido | 25 |
| Guardián de despliegue | Común, terrestre | Humanoide, patrulla corredores y accesos; cuerpo a cuerpo o energía | 50 |
| Guardián acorazado | Pesado | Lento y resistente, embiste y golpea a varios; 4–5 de alto | 120 |
| Reparador Smart | Apoyo | Repara guardianes cercanos; huye por conductos | 20 |
| Unidad corrompida | Irregular | Contaminada por Darkgocum; ataca incluso a otras unidades Smart | 80 |
| Torreta ancestral | Defensa fija | En paredes y techos; se activa con las alarmas; se desactiva en terminales | 40 |

Las entidades deben activarse por proximidad y por eventos de cada sala, nunca cientos activas a la vez.

### Minijefe I — Unidad de asedio abandonada (hangar auxiliar)
- Máquina cuadrúpeda: 7–9 de alto, 6–8 de ancho, **450 HP**. Recompensa: **credencial de mantenimiento**.
- Inmóvil como decoración; se activa cuando el jugador intenta abrir un almacén protegido.
- Ataques: embestidas, proyectiles pesados, pisotones, ondas de choque. Punto débil: un resonador bajo el
  cuerpo, accesible tras ciertos ataques.

### Minijefe II — Supervisor de mantenimiento (núcleo de distribución)
- Máquina suspendida con varios brazos: 5–7 de alto, **600 HP**. Recompensa: **núcleo de autorización
  energética**.
- Repara guardianes, despliega drones, lanza haces de energía, se regenera en las estaciones de
  mantenimiento. Hay que destruir o desactivar los condensadores antes de vencerlo.

### Jefe — Comandante Smart, Unidad 01 (cámara del comandante)
- Guardián de élite con cierta autonomía: defiende el hangar porque toma cualquier presencia no
  autorizada como amenaza. 12–16 de alto, 8–10 de ancho, **1500 HP**, 3 fases. Recompensa: **núcleo de
  autorización I**.
- **Fase I — Protocolo de defensa (100–70 %):** golpes pesados, embestidas, proyectiles rojos; estudia al
  jugador.
- **Fase II — Despliegue militar (70–30 %):** abre las puertas laterales, invoca guardianes y drones; las
  estaciones de energía le dan protección extra.
- **Fase III — Sobrecarga Smart (30–0 %):** pierde armadura, expone el núcleo, más agresivo: ondas de
  choque, haces y ataques de área.
- Al vencerlo se desactiva la seguridad del hangar, las unidades restantes pueden volverse neutrales y
  se obtiene acceso autorizado al siguiente sector.

---

## 8. Recompensas y objetos exclusivos (pendientes)

| Objeto | Utilidad |
|---|---|
| Placa de aleación Smart | Fabricar armaduras |
| Núcleo de dron | Fabricar unidades aliadas |
| Fragmento de resonador | Componentes energéticos |
| Llave de mantenimiento | Abrir puertas |
| Credencial de vuelo | Acceso a zonas restringidas |
| Plano de transportador | Desbloquear tecnología |
| Núcleo de reparación | Fabricar máquinas reparadoras |
| Agua Smart | Combustible y recurso tecnológico |
| Cañón Smart | Arma energética |
| Núcleo de autorización I | Progresión del monumento |

Idea destacada: tras completar el hangar, el jugador puede fabricar su propio **dron Smart**.

---

## 9. Referencias al Offline (adaptaciones provisionales)

Como elementos ambientales, no necesariamente enemigos. Son ideas, no interpretaciones confirmadas.

| Referencia | Posible adaptación |
|---|---|
| La aspiradora de Cheems | Máquina de limpieza abandonada |
| La silla de Cheems | Objeto único en una oficina secreta |
| Silla de Multex | Artefacto coleccionable |
| Grove Street | Nombre de una zona de despliegue |
| CineSmart | Pequeña sala recreativa abandonada |
| Horas de Cheems en CS | Contador de actividad de una terminal |
| Humildadcraft | Nombre de una unidad de transporte antigua |
| Nivel 420 | Cámara secreta numerada |

---

## 10. Implementación (para quien programe)

- **Código:** `src/main/java/net/smartgo/smartcraft/worldgen/SmartMonumentHangar.java`. Lo llama
  `SmartMonumentShape.band()` al final de cada columna de la banda cuando
  `SmartMonumentHangar.contains(x, z)` (x > 0, z -240..239) y el layout es ≥ 14. En esas columnas la banda
  no pone sus pilares de salón.
- **Coordenadas dentro del sector:**
  - `z` (a lo largo), relativo al centro del anillo; las salas se cortan con muros a z constante.
  - `u` (a lo ancho): 0 en la cara exterior, 96 en la interior (`MIDDLE` = 48 es el eje del pasillo);
    `cw = |u - 48|`. Sala interior: u > 56,5; exterior: u < 39,5; pasillo: cw < 6,5; muros del pasillo:
    cw 6,5..8,5.
  - `k`: altura dentro de un salón, 0 = primera capa de aire sobre el piso, 39 = bajo el techo; nivel
    `UPPER_BOTTOM` (-43) o `LOWER_BOTTOM` (-89), relativo a la cubierta de la columna (`base`).
  - Límites de salas: `UPPER = {-180, -130, 70, 135}`, `LOWER = {-170, -90, 10, 110}` (primer z de cada
    sala; ahí hay un muro de 2).
- **Piezas fijas en coordenadas del mundo** (relativas al centro), porque las escaleras de mano necesitan
  dirección: pozo del elevador x 712..722, z -236..-226 (escalera en x 711, z -231, mirando al ESTE);
  agujero del hangar auxiliar centrado en x 686, z 110 (escalera en x 686, z 95, mirando al SUR); gran
  escalera x 676..713, |z| ≤ 3.
- **Vista lejana:** en la proyección (preview) el sector solo abre la puerta al cielo; el interior no se
  dibuja de lejos.
- **Actualización de mundos:** versión 14 del monumento (`SmartMonumentShape.LAYOUT = 14`,
  `SmartMonumentGeneration.VERSION = 14`). Los chunks de la versión 13 que tocan el sector se actualizan
  con `LegacySmartMonumentV13` sin deshacer lo que hizo el jugador. **Cualquier cambio futuro al sector
  necesita subir la versión** y guardar la anterior como `LegacySmartMonumentV14` (mismo patrón).
- **Test:** `SmartMonumentGameTests.hangarSectorHasItsRoomsAndTheGrandStair` (escalera, agua del núcleo,
  puerta al cielo).
- **Reglas a respetar en todos los sectores:**
  - Seguir la inclinación (alturas relativas a la cubierta de cada columna) y la planta escalonada de
    24×24; nada rectangular que atraviese la muralla.
  - Conservar los dos salones de 40 y el piso intermedio de 6; entrepisos solo donde tengan sentido.
  - Quilla sólida, salvo cámaras secretas pensadas.
  - Generación determinista por columna/chunk (sin plantillas gigantes en memoria).
  - Por fuera, conservar los cuadrados de luz de las torres y la franja roja continua del anillo.
  - Luz: rojo carmesí (resonadores) y tuberías con moderación, sin que parezcan franjas blancas.
  - No usar muros (`WallBlock`) ni barrotes: sus conexiones no se actualizan bien al generarse.

## 11. Estado

- **Hecho (v14):** arquitectura completa de las 15 salas, conexiones entre pisos, gran escalera, puerta
  al cielo. Aún sin compilar ni probar en el juego: confirmarlo en la próxima sesión.
- **Falta:** mobs, minijefes, jefe, botín de cofres, mecanismos (alarmas, terminales, llaves, elevador,
  suministro de agua), referencias al Offline, acceso alternativo a la torre B, y los sectores 2–8.
