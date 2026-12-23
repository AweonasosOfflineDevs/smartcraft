# Herramientas de darkgonita y Aweonanium, y la Smartsword

Pedido del usuario el 2026-12-22 («que estas espadas tengan mayor fuerza de lo normal» y una Smartsword con diseño propio
que haga mucho daño). Los números los elegí yo: están todos en `item/custom/SmartWeapons.java`.

| | Daño de la espada | Velocidad de minado | Durabilidad | Se repara con |
|---|---|---|---|---|
| Netherita (vanilla) | 8 | 9 | 2031 | netherita |
| Darkgonita | 11 | 10 | 2300 | lingote de darkgonita |
| Aweonanium | 13 | 12 | 2700 | Aweonanium |
| **Smartsword** | **24** | — | 4000 | Aweonanium |

- Mismo ritmo de ataque que las vanilla, nivel de minado de netherita, no se queman en fuego ni en lava.
- Espada, pico, hacha, pala y azada de cada mineral, con la receta vanilla (mineral + palos). La Smartsword es solo espada.
- **Smartsword** (tipo de receta `smartcraft:aweonaso_upgrade`):

  ```
  A C A      A = Aweonanium              C = Smartcore inestable
  B S B      B = bloque de darkgonita    S = espada de Aweonanium
  A D A      D = espada de darkgonita
  ```

  Conserva encantamientos, desgaste y nombre de la espada de Aweonanium (los de la de darkgonita se pierden).
- Texturas: `node tools/weapon-textures.cjs`. Las herramientas son de 32×32, con la carita del mineral donde se une el mango.
  La Smartsword es de 48×48 y animada (el núcleo rojo late a lo largo de la hoja): hoja negra con filo rojo, grietas
  moradas de darkgonita, guarda dorada de Aweonanium y la cabeza de Smart en el centro. En la mano se ve más grande que
  una espada normal (`models/item/smartsword.json`).
- Prueba: `ArmorForgingGameTests.smartWeaponsLadderAndRecipes`.
