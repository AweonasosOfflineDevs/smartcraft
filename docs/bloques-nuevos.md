# Guía: agregar un bloque y que suelte su drop

## Contexto

Hasta el 2026-12-21, las 32 cabezas Smart, el metal ruinoso y el Smartizador **no soltaban nada** al romperlos en
supervivencia, ni con un pico de diamante. Tenían su tabla de drops, pero son copias del bloque de hierro
(`Properties.copy(Blocks.IRON_BLOCK)`), que exige la herramienta correcta (`requiresCorrectToolForDrops`), y no estaban
en la lista de ninguna herramienta. Para el juego, ningún pico era el correcto. En creativo no se nota.

Se arregló en `data/minecraft/tags/blocks/mineable/pickaxe.json`, con `#smartcraft:smart_heads` y
`smartcraft:smartizador`. Sirve cualquier pico, también el de madera.

## Pasos para un bloque nuevo

1. **Registro** en `ModBlocks.java`. Si copias piedra, hierro o un mineral, el bloque pide herramienta.
2. **Drop** en `data/smartcraft/loot_tables/blocks/<nombre>.json`.
3. **Herramienta** en `data/minecraft/tags/blocks/mineable/`: `pickaxe`, `axe`, `shovel` o `hoe`.
   - Una cabeza Smart nueva solo va en `data/smartcraft/tags/blocks/smart_heads.json`: el pico ya incluye toda esa lista,
     que también usa el ritual.
4. **Nivel mínimo** (opcional): `needs_stone_tool.json` o `needs_iron_tool.json`. Sin esto alcanza con madera.
5. **Prueba en supervivencia**: ponlo, rómpelo y mira que lo devuelva.

El test `everyBlockCanBeMinedForItsDrop` revisa todos los bloques del mod y dice cuáles no tienen herramienta.

## Drops especiales

- **SmartNonsito**: suelta 9 copias de sí mismo a propósito, así que se multiplica sin límite. No usarlo como ingrediente
  ni moneda de algo valioso.
