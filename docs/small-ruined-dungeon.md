# Torre pequena y dungeon: plantilla para revision

Este documento describe el borrador fijo inicial. La implementacion actual
usa el complejo procedural descrito en `procedural-underground-dungeon.md`.
El borrador no participa en la generacion natural.

Plantilla preparada: `smartcraft:small_ruined_dungeon`.
No sustituye todavia las torres naturales y no se ha colocado en ningun mundo.

La plantilla mide 43 x 54 x 43 bloques. Une `dungeon1` (parte inferior,
9 x 33 x 9) en (17, 2, 17), y `dungeon2` (parte superior, 9 x 19 x 9)
en (17, 35, 17). Los originales siguen en el mundo `New World (34)`.
La escalera conserva su secuencia de cuatro pasos al unir ambas partes.
Solo se abre una salida de tres bloques de ancho al sur de su extremo inferior.

Las seis salas son entrada, combate, cripta, almacen, santuario y recompensa.
Los pasillos tienen tres bloques de ancho y cuatro de alto. La distribucion
forma un circuito con dos ramas conectadas al santuario. Tiene tres cofres
con las tablas existentes `fractured_tower_common`, `fractured_tower_improved`
y `fractured_tower_reward`, y dos generadores rompibles (zombis y esqueletos).
Sus reglas de luz permiten funcionar con las linternas decorativas.

Reproducir y verificar: `node scripts/build-small-dungeon.cjs`.
El script comprueba limites, lectura posterior del NBT, acceso desde la base
de la escalera a las seis salas y acceso lateral a los tres cofres. No verifica
en el motor la escalera original ni sustituye una revision visual en Minecraft.

Cuando el usuario solicite colocar la vista previa, se puede usar el comando
vanilla `/place template smartcraft:small_ruined_dungeon X Y Z` en una zona
libre y con una altura que deje espacio para sus 54 bloques. La posicion
es la esquina minima de la plantilla, no la entrada. La plantilla contiene
aire interior para excavar y omite las posiciones exteriores para conservarlas.
La interfaz del bloque de estructuras no puede guardar de nuevo sus 54 bloques
de altura en una sola seleccion; el archivo completo ya queda exportado en
`src/main/resources/data/smartcraft/structures/small_ruined_dungeon.nbt`.
