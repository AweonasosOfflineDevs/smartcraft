# Conducto Smart Adaptativo (`smartcraft:smart_pipe`)

Canal sellado de marco oscuro y cristal casi transparente, lleno de Agua Smart.
Plataforma: Minecraft 1.20.1, Forge 47.4.10.

## Diseño de origen

`textures/models/smart_pipe/` conserva el proyecto de Blockbench, las piezas
JSON y el README originales (namespace provisional `tierras_fracturadas`, sin
registrar). La integración reproduce sus medidas en código: marco de 2 px,
cristal hundido 1 px y líquido de 2 a 14.

## Materiales y texturas (`textures/block/`)

| Material | Textura | Capa de render |
|---|---|---|
| Marco | `smart_pipe_frame.png` (opaco) | `solid` |
| Cristal | `smart_pipe_glass.png` (alfa 9 % de media, máx. 29 %, sin bordes blancos) | `tripwire` (se dibuja después del neón) |
| Agua (neón) | `smart_pipe_neon.png`: la animación de `smart_water_still` pasada a casi blanco (89 % opaca); el color lo da el degradado | `solid` (opaca, sin reordenar), a brillo completo |

**Efecto neón:** el agua se pinta como un tubo de luz. Es rojo intenso en el borde real de la superficie unida y pasa a casi blanco hacia el centro (paradas a 1,5 px y 3,4 px; constantes `MID`, `CORE`, `RIM`, `GLOW`, `WHITE` en `SmartPipeModel`). `SmartPipeShape` marca qué lados de cada cara son borde y cuáles continúan en otra pieza, así que en una fila horizontal la franja blanca corre a lo largo sin cortes en las uniones. El cristal también se dibuja a brillo completo: su leve tono rojo hace de resplandor.

**Capas:** el agua neón es opaca y va en la capa sólida, así Minecraft no la reordena al moverse la cámara. El cristal va en una capa que se dibuja después del agua. **Rendimiento:** las piezas coplanares de cristal y de agua se fusionan, así que dentro de una tubería unida cada cara es un solo cuadro de cristal y uno de agua (antes hasta 9 de cada uno). Si compartieran capa, el orden aproximado de Minecraft hacía que un cristal dibujado antes tapara el neón por parches que parpadeaban al moverse. Las caras de agua que dan a un bloque sólido (conductos empotrados en muros) se ocultan.

**Luz:** el brillo visual del agua (cuadros con emisividad máxima) es
independiente de la luz que emite el bloque, que es nivel 10.

## Fusión

`SmartPipeShape` (código común) construye la geometría a partir de los 26 vecinos:

- Caras: solo donde no hay otro conducto.
- Barras: en aristas convexas (faltan ambos vecinos laterales) o cóncavas (están
  ambos y falta el diagonal). Si no, esa franja de la cara pasa a ser cristal.
- Esquinas: donde las tocan una barra o un cuadro de marco, o en una muesca cóncava.
- Agua: llena cada subcelda cuyo vecindario es todo conducto. Sus caras solo
  aparecen frente al marco o al cristal, nunca entre dos conductos.

`SmartPipeModel` (cargador `smartcraft:smart_pipe`) convierte esas caras en
cuadros, con caché por máscara de vecinos.

## Verificación

`SmartPipeGameTests` comprueba el bloque individual y los cuboides 3×1×1, 1×3×1,
1×1×3 y 2×2×2: ninguna cara en planos compartidos entre conductos, ninguna cara
dentro del volumen y ninguna cara coplanar superpuesta. También comprueba la
detección de vecinos, incluidos los diagonales, y la luz 10. El aspecto en el
cliente (transparencias, orden, brillo) necesita revisión visual en el juego.
