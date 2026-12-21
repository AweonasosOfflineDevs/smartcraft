# CheemsFroger: Abuso de roles

## Uso

Equipar las cuatro piezas, pulsar J (configurable; antes R), elegir permiso, apuntar a una entidad y confirmar con clic izquierdo. Para ADMINISTRADOR sobre uno mismo, confirmar agachado. Clic derecho o J cancelan la seleccion antes del lanzamiento.

Alcance 25 bloques sin atravesar paredes. El servidor mantiene el objetivo seleccionado durante el lanzamiento y vuelve a validar alcance, dimension, equipo, silencio, PvP y relacion de equipos al terminar. No consume recarga si se interrumpe, el objetivo deja de ser valido o no se aplica ningun efecto. Durante el lanzamiento no se puede iniciar otro. Un acierto comienza 60 s de recarga compartida y persistente entre piezas, muerte y dimensiones.

Para pruebas: /smartability reset; desde consola/bloque de comandos: /smartability reset @p. Requiere permisos de operador nivel 2.

| Permiso | Lanzamiento | Area | Jugador / mob / boss |
| --- | --- | --- | --- |
| BAN | 1.5 s | Individual | Dano base 50% vida maxima / ejecucion por dano de combate / dano base 10% vida maxima |
| ADMINISTRADOR | 0.8 s | Individual aliado o uno mismo | Beneficio 20 s / atributos compatibles 20 s / no permitido |
| QUITAR PERMISOS | 1 s | Radio 8 | Ataque -30%, defensa efectiva -25%, 8 s / -50%, -40%, 12 s / -20%, -15%, 8 s |
| MUTE | 1 s | Radio 8 | Bloqueo ofensivo 4 s / bloqueo ofensivo 8 s / dano -40% y bloqueo de especiales compatibles 6 s |
| TIMEOUT | 1.2 s | Radio 6 | Inmovilizado sin ataques 3 s, camara libre / congelado 6 s / velocidad -60% durante 5 s, ataques permitidos |

Las areas son una aplicacion instantanea alrededor de la posicion del objetivo al terminar el lanzamiento. Cada entidad recibe su duracion independientemente, aunque despues salga del radio. Los equipos de Minecraft, uno mismo y las mascotas propias o de companeros se consideran aliados. Los ofensivos excluyen aliados; ADMINISTRADOR excluye enemigos y bosses. PvP desactivado impide los ofensivos sobre jugadores. Las criaturas importantes de ability_protected y las criaturas normales con nombre quedan protegidas frente a BAN. Los bosses se reconocen mediante ability_bosses y su restriccion de viajes entre dimensiones; AdministrativeTarget permite restricciones adicionales para bosses del mod.

BAN usa un tipo de dano propio que ignora armadura, escudo e inmunidad entre golpes, pero conserva invulnerabilidad, proteccion de aparicion, reglas de PvP y eventos normales de combate. Conserva atribucion de muerte y drops normales; nunca llama a discard/kill para ejecutar al objetivo. Absorcion, resistencia administrativa y otras modificaciones de combate pueden modificar el dano base. Los mobs que sobreviven muestran BAN RESISTED. Los jugadores y bosses no se pueden banear, solo reciben el daño. Si sobreviven, el registro de moderación muestra dos entradas, como un log: primero «ERROR · BAN — No tienes los roles necesarios para banear a X» (en rojo) y, medio segundo después, «WARN — X ha sido warneado» (en dorado, con un sonido de campana). La etiqueta flotante del objetivo dice WARN. Si el daño lo mata, sigue siendo «ha sido baneado». El dragon se aborda mediante sus partes.

Administrador es un efecto positivo registrado: ataque +30%, resistencia al dano final +25%, movimiento +20%, velocidad de ataque +20% y 8 puntos de absorcion temporal. A un aliado le da ademas el paquete de la manzana de Notch con la misma duracion (20 s): Regeneracion II, Absorcion IV, Resistencia I y Resistencia al fuego. A si mismo solo el de la manzana dorada normal: Regeneracion II durante 5 s y Absorcion I mientras dure. No acumula modificadores al reaplicarse; renueva su duracion. El sombrero conserva su pasiva de +25% a la duracion de efectos positivos. Leche o expiracion retiran el beneficio y la contribucion no gastada del escudo.

### Autoadministrador

Si CheemsFroger se da ADMINISTRADOR a si mismo le dura **64 s** (51,2 s de base, +25% del sombrero) y, mientras le dure:

- **ADMINISTRADOR queda bloqueado** (ni a si mismo ni a aliados; se avisa en la barra de accion) y nadie se lo puede renovar.
- **Recarga de R:** 8 s en vez de 60 s (tambien la del propio lanzamiento que lo hace autoadministrador). **Cuando el admin termina** (expira, leche o muerte) la recarga de R pasa a ser de **90 s**.
- **BAN:** en radio 6 alrededor del objetivo. Los mobs mueren como siempre; jugadores y bosses no mueren por ejecucion: pierden el 75 % (jugador) o el 25 % (boss) de su vida maxima en vez del 50 % / 10 %. Los mobs con nombre siguen protegidos.
- **TIMEOUT:** radio 12 en vez de 6 y el doble de duracion.
- **QUITAR PERMISOS:** radio 14 en vez de 8 y Wither II durante todo el efecto a todos los del area (medio corazon por segundo; tambien a no-muertos, salvo el Wither y los esqueletos wither, que son inmunes).
- **MUTE:** los mobs normales del area **se pelean entre ellos** durante el silencio: cada uno va a por el silenciado mas cercano (24 bloques) y solo pueden danarse entre ellos, nunca a jugadores ni a otros. Los bosses quedan silenciados el doble (12 s). A jugadores no cambia.

Si un aliado le da ADMINISTRADOR, no cuenta como autoadministrador. El HUD y los anillos de area muestran los radios mejorados.

Sobre las entidades silenciadas aparece un icono de microfono tachado en rojo (pixel art con borde negro).

Defensa efectiva se interpreta como salud efectiva frente al dano final: dano recibido dividido entre (1 - reduccion). Asi funciona tambien en enemigos sin puntos de armadura: -25% significa x1.333, -40% x1.667 y -15% x1.176. El debilitamiento de ataque modifica dano atribuido al atacante, incluidos sus proyectiles.

MUTE conserva movilidad y pasivas. Se bloquean impactos, disparos, proyectiles, colmillos de evocador y nubes nuevas, explosiones y activacion de especiales compatibles. Los bosses conservan sus ataques con dano reducido; sus especiales deben consultar AdministrativeEffects.blocksSpecial o implementar AdministrativeTarget. No se desactiva toda su IA.

El HUD muestra disponibilidad, recarga y lanzamiento; las entidades muestran etiquetas, MUTE/ADMINISTRATOR persistentes y cuenta regresiva de TIMEOUT. Las ondas y particulas son indicadores funcionales. Martillo, corona y demas animaciones elaboradas quedan pendientes de diseno.

Los estados anteriores de BAN temporal y conversion de enemigos se liberan al cargar: no se convierten en ejecuciones nuevas. Los porcentajes, radios y tiempos se concentran en AbilityBalance. No se modifican biomas, minerales ni estructuras.

## Verificacion

Compilacion y seis GameTests de servidor: tres regresiones existentes y tres comprobaciones criticas para categorias/areas/aliados/PvP, lanzamiento/ejecucion/drops/dano porcentual y cancelacion/soporte/escudo/debilitamiento/bloqueo ofensivo. Se evita una ronda amplia de pruebas de contenido ajeno.

## Modelos

Las cuatro piezas proceden de textures/models/cheemsfroger. Consultar cheemsfroger-modelos.md.
