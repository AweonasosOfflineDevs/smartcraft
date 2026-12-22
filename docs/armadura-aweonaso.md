# Armadura de Aweonaso y forja de las armaduras de personaje

Decidido por el usuario el 2026-12-19. Código: `item/custom/AweonasoArmor.java`, `recipe/AweonasoUpgradeRecipe.java`,
`item/custom/CharacterArmorProfile.java`, `item/custom/CharacterArmorProtection.java`.
Pruebas: `gametest/ArmorForgingGameTests.java`.

## La cadena

1. **Netherita → Aweonaso** (mesa de crafteo):

   ```
   A D A      A = Aweonanium
   D N D      D = lingote de Darkgonita
   A D A      N = la pieza de netherita (casco, pechera, grebas o botas)
   ```

2. **Aweonaso → personaje** (mesa de herrería, **sin plantilla**: ese hueco queda vacío):
   pieza de Aweonaso + material del personaje = la pieza del personaje de esa misma ranura.

| Personaje | Material | Piezas |
|---|---|---|
| CheemsFroger | Malla de Frog (botín raro del TenkSit) | sombrero, túnica, pantalones, botas |
| Kannodi | Queso Blindado | cabeza, traje, pantalones, zapatos |
| Franco | Pelota 100 FPS | pelo, camiseta, falda, botines |
| Exio | Nota Perfecta | capucha, abrigo, pantalones, botas |

La netherita no puede saltarse el paso de Aweonaso.

**Dónde salen los materiales** (raros, como un caparazón de tortuga): solo si los mata un jugador, 2,5 % (+1 % por nivel
de botín): Malla Frog de TenkSit, **Queso Blindado** de Cownnodi, **Pelota 100 FPS** de AngelWD y **Nota Perfecta** de
DavidSleepo. Además los cuatro pueden aparecer en los cofres del mod (torres fracturadas y Sapofuerte): 2 % en los
comunes, 4 % en los mejorados y 8 % en los de recompensa, uno de los cuatro al azar.

**Nada se pierde en las transformaciones.** La pieza conserva sus encantamientos, su desgaste, su nombre y sus adornos
(trims), venga como venga. La de netherita puede estar encantada, usada o ser nueva. Como cada paso tiene igual o más
durabilidad máxima, el desgaste se copia tal cual y la pieza nueva nunca queda más gastada.

## Estadísticas

La armadura de Aweonaso es armadura normal, **sin pasivas**.

| | Casco / pechera / grebas / botas | Protección con las 4 piezas | Dureza | Retroceso (por pieza) | Durabilidad |
|---|---|---|---|---|---|
| Netherita | 3/8/6/3 (20) | 1× | 3 | 0,1 | 37 |
| Aweonaso | 7/12/10/7 (36) | 1,8× | 3 | 0,1 | 40 |
| 1. Kannodi (tanque) | 13/20/16/12 (61) | 3,05× | 5 | 0,25 | 50 (+20 de vida) |
| 2. Exio (duelista) | 11/17/14/10 (52) | 2,6× | 4,5 | 0,2 | 45 |
| 3. Matiasmanco (ladrón) | 10/16/13/10 (49) | 2,45× | 4 | 0,15 | 40 |
| 4. Franco (asesino) | 9/15/13/10 (47) | 2,35× | 3,5 | 0,1 | 40 |
| 5. CheemsFroger (mago) | 9/14/12/9 (44) | 2,2× | 3,5 | 0,1 | 40 |

- Aweonaso = netherita **+4 por pieza**. Toda armadura de personaje = Aweonaso **+2 por pieza como mínimo**
  (CheemsFroger, la más débil, se queda justo en el mínimo). Ranking decidido el 2026-12-21.
- Minecraft deja de contar la armadura a partir de 20 puntos. Por eso, con las 4 ranuras ocupadas por piezas de
  Aweonaso o de personaje (se pueden mezclar), el mod cuenta todos los puntos: deja pasar el daño de la netherita
  dividido entre la defensa total / 20. Con piezas sueltas o mezcladas con otra armadura se usa el cálculo normal.
- No se queman en lava ni en fuego, igual que la netherita (las de personaje tampoco, desde el 2026-12-19).
- Se reparan en el yunque con Aweonanium (las de personaje, con lingote de netherita).

## Texturas

Las genera `armor.js` (en la carpeta temporal de la sesión, no está en el repo): toma las formas de la netherita y las pinta
con el dorado del Aweonanium.
- **Casco:** lentes de sol negros con reflejos sobre los ojos.
- **Pechera:** la sonrisa roja de lado.
- **Materiales (16×16, dibujos propios):**
  - Queso Blindado: cuña de queso atornillada a una placa de acero, con una gota de leche.
  - Pelota 100 FPS: pelota albiceleste con estelas de velocidad.
  - Nota Perfecta: corchea rosa dentro de un círculo de ritmo, con destello.

Archivos: `textures/item/aweonaso_*.png`, `textures/models/armor/aweonaso_layer_1.png` y `_layer_2.png`,
`textures/item/queso_blindado.png`, `pelota_100fps.png` y `nota_perfecta.png`.
