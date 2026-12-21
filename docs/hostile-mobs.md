# Hostiles Smart: primera version

Se registran `smartcraft:smart_zombie`, `smartcraft:smart_skeleton` y
`smartcraft:smart_creeper` como entidades independientes de categoria MONSTER.
Los ids no cambian (los mundos guardados siguen valiendo), pero cada uno es un personaje:

- **Guneitor** (`smart_zombie`, modelo `textures/models/Guneitor.bbmodel`): un zombi que siempre lleva **espada de
  netherita**, como el esqueleto wither su espada de piedra; la suelta con un 2 % de probabilidad. Las poses de zombi
  vanilla se copian a sus huesos (`GuneitorRenderer`). Los zombis que invoca Darkgo también son Guneitors con espada.
- **DavidSleepo** (`smart_skeleton`, `Esqueleto_Gorra.bbmodel`): esqueleto vanilla con arco.
- **AngelWD** (`smart_creeper`, `Angelwd.bbmodel`, clase `SmartCreeper`): ya no es un creeper. Camina hacia su
  objetivo con una bomba en las manos (`angelwd_run_bomb`; sin objetivo, `angelwd_walk`) y, a 10 bloques o menos y
  viéndolo, se para y la **lanza** (`angelwd_throw_bomb`, suelta a los 10 ticks, una cada ~3,4 s). La bomba
  (`AngelwdBomb`) vuela como una bola de nieve y explota al tocar algo con potencia 2 (un creeper es 3), **sin romper
  bloques**. Al **morir** se reproduce `angelwd_death`: el cuerpo desaparece, la bomba cae y a los 28 ticks **explota**
  (potencia 3, sin romper bloques) dañando a **todos por igual**: jugadores, mobs y otros AngelWD (cadena). Su botín
  sale después de esa explosión para que no la destruya.

**Bomba de AngelWD** (`smartcraft:bomba_angelwd`, apila 16): AngelWD suelta 0–2 por muerte (+1 por nivel de botín). Se
lanza con clic derecho como una bola de nieve (enfriamiento de medio segundo) y explota igual que la de AngelWD.

**Botín propio** (`data/smartcraft/loot_tables/entities/`): Guneitor y DavidSleepo, el de zombi/esqueleto vanilla;
AngelWD, bombas (nada de pólvora ni discos). Materiales de personaje, solo si los mata un jugador, 2,5 % (+1 % por nivel
de botín), como la Malla Frog de TenkSit: **Nota Perfecta** de DavidSleepo (que además suelta su gorra y el Hueso Sleepo, ver abajo), **Pelota 100 FPS** de AngelWD y **Queso
Blindado** de Cownnodi.

Las clases SmartZombie, SmartSkeleton y SmartCreeper permiten personalizar
despues comportamiento y atributos. Los renderizadores se registran en
SmartCraft.ClientModEvents; alli se pueden sustituir por renderizadores y
texturas del mod cuando se prepare su diseno.

Los tres tienen huevos en la pestana creativa. Comandos de prueba:

```mcfunction
/summon smartcraft:smart_zombie ~ ~ ~
/summon smartcraft:smart_skeleton ~ ~ ~
/summon smartcraft:smart_creeper ~ ~ ~
```

Tierras Fracturadas usa pesos naturales 10, 10 y 4 para zombi, esqueleto y
creeper respectivamente, en grupos de 1..2. Desde el 2026-12-20 no aparecen endermen en toda la Dimension Smart
(los dos biomas). Como el bioma ya no tiene endermen, sus mobs hostiles propios llenan ese hueco y salen algo mas seguido. Los cubos
de magma se quitaron de toda la Dimension Smart (Tierras Fracturadas y Aweonaso Groove). La aparicion natural sigue las condiciones vanilla de monstruos,
incluidas luz, dificultad y limite compartido de poblacion hostil.

Los nuevos encuentros de la dungeon y Torre Monumental usan estas entidades.
Los generadores guardados antes de esta version conservan su entidad anterior;
no se recorren mundos existentes para reemplazarlos. Los nuevos planos
mantienen la misma geometria: elegir la variante de enemigo no consume
numeros adicionales del generador aleatorio del plano.

Los tests verifican atributos, arco, serializacion y carga de entidades,
botin heredado, reglas de colocacion, tabla del bioma y seleccion de encuentros.
La suite de dungeon verifica tambien la configuracion de los generadores
y su generacion real en chunks nuevos. La apariencia cliente no se ha
comprobado visualmente en esta implementacion.

## DavidSleepo (el esqueleto Smart)

`smartcraft:smart_skeleton` se llama ahora **DavidSleepo** (se conserva el identificador para no romper los
generadores ya guardados). Usa el modelo del usuario, un esqueleto con gorra (`textures/models/Esqueleto_Gorra.bbmodel`),
convertido con `node tools/convert-mob.cjs <bbmodel> DavidSleepo textures/mobs/david_sleepo.png --humanoid`
(genera `client/DavidSleepoGeometry.java` y la textura). `client/DavidSleepoRenderer.java` calcula las poses
vanilla del esqueleto (andar, apuntar con el arco, golpear) y las copia a los huesos del modelo; además dobla rodillas
y codos, inclina el pecho y hace castañetear la mandíbula. El arco va en la mano del antebrazo. La IA, el botín y los
sonidos siguen siendo los del esqueleto vanilla. En el Aweonaso Groove sustituye al esqueleto vanilla como monstruo
natural (peso 10, grupos de 1..2).

### La gorra, el Hueso Sleepo y DavidSleepo domesticado

Si lo mata un jugador, DavidSleepo puede soltar su **Gorra de DavidSleepo** (8 %, +2 % por nivel de Botín) y el
**Hueso Sleepo** (5 %, +2 % por nivel). La gorra se lleva en la cabeza (casco de cuero: 1 de armadura, encantable, se
repara con lana verde) y se dibuja con los cubos de la gorra de su propio modelo y su textura
(`client/armor/GorraSleepoClient.java`).

**Domesticarlo:** con la gorra puesta, clic derecho a un DavidSleepo con el Hueso Sleepo (se gasta uno). Sin la gorra
no pasa nada ("ponte su gorra"). El domesticado (`entity/SmartSkeleton.java`, números en `SmartSkeletonBalance`):
- **Inmortal**: nada le hace daño (solo `/kill`); si cae al vacío vuelve junto a su dueño. No arde al sol, no se
  convierte en Stray, no desaparece (ni en Pacífico).
- **Te defiende siempre**: dispara a quien te hiere, a lo que tú atacas y a los monstruos a 14 bloques de ti (los
  neutrales, como el Enderman, solo si van por ti). Responde a quien intente pegarle.
- Nunca daña a su dueño, a sus mascotas ni a otros DavidSleepo domesticados, aunque se estuvieran peleando antes de
  que domesticaran al otro: `canAttack` les dice que no, y los objetivos de vanilla ya no vuelven a fijar al viejo
  enemigo. Los gólems de aldea lo dejan en paz.
- **Usa una M16, no el arco** (el arco desaparece al domesticarlo). La lleva colgada en la espalda. Cuando hay a quién
  disparar, la **saca** (la mano derecha va por encima del hombro, la trae al frente, 0,7 s), **extiende los dos brazos**
  y dispara **ráfagas de 3** (5 de daño por bala, sin tiempo de invulnerabilidad entre balas, alcance 32, se acerca si
  no te ve). Cada disparo tiene fogonazo, humo, trazadora, impacto (chispas en el bloque o en la víctima) y retroceso
  (brazos y pecho). A los 4 s sin enemigos la vuelve a colgar. Es un modelo dibujado por el renderer
  (`client/M16Model.java`), no un objeto: no se suelta. Las balas son instantáneas y los bloques las paran.
- **Sonido** `smartcraft:m16_shot` (`sound/ModSounds.java`): de momento, explosiones de fuego artificial subidas de
  tono, más un chasquido y casquillos. No hay un codificador Ogg en el equipo: con un `m16_shot.ogg` real en
  `assets/smartcraft/sounds/` basta cambiar su entrada de `sounds.json`.
- Te sigue (a partir de 6 bloques; peleando, de 14) y aparece a tu lado si se queda a más de 24.
- Dueño, clic con la mano vacía: **se queda aquí** / **te sigue**. Se guarda con el mundo.

Pruebas: `gametest/DavidSleepoTamingGameTests.java` (solo con gorra + hueso; inmortal salvo /kill; nunca daña a su dueño;
ataca a quien hiere a su dueño y a los monstruos cercanos; dos domesticados que se peleaban dejan de hacerlo; la M16
mata a un zombi).
