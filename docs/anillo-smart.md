# Anillo Smart

## Diseño actual: estructura construida en el juego

La fuente de verdad es `src/main/resources/data/smartcraft/structures/smartportal.nbt`,
copiada del archivo exportado por el jugador en `New World (2)` el 1 de noviembre.
Tiene 13 × 12 × 6 bloques (936 posiciones), siete cabezas, cristales, faroles,
muros, escaleras y losas. `SmartRingTemplate` carga los estados originales y rota
tanto las posiciones como las propiedades de los bloques para las cuatro orientaciones.

El origen sigue en el suelo: X=-6..6, Y=0..11, Z=-3..2. El Smartizador está
en (0,1,-2), las cabezas frontales en Z=-1 y la película roja sin colisión en Z=0.
El ritual conserva su máquina e inventario, rompe los obstáculos y contamina el
suelo con corteza carmesí Smart. Los portales nuevos usan este diseño; los ya
construidos no se reconstruyen automáticamente en el mundo normal.

## Especificación anterior (referencia histórica)

El portal central de la dimensión Smart prepara una explanada de 13 × 7
(X=-6..6, Z=-3..3), a la cota baja del terreno base. Recorta el relieve superior
y no construye columnas de soporte. Al visitar un destino anterior lo adapta
una vez, conservando el inventario del Smartizador central.
La versión 2 de la preparación busca las capas de suelo en los bloques reales
del guardado y exige apoyo sólido debajo de toda la explanada. No usa el nivel
del mar ni la altura estimada por el generador, que pueden diferir en chunks antiguos.
Los destinos preparados por la versión anterior vuelven a nivelarse al entrar.
La preparación 3 admite columnas sin corteza y cuevas poco profundas, busca
primero las capas bajas de terreno y reserva la llegada en (0,1,3), detrás del
marco. Sella las celdas con líquido del borde inmediato para que la lava no
inunde el espacio despejado y desactive el portal. Actualiza también los destinos
de la preparación 2 al siguiente viaje.

La matriz y los materiales descritos a continuación fueron sustituidos por la
plantilla NBT anterior y ya no generan la estructura actual.

El origen es el bloque central del suelo, con Y=0. El frente es Z=-1;
X positivo es la derecha al mirar el frente. `SmartRingLayout.at` rota todos
los desplazamientos para norte, sur, este u oeste.

La plataforma ocupa X=-6..6, Y=0, Z=-1..1. Solo sus cuatro posiciones
X=-2,-1,1,2, Z=-1 llevan smartgorita; el resto son ladrillos de piedra.
El Smartizador está en (0,1,-1). El anillo tiene tres capas: marco frontal
en Z=-1, superficie dimensional roja en Z=0 y marco trasero en Z=1.
La matriz siguiente define el marco frontal:

```text
Y=9  ..BIBSBIB..
Y=8  .BBSBBBSBB.
Y=7  .IBB...BBI.
Y=6  BB.......BB
Y=5  SB.......BS
Y=4  BB.......BB
Y=3  .IBB...BBI.
Y=2  .BBS...SBB.
Y=1  ..BBI.IBB..
```

Las columnas van de X=-5 a X=5. S usa las variantes Smart del ritual;
I usa smartgorita; B usa ladrillos de piedra, con escaleras negras en
algunas celdas del borde. Se mezclan `COBBLED_DEEPSLATE_STAIRS`,
`POLISHED_DEEPSLATE_STAIRS` y `DEEPSLATE_BRICK_STAIRS`, de manera simétrica.
El marco trasero repite la silueta y las escaleras; sus posiciones S llevan
ladrillos de pizarra profunda para mantener exactamente siete cabezas en total.
La capa central usa un borde oscuro continuo que une ambos marcos.

La matriz original y la versión utilizada se conservan en `SmartRingLayout`.
Hay una corrección explícita: la especificación original marcaba ladrillos
en Y=2, X=-1..1 y también pedía portal en esas mismas posiciones. Se deja
libre ese tramo para dar prioridad al interior continuo y a la altura de paso.

La superficie central tiene 56 bloques: Y=1:X=-1..1;
Y=2,3,7:X=-3..3; Y=4,5,6:X=-4..4; Y=8:X=-2..2.
Es roja, animada y sin colisión. Se prolonga detrás del marco, de manera
que las partes vacías de las escaleras dejan ver energía continua. No se
mezclan escaleras y portal en el mismo bloque: ocupan capas distintas.
Las partes opacas del marco ocultan el borde sobrante de la superficie.

## Java

```java
SmartRingStructure structure = new SmartRingStructure(level);
structure.generate(origen, orientacion); // Construye la estructura inactiva.
structure.activate(origen, orientacion); // Valida y llena solo el interior.
```

`generate` recibe un origen de suelo. Durante el ritual, ese origen se calcula
como `machine.below().relative(facing.getOpposite())`: la máquina permanece
en su posición y el nuevo anillo aparece detrás. `replaceRitual` transforma
su base, sin dejar un pedestal de smartgorita debajo de la estructura nueva.
El tramo del piso del ritual fuera de la plataforma se repone con el subsuelo
natural si lo hay; no se extiende la plataforma para cubrirlo.

Un anillo ya construido e inactivo también se activa haciendo clic derecho
en su Smartizador con un Smartcore inestable. Romper el marco o la máquina
apaga el interior. La validación utiliza el mismo plano que la generación.

La superficie central lleva a `smartcraft:smart` desde otra dimensión. Dentro
de la Dimensión Smart permite regresar al punto de origen guardado del jugador.
La llegada se realiza junto a un anillo generado automáticamente, con cuatro
segundos de espera para evitar viajes consecutivos al tocar varios bloques.
Todas las entradas comparten el anillo central de la Dimensión Smart, en
X=0 y Z=0, independientemente de la posición del portal de origen.
