# Villas destruidas y ruinas frecuentes de Tierras Fracturadas

## Agrupaciones decorativas

`SmartDesolateVillages` reserva celdas de 384 x 384 bloques. El 72% de las celdas
intenta encontrar una ubicacion, con hasta diez candidatos dependientes de la
semilla. Se exige terreno seco, apoyos razonables y bioma fracturado en toda
la huella efectiva. El relieve puede impedir que aparezca una villa.

Cada grupo necesita tres o cuatro edificios de 11..15 por 11..13 bloques,
separados alrededor de un centro. Tienen cimientos, paredes incompletas,
ventanas, losas, restos de metal y escombros; no tienen tejados completos.
Los caminos de pavimento roto conectan las parcelas, con tramos perdidos
y bordes irregulares adaptados a la altura real del terreno.

El centro es un gran pozo (75%) o el monumento existente (25%). Alrededor
puede haber hasta dos faroles derruidos, dos columnas caidas y un arco roto
cuando el terreno y el espacio lo permiten. La reserva maxima mide 105 x 105
bloques; el grupo efectivo suele ser menor. Son restos de una villa, sin
aldeanos, puestos de trabajo activos, cofres de botin ni controladores.

## Pozos y faroles grandes

`SmartDesolateRuins` reutiliza los bloques del mod y los faroles/cadenas vanilla.

- Pozo: plaza de unos 17..21 bloques, mas escombros, shaft interior de 5 x 5,
  profundidad de seis a ocho bloques, cuatro pilares desiguales y restos de
  cubierta entre siete y doce bloques sobre la plaza. El brocal tiene losas
  perdidas y material fracturado. El fondo queda seco; no genera fluidos.
- Farol: base de 9 x 9 con apoyos de escaleras, poste de ocho a doce bloques,
  un brazo conservado y otro derribado de once a dieciseis bloques sobre el suelo.
  Las piezas caidas siguen la altura de cada posicion; los pilares horizontales
  rotan tambien su textura. Hay restos de metal, losas, muros y alguna luz activa.
- Columnas caidas: nueve a quince bloques de largo, hasta dos de grosor, con
  roturas y escombros adaptados al terreno.

## Frecuencia de las ruinas aisladas

La cuadricula de `SmartFracturedRuins` pasa de 112 a 96 bloques. La seleccion
base pasa de 55% con descartes de tipos antiguos a 88%, repartida entre los
cinco tipos decorativos. Las dungeons conservan su propio algoritmo y frecuencia.

| Tipo | Probabilidad base antigua por 112 x 112 | Nueva por 96 x 96 | Intentos por superficie, aprox. |
| --- | --- | --- | --- |
| Arco roto | 20,90% | 24,64% | 1,60 veces |
| Puente en ruinas | 12,10% | 21,12% | 2,38 veces |
| Monumento | 2,20% | 12,32% | 7,62 veces |
| Pozo derruido | No existia | 14,08% | Nuevo |
| Farol derruido | No existia | 15,84% | Nuevo |

Son probabilidades previas a validar relieve, agua, bioma y reservas. Las villas
agregan agrupaciones propias y sustituyen las ruinas aisladas dentro de su
reserva. Por eso los multiplicadores describen intentos configurados, no una
promesa de cantidad efectiva ni una probabilidad por chunk. No se cambia la
seleccion de los grandes puentes entre montanas ni de la Torre Monumental.

## Integracion y consistencia

Prioridad: entradas de dungeon e islas existentes, villas, ruinas aisladas,
y despues puentes entre montanas. Los candidatos se comprueban sin pedir
chunks vecinos. Los puentes evitan los volumenes de villas y los bloques de
las ruinas; las villas y nuevas ruinas evitan las entradas de dungeon y las
intersecciones con el plano de las islas. La decoracion vegetal respeta los
espacios excavados de las estructuras, como el interior de los pozos.

Se almacenan planos inmutables y acotados por mundo, indexados por chunk.
La colocacion escribe solo la porcion del chunk actual y conserva entidades
de bloque ya existentes. Las variaciones dependen de la semilla y no del
orden de carga. Los cambios afectan chunks nuevos, sin reformar construcciones
anteriores ni modificar los archivos de entrada hechos por el jugador.

Comandos en la Dimension Smart, con operador:

```mcfunction
/smartcraft tp villa
/smartcraft tp pozo
/smartcraft tp farol
/smartcraft tp arco
/smartcraft tp monumento
/smartcraft tp puente_ruinas
```

Todos admiten `locate` en lugar de `tp`. La llegada a pozos excluye el fondo
del shaft y la llegada a villas busca suelo desde el nivel de la plaza.
Como las ruinas son decoracion de features, estos comandos consultan los
planos propios del mod; no usan el registro vanilla de `/locate structure`.

Las pruebas cubren apoyos en terreno inclinado, escala de los nuevos hitos,
variaciones reproducibles, aumento relativo de densidad base, integridad de
los planos por chunks, reservas de dungeon/islas y una villa natural completa.
La revision visual dentro del cliente sigue pendiente.

## Revisi?n de ruinas decorativas

Las villas reciben paredes con brechas agrupadas, coronaciones incompletas,
vigas ca?das, restos de tabiques interiores y caminos sinuosos. Los puentes
peque?os tienen una rotura central desplazada e irregular, pretiles incompletos,
m?nsulas y escombros apoyados en el terreno. Pozos y faroles presentan remates
desiguales, brazos truncados, restos de cubierta y m?s mamposter?a dispersa.

Respecto a la configuraci?n anterior, los intentos por superficie aumentan
exactamente un 20% para villas, puentes en ruinas, pozos y faroles. Las villas
pasan del 60% al 72% por celda. Las ruinas aisladas conservan la cuadr?cula de
96 bloques; el selector usa pesos 280/288/140/192/216 (arco/puente/monumento/pozo/farol)
y una aceptaci?n de 98,208%. As? se conservan las probabilidades base de arcos
(24,64%) y monumentos (12,32%), mientras los puentes pasan a 25,344%, los pozos
a 16,896% y los faroles a 19,008% por celda. Esta tabla sustituye los valores
anteriores de frecuencia. El terreno y los conflictos todav?a pueden descartar
candidatos; no se garantiza un 20% m?s de estructuras finalmente colocadas.

No se cambia la frecuencia propia de dungeons, torres monumentales ni puentes
entre monta?as. Los dise?os nuevos aparecen en chunks nuevos. La revisi?n
visual dentro de Minecraft sigue pendiente.

Verificaci?n de esta revisi?n: las pruebas de ruinas, apoyos de fragmentos,
aumento del 20% y generaci?n natural de villas pasaron. En la ?ltima suite
pasaron 44 de 45 pruebas; fall? una prueba ajena de recarga de entidades
hostiles (hostileCopiesHaveVanillaAttributesEquipmentAndPersistTheirOwnIds),
que hab?a pasado en las dos ejecuciones anteriores. No se modific? esa prueba.

## Aumento adicional del 30%

Los intentos de villas pasan de 72% a 93,6% por celda. Los de puentes
derruidos, pozos y faroles aumentan otro 30%: 32,9472%, 21,9648% y 24,7104%
por celda respectivamente. Arcos y monumentos mantienen su densidad base.
Para admitir una media total superior a un intento por celda, ahora hay dos
posiciones separadas, cada una con aceptaci?n de 58,2912%. Se conservan
las restricciones de terreno, reservas y bioma. Estos valores sustituyen
la configuraci?n anterior. Dungeons y torres monumentales mantienen su frecuencia.

La decoraci?n superficial de Tierras Fracturadas reduce un 20% las probabilidades
de cristales (3,84% / 2,24% seg?n la zona), brotes (2,88%) y musgo (7,68%
donde lo permite el ruido). Solo afecta chunks nuevos.

Verificacion del aumento adicional: las 45 pruebas pasaron en un mundo nuevo y el JAR compilo correctamente. Informe: build/verification/decoration-density-plus30-final.log.
