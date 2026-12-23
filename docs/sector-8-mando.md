# Sector VIII — Centro de mando

Versión 23 del anillo (2026-12-23). Está al **noreste**, entre la torre del Archivo (292,5°) y la del Hangar (337,5°), partido en dos
mitades por el hueco de 315°. Color: rojo puro (`SCARLET`, `docs/colores-sectores.md`). Con él quedan construidos los 8 sectores.

Desde aquí se gobernaba todo el anillo. Tiene **24 plantas** (tres salas de cuatro plantas en cada mitad) y, colgado en el hueco,
el **Puente de mando**: una cúpula de 72 bloques con un ventanal hacia el Cubo Smart.

## La misión: tres terminales y el Comandante

Tres barreras cierran el puente; cada terminal quita una, en cualquier orden. Coordenadas del mundo:

| Terminal | Dónde | Prueba |
|---|---|---|
| Código | 1664 1542 -2393 (cifrado) | Cuatro diales de color. Cada cifra está en un panel del color de su dial. Un código errado llama a dos drones |
| Relés | 1670 1496 -2387 | Tablero de 3 × 3: tocar un relé lo cambia a él y a los de al lado. Hay que encender los nueve |
| Láseres | 1960 1532 -2136 (se entra por 1909 1531 -2136) | Pasillo con nueve vallas de láser. Tocar uno quita 4 de vida y devuelve a la entrada |
| Consola | 1800 1573 -2313 (puente) | No responde hasta vencer al **Comandante Smart**. En pacífico basta con tocarla |

Paneles del código: radar (1624 1521 -2470), vigilancia (1679 1526 -2436), consejo (1836 1597 -2183) y hangar de drones
(1812 1556 -2228).

**Soluciones:** código 5-2-6-3 (blanco, amarillo, verde, celeste); relés 1, 5, 6 y 8 contando por filas desde abajo.

- Con las barreras puestas se pasa de una mitad a otra por la **pasarela exterior**, delante del ventanal.
- Al caer el Comandante, a los 3 segundos **se abren los blindajes del ventanal y aparece el Cubo Smart**. También se abre la
  jaula que hay detrás del trono (4 cofres de tesoro).
- La consola tiene **7 ranuras**, una por sector, que se encienden cuando la misión de ese sector está completada. La del hangar no
  se enciende: todavía no tiene misión. Los fragmentos de acceso llegarán después (`docs/plan-final-anillo.md`).

## Comandante Smart (`smart_commander`)

420 de vida, 14 de daño y 12 de armadura, con barra de jefe. Además de la lanza da órdenes, siempre con aviso:

| Orden | Aviso | Efecto |
|---|---|---|
| Rayo | 1,7 s con una línea roja; deja de girar 0,6 s antes | 12 de daño y fuego en 34 bloques en línea recta |
| Bombardeo | Siete círculos en el suelo durante 1,6 s | 13 de daño en cada círculo |
| Drones | Campana | Hasta 2 drones centinela |
| Escudo, a media vida y una sola vez | Rugido | Nada le hace daño hasta que caen sus 4 drones (o pasa 1 minuto) |

Si pasa 15 segundos sin rival recupera toda la vida. Suelta darkgonita, diamantes y restos de netherita.

## Dron centinela (`sentinel_drone`)

26 de vida; vuela y mantiene la distancia. Apunta 1,2 s con una línea fina y dispara (5 de daño): **si te escondes, falla**. Hay
tres despiertos en su hangar, que vuelven a los 10 minutos. Los dos mobs tienen huevo y están en el catálogo de Matiasmanco.

## Salas

| Zona | Plantas, de arriba abajo |
|---|---|
| Junto a la torre del Archivo | Comunicaciones, control de entrada, **radar**, depósito |
| | Mapa del anillo en holograma, **cifrado**, **vigilancia**, **relés** |
| | Antepuente, armería, galería de tiro, baterías |
| Puente | Cúpula con balcón, consola, trono y jaula; motores debajo |
| | Observatorio, antepuente, **hangar de drones**, núcleo de datos |
| | **Consejo**, habitación del Comandante, comedor, refrigeración |
| Junto a la torre del Hangar | Sala de guerra, estado mayor, cuartel, **servidores y láseres** |

Para verlo: `/execute in smartcraft:smart run tp @s 1720 1572 -2351 -90 0` (antepuente).

## Implementación

- `worldgen/SmartMonumentSectorEight`: la obra. Usa la planta del Sector II con z invertida; `SmartMonumentFrame` tiene ahora
  también lado este. El puente es `Bridge`, en coordenadas desde su eje.
- `worldgen/SmartLaserFences`: dónde está cada láser según la hora del mundo y nada más, así servidor y cliente coinciden.
  `client/SmartLaserClient` los dibuja. La prueba comprueba que todas las vallas se pueden pasar y que ninguna se pasa sin mirar.
- `dimension/SmartCommand`: terminales, tablero, ranuras, alarmas y jefe, guardado en `smartcraft_command`.
- El anillo cancela a cualquier mob ajeno: lo que un jefe invoque ahí necesita `SmartPrison.admit` antes de aparecer.
- Bloques `SmartTerminalBlock`, `SmartDialBlock`, `SmartRelayBlock`, `SmartSocketBlock` y el cristal de mando. Arte:
  `tools/command-textures.cjs`.
- Mundos existentes: `LegacySmartMonumentV22`. Tests: `SmartCommandGameTests`.

## La imagen lejana del anillo (corregido en esta versión)

`SmartMonumentRenderer` retiraba cada trozo de la imagen lejana solo si encontraba **un** bloque real concreto. Si en ese sitio
había aire (un borde roto, algo que se abre), el trozo no se retiraba nunca y tapaba la vista. Ahora mira hasta ocho por chunk.
Lo que una misión convierte en aire no debe dibujarse en `preview`.
