# Kannodi y Lactoblast MK-IV

Conjunto de armadura de Kannodi y su habilidad especial (tecla J, la misma que usa CheemsFroger).
Forge 47 / Minecraft 1.20.1, sin GeckoLib: los modelos usan `HumanoidModel` + `LayerDefinition` vanilla.

## La ulti tiene dos fases: Lactosil y Lactoblast

La R de Kannodi empieza como **Lactosil** y **evoluciona a Lactoblast MK-IV** cuando la reserva de los Clavos de la
Venganza (pantalones) está llena (100). Código: `ability/LactosilAbility.java` (decide cuál usar), `entity/MilkMissile.java`,
`client/ability/LactosilClient.java` y `MilkMissileRenderer.java`. Valores en `LactoblastBalance` (sección LACTOSIL).

**Lactosil** (reserva sin llenar):
1. R entra en modo apuntado, como el objetivo de CheemsFroger: anillos giratorios dorados alrededor del enemigo que miras
   (rojo si no es un enemigo), corchetes en la mira y un panel abajo. Clic izquierdo lanza, clic derecho o R cancelan.
   Alcance 40 bloques, sin atravesar paredes; el servidor vuelve a comprobarlo (enemigo, alcance, línea de visión).
2. Kannodi gira el cuerpo hacia el objetivo y **extiende el brazo derecho apuntándole** (pose procedural; da un tirón
   con cada disparo). A los 0,6 s salen **6 tarros de leche** de la punta del dedo, uno cada 3 ticks.
3. Cada misil sale en abanico (izquierda/derecha y hacia arriba), acelera hasta 1,5 bloques/tick y **persigue al objetivo
   aunque se mueva**. Gira poco al principio y cada vez más, así que hace curvas de misil en vez de ir en línea recta;
   cerca del objetivo (o pasada la mitad de su vida) va directo, para no quedarse orbitándolo. Si el objetivo muere antes
   de que llegue (los primeros ya lo mataron), **ya no busca otro: cae al suelo a 1,2–2,6 bloques de donde murió**, así
   que el resto de la ráfaga se vuelve daño en área. Solo un misil lanzado sin objetivo busca al enemigo más cercano
   (16 bloques). Dura 8 s como máximo.
4. Los "misiles" son **tarros de leche** (cuerpo blanco, tapa roja, etiqueta azul con manchas de vaca) que giran en el
   aire dejando un rastro de leche. Revientan con el primer enemigo o bloque que tocan: vidrio roto y **mini salpicadura**
   de leche, sin romper bloques. Daño por tarro directo (la armadura cuenta un 25 % menos; tipo `smartcraft:lactosil`,
   sin inmunidad entre golpes): jugador 3, mob 8, boss 10. Si el objetivo **sobrevive** queda con **Lentitud 3 s**, que
   sube un nivel por cada tarro (máx. Lentitud III). La **salpicadura** (radio 2,5) daña a los demás enemigos cercanos
   con el 50 % del daño de un tarro (25 % en el borde) y les da Lentitud I 2 s; nunca vuelve a dañar al golpeado directo.
   Valores `JAR_*` en `LactoblastBalance`.
5. Recarga: **15 s**. No inmoviliza ni da invulnerabilidad.

**Evolución:** al llenarse la reserva sale un aviso grande, «¡LA ULTI EVOLUCIONÓ! LACTOSIL ➜ LACTOBLAST MK-IV», con sonido.
La tarjeta del HUD cambia de LACTOSIL a LACTOBLAST MK-IV y late en dorado. Entonces R lanza **Lactoblast directamente**
(sin apuntar) y **gasta toda la reserva**. Su recarga sigue siendo de 60 s. La V (los clavos) sigue disponible: puedes
gastar la reserva con los clavos o con el Lactoblast.

## Piezas

| Ítem (registry id) | Ranura | Estado |
|---|---|---|
| `smartcraft:kannodi_head` | casco | placeholder: icono y capa de cuero vanilla |
| `smartcraft:kannodi_suit` | pecho | placeholder |
| `smartcraft:kannodi_trousers` | piernas | placeholder |
| `smartcraft:kannodi_shoes` | pies | placeholder |

Son `CharacterArmorItem("kannodi", …)`. La comprobación central es `CharacterAbilities.fullSet(entity, CharacterAbilities.KANNODI)`.
**Pasivas individuales: sin definir.** El tooltip dice "pendiente de definir". Cuando haya valores, añádelos siguiendo
el patrón de `CheemsFrogerAbilities` (un evento por pasiva, comprobando `CharacterAbilities.wears(entity, slot, KANNODI)`).

## Balance (todo en `ability/LactoblastBalance.java`)

| Parámetro | Valor |
|---|---:|
| Preparación | 30 ticks (1,5 s) |
| Disparo | **120 ticks (6 s)** |
| Duración total (inmóvil + invulnerable) | 150 ticks (7,5 s) |
| Cooldown | 1200 ticks (60 s), empieza al activar |
| Láseres | 4 |
| Alcance | 40 bloques desde cada emisor |
| Intervalo de daño | 10 ticks (0,5 s) → 12 pulsos |
| Grosor de impacto | 0,1 bloques (`BEAM_RADIUS`) |

Daño por láser y pulso (propuesta pendiente de aprobación) y máximo bruto con 4 láseres × 12 pulsos:

| Objetivo | Por láser | Máximo bruto | Penetración de armadura |
|---|---:|---:|---:|
| Jugador | 1,5 | 72 | 25 % |
| Mob normal | 4 | 192 | 50 % |
| Boss | 5 | 240 | 50 % |

Ojo: al pasar el disparo de 4 s a 6 s los máximos suben un 50 % respecto a la tabla original (48/128/160).

## Activación

1. Cliente: con el conjunto completo puesto y la ulti evolucionada, R envía `AbilityNetwork.Use("kannodi", -1, …)`
   (para Lactosil el primer número es el id de la entidad apuntada). `LactosilAbility.begin` decide: reserva llena → Lactoblast.
2. Servidor: `CharacterAbilities.activate` → `canUse` (vivo, no espectador, conjunto completo, sin cooldown, sin MUTE/TIMEOUT,
   sin otro casteo) → `LactoblastAbility.begin` (además rechaza: montado, durmiendo, planeando con élitros, nadando).
3. Se inicia el cooldown, se fija el ancla (posición actual) y se emite `LactoblastVisual` a observadores + propio jugador.

## Máquina de estados (`ability/LactoblastAbility.java`)

`IDLE → CHARGING (30 t) → FIRING (120 t) → COOLDOWN → IDLE`. Solo CHARGING/FIRING se guardan, en memoria (nunca en NBT).
`active()` comprueba además `now < inicio + 150`: aunque el tick del servidor dejara de avanzar la sesión, la protección caduca sola.

| Caso | Qué pasa | Cooldown |
|---|---|---|
| Termina normalmente | Fin, sonido de cierre, cliente reproduce cierre del traje (12 t cosmético, ya libre) | se mantiene |
| Desconexión | Sesión eliminada en `PlayerLoggedOutEvent`; nada persiste salvo el cooldown | persiste en `PERSISTED_NBT_TAG` |
| Muerte | `LivingDeathEvent` o salud 0 detectada en el tick → fin | se copia al respawn (`CheemsFrogerAbilities.clone`) |
| Cambio de dimensión | Portales bloqueados durante la habilidad; si ocurre igualmente (comando/otro mod) → fin | se mantiene (gametime del overworld) |
| Pierde una pieza | `LivingEquipmentChangeEvent` o tick → fin inmediato, sin más daño | se mantiene |
| `/tp`, `/spreadplayers` | Cancelación forzada y el teleport continúa | se mantiene |
| `/smartability cancel [jugadores]` | Cancelación forzada (operadores) | se mantiene |
| Paquetes perdidos | El cliente libera el bloqueo por tiempo (150 t) aunque no llegue el paquete de fin | — |

## Inmovilidad e invulnerabilidad (solo mientras `active()`)

- Daño: se cancelan `LivingAttackEvent`, `LivingHurtEvent` y `LivingDamageEvent` con prioridad HIGHEST (cubre físico, mágico,
  proyectiles, explosiones, ambiental y fuego). Excepción: `/kill` y el vacío (`BYPASSES_INVULNERABILITY`) sí lo matan.
- Empujes: `LivingKnockBackEvent` cancelado; el jugador se quita de `ExplosionEvent.Detonate` (ni daño ni empuje).
- Efectos: `MobEffectEvent.Applicable` deniega efectos HARMFUL (lentitud, levitación, aturdimientos de otros mods);
  TIMEOUT/MUTE/STRIP/BAN de CheemsFroger no pueden apuntarle (`AbilityTargeting.valid`).
- Desplazamiento: ancla en servidor cada tick (velocidad 0, sin sprint ni agacharse, desmonta, corta élitros, y teleport de vuelta
  con rotación relativa 0 para no mover la cámara); perlas de ender y chorus cancelados; no puede montar ni ser montado.
- Cliente: entradas de movimiento a cero (incl. salto y agacharse), posición fijada al ancla antes de enviar la posición,
  clics de ataque/uso cancelados. La cámara gira con normalidad.
- Acciones: atacar, usar ítems/bloques, romper bloques e interactuar con entidades se cancelan en servidor.

Limitación conocida: un mod que llame directamente `setHealth(0)` o `discard()` no pasa por eventos; en ese caso la sesión
termina (muerte/INVALID) y no queda estado colgado, pero no se puede impedir.

## Rayos y daño

- Origen: 4 emisores. En servidor salen de `LactoblastBalance.EMITTER_OFFSETS` (derecha, arriba, adelante respecto a los
  pies y el yaw de la cámara). **Son placeholders**: al tener el modelo, copia ahí la posición en reposo de `emitter_1..4`.
- Dirección: `getLookAngle()` (yaw/pitch de la cámara que envía el cliente), recalculada en cada pulso. Los 4 rayos son paralelos.
  El cliente no envía dirección, alcance ni daño.
- Colisión: `ClipContext.Block.COLLIDER`. Antes se valida el tramo desde el interior del hitbox hasta el emisor, así que pegarse
  a una pared no permite disparar a través de ella. Los rayos atraviesan entidades y se detienen en bloques sólidos o a 40 bloques.
- Daño (`pulse`): una consulta de entidades sobre el AABB que une los 4 rayos; por cada entidad se calcula una máscara de bits de
  rayos que la cruzan (partes de dragón → entidad padre). Se aplica **un único impacto combinado** por objetivo y pulso:
  `daño = porLáser(tipo) × nºláseres`, luego `CombatRules.getDamageAfterAbsorb(daño, armadura × (1 − penetración), dureza)`.
  El tipo `smartcraft:lactoblast` está en `bypasses_armor` (la armadura ya se calculó) y `bypasses_cooldown` (el ritmo de 0,5 s lo
  controla el servidor, `hurtTime` no se come impactos). Encantamientos de protección y Resistencia sí aplican. Sin empuje.
- Filtro: solo `Player` o `Mob` vivos, no espectadores, no `ability_protected`, no aliados/equipo/mascotas de aliados,
  jugadores solo con PvP activo (`AbilityTargeting.enemy`). No destruye terreno.
- Bosses: tag `smartcraft:ability_bosses` (o entidades que no pueden cambiar de dimensión), la misma clasificación de CheemsFroger.

Visual (`client/ability/LactoblastRenderer`): independiente del daño; cada frame traza los 4 rayos con la dirección interpolada
de la cámara: núcleo blanco + aura dorada (render type `ModerationRenderType.SPECTRAL`), brillo creciente en los emisores durante
la carga, partículas END_ROD convergiendo, chispas/humo donde el rayo toca bloques; el servidor envía chispas doradas en cada impacto
a entidades.

## Integración con Blockbench (`client/armor/KannodiRig.java`)

La lógica de combate no depende de esto. Pasos cuando el modelo exista:

1. Implementar `KannodiRig.Model#armorModel(wearer, stack, slot, original, pose)` devolviendo el `HumanoidModel` de cada pieza y
   llamar `KannodiRig.install(...)` desde un evento de setup del cliente. `CheemsFrogerArmorClient` ya enruta las piezas Kannodi ahí.
   Si el modelo anima también el cuerpo, `drivesBody()` → `true` desactiva la pose placeholder de brazos/piernas vanilla.
2. Mover los huesos según los canales de `KannodiRig.Pose` (0..1):

| Canal | Paso de animación | Ventana (ticks desde la activación) |
|---|---|---|
| `stance` | postura firme, piernas separadas | 0–6 |
| `armsBack` | brazos hacia atrás | 3–12 |
| `torsoLean` | inclinar torso | 3–12 (**solo con rig**; vanilla no lo permite) |
| `jacketOpen` | apertura del saco | 10–18 |
| `shirtOpen` | apertura de la camisa | 14–22 |
| `udderExposed` | ubre expuesta | 18–24 |
| `emitterCharge` | carga de los 4 emisores | 20–30 |
| `channel` | canalización | 30–150 |
| (recuperación) | cierre del traje 0–6, postura 4–12 ticks tras terminar | `KannodiRig.recovery` |

3. Al renderizar el pecho, transformar el pivote de `emitter_1..emitter_4` con la matriz actual del `PoseStack` y llamar
   `KannodiRig.reportEmitter(entity, índice 0..3, matrix, x, y, z)`. Los rayos visuales saldrán exactamente de los huesos.
   Copiar además esas posiciones en reposo a `LactoblastBalance.EMITTER_OFFSETS` para que el daño del servidor coincida.

Los nombres de los demás huesos (saco, camisa, brazos, ubre) los define el modelo; esta capa solo expone canales.
La animación se sincroniza entre observadores con `LactoblastVisual` (también al empezar a rastrear a un jugador a mitad de la habilidad).

## HUD

Tarjeta "LACTOBLAST MK-IV" abajo a la derecha (encima de la de CheemsFroger si ambas se ven): icono (ítem cabeza), 4 indicadores de
pieza, estados Preparando / Disparando / Recarga / Conjunto incompleto / Bloqueada (MUTE/TIMEOUT) / Disponible. "Disponible" solo
aparece si el **servidor** informó conjunto completo y cooldown 0 (`AbilityNetwork.KannodiState`, sincronizado cada 0,5 s y en cada
transición). Al cambiar de dimensión no se borra el cooldown del HUD; al desconectar sí y no vuelve a "Disponible" hasta el siguiente sync.

## Recursos que faltan

- Modelos Blockbench de las 4 piezas y sus texturas de armadura (ahora: capa de cuero vanilla).
- Texturas de ítem de las 4 piezas (ahora: iconos de cuero vanilla en `models/item/kannodi_*.json`).
- Icono propio de Kannodi para el HUD (ahora: el ítem de la cabeza).
- Sonidos propios (el mod no tiene `sounds.json`). Puntos de integración en `ability/LactoblastSounds.java`, hoy con sonidos vanilla:
  preparación (`BEACON_POWER_SELECT`), carga (`RESPAWN_ANCHOR_CHARGE`), inicio de disparo (`BEACON_ACTIVATE`),
  bucle continuo (`BEACON_AMBIENT`, cliente), final (`BEACON_DEACTIVATE`).
- Valores de las pasivas individuales.

## Decisiones pendientes de balance

- Los escudos bloquean el daño (el tipo no está en `bypasses_shield`).
- El daño no cuenta como "mágico" (no está en `smartcraft:magic_damage`, así que la túnica de CheemsFroger no lo reduce).
- Durante la habilidad Kannodi no puede atacar ni usar ítems.

## Pruebas (`gametest/KannodiGameTests.java`, `./gradlew runGameTestServer`)

Un batch por test para que rayos y explosiones no alcancen otros tests en paralelo.
Cubre: activar con 4 piezas, rechazo con 3 (y con pieza de otro personaje), rechazo en cooldown, instancia doble, daño de todos
los tipos en preparación y en disparo, empujes, explosión, efectos de control, ancla, cámara girando (yaw, arriba, abajo, cabeza
desincronizada), un láser, cuatro láseres, atravesar entidades, objetivo fuera del rayo, paredes, jugador (PvP on/off, equipo),
mob, boss, perder una pieza, muerte, cambio de dimensión, desconexión + reentrada, cancelación forzada y que al acabar no queda
invulnerabilidad ni inmovilidad.

## Modelos de armadura (Blockbench)

Fuentes: `src/main/resources/assets/smartcraft/textures/models/kannodi/*.bbmodel` (no se modifican). Conversion reproducible: `node tools/convert-kannodi-armor.cjs` (usa el conversor comun `tools/armor-converter.cjs`, el mismo de CheemsFroger). Genera `client/armor/KannodiArmorGeometry.java` y extrae las texturas a `textures/models/armor/kannodi_{helmet,suit,leggings,shoes}.png`.

Ajustes de encaje (solo inflate extra, UV intactas), porque varias piezas estaban al ras de la piel y harian z-fighting o quedarian bajo la capa exterior de la skin (0.25): mangas y puños +0.15, cinturon +0.35, pantalones +0.3, zapatos y suelas +0.45 (por encima de los pantalones). La camisa se adelanta 0.3 en tiempo de ejecucion por la misma razon.

Animacion (`KannodiArmorModel`): las extremidades copian la pose del jugador (agacharse/liberar de Lactoblast). En la liberacion la chaqueta se abre como dos puertas con bisagra en el borde exterior (`jacket_front_*`), luego se abre la camisa (`shirt_panel_*`), y ambas aletean mientras dispara. El traje aun no tiene ubre ni huesos `emitter_1..4`: los rayos siguen saliendo de `LactoblastBalance.EMITTER_OFFSETS`.
