# Alanreyes, rey de la Sapofuerte

Minecraft Java 1.20.1, Forge. Código: `entity/Alanreyes.java` (entidad), `entity/AlanreyesDirector.java` (cuándo y
dónde aparece), `entity/AlanreyesBalance.java` (valores), `client/AlanreyesRenderer.java` (disfraz).
Depende de `worldgen/SapofuerteTracker.java` (piso de cada jugador). Pruebas: `gametest/SapofuerteGameTests.java`.
La dungeon está en `docs/procedural-underground-dungeon.md`.

**Quién es:** rey de la Sapogang (el reino del dictador Mitrox). **No es un sapo:** es una **oruga verde gruñona que
fuma un cigarro**. Sus mecánicas se inspiran en la oruga (seda, capullo, reptar, metamorfosis), no en una rana.
Los pisos se cuentan del 1 al 5 (Piso 1 = Las Ruinas, Piso 5 = el trono).

## Estado

| Parte | Estado |
|---|---|
| Entidad `smartcraft:alanreyes` (tamaño de jugador, 300 de vida, no se guarda con el mundo) | Hecho |
| Disfraz: piel, brazos finos/anchos, nombre, armadura y objetos en las manos de un jugador | Hecho |
| Se comporta como otro jugador: deambula, corre, salta, se agacha para saludar, acompaña a la gente, abre cofres y rebusca, pelea con los mobs con el arma copiada | Hecho |
| Verlo no cambia nada. Si lo golpean le duele (sin morir), huye corriendo y desaparece cuando nadie lo mira (en el Piso 4 no: muestra su forma real y ataca) | Hecho |
| Director: elige a quién cazar, de quién disfrazarse y dónde aparecer | Hecho |
| Piso 2: agarre al jugador solo + escape machacando espacio | Hecho |
| Piso 2: desmayo (ceguera, mareo, sin poder moverse) y robo de un objeto que esconde en un cofre | Hecho |
| Piso 3: agarre → capullo en la Capullera (spawners irrompibles, palanca escondida); liberarse, defenderse y escapar | Hecho (falta probarlo en el juego) |
| Piso 4: cambiaformas total (jugador o cosa: cofre, barril, vasija, caldero), susto, aguijón, huevos y cabezas araña; rompe los bloques de los jugadores | Hecho (falta probarlo en el juego) |
| Modelo propio de oruga con cigarro (`textures/models/Alan_Reyes.bbmodel`, del usuario) | Hecho: sin disfraz se ve como él (cola ondulante, patitas, cejas fruncidas; animación procedural, el .bbmodel no trae animaciones) |
| Pelea del trono (Piso 5): Alanreyes, rey de la Sapofuerte; reaparece cada día de Minecraft; la muralla de la salida se abre al vencerlo la primera vez | Hecho (falta probarlo en el juego) |

## El cambiaformas (Pisos 2–4)

Sin pistas visuales: el usuario descartó a propósito el humo del cigarro o cualquier otra señal que lo delate.

- **Disfraz.** Copia la piel del jugador (y si usa brazos finos o anchos), el nombre sobre la cabeza, la armadura y lo
  que lleva en las manos (con la pose de sostenerlo). Son copias: no le quita nada a nadie y no suelta nada.
- **Como un jugador de verdad.** Explora caminando (sin correr ni saltar): recorre los pasillos, se para a mirar,
  va a los cofres cercanos (16 bloques), los abre (tapa y sonido reales), rebusca agitando el brazo y los cierra (los
  cofres no cambian). Si un jugador cerca lo está mirando, a veces lo saluda agachándose y levantándose. Una vez
  visto, a veces camina un rato junto al jugador más cercano, como un compañero. A los jugadores no los ataca.
- **Pelea como un jugador** contra los mobs de la dungeon (no los creepers), con el arma copiada (o a puñetazos): se
  acerca, cuando el arma está lista salta y golpea al caer (**crítico**: ×1,5, partículas y sonido de crítico; 75 %
  de las veces), y **retrocede de espaldas, sin dejar de mirar al mob** (y un poco de lado) mientras el arma se recarga (espada 13 ticks, hacha 20, puño 5), y
  vuelve a entrar. Daño como el de un jugador: 1 + el del arma + encantamientos (filo, aspecto ígneo, empuje).
- **Come para recuperarse.** Al disfrazarse copia la comida del jugador (hasta 8). Si ha perdido 4 de vida o más y no
  está peleando, guarda el arma, se lleva la comida a la boca (sonido y migajas), eructa y recupera 2 de vida por
  punto de nutrición. Espera 5 s antes de volver a comer.
- **Verlo no hace nada.** Puede pasearse delante de ti todo lo que quiera.
- **Nunca lo ves desaparecer.** Para irse siempre se aleja caminando por un pasillo y solo se esfuma cuando ningún
  jugador puede ver ninguna parte de su cuerpo durante medio segundo y nadie está a menos de 6 bloques.
- **Lo pierdes de vista y vuelve detrás de ti.** Si alguien lo ha visto y luego, durante 2 s, nadie lo ve (dobló una
  esquina, una pared en medio), sigue caminando, se va, y a los **5–12 s** vuelve a aparecer en un pasillo detrás de
  su presa, donde nadie lo vea, y sigue con lo suyo. Si en 30 s nadie lo ve, hace lo mismo para volver más cerca.
- **Si lo golpeas** (cuerpo a cuerpo o flecha): le duele como a un jugador (parpadeo rojo, sonido, empujón), pero no
  puede morir en el laberinto. Sale corriendo lejos de quien le pegó (en el Piso 4 no: ver «Piso 4: su verdadera forma») y desaparece cuando nadie lo ve. El director lo
  trae de vuelta con la espera normal (20–40 s).
- **Fin de la visita.** Cada visita dura de 90 a 150 s. Después se aleja caminando y desaparece sin que lo vean.
- **Ver** = cualquiera de 9 puntos de su cuerpo (cabeza, pecho y pies; izquierda, centro y derecha) dentro de un campo
  de visión ancho (unos 78° desde el centro de la mirada), a menos de 64 bloques y sin bloques en medio; a menos de 2
  bloques siempre cuenta como visto. Un jugador ciego no ve.

## Piso 2: el agarre y el desmayo

1. **A quién.** A cualquier jugador de su piso (no solo al que eligió el director) que esté **solo**: ningún otro
   jugador a menos de 12 bloques. Nunca al jugador cuya cara lleva puesta. Si hay 2 o 3 jugadores juntos, **espera a
   que se separen**: en cuanto uno se aleja lo suficiente, va por ese.
2. **Si nunca se separan** (90 s siempre juntos), juega sucio: va por el que está más apartado del grupo igualmente,
   y al agarrarlo **a los demás (a 16 bloques) se les apaga la vista** 4 s (ceguera y oscuridad), así no lo pueden
   ayudar enseguida.
3. **Acecho.** A los 10 s de su visita ve que la presa está de espaldas y se le acerca por detrás.
   - **En el Piso 2 no se agacha** (decidido por el usuario el 2026-12-18): camina normal, como cualquier jugador. En
     los pisos de abajo sí va agachado.
   - Si la presa lo pilla acercándose (lo ve estando a más de 3 bloques), **se para en seco y disimula**, con una de
     estas al azar: se va caminando (desaparece y a los 5–12 s vuelve por detrás), la saluda agachándose, va a abrir un
     cofre cercano, o sigue explorando como si nada. A los 10 s lo vuelve a intentar.
   - Si llega otro jugador, disimula y espera 10 s.
4. **Agarre.** A 1,7 bloques la agarra por detrás con los dos brazos. La presa no puede moverse, saltar ni usar las
   manos ni golpearlo; otro jugador sí puede golpearlo, y entonces la suelta y huye (en el Piso 4 se transforma y se le sube a la cara).
5. **Forcejeo.** Aparece una barra y la tecla ESPACIO: cada pulsación empuja hacia «SOLTARTE»; él tira hacia
   «DESMAYO» cada vez más fuerte. Bastan unas 3 pulsaciones por segundo. A medida que pierdes, toda la pantalla se
   va a negro como cuando te duermes en una cama. Dura como mucho 8 s; si se acaba el tiempo, gana él. Cuanto más
   abajo, más fuerte tira (decidido por el usuario el 2026-12-18): igual en el Piso 2, ×1,3 en el Piso 3 (unas 4
   pulsaciones por segundo) y ×1,6 en el Piso 4 (unas 5). Valores en `GRIP_PULL_SCALE`.
6. **Si te sueltas**, trastabilla hacia atrás y huye.
7. **Si pierdes, te desmayas**: «Todo se vuelve negro...». La pantalla queda negra unos 5 s y se aclara poco a poco. Ceguera 7 s, náusea (visión borrosa que se balancea) 10 s,
   lentitud y debilidad fuertes 6 s. Te roba **un montón entero de tu inventario al azar** (no la armadura) y huye.
8. **Lo robado** lo deja en el cofre con hueco más cercano (24 bloques) al sitio donde desaparece. Si no hay ninguno
   con hueco, se pierde.

## La emboscada del cofre (Pisos 2 y 3)

Decidido por el usuario el 2026-12-18. Código: `AlanreyesDirector.openChest` y `ambush`, y `Alanreyes.ambush`.

1. **Cuándo.** Un jugador abre un cofre estando **solo**: ningún otro jugador de la Sapofuerte a menos de 12 bloques.
   Tiene que estar en supervivencia o aventura, en el Piso 2 o 3 y fuera de la Capullera.
2. **Probabilidad.** 20 %. Después, ese jugador no puede volver a sufrirla durante 2 minutos.
3. **Cómo.** Mientras el jugador mira el inventario del cofre (de 0,75 a 2 s), Alanreyes ocupa el sitio justo **delante
   de él**. La interfaz del cofre tapa la vista, así que no se le ve aparecer. El cofre se cierra de golpe y el jugador
   queda **agarrado cara a cara**. Lleva la cara de otro jugador, como siempre, o la tuya si estás solo en la Sapofuerte.
4. **Después**, el forcejeo de siempre: machacar espacio. Si pierdes, en el Piso 2 te desmayas y te roba, y en el
   Piso 3 vas al capullo de la Capullera.
5. **No pasa** si el jugador ya cerró el cofre, si dejó de estar solo, si otro jugador podría ver el sitio donde aparece,
   o si Alanreyes está agarrando a otro. Si estaba en otro lugar de la Sapofuerte sin que nadie lo viera, desaparece de
   ahí para hacer la emboscada.

Valores: `AMBUSH_CHANCE`, `AMBUSH_DELAY_*` y `AMBUSH_COOLDOWN` en `entity/AlanreyesBalance.java`.
Comando de prueba: `/sapofuerte alanreyes cofre` hace que el próximo cofre que abras estando solo sea una emboscada segura.

## El disfraz con varios jugadores

Siempre lleva la cara de **otro jugador de la Sapofuerte** (de cualquier piso, no solo del suyo), preferiblemente uno
de otro piso, y nunca va por el jugador cuya cara lleva. Solo si estás solo en toda la Sapofuerte se disfraza de ti.

## Piso 3: las puertas de pistón

En el Piso 3 el laberinto cambia solo (`worldgen/SapofuerteDoors.java`). Mientras haya jugadores en ese piso, cada
8–14 s se cierra una abertura entre dos pasillos cerca de alguno (a 3 celdas como mucho): una pared de metal oxidado
sube desde el suelo fila a fila con sonido de pistón, y a los 25–45 s baja otra vez. Como máximo 4 cerradas a la vez.
Prefiere las aberturas que **separan a dos jugadores** que están cerca uno a cada lado. Nunca se cierra sobre alguien:
si alguien se mete en la abertura mientras sube, vuelve a bajar. No se pueden romper ni volar, y se guardan con el
mundo (si se reinicia el servidor, se abren a su hora). En el Piso 2 no hay puertas (es tranquilo).

En el Piso 4 se muestra en su forma real: ver «Piso 4: su verdadera forma».

### Piso 3: su laberinto (más listo y más agresivo)

Decidido por el usuario el 2026-12-18, porque en el Piso 3 se sentía poco activo.

- **Las puertas trabajan para él.** Mientras se acerca agachado a su presa, ninguna puerta se cierra en el camino más
  corto entre los dos, y si una ya cerrada le estorba, baja enseguida. Además, las puertas se cierran más seguido (cada
  3 s en vez de 8–14 s) y primero las que rodean a la presa, para dejarla aislada con él.
- **Divide a los grupos.** Si los jugadores no se separan, cada 6 s el laberinto cierra una puerta entre la presa y los
  demás.
- **«Solo» cuenta las paredes.** En el Piso 3, un amigo a menos de 12 bloques pero detrás de una pared o de una puerta
  cerrada no te salva: para Alan estás solo.
- **Más agresivo:** reaparece cada 10–20 s (en vez de 20–40), empieza a acercarse a los 5 s de aparecer (en vez de 10),
  si falla lo vuelve a intentar a los 5 s, cuando se va vuelve en 3–7 s (en vez de 5–12), anda agachado
  un poco más rápido y, si un grupo nunca se separa, juega sucio a los 45 s (en vez de 90).
- **No se acobarda.** Decidido por el usuario el 2026-12-18. Si la presa se da la vuelta y lo ve acercándose:
  - **A 12 bloques o menos**, corre hacia ella y la **agarra del cuello, de frente**. Es el forcejeo de siempre y, si
    pierde, va al capullo. Si en 5 s no la alcanza, pasa a hacerse el tonto.
  - **Más lejos, se hace el tonto.** Vuelve a ser un jugador más: pasea, mira, a veces saluda agachándose. En cuanto
    la presa lleva 1 s sin mirarlo, vuelve a acercarse agachado. Si la presa se le acerca a 3,5 bloques o menos, la
    agarra. A los 25 s se va.
  - Si le pegan, huye, como en el Piso 2.
- **Atajo del cambiaformas (todos los pisos).** Si mientras se acerca no consigue acercarse durante 2,5 s (una pared,
  una puerta, un callejón) y nadie lo ve, reaparece en un pasillo a 6–12 bloques a la espalda de la presa, donde nadie
  pueda verlo.

Valores en `entity/AlanreyesBalance.java` (`P3_*`, `STALL_TICKS`, `CUT_IN_*`). Prueba:
`alanreyesWayThroughPisoThree` (su camino por el laberinto nunca atraviesa una pared).

### Piso 4: su verdadera forma (hecho, falta probarlo en el juego)

Decidido por el usuario el 2026-12-18. Cuando va como jugador, en el Piso 4 no le importa estar a tu espalda: se acerca directo y, en
cuanto está cerca, ataca. No huye y aguanta los golpes. Como en los otros pisos, solo va a por alguien que esté solo
(o juega sucio si el grupo nunca se separa).

- **Cuándo se transforma:** cuando la presa lo ve, cuando llega a 4 bloques de ella (aunque no lo vea) o cuando alguien le pega. Le
  pegue quien le pegue, va a por quien le pegó, salvo que esté en creativo.
- **Cómo se transforma:** se quita el disfraz (la cara, el nombre y lo que lleva en las manos) y muestra su forma
  real, la oruga, con un chillido.
  1. Se encabrita durante 0,7 s.
  2. Corre hacia la presa.
  3. Se arrastra rápido hasta ella y se le sube a la cara. **Nunca salta** como oruga (pedido del usuario el
     2026-12-20; el salto del rey del Piso 5 sí se queda).
- **Cuando la atrapa (el susto):** se queda pegado a su cara con el aguijón saliendo hacia su boca. A la presa le
  pasa esto:
  - destello blanco y un chillido en los oídos;
  - la cámara tiembla y no puede apartar la vista de él;
  - los bordes de la pantalla laten en rojo y el veneno tiñe la pantalla de verde.
- **El forcejeo:** se machaca espacio, como en el agarre normal. Cada golpe de un amigo le suma un 20 % de la barra a
  la presa.
  - Si la presa pierde, **le pone huevos** con el aguijón (ver «Los huevos y las cabezas araña») y huye.
  - Si se lo quita de encima, sale despedido y entonces sí huye, en su forma real. Desaparece cuando nadie lo ve.
- **Si no llega:** si en 8 s no alcanza a la presa, huye.
- **Si lo agarran por detrás:** si un amigo le pega mientras tiene agarrada a la presa por detrás, se transforma ahí
  mismo y se le sube a la cara.
- **Empuje:** en su forma real casi no se le puede empujar.
- **Rompe los bloques de los jugadores.** Si los jugadores ponen bloques para cerrarle el paso, los rompe como
  un jugador que pica: con grietas, el brazo y el sonido del bloque, y el bloque cae.
  - Tarda 1,5 s si va disfrazado y 0,6 s en su forma real.
  - Solo rompe bloques que estén donde el plano del dungeon dice que hay aire, es decir, bloques que puso alguien.
    Nunca rompe paredes, puertas de pistón, cofres ni nada generado.
  - Solo lo hace cuando lleva 0,75 s sin poder acercarse.

**Cambiaformas total.** Decidido por el usuario el 2026-12-18; más seguido desde el 2026-12-20. En el Piso 4, el **85 %**
de las veces no aparece como un jugador sino como **una cosa**: un **cofre** (55 % de las cosas), un barril, una vasija,
un caldero o un bloque de hueso (`P4_OBJECT_CHANCE`, `P4_OBJECT_CHEST`). Vuelve más seguido que en ningún otro piso:
6–12 s entre apariciones (`P4_APPEAR_MIN/MAX`).
- Aparece en un pasillo a 6–16 bloques de la presa, donde nadie lo vea. Está cuadrado con las paredes, en el centro de
  su bloque, quieto y sin sombra.
- **El susto:** si cualquiera se le acerca a 2,6 bloques o menos con vista directa, la cosa revienta en la oruga, chilla
  y se arrastra a toda prisa hacia él.
- **Cofre trampa (jumpscare):** si lo **abres** o lo **golpeas**, en el acto lo tienes en la cara: chillido, destello,
  la cámara tiembla y empieza el forcejeo (`Alanreyes.jumpscare`).
- **Cofres de verdad:** en el Piso 4, abrir un cofre estando solo tiene un **30 %** de que salga de dentro, en su forma
  real, directo a tu cara (`P4_AMBUSH_CHANCE`; misma espera y enfriamiento que la emboscada de los Pisos 2–3).
- Si en 30 s nadie se acerca y nadie lo mira, aparece en otro sitio cerca de la presa.

**Lo ves pasar corriendo (Piso 4).** Pedido del usuario el 2026-12-20, solo para asustar. Cada 35–75 s por jugador
(`P4_RUN_BY_*`) sale en su forma real de un pasillo escondido delante del jugador (9–22 bloques), a un lado de donde
mira, y cruza arrastrándose rápido hasta un punto del otro lado (uno que el jugador vea, si hay). Luego sigue alejándose
y desaparece cuando nadie lo mira. No ataca ni se detiene si le pegan. No pasa mientras ya está encima de ese jugador.
Código: `AlanreyesDirector.runBy`, modo `RUN_BY` de `Alanreyes`.

### Los huevos y las cabezas araña (Piso 4)

Decidido por el usuario el 2026-12-18. Código: `entity/AlanreyesEggs.java`, `entity/HeadCrawler.java`,
`client/HeadCrawlerRenderer.java` y `client/ability/HeadCrawlerClient.java`.

1. **Los huevos.** Si pierdes el forcejeo del Piso 4, te pone huevos: un efecto, «Huevos de Alanreyes», que te quita
   medio corazón cada 1,5 s y atraviesa la armadura. La leche no lo cura y no hay otra cura: te mata en unos 30 s,
   salvo que te cures más rápido de lo que te quita.
2. **La cabeza araña.** Si mueres con los huevos (de lo que sea), tu cabeza sigue viva: con tu skin y ocho patas de
   araña, se queda donde moriste y caza a los jugadores. Muestra la cara de quien murió.
3. **Salta a la cara.** Corre hacia el jugador y, a 4,5 bloques o menos, salta y se le pega a la cara (la cámara
   queda tapada). Muerde 0,75 corazones por segundo y **sí puede matar**. Quien muere así no suelta otra cabeza.
4. **Quitártela.** Con una cabeza en la cara puedes andar pero no saltar: el espacio sirve para arrancarla, con una
   barra. Tú no puedes pegarle mientras la tienes encima, pero un amigo sí.
5. **Matarla.** Arrancada, cae delante de ti aturdida 2 s: es el momento de matarla. Tiene 5 corazones. Al morir
   suelta la cabeza del jugador (con su skin).
6. Se guardan con el mundo y no desaparecen solas.

Valores en `entity/AlanreyesBalance.java` (`P4_OBJECT_*`, `P4_EGG_*`, `CRAWLER_*`).

Valores en `entity/AlanreyesBalance.java` (`P4_*`). Prueba: `alanreyesStandsHisGroundOnPisoFour`.

### Piso 3: el capullo y la Capullera (hecho)

Decidido por el usuario el 2026-12-18. En el Piso 3 sustituye al desmayo: es el castigo más duro.
Código: `worldgen/SapofuerteCocoonChamber.java` (la cámara), `entity/SilkCocoon.java` (el capullo),
`client/SilkCocoonRenderer.java` y `client/ability/SilkCocoonClient.java`.

1. **Agarre.** Es el mismo del Piso 2: agarra a un jugador solo y este escapa machacando espacio.
2. **Si no escapa:** la pantalla se va a negro solo un momento (1,5 s de ceguera) y el jugador **despierta envuelto en
   un capullo de seda** en medio de la **Capullera**. No le roba nada. Alanreyes huye como siempre.
3. **Dentro del capullo** no puede andar, saltar ni agacharse, y el servidor lo devuelve al centro si se mueve. Todo lo
   que hace con las manos le da al capullo: no puede pegar a los mobs ni usar bloques, pero sí comer o beber. Recibe
   **la mitad de daño**. Las flechas se clavan en la seda, pero igual le hacen daño a él.
4. **Romperlo.** Se rompe **a golpes**: unos 20 golpes de dentro (como mucho uno cada 6 ticks, así que machacar el clic
   no ayuda; son unos 6 s). Un **compañero** que lo golpee desde fuera cuenta triple. Una barra en la barra de acción
   muestra el avance, y un marco de seda alrededor de la pantalla se va adelgazando. Al romperse estalla en lana.
5. **La cámara.** Es una sala de 11 × 11 y 5 de alto, pegada al borde este del laberinto del Piso 3 y unida a un pasillo
   del borde por un túnel corto. Tiene cuatro **spawners irrompibles**: dos de Smart Zombie y dos de Smart Skeleton.
   No hay creepers, porque con el jugador encerrado serían demasiado. Los mobs no salen del spawner solos, los manda la
   cámara: el primero a los 3 s y luego uno cada 3,5 s, con un máximo de 5 vivos, siempre contra el prisionero. Solo
   cuentan los jugadores en supervivencia o aventura.
6. **Salir.** La salida es una **pared de metal** en el muro oeste. Se abre con una **palanca escondida** en uno de los
   seis huecos de las paredes (a ras del suelo). Cada hueco está tapado por una telaraña; los otros tienen una calavera
   o nada. Cuál es el bueno depende de la semilla de cada Sapofuerte. Las telarañas de la Capullera son débiles: se
   rompen de un solo golpe, también a mano (no sueltan hilo), y vuelven a crecer cuando la cámara se reinicia.
   Al tirar de la palanca, la pared baja como las
   puertas de pistón y se sale por el túnel al laberinto.
7. **Se apaga y se reinicia.** Mientras no quede nadie dentro (todos salieron o murieron) no aparece ningún mob. A los
   5 s se reinicia: palanca abajo, pared cerrada, telarañas repuestas y los mobs que quedaban, eliminados. Cuando llega
   un prisionero y no hay nadie más dentro, la cámara se cierra igual aunque se hubiera quedado abierta (por ejemplo,
   si se reinició el servidor a mitad).
8. **Alanreyes no caza a nadie que esté dentro de la Capullera.** La cámara cuenta como Piso 3.

Los spawners y la palanca están protegidos como el resto de la Sapofuerte (los demás spawners de la dungeon sí se
pueden romper). Mientras se pica un spawner de la Capullera se ve la grieta, pero el servidor no deja romperlo.
Las Sapofuertes generadas antes de existir la cámara la construyen la primera vez que se necesita.

Comando de prueba: `/sapofuerte capullo` te mete en el capullo de la Capullera de tu Sapofuerte. Los mobs solo vienen
si estás en supervivencia.

## El director: caza a los de arriba y a los de abajo

Cada segundo, por cada Sapofuerte con jugadores dentro (`SapofuerteTracker.occupied`) y **por cada piso** (2, 3 y 4) que
tenga a alguien que cazar: **puede estar en varios pisos a la vez**, uno por piso (decidido por el usuario el
2026-12-20: «q un jugador este en el piso 2 y otro en el piso 3 no significa q alan reyes no pueda estar en los dos»).
**Mientras el rey (Piso 5) está alzado, no hay Alanreyes en ningún piso**: al alzarse desaparecen todos; cuando el rey
se va (lo vencen, o el salón se queda vacío y se esconde) vuelven a todos los pisos a los 5 s.

1. **Espera.** La primera aparición llega a los 30 s de que alguien entra. Después de que se vaya, la siguiente llega a los 20–40 s (al azar).
   Cada piso lleva su propia cuenta. Si no encuentra sitio, reintenta a los 5 s.
2. **Presa.** Entre los jugadores de ese piso (en supervivencia o aventura), elige el más aislado: el más lejos
   de todos los demás jugadores de la Sapofuerte, estén en el piso que estén.
3. **Cara.** Se disfraza preferentemente de un jugador de **otro piso**, que no puede estar al lado de la presa. Si no
   lo hay, del jugador del mismo piso más lejano. Si la presa está sola, se disfraza de ella misma.
4. **Sitio.** Un pasillo del piso de la presa, a 10–26 bloques, que ningún jugador de la Sapofuerte pueda ver y a más
   de 6 bloques de todos. Prefiere los sitios a la espalda de la presa.
5. Si la presa sale de la Sapofuerte o se desconecta, él desaparece. Si en su piso ya no queda nadie que cazar (y no
   tiene a nadie agarrado), se va de ese piso. Si la Sapofuerte se queda vacía, también.

## Piso 5: Alanreyes, rey de la Sapofuerte (hecho, falta probarlo en el juego)

Decidido por el usuario el 2026-12-20. Código: `entity/AlanreyesKing.java` (la pelea), `entity/AlanreyesThrone.java`
(aparición, reaparición y muralla), `client/AlanreyesKingRenderer.java`; valores en la sección «THE THRONE» de
`AlanreyesBalance`. Entidad aparte, `smartcraft:alanreyes_rey`: el Alan acosador de los Pisos 2–4 no cambia.

- **Te espera frente al trono** (pedido del usuario el 2026-12-20). Cuando un jugador (supervivencia o aventura) entra al
  salón del trono, Alan aparece al pie de la tarima, del **tamaño normal** de la oruga, mirando hacia la puerta, quieto
  y sin barra de jefe. No se le puede hacer daño. Cuando alguien se acerca a **14 bloques** (`KING_WAKE`) o le pega,
  **crece** hasta su tamaño real en 2 s (`KING_GROW`; la caja de choque crece con él) entre chapoteos, ruge, sale el
  título «ALANREYES / Rey de la Sapofuerte» y empieza la pelea (3 s intocable en total, `KING_INTRO`).
- **Jefe que se puede matar cada cierto tiempo.** Al morir vuelve
  **un día de Minecraft** después (20 min). Si el salón se queda vacío 30 s, se esconde y vuelve entero la próxima vez
  (sin espera). No se guarda con el mundo: si se descarga a mitad de pelea, empieza de nuevo. Su barra de jefe se le
  quita cada segundo a quien no esté en el salón, aunque su chunk ya no se actualice (arreglado el 2026-12-20: seguía
  en pantalla en el Overworld); y si nadie entra al salón en 30 s, se va aunque su chunk esté quieto.
- **Cuatro veces más grande** (2,4 × 7,2 bloques, la oruga del usuario escalada). 1200 de vida, armadura 10, dureza 4,
  sin empuje y **60 % de daño reducido** (salvo desmayado). Barra de jefe verde para quien está en el salón. Camina
  hacia su presa y muerde a quien tenga cerca (22).
- Entre mordiscos, cada 2,5–4,5 s, una de estas (nunca la misma dos veces seguidas):
  1. **Carga:** se encabrita 1,25 s mirando a su presa y corre recto a toda velocidad hasta 2,25 s: atropella (28 y
     empujón) y deja un **rastro de baba** de 15 s, dibujado en el suelo como textura (`textures/effect/alan_slime.png`)
     que se desvanece los últimos 3 s; pisarla da lentitud II y veneno. Si se estrella contra una pared queda
     **aturdido 2,5 s**.
  2. **Hilos:** marca **5 cuadros de 3×3** en el suelo (uno sobre cada jugador primero, los demás al azar cerca; textura
     de telaraña que late en rojo) y 1,75 s después cae la seda: quien siga dentro queda en un **capullo más duro que el
     de la Capullera** (30 golpes en vez de 20, y si dejas de golpear 2 s se va rearmando).
  3. **Huevos:** escupe 3 huevos (+1 por jugador extra, máx. 5) que caen alrededor de los jugadores y a los 2,5 s nacen
     **Guneitors** con espada de netherita (máx. 6 vivos). Desaparecen cuando termina la pelea.
  4. **Imitar** (avisa «¡Alanreyes imita a …!»), una de las cuatro, sin repetir:
     - **Kannodi:** 6 misiles de leche que persiguen (9 cada uno y lentitud breve).
     - **Franco:** una pelota que persigue y explota: hasta 24 en radio 4 (también a otros mobs, no a sus Guneitors).
     - **CheemsFroger:** a cada jugador del salón, 2 efectos negativos al azar 8 s (lentitud, debilidad, fatiga,
       náusea, hambre o 3 s de ceguera).
     - **Exio:** 15 s con los **4 puntos vitales** expuestos (se ven a los 4 lados del jugador): cada golpe de un mob
       hace además la mitad de su daño como **daño verdadero** (sin armadura).
  5. **Rayo (su momento de debilidad):** avisa «¡Alanreyes carga un rayo! Dispárale una flecha», junta luz en la boca
     3,5 s apuntando a su presa (fija la puntería los últimos 0,6 s) y dispara un rayo recto de hasta 32 bloques: 30 a
     quien esté en la línea. **Si un jugador le acierta una flecha mientras carga**, el rayo se corta, esa flecha le
     quita 60 de vida más su daño (entero) y **cae inconsciente de lado 6 s** sin reducción de daño; luego se levanta en
     1 s y sigue normal.
  6. **Salto:** se agacha 1 s, salta (7 bloques de alto, 1,1 s en el aire) hacia donde estaba su presa, con un anillo
     rojo en el suelo que marca la caída, y aterriza: 26 y empujón hacia arriba a todos dentro de su cuerpo + 3 bloques.
     Tiembla la pantalla de todos a 24 bloques (más fuerte dentro del anillo). Sin pinchos.
- **Recompensa:** uno de los 4 materiales de personaje al azar, 2–4 de Aweonanium (+ botín), 600 de experiencia, y con
  suerte un **tótem de la inmortalidad** (30 %, +5 % por botín) y una **manzana de Notch** (20 %, +5 % por botín).
- **La muralla:** la puerta de hierro del vestíbulo de las Ruinas ya no existe. La salida (sala sellada al final de la
  escalera de mano detrás del trono) está tapada por una **muralla de metal en ruinas**, indestructible como todo, y
  el cartel dice «MURALLA SELLADA – Cae cuando cae ALANREYES». **La primera vez** que lo vencen en esa Sapofuerte se
  hunde como una puerta de pistón y queda abierta para siempre (se guarda por Sapofuerte). En mundos viejos, la puerta
  de hierro y su botón se cambian por la muralla la primera vez que alguien entra.

## Comandos de prueba (nivel 2)

- `/sapofuerte rey`: Alanreyes rey aparece ya en el salón del trono de esta Sapofuerte (sin esperar).
- `/sapofuerte muralla abrir|cerrar`: abre o cierra la muralla de la salida.

- `/sapofuerte alanreyes`: aparece ahora mismo cazándote (hay que estar en los Pisos 2–4; funciona también en creativo).
- `/sapofuerte alanreyes cofre`: el próximo cofre que abras estando solo (Pisos 2–4, en supervivencia) es una emboscada
  (en el Piso 4, el cofre trampa con jumpscare).
- `/sapofuerte alanreyes pasar`: en el Piso 4, Alanreyes pasa corriendo por delante de ti ahora.
- `/sapofuerte alanreyes copia <jugador>`: una copia quieta de ese jugador delante de ti, para revisar el disfraz.
  Esta no desaparece sola ni está atada a la dungeon.
- `/sapofuerte pisos`: en qué piso está cada jugador.
- `/sapofuerte capullo`: despiertas en el capullo de la Capullera (Piso 3), como si Alanreyes hubiera ganado.

## Siguiente paso

Probar en el juego la Capullera, la carga y el hacerse el tonto del Piso 3, la forma real del Piso 4 y la pelea del
trono del Piso 5 (pruebas: `gametest/AlanreyesKingGameTests.java`). Calcas del suelo, rayo y temblor:
`client/AlanreyesKingClient.java` + `network/AlanreyesKingNetwork.java`.
Valores en `entity/AlanreyesBalance.java`; el cliente del agarre en `client/ability/AlanreyesGrabClient.java`.
Piso 4 y el trono nuevo: `gametest/SapofuerteFloorFourGameTests.java`.
Pruebas: `alanreyesFaintStealsAndHidesInAChest` y `alanreyesSwordCritLikeAPlayer` en `gametest/SmartMobGameTests.java`,
`pistonDoorsShutOpeningsOnPisoThree`, `capulleraWrapsAndLetsOut`, `alanreyesWayThroughPisoThree` y `alanreyesStandsHisGroundOnPisoFour` en `gametest/SapofuerteGameTests.java`.
