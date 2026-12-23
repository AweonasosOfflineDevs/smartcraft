# Matiasmanco — Definitiva «A Offliner's Secret» (copia temporal)

Lista de lo que se puede copiar de cada mob, personaje y jefe, para retomar la programación en otra sesión.
Pedido del usuario el 2026-12-20. **Versión funcional programada el 2026-12-20** (armadura completa + libro +
definitiva). El usuario pidió primero que funcione lo principal, sin tests exhaustivos.

## Estado y cómo retomar

### Lo que ya está (código en `ability/matias/`, `entity/MatiasBook`, `client/matias/`)

| Pieza | Qué hace | Dónde |
|---|---|---|
| Casco «Memoria del ladrón» | Ataques, disparos (proyectiles con dueño), teletransportes de ender y explosiones de alguien a ≤24 bloques con línea de vista (o hechos a él) quedan **observados 1 min**; de esas habilidades recibe **50 % de daño**. Solo con el casco: observa, no roba | `MatiasPassives` |
| Enciclopedia (N) | Se abre con el casco (pestaña Habilidades) o el pantalón (pestaña Criaturas); con los dos, ambas pestañas. Animación: tapa que se abre y 3 páginas que giran. Libro de pergamino (`textures/gui/matias_encyclopedia.png`): lista paginada con íconos (huevos de spawn / íconos de personaje), página derecha con el mob renderizado, Descripción, Información (origen, tipo, efecto, alcance), Estado y botón «elegir para la definitiva». Observadas en **gris** con su tiempo; se borran solas | `MatiasEncyclopediaScreen` |
| Pechera «Integración» | Quien le hace daño queda integrado 1 min (pasivas de piezas SmartCraft, atributos de armadura, stats con tope, inmunidades, vuelo). Se restaura al terminar | `MatiasCopies` (kit `integration`) |
| Pantalones «Archivo viviente» | Igual que antes (solo datos reales, «No identificado» si no se sabe) | `MatiasCatalog` |
| Botas «Paso fantasma» | Shift + S + Espacio, mortal hacia atrás | `MatiasActions.dash`, `MatiasClient.pose` |
| **Tocar J** (set) | Lanza el libro bumerán: **8 de daño, sin recarga**. Si golpea al dueño de una habilidad observada (dentro del minuto), se la roba para siempre | `MatiasBook`, `MatiasActions.bookHit` |
| **Mantener J 2 s** (definitiva) | Con una robada elegida: el libro se abre **3 min** con esa habilidad; **tocar J la usa** (recarga propia por habilidad); **mantener J 2 s otra vez la cierra**. Libro abierto = manos ocupadas: no usa objetos, bloques ni herramientas (puede pegar con la mano vacía). Al cerrarse: **30 s** de recarga | `MatiasActions.open/close/use` |
| Tarjetas | Abajo a la derecha, apiladas sobre las de los demás: «MATIAS · LIBRO» y «DEFINITIVA» (barra de carga al mantener J, tiempo restante, recarga) | `MatiasClient.render` |
| Habilidades | Lista aprobada por el usuario el 2026-12-20 (vanilla completo, SmartCraft, personajes); otros mods = «Esencia». Kamikaze del creeper, aplastamiento del slime, esbirros aliados (lepismas, vex, lobos), ráfagas programadas, trepar (araña), efectos al golpear (zombi, esqueleto wither, araña de cueva) | `MatiasAbilities` |

Se quitó: la copia de 2 min con Shift+J y el botón «abrir libro» (decisión del usuario, 2026-12-20).


### Cambios del 2026-12-20 (noche)
- **Habilidad de un personaje = su ulti real**, sin reescribirla: al abrir el libro con `player:X`, Matias recibe un kit `ultimate` con las **4 piezas de X** (`MatiasCopies.characterKit`: pasivas por `wears` + atributos extra del perfil). `CharacterAbilities.fullSet` ahora usa `wears` (piezas copiadas cuentan), así que las ultis originales (que exigen el set) funcionan. J (tocar) llama: Exio y Franco → `CharacterAbilities.activate`; Kannodi → `LactoblastAbility.begin` (Lactoblast directo, no Lactosil); CheemsFroger → su `RolesRadialScreen` en el cliente. Mientras la ulti prestada usa teclas (`AbilityClient.borrowedBusy`), J pasa a ese personaje; con Exio/Kannodi prestado, N es su tecla de pieza.
- **Mensaje al observar**: «✦ Aprendiste «X» de <mob> · temporal 1:00».
- **Offlinepedia** (nuevo nombre): se pueden **elegir también las temporales** (grises) para la definitiva; una vez abierto el libro dura 3 min aunque la observación caduque (`ultMeta` guarda sus datos).
- **Tarjetas en dos sitios**: «LIBRO» junto a la hotbar (donde la barra de Kannodi; se corre a la derecha si esa barra o la de Exio está), «MATIASMANCO · DEFINITIVA» abajo a la derecha apilada con las demás.
- **Libro en la mano**: ítems solo visuales `offlinepedia` / `offlinepedia_open` dibujados en primera persona (sube cerrado, se abre; al cerrar se cierra y baja). Hotbar bloqueada (números, rueda, F, Q) y oscurecida con «Offlinepedia abierta». En tercera persona todavía no se dibuja.


### Cambios del 2026-12-20 (madrugada)
- **Armadura con el modelo 3D del usuario** (`textures/models/matiasmanco/*.bbmodel`): convertida con `node tools/convert-matiasmanco-armor.cjs` → `client/armor/MatiasArmorGeometry` + `MatiasArmorClient` (mismo rig que Exio) y texturas `models/armor/matiasmanco_{head,coat,pants,boots}.png`. Íconos de los 4 ítems redibujados con su paleta (generador `sprites/MItems.java` del scratchpad).
- **Libro: uno a la vez.** Se puede volver a lanzar solo cuando vuelve (o se pierde): `MatiasActions.FLYING`, `MatiasBook.remove` → `bookBack`.
- **Tarjetas**: N «Ver Libro / Presiona N - <robadas permanentes>» junto a la hotbar; J «A OFFLINER'S SECRET» abajo a la derecha. Con el libro abierto en una habilidad de criatura, encima va **su tarjeta**: huevo del mob, nombre y recarga. Si es de un personaje, sale **la tarjeta propia de ese personaje**, que aparece porque lleva su set prestado.
- **Libro en la mano = libro 3D de la mesa de encantamientos** (`MatiasBookHeld`), no un ítem: sube, se abre, pasa páginas; al cerrar se cierra y baja. Los demás jugadores lo ven delante de su pecho (paquete `Book`; `StartTracking` avisa a los que llegan). Se quitaron los ítems `offlinepedia`.
- **Multijugador**: un Matiasmanco ya no «aprende» de otro (antes cada golpe o libro del otro le mandaba un mensaje). `idFor` usa el set de verdad (no el prestado).
- **Darkgo robado = Tajo de la Realidad en miniatura** (`MatiasSwordFx`, reutiliza el brazo y la espada pixelada de `DarkgoFxClient`): sale detrás de él, la alza y corta en círculo; **20 de daño a 10 bloques**, recarga **50 s**.
- **Pechera nueva**: quien le pega le da sus stats y rasgos **1 min**; otro solo puede reemplazarlo **20 s** después de la absorción. Con el libro abierto no absorbe a nadie: el kit `ultimate` trae los stats/rasgos de la criatura de la habilidad (`MatiasCopies.creatureKit`, un ejemplar que nunca entra al mundo ni se quita) o las 4 piezas del personaje (pieza con pieza), por 5 min o hasta cerrar.
- Decisión mía: el cooldown de 20 s de la pechera cuenta desde que absorbió (no desde que acabó el minuto).

### Cambios del 2026-12-21
- **Varias habilidades en un mismo libro:** con el libro abierto, elegir otra en la Offlinepedia (N) pasa el libro a esa al momento (`MatiasActions.turnTo`); los 3 min siguen. Cada habilidad guarda su propia recarga (`recharge` por id), así que una que no usaste sale disponible. Al abrir el libro todas empiezan listas; al cerrarlo, la recarga normal de 30 s. No se cambia mientras corre la definitiva prestada de un personaje. N siempre abre la Offlinepedia (con Exio/Kannodi prestado ya no es su tecla de pieza).
- **Nombre:** la definitiva se llama ahora **A OFFLINER'S SECRET** (antes «El secreto del offliner»), pedido del usuario.
- **Durante la cinemática** (`MatiasOpening`, `ULT_FILM_TICKS`; pedido del usuario, 2026-12-21): no se puede mover (tampoco cae si la abre en el aire) ni girar la vista, y es invulnerable: sin daño, empujes ni efectos negativos nuevos; solo `/kill` y el vacío lo afectan. J, el Paso fantasma y los golpes no responden hasta que termina. Un teletransporte de verdad (más de 8 bloques) sí lo mueve.
- **Cinemática al abrir la definitiva** (`MatiasUltCinematic`, 6,5 s = 130 ticks, rehecha el 2026-12-21 con 5 imágenes de referencia del usuario): barras negras, sin HUD, **dos planos** con cámara propia (`SIDE` y `FRONT`: punto, ángulo, distancia, inclinación, FOV).
  1. De costado (ticks 0-62): el brazo principal sale estirado, aura blanca rasgada, y el libro **cerrado** aparece en la mano como silueta oscura (tick 32, tras un momento con la mano abierta); en el 42 y 45 **caen dos rayos** detrás de él.
  2. Corte al frente, desde abajo e inclinado (62-130): brazos abiertos mirando a un lado; en el tick 71 el brazo cruza y el libro queda frente al pecho con la tapa a cámara y la otra mano en alto; en el 88 y 91 **caen otros dos rayos**. Los rayos (`STRIKES`) los crea cada cliente: se ven y truenan, pero no queman ni dañan. Los últimos 8 ticks pasa a sostener el libro abierto.
  Los demás ven las poses, el libro y el aura; solo él ve los planos. Al volver a entrar con la definitiva activa **no** se repite.
- **Brazo que sostiene el libro** (`MatiasBookArm`): mientras dura la definitiva todos lo ven con el brazo principal **doblado por el codo** (antebrazo casi horizontal, bastante extendido por pedido del usuario; antes a 45°) y el libro abierto en la mano. El brazo de Minecraft es rígido: se oculta y se dibuja cortado en el codo, con la manga del abrigo. Con otra pechera que no sea la suya el brazo queda recto. El ítem de esa mano no se dibuja mientras tanto.
- **`/smartability reset`** también deja lista la definitiva de Matiasmanco y las habilidades del libro.
- **Duración:** la definitiva dura **3 min** (antes 5), pedido del usuario (`MatiasBalance.ULT_TICKS`).
- **Música** (`MatiasMusic`, `sounds/matias/offliners_secret.ogg`, 3:19, elegida por el usuario: Hunter x Hunter 2011 OST 3 «Riot», sin el segundo de silencio inicial del original): empieza con la cinemática a volumen completo, baja al 60 % cuando termina (`AFTER`) y se apaga en 2 s al cerrarse el libro. Él la oye entera; los demás según la distancia (completa a 10 bloques, nada a 48). Calla durante el duelo de un Exio prestado. Va con el volumen de «Bloques musicales». Tiene derechos de autor: reemplazarla antes de publicar el mod.
- **Caminar leyendo:** con la Offlinepedia (N) abierta puede caminar, saltar y agacharse (`MatiasClient.walkReading`); la cámara no gira porque el mouse maneja el libro.
- Habilidades de personajes renombradas: Lactoblast, La Pulga, Definitiva del duelista, Abuso de roles (los textos guardados se refrescan al entrar).

- **Robo (regla del usuario):** solo se roba la temporal **elegida** en la Offlinepedia, golpeando a su dueño con el libro (J). En la lista las temporales van primero (grises, se borran solas); una habilidad ya robada no vuelve a salir como temporal ni da el aviso «Aprendiste».

### Mobs del modpack (2026-12-21)
Lista real sacada de la carpeta mods del usuario (Prism, instancia `1.20.1(1)`): ~900 entidades de ~55 mods. En `MatiasAbilities.modpack`: **~50 jefes** con nombre propio combinando habilidades existentes (`BOSSES`: Ignis, Harbinger, Leviathan, Night Lich, Frostmaw, Dead King…) y **reglas por id** (`LIKE`: enderman → Teletransporte, spider → Trepadora, scorpion → veneno…), ~450 entidades. El resto (casi todo no son mobs: telarañas, spawners, animaciones de ArPhEx) queda en «Esencia». Iron's Spells no usa su API de hechizos (se mapeó a mecánicas propias para ahorrar). `generic()` y `creatureKit` ya no hacen `discard()` del ejemplar.

### Variedad (2026-12-21)
Cada habilidad del modpack lleva un **elemento** según su id (`ELEMENTS`, primer acierto: luminoso, ígneo, helado, eléctrico, de arena, maldito, venenoso, acuático, del viento, sombrío, del vacío, pétreo, salvaje) y un **nivel I–IV** por vida+ataque del mob (jefes mínimo III); el extra se aplica tras la habilidad copiada y el nombre lleva el adjetivo («Teletransporte de arena»). Pechera: ahora **suma** el 50 % del valor propio del mob a tus stats (antes solo lo que superaba tu base), con los mismos topes.

### Daño según el ataque real (pedido del usuario, 2026-12-22)
Los golpes de las habilidades de mobs del modpack escalan con el atributo de ataque del mob: un golpe base de 10 pasa a ser su ataque real y los demás crecen en proporción (`MatiasBalance.BOOST_REFERENCE`), **máximo 30 por golpe** antes de armadura (`BOOST_HIT_CAP`) y nunca menos que el daño base. Vale también para ráfagas, golpes retardados y proyectiles (`MatiasAbilities.boosted`). Las vanilla, SmartCraft y personajes no cambian. No escalan los aliados invocados ni los efectos (veneno, wither, fuego). La embestida de «Esencia» sigue siendo el doble del ataque, ahora de 6 a 30. Un mob que no use el atributo de ataque (daño fijo en su código) se queda con el daño base.

### Ataques reales de los jefes y gestos (pedido del usuario, 2026-12-22)
Con el mod del jefe instalado, la habilidad robada lanza **sus ataques de verdad** (sus entidades, rayos, partículas y
sonidos), y cada uso lanza el siguiente de su lista. El nombre sale sobre la barra. Código: `ability/matias/MatiasForeign.java`,
todo por reflexión: SmartCraft no depende de esos mods. Si falta el mod o cambia una clase, ese ataque se salta (avisa una
vez en el log) y, si no queda ninguno, se usa la imitación de antes.
- **Reales:** L_Ender's Cataclysm (12 jefes), Night Lich y Void Blossom, Ferrous Wroughtnaut, Umvuthi, Frostmaw y Naga (sus proyectiles), los 8 de
  Iron's Spells (el mismo hechizo que `/cast`, sin maná, con su animación), Necromancer/Invoker/Firecaller de Illager
  Invasion, Iceologer y Wildfire, Sun Spirit y Valkyrie Queen, Electromancer, Hadean Ghast, Devourer of Gods y Azazel.
- **Adaptados con sus partículas y sonidos** (el suyo solo existe pegado al jefe): Obsidilith, Nether Gauntlet, espinas de Void Blossom, aliento
  de Frostmaw, vuelo de Naga, Tongbi.
- **Imitación con la voz de la criatura** (`voice`): el resto. Los proyectiles de Endorah no se usan: hacen 50-80 de daño a todos, también a quien los lanza.
- **Reglas:** tope de 30 por golpe, no rompen bloques ni dejan fuego, no dañan a Matiasmanco ni a sus mascotas y aliados.
- «Embestida ardiente» (Pyromancer) falla en servidores dedicados por un error de Iron's (pide una clase del cliente): se salta. En un jugador no se ha probado.
- **Gestos** (`MatiasGesture`, `client/matias/MatiasGestures`): el brazo libre dispara, golpea el suelo, se alza o va al pecho según la
  habilidad; lo ven todos. En primera persona se sacude el libro. Valen para todas las habilidades robadas. Los hechizos de Iron's llevan su propia animación.
- **Prueba:** `MatiasForeignGameTests`. Sin los mods comprueba la imitación; con ellos lanza cada ataque y mide daño, tope, bloques y mascota.

### Decisiones que inventé
- Recarga por habilidad dentro del libro según su tipo (`MatiasAbilities.recharge`); las ultis de personajes usan su propia recarga.
- Con el libro abierto se puede pegar con la mano vacía.

### Pendiente
- Probar en el juego (nada probado en el cliente: animación del mortal, HUD, pantalla).
- Mobs del modpack (no jefes): siguen hechos por reglas y combinaciones; los jefes principales ya usan sus ataques reales (arriba).
- Probar en el juego: espada de Darkgo en miniatura, libro 3D (posición en 1.ª y 3.ª persona), tarjetas nuevas, armadura 3D.

## Reglas de la definitiva (del pedido del usuario)

- Se elige un objetivo: enemigo, aliado, jugador, mob o jefe vanilla, o criatura o jefe de otro mod.
- Se copian sus capacidades durante **exactamente 2 minutos**, contados desde que termina la copia. Si el objetivo
  muere o desaparece, la copia sigue hasta el final.
- Si lleva armadura con pasivas, se copian las de sus 4 piezas (casco, pechera, pantalones, botas). Si es un mob sin
  armadura, se copian sus capacidades propias. Se detecta lo que el objetivo tiene de verdad.
- **No confundir con el libro:** el libro roba **permanentemente** (lo registra en la enciclopedia y se usa con el libro
  abierto). La definitiva copia **temporalmente** y no registra nada.
- Al terminar se quita todo: efectos, atributos (con modificadores de UUID fijo, para no duplicar si se copia otra vez)
  y habilidades. Todo se decide y valida en el servidor y se sincroniza a los clientes. Dos jugadores pueden copiar la
  misma entidad a la vez, cada uno con su propia copia.
- No inventar condiciones extra para activarla.

## Diseño previsto (resumen)

- **`CopiedKit`** (servidor, guardado en el jugador): lista de **rasgos** + hora de fin. Cada rasgo es una clase con
  `apply(player)`, `tick(player)` y `remove(player)`.
- **Detectores**, en este orden:
  1. adaptador específico de la entidad o del mod (SmartCraft, vanilla, mods del modpack);
  2. lector de armaduras (pasivas de SmartCraft y atributos de piezas de cualquier mod);
  3. **capa genérica**, que vale para cualquier entidad.
- **Habilidades activas copiadas:** van en una ranura de habilidad con tecla (las teclas de habilidad ya usadas son
  J y N; definir con el usuario).
- **Pasivas de armaduras SmartCraft:** hoy cada pasiva comprueba «lleva la pieza». Hay que cambiarlo a
  `tienePasiva(jugador, pieza)` = la lleva puesta **o** la tiene copiada.

## 1. Capa genérica (cualquier entidad, de cualquier mod)

Se lee con métodos públicos de Minecraft y Forge; no hace falta adaptador.

| Qué se lee | Qué copia Matiasmanco |
|---|---|
| `fireImmune()` | Inmunidad al fuego y a la lava (Resistencia al fuego que se renueva) |
| `canBreatheUnderwater()`, tipo agua | Respiración acuática |
| `FlyingMob`, `FlyingAnimal`, sin gravedad | Vuelo (como creativo, sin daño de caída) |
| `canStandOnFluid` (strider) | Caminar sobre lava o agua |
| `canBeAffected(efecto)`, probado efecto por efecto | Inmunidad a esos efectos (veneno, wither, lentitud…) |
| `MobType` UNDEAD / ARTHROPOD / ILLAGER / WATER | No muerto: curación con daño mágico; resistencias del tipo |
| Etiquetas de entidad (`freeze_immune_entity_types`, `fall_damage_immune`…) | Inmunidad al congelamiento o a la caída |
| Atributos (vida, armadura, dureza, daño, velocidad, empuje) | Bonificación proporcional y con tope (definir el tope; por ejemplo, la mitad de la diferencia) |
| Efectos activos del objetivo | Copia de esos efectos con la duración que quede (máximo 2 min) |
| Armadura puesta (`getArmorSlots`) | Modificadores de atributos de cada pieza y sus encantamientos de protección |

## 2. SmartCraft — armaduras de personaje (pasivas por pieza)

| Conjunto | Casco | Pechera | Pantalones | Botas | Conjunto completo (habilidad J) |
|---|---|---|---|---|---|
| **Kannodi** | Euforia (a ≤2 corazones: +50 % daño, robo de vida, no muere 13 s; recarga 180 s) | Vitalidad (+20 vida máx.) | Clavos de la Venganza (reserva de daño recibido, se suelta con N) | Caída nula | Lactosil / Lactoblast |
| **Franco** | Visión de la Pulga (marca enemigos a 24 bloques a través de paredes) | Falta táctica (golpe por la espalda: tarjeta amarilla) | Reflejos imposibles (50 % de esquivar) | Aceleración cinética (impulso al correr) | La Pulga |
| **Exio** | Visión de puntos vitales (perfiles críticos: ×1,5 + daño verdadero) | Parry (reserva de 30, guardia con N) | Combo ascendente (+5 % por golpe, hasta +30 %) | Voltereta aérea (doble salto) | Definitiva del duelista (ritmo) |
| **CheemsFroger** | +25 % de duración de efectos positivos | — | — | — | Abuso de roles (permisos) |
| **Aweonaso** | Solo estadísticas (netherita +4 por pieza) | ídem | ídem | ídem | — |

Decidir con el usuario si la definitiva también copia la **habilidad J del conjunto completo**; el pedido solo dice
«pasivas de las cuatro piezas» y «capacidades». Recomendación: sí, cuando el objetivo lleva el conjunto completo.

## 3. SmartCraft — mobs y jefes

| Entidad (id) | Capacidad copiable |
|---|---|
| Guneitor (`smart_zombie`) | Golpes con espada de netherita (+daño cuerpo a cuerpo); rasgos de no muerto |
| DavidSleepo (`smart_skeleton`) | Ráfaga de M16 (habilidad activa: 3 disparos de 5 de daño, alcance 32) |
| AngelWD (`smart_creeper`) | Lanzar bomba (habilidad activa: bomba que explota sin romper bloques) |
| Darkgo (`darkgo`) | Reducción de daño (80 %; versión copiada menor, a definir); La Fuerza (agarre a distancia); invocar Guneitors; rayo/corte de realidad (elegir 1–2) |
| Fantasma de Darkgo (`darkgo_ghost`) | Volverse intangible un momento / sombra que devuelve golpes (revisar `docs/darkgo.md`) |
| Alanreyes (`alanreyes`) | Disfraz con la cara y el nombre de otro jugador; agarre por la espalda que desmaya |
| Alanreyes rey (`alanreyes_rey`) | Carga con rastro de baba; hilos de seda que encapullan; escupir huevos que sacan Guneitors; imitar (Kannodi/Franco/Cheems/Exio) |
| Cabeza araña (`head_crawler`) | Saltar a la cara de un enemigo y morder |
| Cownnodi, Esocheems, Esocristian, Cuy, TenkSit | Pacíficos: solo la capa genérica (atributos). Opcional: Cuy = velocidad; TenkSit = rebote |

## 4. Vanilla

Habilidad **activa** = se usa con tecla; **pasiva** = siempre activa mientras dure la copia.

| Mob | Capacidad copiable |
|---|---|
| Jugador | Su armadura y sus pasivas (secciones 1 y 2) y, si es personaje de SmartCraft, su habilidad |
| Allay | Vuelo lento; atraer objetos iguales al que tienes en la mano |
| Ajolote | Respiración acuática; regeneración al quedar bajo de vida («hacerse el muerto») |
| Murciélago | Vuelo; ver en la oscuridad (Visión nocturna) |
| Abeja | Vuelo lento; picadura con veneno |
| Blaze | Inmunidad al fuego; **activa:** 3 bolas de fuego pequeñas; caída lenta |
| Camello | Carrera con impulso (dash) |
| Gato / ocelote | Sin daño de caída; los creepers huyen de ti |
| Araña de cueva | Trepar paredes; mordisco con veneno |
| Araña | Trepar paredes; Visión nocturna |
| Pollo | Caída lenta |
| Bacalao, salmón, pez tropical, calamar | Respiración acuática y nado rápido |
| Calamar brillante | Respiración acuática; brillo (Visión nocturna) |
| Vaca, cerdo, oveja, conejo, burro, mula, caballo, llama | Capa genérica; caballo = velocidad; conejo = Salto II; llama = **activa:** escupitajo |
| Creeper | **Activa:** explosión propia sin morir (daño a otros, sin romper bloques) |
| Delfín | Gracia del delfín; respiración acuática |
| Ahogado | Respiración acuática; **activa:** lanzar tridente |
| Guardián | Respiración acuática; **activa:** rayo láser cargado |
| Guardián anciano | Lo del guardián + aplicar Fatiga de minería en área |
| Dragón del Ender | Vuelo; **activa:** aliento de dragón (nube); inmunidad al fuego |
| Enderman | **Activa:** teletransporte corto hacia donde miras; esquivar proyectiles teletransportándose |
| Endermite | Capa genérica |
| Evocador | **Activa:** colmillos en línea; **activa:** invocar 3 vexes |
| Zorro | Visión nocturna; salto alto sobre el objetivo |
| Rana | Salto alto; **activa:** lengua que atrapa mobs pequeños |
| Ghast | Vuelo; inmunidad al fuego; **activa:** bola de fuego explosiva |
| Cabra | Salto alto; **activa:** embestida que empuja |
| Hoglin / Zoglin | Embestida que lanza por el aire |
| Golem de hierro | Mucha resistencia al empuje; golpe que lanza hacia arriba |
| Golem de nieve | **Activa:** bolas de nieve; inmunidad al congelamiento |
| Cubo de magma | Inmunidad al fuego; Salto alto; sin daño de caída |
| Champiñaca | Capa genérica |
| Panda | Capa genérica |
| Loro | Vuelo lento; caída lenta |
| Phantom | Vuelo; **activa:** picada en zambullida |
| Piglin / Piglin bruto | Golpes fuertes con hacha (bruto); los piglins no te atacan |
| Saqueador | **Activa:** ballesta de varios disparos |
| Oso polar | Nado rápido; inmunidad al congelamiento |
| Pez globo | Pinchos: veneno a quien te golpea cuerpo a cuerpo |
| Devastador | Golpe que derriba; rugido que empuja a todos |
| Shulker | **Activa:** proyectil que da Levitación; caparazón (resistencia mientras estás agachado) |
| Lepisma | Capa genérica (opcional: esconderse en piedra) |
| Esqueleto / Vagabundo | Arco infinito; vagabundo = flechas de Lentitud, inmune al congelamiento |
| Caballo esqueleto / zombi | Respiración acuática; no muerto |
| Slime | Salto alto; sin daño de caída |
| Sniffer | Capa genérica (opcional: olfatear semillas) |
| Lavagante (strider) | Caminar sobre lava; inmunidad al fuego |
| Renacuajo | Respiración acuática |
| Tortuga | Respiración acuática; resistencia (Resistencia I) |
| Vex | Vuelo atravesando bloques (cuidado: limitarlo para no romper dungeons) |
| Aldeano, vendedor ambulante | Capa genérica (opcional: Héroe de la aldea) |
| Vindicador | Golpes fuertes con hacha |
| Warden | **Activa:** estallido sónico (atraviesa armadura); ver por vibraciones; efecto Oscuridad a los cercanos |
| Bruja | **Activa:** lanzar pociones; resistencia al veneno; tomar poción de curación al bajar de vida |
| Wither | Vuelo; inmunidad al wither; **activa:** cráneos de wither |
| Esqueleto wither | Inmunidad al fuego y al wither; golpes que aplican Wither |
| Lobo | Velocidad; mordisco |
| Zombi / Husk / Aldeano zombi | No muerto; husk = golpes que dan Hambre |
| Piglin zombificado | Inmunidad al fuego |
| Iluminador (illusioner) | **Activa:** clones ilusorios; ceguera a un objetivo |

## 5. Mods del modpack (verificar contra los `.jar`)

### Con API pública (copia casi «real»)

- **Iron's Spells 'n Spellbooks** (`irons_spellbooks`): los mobs magos (Dead King, Necromancer, Cryomancer, Pyromancer,
  Archevoker, Apothecarist, Priest, Cultist…) y los jugadores tienen una lista de hechizos. Copiar = poder lanzar sus
  hechizos 2 min con su API (y el maná prestado). Es el mejor caso del modpack.
- **Spell Engine** (Wizards, Paladins & Priests, Archers, Rogues & Warriors): las armaduras dan poder de hechizo por
  atributos (los copia la capa genérica). Los hechizos de sus objetos se pueden lanzar con su API.
- **Curios**: API para leer los accesorios que lleva el objetivo. Copiar sus atributos sí; sus pasivas especiales,
  solo con un adaptador por mod (Artifacts, Relics, Jewelry…).

### Jefes y criaturas con adaptador propio (reimplementación nuestra, no copia de su código)

| Mod | Entidad | Capacidad copiable (propuesta) |
|---|---|---|
| L_Ender's Cataclysm | Ignis | Inmunidad al fuego; **activa:** bolas de fuego del alma / escudo en llamas |
| L_Ender's Cataclysm | Netherite Monstrosity | Inmunidad al fuego; **activa:** golpe al suelo con lava en área |
| L_Ender's Cataclysm | Ender Guardian | **Activa:** teletransporte; puños del vacío en el suelo |
| L_Ender's Cataclysm | The Harbinger | **Activa:** láser; misiles teledirigidos |
| L_Ender's Cataclysm | The Leviathan | Respiración y nado rápido; **activa:** tentáculo que atrapa |
| L_Ender's Cataclysm | Ancient Remnant | **Activa:** embestida + tormenta de arena |
| L_Ender's Cataclysm | Maledictus | **Activa:** lanza fantasmal / salto con impacto |
| L_Ender's Cataclysm | Ender Golem, Prowler, Koboleton, Deepling, Ignited Revenant | Golpes fuertes; Revenant = escudo de huesos en llamas |
| Bosses of Mass Destruction | Night Lich | Vuelo; **activa:** misiles de alma / meteoros |
| Bosses of Mass Destruction | Obsidilith | **Activa:** pilares de obsidiana del suelo; resistencia alta |
| Bosses of Mass Destruction | Gauntlet | **Activa:** láser; puñetazo que empuja |
| Bosses of Mass Destruction | Void Blossom | **Activa:** espinas del suelo; curación con esporas |
| Mowzie's Mobs | Ferrous Wroughtnaut | Bloqueo frontal; **activa:** tajo circular con hacha |
| Mowzie's Mobs | Frostmaw | Inmunidad al congelamiento; **activa:** aliento de hielo / salto con onda de hielo |
| Mowzie's Mobs | Umvuthi | **Activa:** rayo solar; invocar Umvuthana |
| Mowzie's Mobs | Naga | Vuelo; **activa:** escupitajo ácido |
| Mowzie's Mobs | Foliaath, Grottol, Lantern, Bluff | Foliaath = mordisco desde el suelo; Grottol = resistencia; Lantern = flotar con luz |
| Iron's Spells | Dead King | Sus hechizos con la API (ver arriba) + no muerto |
| Born in Chaos | Lord Pumpkinhead, Supreme Bonescaller, otros | Revisar en el jar (de memoria: invocaciones y golpes de fuego/hueso) |
| Aquamirae | Captain Cornelia | Respiración acuática; **activa:** ataque de ancla / ola |
| Aquamirae | Maze Mother, Eel, Anglerfish | Respiración acuática; Anglerfish = luz que atrae |
| The Aether | Slider | Resistencia alta; **activa:** embestida en línea recta |
| The Aether | Valkyrie Queen / Valkyrie | Vuelo corto (planeo); **activa:** rayo |
| The Aether | Sun Spirit | Inmunidad al fuego; **activa:** bolas de fuego/hielo |
| The Aether | Moa, Zephyr, Aerwhale, Cockatrice | Moa = doble salto; Zephyr = ráfaga que empuja; Aerwhale = vuelo; Cockatrice = veneno |
| Deeper Darker | Stalker, Shattered, Sculk Snapper, Sculk Leech | Ver en la oscuridad; Stalker = invisibilidad en la oscuridad |
| Friends and Foes | Wildfire | Inmunidad al fuego; **activa:** escudos y bolas de fuego |
| Friends and Foes | Iceologer, Illusioner, Glare, Mauler, Copper/Tuff Golem, Rascal | Iceologer = **activa:** bloque de hielo que cae; Glare = ver zonas oscuras; Mauler = mordisco fuerte |
| Illager Invasion | Invoker, Necromancer, Provoker, Sorcerer, Basher, Marauder, Firecaller, Archivist, Inquisitor | Invoker = colmillos + vex; Firecaller = lluvia de fuego; Basher = escudo; resto revisar en el jar |
| Wither Reincarnated | Wither mejorado | Como el Wither vanilla, con sus ataques nuevos (revisar) |
| Enderman Overhaul | Variantes de enderman | Teletransporte + el rasgo de cada variante (revisar) |
| Unusual End, Ender Trigon, End's Phantasm, End Remastered | Criaturas y jefes del End | Revisar en el jar |
| Nyf's Spiders | Arañas | Trepar paredes (como la araña vanilla) |
| Horseman | Jinete sin cabeza | Revisar en el jar |
| From the Fog | Herobrine | Revisar en el jar (de memoria: teletransporte, aparecer y desaparecer) |
| Cult of Azazel, Wrath of Paimon, Devourer of Gods, Skarrier Mobs, Orcz, Kung Fu Kitty, Creatures and Beasts, Ribbits, Goblin Traders, Touhou Little Maid, Ghost Villager, Piglin Proliferation, Born in Chaos (resto), Ends Phantasm | Desconocidos o sin revisar | Mientras no haya adaptador: **capa genérica** |

Prioridad sugerida para los adaptadores: Iron's Spells → Cataclysm → Bosses of Mass Destruction → Mowzie's →
Aether → el resto según qué use el grupo.

## Orden de trabajo propuesto

1. Base de Matiasmanco (personaje, libro, robo permanente y enciclopedia), con la definición del usuario.
2. Núcleo de la definitiva: elegir objetivo, `CopiedKit` de 2 min, limpieza, red y pruebas, con la capa genérica.
3. Pasivas de SmartCraft copiables (refactor a `tienePasiva`) y mobs/jefes de SmartCraft.
4. Vanilla (sección 4).
5. Mods del modpack, con permiso para descargar los jars, en el orden de prioridad de arriba.

## Diseño de la Offlinepedia (2026-12-22)

Rehecha según la imagen del usuario, con la misma estructura: hojas gastadas y quemadas, tapa de cuero morado, placas,
cintas rasgadas y barra de desplazamiento. En la lista cada criatura sale con su cara en 3D. El dragón se ve de perfil.
- Todo el arte sale de `tools/matias-book-textures.cjs` (atlas de 1024x512, `textures/gui/matias_encyclopedia.png`).
- El libro crece hasta llenar la pantalla en píxeles enteros (`MatiasEncyclopediaScreen.size`).
