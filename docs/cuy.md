# Cuy

Código: `entity/Cuy.java`, valores en `entity/CuyBalance.java`, cliente en `client/CuyRenderer.java`. Modelo y texturas:
`textures/models/cuy_variantes/` (`Cuy_<variante>.bbmodel` + `cuy_<variante>.png`). `node tools/convert-cuy.cjs` genera
`client/CuyGeometry.java` y comprueba que todas las variantes tengan la misma geometría (solo cambia la textura). El
juego usa esos PNG directamente.

## Variantes

Al aparecer elige una al azar (y se guarda): gris (5), chocolate (5), negro (4), albino (3), tricolor (2), **dorado (1,
el más raro)**. Las crías heredan la de uno de los padres. Para añadir una variante: su .bbmodel y PNG en la carpeta, el
valor en `Cuy.Variant` y en la lista del conversor.

## Dónde aparece

Overworld, en grupos de 2 a 4 (peso 8), sobre hierba y con luz como los animales vanilla: llanuras (y de girasoles),
pradera, sabana (y meseta), bosque, bosque de flores, bosque de abedules, arboleda de cerezos y colinas ventosas
(`data/smartcraft/forge/biome_modifier/add_cuy.json`). También con su huevo (pestaña creativa).

## Mascota

- Salvaje es **tímido**: se aparta de los jugadores, salvo de quien lleva **semillas** en la mano (las sigue).
- **Semillas** (cualquiera: trigo, remolacha, melón, calabaza…): 1 de cada 3 lo domestica (corazones y salto de
  alegría); si no, humo.
- Domesticado:
  - **te sigue**, y se teletransporta si te alejas mucho;
  - con la mano vacía se **sienta** o se levanta;
  - **agachado** con la mano vacía lo **acaricias** (corazones, ronroneo agudo y salto de alegría);
  - las semillas lo **curan** (2 de vida) si está herido, y si no sirven para **criar**.
- 6 de vida. Huye al ser herido.
- Pequeño: el modelo se dibuja al 70 % (las crías a la mitad de eso) y su caja de colisión es de 0,4 × 0,4. Camina a
  0,28 (un poco más rápido que una gallina). Ambos valores están en `CuyBalance`.

## Cosas de cuy

De vez en cuando hace algo; mucho más a menudo cerca de su dueño:

| Acción | Qué hace |
|---|---|
| Popcorn | Saltitos de alegría, girando en el aire y pateando con las patas de atrás. |
| Rodar | Se tumba y rueda de lado una vuelta completa. |
| Zoomies | 3,5 s corriendo como loco de un lado a otro, chillando, con las orejas hacia atrás. |
| Mordisquear | Baja la cabeza y mastica. También al comer semillas. |

Además camina con pasitos rápidos, olfatea (la cabeza tiembla un poco), mueve las orejas de vez en cuando, y sentado
se aplasta en el suelo con las patas recogidas. Los sonidos son vanilla con tono agudo; se cambian cuando haya
sonidos propios.

## Carne

Muerto suelta 1–2 de **carne de cuy** (+1 con botín), cocinada si moría ardiendo. Se cocina en horno, ahumador o
fogata en **cuy asado**.

| Comida | Hambre | Saturación |
|---|---|---|
| Carne de cuy | 3 | 0,3 |
| Cuy asado | 7 | 0,75 |

**Cuy chactado** (`item/custom/CuyChactadoItem.java`): cuy asado + una papa (cruda o asada) en la mesa de crafteo.
Es un plato: no se come de una vez. Cada porción da **10 de hambre** (la mitad de la barra) y 0,6 de saturación, y
tiene **6 porciones**; las que quedan se ven en la barra del objeto y en su descripción, y el plato se acaba con la
última. No se apila ni se encanta (Reparación no lo rellena).

Texturas de los objetos: `node tools/cuy-food-textures.cjs` dibuja `item/cuy_meat.png` y `item/cooked_cuy.png` (un cuy entero de
perfil, crudo rosado y asado dorado).

## Pruebas

`gametest/CuyGameTests.java`:
1. Las semillas lo domestican (una por intento); se sienta y se levanta; acariciarlo hace popcorn y no lo sienta.
2. La variante se guarda; las semillas son su comida (el trigo no); la cría hereda la variante.
3. Muerto suelta carne de cuy.

`gametest/DavidSleepoTamingGameTests.java`: el cuy chactado tiene 6 porciones de media barra de hambre y luego se acaba.

Sin probar en el juego: lo visual (modelo, animaciones, texturas) y la aparición natural.
