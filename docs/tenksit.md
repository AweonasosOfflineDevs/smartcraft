# TenkSit y la Malla de Frog

Minecraft Java 1.20.1, Forge. Código: `entity/Tenksit.java`, `client/TenksitRenderer.java`,
`client/TenksitGeometry.java` y `client/TenksitAnimations.java` (generados). Pruebas: `gametest/SmartMobGameTests.java`.

## TenkSit

Mob **pacífico** (como Cownnodi, Esocheems y Esocristian): una bola verde con cara de rana. Mide casi un bloque y tiene
12 de vida.

- **Aparición**: en el **Aweonaso Groove** (el bosque de la Dimensión Smart), como criatura: peso 20, grupos de 1–3,
  sobre el mismo suelo que el Cownnodi.
- **Modelo y animaciones**: los del usuario (`textures/models/Tenksit.bbmodel`), convertidos con
  `node tools/convert-mob.cjs src/main/resources/assets/smartcraft/textures/models/Tenksit.bbmodel Tenksit src/main/resources/assets/smartcraft/textures/mobs/tenksit.png`.
  Al cambiar el .bbmodel hay que volver a ejecutar ese comando.
  - `walk`: al caminar.
  - `hop`: al huir corriendo, después de que le peguen.
  - `idle`: quieto (respira).
  - `look_around` y `sad_sigh`: de vez en cuando, cuando está quieto, mira alrededor o suspira triste.
  - `slap`: si le pegas de cerca, **te devuelve una cachetada** (medio corazón y un empujón) y después huye.
- **Sonidos**: los de la rana.
- **Botín**: **Malla de Frog** es un botín raro: solo cae si lo mata un jugador, con un 2,5 % de probabilidad (+1 % por nivel de Botín), 1 unidad. Es igual de raro que los botines raros de los zombis (lingote de hierro, zanahoria, papa).
- Huevo en la pestaña creativa: «Huevo de TenkSit».

## Malla de Frog (`smartcraft:malla_frog`)

Retal de tela de malla tejida con la misma tela lima que la armadura de **CheemsFroger**, con nudos y canalé verde
oscuro e hilos sueltos. La paleta sale de `textures/models/armor/cheemsfroger_tunic.png`. Textura:
`textures/item/malla_frog.png`, generada por `node tools/malla-frog-texture.cjs` (dibujo de 16 × 16 editable en el
script).

Es el material con el que se **arma la armadura de CheemsFroger**. **Todavía no tiene receta.** Según el plan de las
armaduras, cada set usa **Aweonanium** transformado de una forma propia de cada personaje, en varios pasos, y el
último paso lo da un jefe. La receta concreta de CheemsFroger (cuánta malla, en qué orden, qué jefe) falta por decidir.
