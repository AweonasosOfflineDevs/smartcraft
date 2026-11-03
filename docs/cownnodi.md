# Cownnodi

- ID: `smartcraft:cownnodi`; huevo en la pestaña SmartCraft.
- Modelo propio convertido de `textures/models/cow.bbmodel`, con atlas 64×64,
  hocico adicional y textura `textures/mobs/cownnodi.png`. Atributos de vaca y aparición natural en grupos
  de 2–4 sobre suelo Smart, sin requerir luz diurna ni hierba del Overworld.
- El botín de la entidad contiene exactamente dos manzanas doradas, sin multiplicador
  de Saqueo ni carne/cuero vanilla.
- El trigo activa un baile de cuatro segundos (dos ciclos suaves de dos segundos),
  con inclinación lateral de 14 grados, parejas de patas del mismo lado levantadas
  y sacudidas dos veces, y un pequeño salto al cambiar de apoyo. Las uniones de las
  patas permanecen fijas. Conserva la reproducción y el
  crecimiento de las crías. Dos adultos alimentados producen una mini Cownnodi.
- Un adulto golpeado prepara la embestida durante un segundo y corre hacia su
  atacante: cuatro puntos de daño y empuje. Los obstáculos detienen la carrera.
- El modelo baja la cabeza para embestir. El baile alterna patas de cada lado,
  balanceo lateral, cabeza y pequeños saltos, adaptando la referencia del meme.

Referencia de movimiento: [Polish Cow en Tenor](https://tenor.com/view/polish-cow-cow-dancing-dance-dancing-cow-gif-19109155).
Se revisaron fotogramas de la animación; la animación del mod se realiza en Java.

## Portal central y cráter

El destino compartido mantiene X=0, Z=0. Al prepararse, un trabajo persistido
excava en tandas adaptativas de hasta 96–768 bloques por tick, con un límite temporal
de unos 8 ms por tanda. Intercala alturas y se expande desde el centro.
El cráter tiene perfil de cuenco y borde irregular dentro de los cuatro chunks
adyacentes al origen (X/Z=-16..15), con un radio aproximado de 13–15 bloques.
No se vuelan todos los bloques de una columna en una sola operación.

Durante la excavación se muestra el mensaje de preparación; al terminar se genera
la plantilla del jugador, se restaura el inventario del Smartizador y se habilita
la llegada. Los líquidos en los bordes se sellan para evitar inundaciones.
La preparación 4 actualiza los destinos anteriores al siguiente viaje.

El marco, su Smartizador y su abertura están protegidos contra jugadores, TNT,
pistones y modificaciones normales de bloques en la dimensión Smart. Una reparación
periódica cubre modificaciones que omitan esos eventos. Los portales del Overworld
conservan su comportamiento destructible.
