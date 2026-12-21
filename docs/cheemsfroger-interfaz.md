# Interfaz de Abuso de roles

## Activacion

Mantener la tecla configurada (J por defecto) abre la rueda. Mover el raton sobre un permiso y soltar la tecla entra en modo de apuntado. Soltar sobre el centro, pulsar ESC o clic derecho cancela sin gastar recarga. El menu no pausa el mundo. La apertura dura 150 ms, con sonidos distintos de apertura, seleccion y cancelacion. Los iconos y el sombrero son pixel art nativo, sin recursos descargados ni texturas borrosas al escalar.

Al apuntar, el servidor devuelve validez, nombre, categoria, salud, distancia, duracion y numero de enemigos alcanzables. Las consultas estan limitadas a una cada cuatro ticks. El target verde es valido, rojo invalido y dorado fijado durante el lanzamiento. Se mantiene el alcance de combate de 25 bloques: la previsualizacion puede detectar hasta 48 para mostrar claramente objetivos fuera de alcance, sin permitir ejecutarlos. No atraviesa paredes.

Clic izquierdo confirma. Clic derecho cancela la seleccion o un lanzamiento aun pendiente. Agachado + clic izquierdo aplica ADMINISTRADOR a uno mismo. El servidor conserva las validaciones existentes; los mensajes nuevos no seleccionan entidades ni aplican dano directamente.

## Area visible

El anillo proyectado sigue al objetivo al apuntar y lanzar. Al ejecutar, queda fijo en el origen real de la onda, con color y radio del permiso. Su vida viene del ultimo vencimiento de los efectos realmente aplicados: hasta 12 s para QUITAR PERMISOS, 8 s para MUTE y 6 s para TIMEOUT; menos si las categorias afectadas tienen duraciones inferiores. Si todos los afectados cargados mueren o pierden el efecto, se retira antes.

Es exclusivamente visual: entrar en el circulo despues no aplica nada y salir no elimina el estado. Se sincroniza con los jugadores de la dimension, incluidos quienes entran mientras siga activo. El terreno se muestrea en cliente con cache; no se consultan colisiones de suelo en cada frame salvo cambios suficientes de posicion/radio.

## HUD y registro

Indicador compacto centrado sobre la barra de inventario, con sombrero, titulo, cuatro puntos de piezas, disponibilidad, barra de recarga y tiempo de lanzamiento. Se muestra con cualquier pieza del conjunto, durante el apuntado o si queda recarga. La tecla mostrada respeta la configuracion de controles. El panel de objetivo aparece a la izquierda para dejar libre la mira y las barras de salud/armadura.

OFFLINE / MODERATION LOG muestra hasta tres avisos durante cinco segundos, con color e icono propios. No llena el chat. Los avisos de errores/cancelaciones tambien se muestran ahi.

## Identidad de los permisos

- BAN: martillo espectral 3D descendente que sigue al objetivo durante el lanzamiento, onda roja y sello BANNED o BAN RESISTED.
- ADMINISTRADOR: corona dorada 3D giratoria y particulas verdes/doradas durante el beneficio.
- QUITAR PERMISOS: onda naranja y simbolo pixelado de espada/escudo rotos.
- MUTE: onda violeta y microfono tachado persistente.
- TIMEOUT: onda celeste, reloj espectral y cuenta regresiva sobre las entidades congeladas; SLOW para bosses.

Los efectos visuales no alteran dano, radios, duraciones ni recarga. Protocolo de red de habilidades version 3: cliente y servidor deben actualizarse juntos y reiniciarse.

## Verificacion de esta entrega

Compilacion y JAR actualizados. Pasaron las seis comprobaciones de servidor existentes, sin ampliar la bateria de pruebas. El cliente se inicio y entro al mundo aislado con el protocolo de habilidades version 3. La herramienta de control de ventanas sigue fallando al iniciar (failed to write kernel assets), por lo que no se afirma una inspeccion visual manual de la rueda o de los efectos.

## Cinemática de lanzamiento

Al confirmar un permiso válido, el servidor primero manda la pose (CastVisual etapa 3, AbilityBalance.CAST_POSE = 29 ticks = 1,45 s) y solo después empieza la carga normal (etapa 0: anillo, martillo, etc.), para que esos efectos se vean con la cámara normal. Durante la pose el lanzador sube la mano principal sobre la cabeza y la extiende hacia un lado, la otra mano queda abajo y atrás, y todos los clientes cercanos la ven. El cliente del lanzador pasa a un primer plano casi frontal (de la cintura arriba, con zoom), con barras negras y HUD oculto, y al terminar restaura su cámara. Si el lanzamiento se cancela durante la pose, la cinemática termina. Código: client/ability/ModerationCinematic.java.
