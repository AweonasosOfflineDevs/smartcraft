# Franco100FPS — Asesino veloz (pasivas de piezas)

Habilidad del conjunto completo (J): La Pulga, ver `docs/franco-la-pulga.md`.
Lógica: `ability/FrancoPassives.java` (servidor). Valores: `ability/FrancoBalance.java`.
Visuales: `client/ability/FrancoPassivesClient.java`.

## Botas — Aceleración cinética

Correr (sprint que realmente avanza) acumula impulso: 0 → 100 % en 5 s. Cuenta corriendo recto, girando,
saltando y esquivando. Recibir golpes, pegar o saltar no lo quitan: solo se pierde tras 1,5 s quieto o
caminando (luego baja en 2,5 s).

| Nivel | Impulso | Velocidad | Daño cuerpo a cuerpo | Efecto |
|---|---|---|---|---|
| 1 Calentamiento | 0–25 % | — | — | chispas detrás |
| 2 Aceleración | 25–50 % | +10 % | — | estela celeste |
| 3 Alta velocidad | 50–75 % | +20 % | +15 % | estela más larga, golpes con chispas |
| 4 100 FPS | 75–100 % | +30 % | +30 % | estela doble blanca/celeste, partículas intensas |

La velocidad se multiplica con la del sprint (y con la de La Pulga si está activa).
HUD: barra de 4 segmentos a la izquierda de la barra rápida.

## Pantalones — Reflejos imposibles

50 % de probabilidad de esquivar por completo un golpe cuerpo a cuerpo o un proyectil. Al esquivar se aparta
de un salto lateral, deja una silueta plateada y suena un destello. Un proyectil esquivado lo atraviesa y sigue
volando (se decide una vez por proyectil). En su pantalla aparece «¡ESQUIVA!» con un brillo plateado.

## Casco — Visión de la Pulga

Marca a los enemigos a 24 bloques con un rombo celeste pequeño sobre la cabeza, visible a través de las paredes;
si está tapado, además un anillo tenue a la altura del cuerpo. Se desvanece con la distancia. Un «ping» suave
(como mucho cada 2 s) cuando aparece un enemigo nuevo. Es solo del cliente: marca lo que el cliente ya conoce.

## Pechera — Falta táctica

Golpe cuerpo a cuerpo por la espalda (cono de ~110°) a un mob hostil: silbato de árbitro, tarjeta amarilla sobre
el mob, empujón hacia delante y cae al suelo aturdido 1,5 s (no camina ni ataca; los creepers se desinflan),
estrellas encima, y luego se levanta. Jefes (`forge:bosses`): no caen, solo se tambalean y quedan aturdidos 0,5 s
con un empujón menor. Un mismo objetivo no puede recibir otra falta en 5 s.

## Tests

`gametest/FrancoPassivesGameTests.java`: niveles del impulso, velocidad, drenaje y caminar; daño extra;
esquiva ~50 % de golpes y proyectiles (y decisión única por proyectil); falta solo por la espalda, aturdimiento
sin ataques, empujón, levantarse, enfriamiento por objetivo y detección de jefes.
