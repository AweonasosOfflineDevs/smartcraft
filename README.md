# SmartCraft

Versión actual: `0.1.0-alpha.1`.

Un mod de Minecraft para nuestro grupo de amigos. Bloques con caras, variantes
del grupo y una máquina para elegir cuál quieres: el Smartizador.

## Para jugar

- Minecraft Java Edition **1.20.1**.
- Minecraft Forge **47.4.10**.
- El archivo `.jar` de SmartCraft.

Descarga el `.jar` desde [Releases](https://github.com/AweonasosOfflineDevs/smartcraft/releases)
y colócalo en la carpeta `mods` de tu instalación de Minecraft. Luego inicia
el juego con el perfil de Forge.

Si todavía no hay un `.jar` publicado, puedes descargar una compilación desde
Actions siguiendo las instrucciones de abajo. Para jugar en un servidor,
instala el mod tanto en el servidor como en el cliente y usa la misma versión
en ambos.

## Qué trae

- El bloque Smart y 31 variantes, como Smartgo, Darkgo y SmartSans. Se recogen con
  cualquier pico; el SmartNonsito suelta 9 copias a propósito. Para agregar bloques,
  sigue [la guía](docs/bloques-nuevos.md).
- El Smartizador, con un selector de variantes y una barra de carga.
- Smartgorita bruta, lingotes de Smartgorita y el Smartcore.
- Una pestaña SmartCraft en el inventario creativo.

## Cómo usar el Smartizador

Primero necesitas fabricar estas cosas:

| Objeto | Receta |
| --- | --- |
| Smart | Dos bloques de lana en una fila y dos de tablones justo debajo. |
| Smartcore | Pólvora en el centro y un lingote de Smartgorita arriba, abajo, a la izquierda y a la derecha. |
| Smartizador | Un Smart, un Smartcore y dos bloques de tablones, sin un orden específico. |

La Smartgorita bruta se puede fundir en un horno o un alto horno para obtener
lingotes. La mena se genera en los biomas del Overworld, únicamente reemplazando
piedra normal: no reemplaza pizarra profunda, granito, diorita ni andesita.
Su distribución se basa en el hierro: vetas de tamaño 9 entre Y=0 y Y=56
(más frecuentes cerca de Y=28), vetas pequeñas de tamaño 4 entre Y=0 y Y=72,
y vetas de tamaño 9 en montañas desde Y=80, con mayor frecuencia cerca de Y=232.
Los intentos por chunk son 7, 7 y 63 respectivamente: un 30 % menos que
los del hierro. El tamaño real depende de la piedra disponible.
En mundos existentes, explora chunks nuevos para encontrarla.

Una vez colocado el Smartizador:

1. Haz clic derecho para abrirlo.
2. Pon bloques Smart en la ranura superior y un Smartcore en la inferior.
3. Elige una variante en el selector. Puedes desplazarte para ver las demás.
4. Retira el resultado. Cada bloque consume un Smart y una carga.

La máquina guarda hasta **20 cargas** y cada Smartcore aporta **80** en total.
Se recarga automáticamente mientras el Smartcore tenga usos disponibles.
Elegir una variante no gasta carga; retirar el bloque sí. El inventario y la
carga se conservan al guardar el mundo.

## Ritual de la grieta Smart

Construye esta base horizontal de 3 × 3 en el suelo. `S` es cualquier cabeza
Smart (puedes mezclar variantes) y `B` es un bloque de smartgorita:

```text
S B S
B B B
S B S
```

Pon el Smartizador encima del bloque central. La plataforma final ocupa
13 × 3 bloques al nivel del piso del ritual, y el anillo mide 11 bloques de
ancho y 9 de alto sobre ese piso. Se forma un bloque detrás del Smartizador,
que queda delante de la entrada, en `(0,1,-1)` respecto al centro del suelo.
La plataforma puede sustituir tierra, piedra natural y los componentes del
ritual; las demás construcciones y los contenedores impiden la activación.

Cada bloque de smartgorita se fabrica con 9 lingotes y se puede deshacer en
9 lingotes. Para el Smartcore inestable, coloca un Smartcore normal en el centro,
una perla de ender arriba y otra abajo, y un lingote de smartgorita a cada lado.
El núcleo inestable tiene brillo animado y un pulso de color de 1,4 segundos,
visible en la mano y en el inventario, usando la textura provisional existente.

Con el Smartcore inestable **en la mano**, haz clic derecho sobre el Smartizador.
El ritual consume el núcleo en supervivencia y dura 24 segundos: las cuatro
cabezas levitan primero; después la máquina sube hasta su misma altura, tiembla
y las cabezas empiezan a orbitar cada vez más rápido. Aparecen haces de luz y un destello
blanco cercano revela el anillo circular con siete cabezas: una en la cima y
tres a cada lado. Las variantes de las cuatro cabezas originales se repiten
para completar las siete. La matriz de [Anillo Smart](docs/anillo-smart.md)
define las posiciones: ladrillos de piedra, smartgorita y escaleras negras
de pizarra abismal, pulida y en ladrillos. Tiene tres capas de profundidad:
marco frontal en Z=-1, superficie violeta de 56 bloques en Z=0 y marco trasero
en Z=1. La superficie se prolonga detrás de los huecos de las escaleras para
que el borde tenga relieve sin recortar la energía. Solo el frente lleva las
siete cabezas; el reverso completa el marco con mampostería oscura.
La base del ritual se transforma en la plataforma;
el Smartizador y su inventario se conservan. El portal es rojo, animado y
sin colisión. Al atravesarlo entras en la Dimensión Smart.
Romper el anillo cierra la superficie del portal.
Los 80 haces de luz nacen en el centro de la máquina mientras levita y llegan
hasta 64 bloques. La máquina también emite luz de bloque durante el ritual.
El cielo se oscurece con tormenta y relámpagos cinematográficos acompañados
de truenos; al terminar o cancelarse vuelve el tiempo despejado. Si coinciden
varios rituales, la tormenta sigue hasta que termina el último. El estado se
guarda y una máquina descargada deja de mantener la tormenta en dos segundos.
Al comenzar se abre un halo luminoso bajo las nubes. Cuando comienza el giro,
una columna continua de luz desciende desde ese halo al Smartizador y sigue
su altura mientras levita; es un efecto luminoso, independiente de los relámpagos.
El destello mantiene la pantalla blanca durante 0,8 segundos
y luego se desvanece durante 1,2 segundos para los jugadores cercanos.
El ascenso inicial termina a los 4 segundos. El giro sigue acelerando hasta
aproximadamente 6 vueltas por segundo justo antes del destello. Un soplido y
un zumbido circulares aumentan de tono y volumen hasta cortarse con el golpe
final. Durante el ritual se detiene y bloquea la música y los discos para los
jugadores a menos de 64 bloques; después se permite que la música vuelva a
iniciarse normalmente, sin modificar las opciones de volumen.

Una base incompleta o un espacio ocupado impiden la activación sin gastar el
núcleo. Si se rompe la base, se rompe la máquina o se ocupa el espacio durante
el ritual, este se cancela, devuelve el núcleo consumido como objeto y restaura
las cabezas (o las suelta si su sitio ya está ocupado). El ritual se guarda con
el mundo; si su tiempo transcurrió mientras no estaba cargado, termina al cargarlo.

### Texturas provisionales del ritual

Están separadas para poder reemplazarlas en `src/main/resources/assets/smartcraft/textures/`:

| Archivo | Uso provisional |
| --- | --- |
| `block/smartgorita_block.png` | Copia del bloque de hierro de Minecraft. |
| `item/unstable_smartcore.png` | Copia del Smartcore actual. |
| `block/smart_portal.png` | Copia animada del portal del Nether, teñida de rojo al renderizar. |
| `block/smart_portal.png.mcmeta` | Animación del portal; conservar al reemplazar la textura. |

El tinte se registra en `SmartCraft.ClientModEvents.registerBlockColors`.
Las cabezas y el Smartizador usan sus modelos y texturas existentes durante la animación.

## Para trabajar en el mod

### Dimensión Smart

Las Tierras fracturadas Smart tienen cielo oscuro, bruma carmesí, montañas
abruptas, lava, cristales rojos y vetas luminosas. Hay arcos de ruinas con
columnas iluminadas e islas suspendidas con restos colgantes. Tiene un cielo
panorámico propio con nubes carmesí animadas, estrellas tenues y un planeta
cúbico de grietas rojas que gira sobre su eje, rodeado de un halo giratorio.
El cubo y su anillo forman ahora un monumento anclado en **(1280,1536,-1792)**:
el anillo supera los 1500 bloques de diámetro y se construye con bloques reales. Una imagen lejana lo mantiene
visible fuera de los chunks cargados. La perspectiva cambia al desplazarse y cada
sección cede a los bloques reales cuando está lista, pasando por una banda de nubes entre Y=880 y Y=1240. La altura construible de Smart llega a Y=1983. El cubo sigue girando mediante
renderizado propio. Consulta [el monumento y su LOD](docs/monumento-smart.md).
El sol, la luna y las nubes vanilla se sustituyen
por el renderizador de `smartcraft:smart`. El relieve utiliza ruido amplificado y reglas de
superficie propias. La smartgorita puede generarse dentro de su roca.

Los bloques nuevos son roca umbría, ceniza, corteza carmesí, roca fracturada,
resonador, pilar umbrío y cristal carmesí. La ceniza se excava con pala y
ralentiza levemente al caminar; los materiales pétreos se minan con pico.
La corteza, las fracturas, los cristales y los resonadores emiten distintos
niveles de luz. Se reutilizan texturas de Minecraft mediante modelos propios:
blackstone, soul soil, crimson nylium, deepslate redstone ore, redstone block,
polished basalt y amethyst cluster teñido de rojo. El ambiente es cálido
como el Nether y mantiene una noche fija.

Al cruzar un Anillo Smart, se prepara un lugar de llegada con suelo firme,
espacio libre y otro anillo activo. Apareces fuera de la superficie del portal,
con cuatro segundos de espera antes de poder volver a cruzar. La entrada
original queda guardada por jugador, por lo que dos personas comparten
el anillo de llegada en **X=0, Z=0** y regresan a portales distintos. La altura
se adapta al terreno, sin desplazar X/Z según la entrada. Un destino guardado
de una versión anterior fuera del centro se migra al anillo central al viajar.
El dato se conserva en
el guardado del jugador y el destino de llegada se guarda con la dimensión.

Si la zona de regreso está bloqueada, se busca un punto seguro cercano. Si
la dimensión de origen ya no existe, se usa el spawn del Overworld. Si el
anillo de llegada fue destruido, el próximo viaje intenta repararlo en el
mismo centro. Se nivela una zona de 13 × 7 en el terreno base, recortando
las elevaciones y retirando el soporte de las versiones anteriores, sin crear
pilares ni subir el portal a otra altura. La preparación se guarda y no se repite
en cada visita. Los contenedores ajenos bloquean la preparación hasta que se muevan.

Después de actualizar el JAR, cierra y vuelve a abrir el mundo para cargar
los datos de la dimensión. Los portales activos existentes ya pueden utilizarse.
El paisaje nuevo se genera en chunks nuevos; los chunks explorados no se
borran ni se regeneran automáticamente. Para ver todo el relieve desde el
principio, usa un mundo de prueba nuevo.

Las texturas del cielo están en `assets/smartcraft/textures/sky/`:
`smart_sky.png` (panorama), `crimson_cloud.png` (nubes), `red_stars.png`
(estrellas), `smart_moon.png` (las seis caras del planeta) y `smart_vortex_2.png`
(halo). El renderizador usa los originales con filtrado suave, sin editar las
imágenes. `sky_front.png.png` y `sky_back.png` se conservan como referencias.
Los cambios del cielo se aplican a los chunks existentes al volver a abrir el
mundo; los cambios de terreno necesitan chunks nuevos. La compatibilidad
visual con shaders externos no ha sido verificada.

### Compilación y pruebas

Necesitas un **JDK 17**. Usa el wrapper de Gradle incluido en el repositorio;
no hace falta instalar Gradle por separado. La primera ejecución descarga las
dependencias y necesita conexión a internet.

En Linux o macOS:

```sh
bash ./gradlew build
```

En Windows, desde PowerShell:

```powershell
.\gradlew.bat build
```

El `.jar` compilado queda en `build/libs/`.

Para abrir Minecraft con el mod en desarrollo, cambia `build` por `runClient`.
Para ejecutar las pruebas de servidor del Smartizador, usa `runGameTestServer`.
Estas pruebas cubren la carga, el guardado y la fabricación con Shift-clic.
También comprueban la activación, finalización, cancelación y cierre de la grieta Smart.
La prueba de dimensión verifica la carga del bioma, el anillo de llegada,
el tiempo de espera y la ida y vuelta de dos jugadores a sus entradas respectivas.

Las instrucciones para añadir recetas están en
[Recetas del Smartizador](docs/smartizador-recipes.md).

## Compilar en GitHub y publicar versiones

El flujo [Compilar y publicar SmartCraft](.github/workflows/build.yml) usa
Java 17 y compila en los servidores de GitHub, sin ejecutar Gradle en tu PC.
Se ejecuta al subir cambios a `main`, abrir o actualizar un PR hacia `main`,
o subir una etiqueta que empiece por `v`.

También puedes iniciarlo desde
[Actions](https://github.com/AweonasosOfflineDevs/smartcraft/actions): selecciona
el flujo y pulsa **Run workflow**. Necesitas permisos de escritura para hacerlo.
Cuando una compilación termine correctamente, descarga `smartcraft-jar` desde
la sección **Artifacts** de esa ejecución y extrae el `.jar` del ZIP. Necesitas
iniciar sesión en GitHub para descargarlo. El archivo se conserva durante
14 días; las descargas de Releases no tienen esa caducidad.

Para publicar una versión en el repositorio principal:

1. Ajusta `mod_version` en `gradle.properties` y sube ese cambio a `main`.
2. Crea una etiqueta sobre ese commit, con `v` delante de la versión.
3. Sube la etiqueta al repositorio principal.

Por ejemplo, si `mod_version=0.1.0-alpha.1` y tu remoto `origin` apunta a
`AweonasosOfflineDevs/smartcraft`:

```sh
git switch main
git pull --ff-only origin main
git tag v0.1.0-alpha.1
git push origin v0.1.0-alpha.1
```

Solo ejecutes estos comandos cuando quieras publicar esa versión. Una
compilación correcta de la etiqueta crea la release y adjunta el JAR instalable.
Si la etiqueta no coincide con `mod_version`, el flujo falla antes de compilar.
Las etiquetas subidas a un fork no publican releases. Las ejecuciones manuales
y los PR tampoco las publican. Las versiones con sufijo, como `0.1.0-alpha.1`,
se publican como versiones preliminares.

Este flujo ejecuta `build`, no las pruebas de servidor `runGameTestServer`.
Antes de publicar, comprueba también el mod dentro del juego.

## Créditos y licencia

Smartgo, Iluh7 y MultexYT figuran como autores del mod. Los créditos de Forge están
conservados en [CREDITS.txt](CREDITS.txt).

Los metadatos del mod indican `All Rights Reserved`.
[LICENSE.txt](LICENSE.txt) contiene los avisos y la licencia de Forge incluidos
con la plantilla; no define una licencia propia para SmartCraft.

Y sí, Smart: sube las texturas.
