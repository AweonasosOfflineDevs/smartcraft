# Rayos dimensionales de las islas

## Isla de prueba

En la Dimensión Smart, con permisos de comandos:

```mcfunction
/smartcraft energy_island_test
```

Genera una isla compacta cerca del jugador, por encima de la superficie. Rechaza el lugar si hay bloques ocupando su volumen. El mensaje indica sus coordenadas. Tiene un único haz central continuo de 72 bloques, con núcleo de 0,85–1,1 bloques y halo de 2,2–2,8 bloques. La profundidad del terreno puede ocultar la parte que queda bajo tierra; la luz respeta la oclusión de los bloques.

## Sistema visual

- Un bloque `smart_energy_emitter` por isla de Tierras Fracturadas; mantiene el aspecto del resonador existente.
- Un único BlockEntity pasivo controla el haz central de la isla, sin ticker de servidor.
- Semilla y parámetros geométricos se guardan en NBT y se sincronizan mediante los paquetes estándar del bloque y del chunk.
- El cliente conserva las cintas luminosas en caché. La apariencia larga usa las tres capas de luz, con halo reforzado. Un núcleo opaco de dieciséis lados ocupa solo los primeros diez bloques bajo la isla, cubriendo la zona de pilares y fragmentos. Es blanco rosado uniforme (`#FFF9FC`), sin sombreado lateral ni franjas de intensidad, y se estrecha durante sus últimos 2,5 bloques para integrarse con la luz larga. El pulso se conserva en el halo.
- Tres capas: núcleo `#FFD6E3`, capa intermedia `#FF4C89` y halo `#E51B50`.
- Luz propia sin textura de beacon: el degradado y las bandas suaves de energía se calculan con geometría y color de vértices, sin PNG adicional ni shaders externos.
- Núcleo y anillos: material opaco sin mezcla, con escritura de color y profundidad. Halo exterior: mezcla aditiva con alfa y sin escritura de profundidad. Los fragmentos tras el núcleo quedan ocultos; los que pasan por delante conservan su visibilidad.
- Pulso suave de baja amplitud. El haz permanece fijo y centrado en la punta inferior de la isla.
- Dos anillos con volumen tubular de sección octogonal: grosor intermedio de 0,22 y 0,20 bloques, situados 1,2 y 0,6 bloques bajo el origen del haz. Giran con la misma fase; el superior conserva sus interrupciones con extremos cerrados. La cantidad de segmentos se reduce con la distancia.
- Dos minipilares rectos de unos 5,2 bloques de alto, con fuste texturizado y remates rúnicos, flotan en lados opuestos a 2,85 bloques del eje, separados de los anillos. Comparten velocidad y balanceo vertical; su órbita es un 50 % más rápida que la de los fragmentos. No tienen entidad física ni colisión.
- Entre 8 y 11 fragmentos de roca de 0,45–0,85 bloques de tamaño, con inclinación permanente y giro, órbita y balanceo suaves. Se concentran a 0,7–1 bloque del eje y en los primeros ocho bloques bajo la isla. Se dibujan como cubos texturizados, sin entidades, físicas ni bloques de colisión.
- La base tiene un realce luminoso visual localizado en un radio de 4,8 bloques desde el nacimiento del haz. Redibuja las texturas expuestas con material emisivo y luz empaquetada máxima, con intensidad que disminuye hacia el borde. No aumenta la luz global ni cambia la iluminación del servidor o la aparición de criaturas. La selección se guarda diez ticks, solo consulta chunks cargados y se limita a 64 bloques por emisor cercano.

## Dónde termina el rayo

El rayo ya no atraviesa todo: se detiene en el **primer bloque que toca y entra un bloque más** en él. Cuentan los
bloques sólidos (con colisión) y los fluidos (agua, Darkgocum, Aguabendita); la hierba, las flores, las telarañas y
las lianas no lo paran. Si no hay nada debajo, conserva su longitud normal (48–120). El cliente lo recalcula cada
segundo (`SmartIslandEnergy.reach`), así que poner o quitar un bloque bajo un rayo lo acorta o lo alarga. La
longitud guardada en el emisor no cambia.

## Generación natural

Todas las islas compactas de Tierras Fracturadas generan un emisor y un solo haz bajo su centro. Las longitudes habituales son de 48–90 bloques y excepcionalmente alcanzan 120. El tamaño y la distribución horizontal se conservan; la altura de las islas nuevas se ha reducido para acercarlas al terreno suavizado. Las islas guardadas conservan su altura.

Los parámetros se inicializan al construir la porción del chunk que contiene el emisor; no se fuerza la carga de otros chunks. Al cargar islas compactas existentes, una actualización diferida verifica su corona y base según la semilla y añade el controlador si falta, sin sustituir construcciones. Las islas de versiones con alturas o formas diferentes no se reconstruyen. Los emisores anteriores adoptan automáticamente el diseño de un solo haz. Los otros biomas, el agua, los portales y el relieve principal conservan sus funciones.

## Distancia y coste

El volumen de renderizado abarca el haz y los minibloques. El emisor puede renderizarse aunque su sección no esté dentro del encuadre, siempre que el efecto sea visible. Hay descarte por frustum, alcance de 256 bloques con desvanecimiento en los últimos 48 y límite global de 64 haces por fotograma. Los minibloques se ven hasta 128 bloques, con límite global de 192 cubos. El efecto depende de que el chunk del controlador esté cargado.

## Comprobación visual en el cliente

1. Generar la isla de prueba y observarla desde el suelo y volando a su alrededor.
2. Mirar los extremos inferiores dejando el emisor fuera del encuadre; no deberían desaparecer por ese motivo.
3. Revisar el haz único, su grosor, halo, transparencia y los cubos flotantes.
4. Alejarse para comprobar la reducción gradual y comparar los FPS.
5. Revisar distintas islas de Tierras Fracturadas y recargar una isla compacta antigua sin emisor.

Las pruebas de servidor comprueban sincronización, persistencia, trazado determinista, dimensiones, variedad, límites de renderizado y ausencia de bloques bajo los rayos. No sustituyen una revisión visual ni una medición de FPS en Minecraft.

Verificación de esta implementación: 39 pruebas de servidor aprobadas, incluida una isla especial generada realmente a través de varios chunks, con un solo emisor configurado. La revisión visual en el cliente y la medición de FPS quedan pendientes.
