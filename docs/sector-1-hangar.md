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
| 02 | Planta de distribución energética | Depósitos de agua Smart, tuberías adaptativas, válvulas; restablecer el suministro. **Construida** (versión 16, sureste): `docs/sector-2-planta.md`. |
| 03 | Complejo penitenciario | Prisión vertical, celdas en niveles, aislamiento, criaturas encerradas; personajes del iceberg. **Construida** (versión 17, sur): `docs/sector-3-prision.md`. |
| 04 | Laboratorios de experimentación | Cápsulas de contención, Darkgocum, cámaras de transformación; origen de la fractura. |
| 05 | Fábrica de guardianes | Cadenas de ensamblaje, hornos, brazos mecánicos; enemigos que se generan hasta apagar la maquinaria. **Construida** (versión 20, oeste): `docs/sector-5-fabrica.md`. |
| 07 | Archivo del Offline | Biblioteca ancestral con registros, artefactos y referencias al iceberg; cámaras secretas. (Propuesto al norte, tramo entero.) **Construida** (versión 22, norte): `docs/sector-7-archivo.md`. |
| 06 | Sector de contención fracturado | Devastado por el Darkgocum, pisos rotos, mutantes, caminos por el exterior de la muralla. **Construida** (versión 21, noroeste): `docs/sector-6-contencion.md`. |
| 08 | Centro de mando | Ventanales hacia el Cubo Smart, mapas, terminales; el mecanismo que abre la batalla final. **Construido** (versión 23, noreste): `docs/sector-8-mando.md`. |

(El diagrama del usuario ponía Hangar arriba, luego Energía, Prisión, Laboratorios, Fábrica, Archivos,
Contención y Mando en sentido horario; el orden exacto de los sectores 2–8 aún no está fijado en el
código.)

---

## 2. Datos técnicos del anillo (no cambiar)

- Centro del anillo: **X 1280, Y 1536, Z -1792** (dimensión `smartcraft:smart`).
- Radio exterior **768**, interior **672** → banda de **96** de ancho; muros de 4 → **88** útiles.
- **Inclinación ~9°:** la cubierta sube **0,16 bloques por bloque en X** (`base = floor(x * 0.16)`, x
  relativo al centro). Todo lo de la banda se mide relativo a la altura de cubierta de **su propia
  columna**, así que los salones de los sectores vacíos siguen la pendiente. **El Sector I (v15) no:** sus pisos son
  planos. En el sector este la pendiente va **a lo ancho** de la
  banda (radial), casi nada a lo largo.
- Planta pixelada en cuadros de 24×24 (2×2 bloques gigantes de 12×12×12).
- Corte (relativo a la cubierta, `dy`): cubierta 0..-3 · **salón superior -4..-43 (40 de alto)** · piso
  intermedio -44..-49 (6) · **salón inferior -50..-89 (40)** · piso inferior -90..-95 (6) · quilla hasta -168.
- Plataforma de la arena: radio 72, Y 1272. Rampas de 15 de ancho. Nubes Y 880–1240.
- Torres: 72×72, 136/160 de alto sobre la cubierta, portones de 14×16 hacia los dos sectores vecinos en ambos salones y puertas de 10 de ancho en la cubierta (v15); un mamparo cierra los salones a cada lado de cada torre.

---

## 3. El Sector I en el mundo

- **Ubicación:** sector este, entre la torre de 337,5° (torre A, al norte, z≈-276) y la de 22,5° (torre
  B, al sur, z≈+276). En coordenadas relativas al centro: **x > 0, z de -240 a 239**.
- **Accesos:** los portones de ambas torres (en los dos salones) y la **escalera imperial** desde la rampa de la
  arena (z = 0). Entre los dos salones: una escalera ancha en cada galería, la escalera de cada torre y el suelo
  hundido del hangar auxiliar.
- **Superficie útil:** ≈ 99 600 bloques² entre los dos salones (≈ 565 de largo medio × 88).
- Teletransporte (con el anillo en Y 1536):
  - Gran hangar: `/execute in smartcraft:smart run tp @s 2000 1598 -1792`
  - Rellano de la escalera imperial: `/execute in smartcraft:smart run tp @s 1971 1633 -1792`
  - Salón inferior, puerta del núcleo: `/execute in smartcraft:smart run tp @s 2000 1552 -1824`
  - Torre A, salón de los héroes: `/execute in smartcraft:smart run tp @s 1960 1642 -2064`

---

## 4. Salas — salón superior (despliegue)

Desde la v15 el sector es **simétrico y de pisos planos**: el piso superior está en Y 1597 (primer aire en 1598) y
el inferior en Y 1551 (primer aire en 1552), a ras de los salones de las torres. `w` = bloques desde el centro del
sector (z = 0) hacia cada torre. Entre franjas hay muros de 2 con portones de 16×14 en el eje. Todo lleva bóveda con
costillas, roseta de luz sobre los portones, estandartes y luces a intervalos fijos.

| w (norte = hacia la torre A, sur = hacia la torre B) | Norte | Sur |
|---|---|---|
| 0..95 | **04 Gran Hangar** (sala única de 192 de largo) | ← |
| 98..117, dos plantas con puente entre ellas | **02 Control de vuelo** (interior) · **03 Cuarteles** (exterior) | **05 Hangar auxiliar** (interior) · **06 Arsenal** (exterior) |
| 120..143 | **Galería** norte | **Galería** sur |
| 146..215 | **01 Aduana ancestral** | **07 Cámara del comandante** |
| 218..239 | **Vestíbulo** de la torre A | **Vestíbulo** de la torre B, con el santuario del núcleo |

- **Galerías:** jardín con fuente de agua Smart (que cura), árboles, bancos, bustos y estandartes, y la escalera de
  46 escalones y 8 de ancho que baja al salón inferior.
- **Vestíbulos:** rosa de los vientos en el suelo y camino de luz hasta el portón de la torre. En el del sur, el
  **santuario** donde descansará el núcleo de autorización.

### 01 Aduana ancestral
- **Idea:** primera sala al entrar desde una torre; transmitir que es una instalación restringida.
  Barreras de seguridad, puertas monumentales, cabinas elevadas, conductos, terminales apagadas,
  guardianes inmóviles, almacenes laterales. Al entrar, guardianes que se activan con luces y alarma.
- **Construido (v15):** barrera con tres arcos escáner y cuatro guardianes inmóviles, bancos de espera, vallas de cola,
  mostradores, casilleros, maqueta del monumento, columnas y balcones laterales con escalera.
- **Pendiente:** guardianes inmóviles que se activan, alarma, terminal que active mecanismos, escáneres
  que detecten al jugador, cofres en las cabinas.

### 02 Control de vuelo (interior)
- **Idea:** sala elevada desde la que se observaba el hangar: ventanal enorme, estaciones de control,
  mapas de la dimensión, asientos, terminales, mesa holográfica del monumento; libros/registros sobre la
  función del hangar; mecanismo para abrir las puertas de despliegue y caminos alternativos.
- **Construido (v15):** arriba, consolas ante un ventanal rojo al hangar, holograma del anillo con sus torres y el cubo, y mapa
  del monumento en la pared; abajo, sala de reuniones con bancos, pizarra y estantes de registros.
- **Pendiente:** libros/registros, mapas, mecanismo de las puertas de despliegue.

### 03 Cuarteles de guardianes (exterior)
- **Idea:** más funcional que monumental: dormitorios, armarios, comedores, depósitos, entrenamiento,
  vigilancia; referencias humorísticas del Offline (objetos personales, carteles, diarios).
- **Construido (v15):** abajo, comedor con cocina; arriba, dormitorio con camas, taquillas, mesas y alfombra.
- **Pendiente:** objetos personales, carteles, diarios, zona de entrenamiento.

### 04 El Gran Hangar
- **Idea:** la sala más importante del sector, toda la anchura y los 40 de alto. Seis plataformas de
  despliegue en dos filas a ambos lados de un corredor central; unas vacías, otras con máquinas
  abandonadas, otras con unidades activas. Grúas, pasarelas, columnas, balcones, puertas al exterior.
  Eventos: alarmas, puertas que se cierran y unidades que despiertan.
- **Qué almacena (vehículos/entidades propios):** drones de reconocimiento, guardianes pesados,
  transportadores Smart (plataformas flotantes), unidades de asedio. Algunos decorativos (bloques) y otros
  entidades reales (Blockbench).
- **Construido (v15):**
  - **Escalera imperial** desde la rampa de la arena: tramo central de 10 de ancho entre faroles, rellano con balcón
    sobre la sala y dos tramos laterales que bajan al suelo y enlazan con las pasarelas. Debajo, un **guardián
    colosal** de 30 de alto con espada.
  - Seis plataformas de 24×24 con borde de luz: cazas, transporte, caminante, guardianes y un caza destrozado, en
    gris con franjas rojas para que destaquen de la piedra.
  - **Puerta de lanzamiento** de 40×12 en la muralla exterior, bajo la franja roja continua, que sale a una
    **plataforma al aire libre** de 28 de largo. Ventanales rojos en lo alto.
  - Pasarelas a los dos lados y en los extremos, columnas con conducto, grúa con carga, consolas y cajas.
- **Pendiente:** unidades activas (entidades), drones, transportadores, unidades de asedio, eventos de
  alarma, balcones de observación de 8 de ancho (hoy están las pasarelas).

### 05 Hangar auxiliar (interior)
- **Idea:** más deteriorado, para unidades pequeñas: plataformas destruidas, depósitos de piezas,
  vehículos incompletos, tuberías rotas, acceso exterior de mantenimiento. Parte del suelo derrumbado
  permite bajar al salón inferior por los restos. **Aquí aparece el Minijefe I.**
- **Construido (v15):** suelo hundido hasta el salón inferior con escombros y **escalera de mano**, drones en soportes, piezas,
  tuberías rotas y balcón desde el puente superior.
- **Pendiente:** plataformas destruidas, vehículos incompletos, Minijefe I, acceso exterior.

### 06 Arsenal superior (exterior)
- **Idea:** armamento ancestral, cofres de equipo, munición energética, cristales Smart, materiales; lo
  más valioso en cámaras blindadas que requieren llaves o autorización.
- **Construido (v15):** abajo, espadas gigantes sobre una tarima, soportes y cámaras blindadas; arriba, campo de tiro y trofeos.
- **Pendiente:** cerraduras/llaves.

### 07 Cámara del comandante (jefe principal)
- **Idea:** gran puerta blindada, cuatro estaciones de energía, balcones laterales, plataforma de
  activación y suelo completamente transitable. Sin obstáculos: la arquitectura sirve a las mecánicas.
- **Construido (v15):** puerta blindada de 20×20, cuatro **estaciones de energía** unidas por conductos a la plataforma central,
  balcones, y al fondo una tarima con el **trono** entre estandartes. El centro queda libre para el combate.
- **Pendiente:** el jefe, la mecánica de las estaciones, la plataforma de activación.

---

## 5. Salas — salón inferior (mantenimiento)

Mismas franjas que arriba, con portones de 16×14 en el eje.

| w | Norte | Sur |
|---|---|---|
| 0..31 | **13 Núcleo de distribución** (centrado) | ← |
| 34..95 | **10 Depósitos de agua Smart** | **11 Talleres** · **12 Cámara de reparación** (línea de ensamblaje) |
| 98..117 | Bombas y filtros | Fundición |
| 120..143 | Llegada de la escalera de la galería | ← |
| 146..215 | **08 Almacenes** · **09 Zona de carga** | **14 Tratamiento de residuos** · **15 Cámara de emergencia** |
| 218..239 | Vestíbulo de la torre A | Vestíbulo de la torre B |

### 08 Almacenes de suministros (interior)
- **Idea:** estanterías de hasta 25 de alto, cajas, pasarelas, plataformas elevadoras; explorar en
  vertical para encontrar los mejores cofres; estanterías derrumbadas como caminos improvisados.
- **Construido (v15):** filas rectas de estanterías de 20 de alto llenas de cajas, con pasarela por encima y escalera para subir.
- **Pendiente:** plataformas elevadoras.

### 09 Zona de carga (exterior)
- **Idea:** conecta ambos pisos con grandes elevadores industriales (atravesando solo localmente el piso
  intermedio); grúas, plataformas de transporte, descarga, maquinaria.
- **Construido (v15):** dos muelles con trineo de carga, puente grúa con carga colgada, palés y cajas. El pozo del elevador de la v14 se
  sustituyó por las escaleras de las galerías.
- **Pendiente:** elevador funcional, grúas con movimiento.

### 10 Depósitos de agua Smart
- **Idea:** 4–6 depósitos de ~13×13 y 26 de alto unidos por tuberías fusionables (los conductos
  adaptativos del mod); unos llenos, otros vacíos, otros dañados. Recuperar agua Smart, restablecer el
  suministro y abrir zonas bloqueadas.
- **Construido (v15):** seis depósitos de vidrio con armazón, a distinto nivel de agua Smart, en dos filas a los lados de la nave, con
  grifos, medidores y tuberías entre ellos; pasarela elevada.
- **Pendiente:** mecánica de suministro, usar las tuberías adaptativas reales.

### 11 Talleres mecánicos (interior)
- **Idea:** talleres interconectados con mesas, piezas de guardianes, herramientas, hornos, estaciones;
  divisiones internas, pasillos pequeños, entrepisos con escaleras; planos de componentes Smart.
- **Construido (v15):** bancos de trabajo, hornos, yunques y herramientas junto a la pasarela interior.
- **Pendiente:** piezas de guardianes, planos.

### 12 Cámara de reparación (exterior)
- **Idea:** altura completa; guardianes enormes sujetos con cadenas y mecanismos; algunos incompletos;
  uno aparentemente decorativo que se vuelve enemigo al acercarse.
- **Construido (v15):** línea de ensamblaje: guardianes en tres etapas sobre la cinta, con un brazo mecánico sobre cada estación.
- **Pendiente:** el guardián que despierta, estaciones de mantenimiento.

### 13 Núcleo de distribución (Minijefe II)
- **Idea:** controla solo la energía del hangar: núcleo central de agua Smart, cuatro condensadores,
  tuberías gruesas, válvulas, plataformas de mantenimiento.
- **Construido (v15):** columna de vidrio con agua Smart sobre una base, dos **anillos de pasarela con escaleras** (ya se puede subir a los
  dos), cuatro condensadores y conductos de luz en el suelo.
- **Pendiente:** Minijefe II y la mecánica de los condensadores.

### 14 Tratamiento de residuos (interior)
- **Idea:** zona deteriorada con Darkgocum, parcialmente inundada de líquido negro; conductos averiados,
  caminos elevados, residuos, criaturas corrompidas; iluminación tenue y enemigos menos mecánicos.
- **Construido (v15):** cuatro piscinas de Darkgocum entre pasarelas, alimentadas por tuberías, con brotes luminosos en los muros.
- **Pendiente:** criaturas corrompidas.

### 15 Cámara de emergencia (exterior)
- **Idea:** refugio sellado: suministros, registros históricos, aislamiento, **habitación secreta** y un
  **acceso alternativo hacia la segunda torre**; pistas sobre lo que ocurrió en la fractura.
- **Construido (v15):** literas, suministros, atriles y la **habitación secreta** detrás de una pared agrietada (dentro hay cofres).
- **Pendiente:** el acceso alternativo a la torre B (necesita una puerta extra en la torre), contenido de
  los registros.

---

## 6. Progresión de la dungeon (plan)

1. Entrada desde una torre o desde la arena (piso superior).
2. Exploración del gran hangar.
3. **Minijefe I — Unidad de asedio** (hangar auxiliar).
4. Descenso al mantenimiento (por las escaleras de las galerías o el suelo hundido).
5. Recuperar el suministro (depósitos y talleres).
6. **Minijefe II — Supervisor de mantenimiento** (núcleo de distribución).
7. **Jefe — Comandante Smart** (cámara del comandante).
8. **Núcleo de autorización I** → sector completado.

No debe poderse correr por el piso superior directo al jefe: recorrido obligatorio combinado con atajos
desbloqueables, rutas secundarias y salas opcionales.

---

## 6b. La misión: el último despegue (hecha, versión 24)

La nave **Humildadcraft** espera ante la puerta de lanzamiento cerrada, con una bóveda sellada debajo. Coordenadas del mundo:

| Preparativo | Dónde | Prueba |
|---|---|---|
| Combustible | 2033 1553 -1906 (sala de bombas, abajo al norte) | Parar la aguja en verde 3 veces, cada vez más rápida. Fallar quita 2 de vida y vuelve a empezar |
| Escudo | 1993 y 2007 1615 -1884 (galería del extremo norte, delante de Control) | Grúa de 19 posiciones: un mando avanza 7, el otro retrocede 4. De la 5 a la 10 sin salirse del riel |
| Corriente | 1970 1553 -1758 (talleres, abajo al sur) | Tablero de 5 × 4 conductos que se giran hasta que la luz sale por la derecha |
| Seguridad | Plataforma sur del hangar | Con lo anterior listo, el **caminante de asedio** de la plataforma se levanta y pelea |
| Lanzamiento | 2000 1615 -1884, entre los dos mandos | Cuenta atrás de 10 s: se abre la puerta, la nave sale volando y queda abierta la bóveda (4 cofres de tesoro) |

Usar el mando de lanzamiento antes de tiempo escribe en el chat lo que falta. **Solución de la grúa:** +7 −4 −4 +7 −4 −4 +7.
La del tablero está en `SmartMonumentLaunch.SOLVED`. En pacífico el caminante se desarma solo. La consola del Sector VIII ya
enciende la ranura del hangar.

**Caminante de asedio (`siege_walker`):** 320 de vida, con barra de jefe y golpeable por partes.

| Parte | Daño que recibe |
|---|---|
| Blindaje y torreta | Un cuarto |
| Patas | La mitad; con 55 de daño acumulado **se arrodilla** 7,5 s |
| Resonador de abajo | × 1,25, o × 2 arrodillado |

Ataques, siempre con aviso: **cañón** (12; lo paran las máquinas del hangar), **hilera** de explosiones (10; esquivar de lado) y
**pisotón** si te acercas (9; la onda se salta). A media vida descansa la mitad. Tras 15 s sin rival recupera la vida.

**Código:** `worldgen/SmartMonumentLaunch` (geometría y pruebas), `dimension/SmartLaunch` (misión), `entity/SiegeWalker`,
`entity/SmartMachine` (grúa y nave en movimiento; no se guarda, la misión la repone), `client/SmartBlockShapes` (dibuja una entidad
con los mismos bloques del plano), arte en `tools/launch-textures.cjs`, tests en `SmartLaunchGameTests`. La posición de la grúa
vuelve a la 5 si se reinicia el servidor. Mundos existentes: `LegacySmartMonumentV23`.

---

## 7. Mobs del sector (ideas; hechos solo el caminante y, en el Sector VIII, los drones y el Comandante)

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

- **Código (v15):** `worldgen/SmartMonumentSectorOne.java` (el sector), `SmartMonumentTowerHalls.java` (el interior de
  las 8 torres) y `SmartMonumentCanvas.java` (lienzo recortado al chunk, con los muebles comunes: guardián, busto,
  espada, árbol, cajas, consola, lámpara…). `SmartMonumentShape.chunk()` los llama después de la banda.
- **Coordenadas:** relativas al centro del anillo. `x` crece hacia fuera; `w` va del centro del sector a cada torre
  (`Side` hace el espejo: s -1 = norte, 1 = sur). Pisos: `UP` = 62 y `LOW` = 16 (primer aire). Ejes de los portones:
  `CENTRE` 720 en el hangar, `WING` 696 en las alas, `TOWER` 660 en los vestíbulos.
- **Layout anterior:** `SmartMonumentHangar.java` es el hangar de la v14 y solo sirve para reconocer sus bloques al
  actualizar mundos. No editarlo.
- **Vista lejana:** la proyección muestra la puerta de lanzamiento, la plataforma y los ventanales, no el interior.
- **Actualización de mundos:** versión 15 (`LAYOUT` y `SmartMonumentGeneration.VERSION`). Los chunks de la 14 que tocan
  el sector o una torre se actualizan con `LegacySmartMonumentV14` sin deshacer lo que hizo el jugador. **Cualquier
  cambio futuro necesita subir la versión** y guardar la anterior (mismo patrón).
- **Botín:** `SmartMonument.fill()` da a los cofres la tabla `chests/monumento_tesoro` y a unos 2 de cada 5 barriles
  `chests/monumento_suministros`; los demás barriles son decoración y están vacíos.
- **Tests:** `SmartMonumentGameTests` recorre el plano como un jugador (`RingWalk`): del puente de la arena a todas las
  salas y a los sectores vecinos, todas las plantas y ambos portones de las 8 torres, y la actualización 14 → 15.
- **Reglas a respetar en todos los sectores:**
  - Pisos planos a la altura de las torres vecinas (`SmartMonumentTowerHalls` pone escalones donde no coincidan) y
    respetar la planta escalonada de 24×24; nada rectangular que atraviese la muralla.
  - Conservar los dos salones de 40 y el piso intermedio de 6; entrepisos solo donde tengan sentido.
  - Quilla sólida, salvo cámaras secretas pensadas.
  - Generación determinista por columna/chunk (sin plantillas gigantes en memoria).
  - Por fuera, conservar los cuadrados de luz de las torres y la franja roja continua del anillo.
  - Luz: rojo carmesí (resonadores) y tuberías con moderación, sin que parezcan franjas blancas.
  - No usar muros (`WallBlock`) ni barrotes: sus conexiones no se actualizan bien al generarse.

## 11. Estado

- **Hecho (v15):** el sector entero rehecho (pisos planos, simétrico, amueblado, con naves, galerías, vestíbulos y
  botín) y el interior de las 8 torres. Comprobado con tests y con imágenes generadas del plano; **falta verlo en el juego**.
- **Falta:** mobs, minijefes, jefe, mecanismos (alarmas, terminales, llaves, suministro de agua), referencias al
  Offline y los sectores 2–8.
