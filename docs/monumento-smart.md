# Monumento Smart gigante

El centro del cubo está en **(1280,1536,-1792)** de smartcraft:smart.
El anillo ocupa aproximadamente **1537 × 1537 bloques**. La plataforma central
está en Y=1272 y las ruinas se extienden aproximadamente entre Y=1261 e Y=1700.
El cubo renderizado tiene 288 bloques de lado, antes de aplicar su rotación.

La altura construible de esta dimensión es de -64 a 1983. El terreno natural
conserva sus ajustes de ruido de 384 bloques: el espacio superior se usa para el
monumento, sin extender las montañas hasta esa altura. El Overworld no cambia.
Al cargar chunks antiguos, Minecraft puede recalcular sus mapas de alturas.

Para visitar la plataforma central:

```mcfunction
/execute in smartcraft:smart run tp @s 1280 1273 -1792
```

Para visitar el tramo oriental del anillo:

```mcfunction
/execute in smartcraft:smart run tp @s 2022 1655 -1792
```

## Imagen, nubes y estructura

Desde el suelo se dibuja ring_structure.png alrededor del cubo en la posición
real del monumento. Su perspectiva y tamaño aparente cambian con la cámara.
smart_vortex_2.png conserva el halo atmosférico detrás del conjunto.

Al aproximarse al monumento por el aire, entre Y=880 e Y=1240 aparecen nubes
carmesí y niebla localizada. La imagen se desvanece mientras entra una malla
intermedia simplificada. Cada sección de esa malla cede a los bloques reales
cuando Minecraft ha cargado y compilado su chunk. La capa es completamente densa entre Y=980 e Y=1120. La transición de imagen
a geometría ocurre entre Y=1000 e Y=1100, dentro de ese tramo opaco. La vista
se despeja al salir por Y=1240 y permanece un mar de nubes debajo del observador.
La capa cubre la dimensión Smart a esa altitud, incluido el ascenso desde el portal;
el suelo y las alturas superiores quedan despejados.

La malla intermedia se conserva como respaldo para las partes fuera de la
distancia de renderizado. Es una aproximación de la construcción original;
las modificaciones del jugador se ven en los bloques reales al acercarse.
El cubo mantiene su giro mediante renderizado propio, sin interior ni colisión
de bloques giratorios. Con distancias de renderizado muy cortas puede conservar
su representación lejana para evitar que el plano de recorte lo corte.

## Generación y partidas existentes

SmartMonumentShape calcula solo las columnas de cada chunk. El servidor no
conserva un plano completo de millones de bloques; el cliente utiliza una malla
mucho más pequeña para la transición. Se genera un chunk por tick y se guarda
qué tramos están terminados, para no reconstruir los cambios del jugador.

La versión 2 registra la construcción en la ubicación elevada. Los chunks
generados por la versión anterior se limpian cuando se cargan: se retiran solo
los bloques que aún coinciden con el plano antiguo, conservando contenedores
y cambios de material. No se fuerzan todos los chunks del monumento a permanecer
cargados.

## Verificación

El GameTest verifica la altura ampliada, la escala, los límites de la niebla,
la generación por chunk, los materiales, los contenedores y la persistencia.
La apariencia de las nubes y de la transición necesita revisión en el cliente;
la compatibilidad con shaders externos no se ha verificado.
