# Integración con JEI

JEI (Just Enough Items) es opcional: SmartCraft funciona sin él, y si está instalado añade sus recetas. Código en
`compat/jei/`; JEI encuentra `SmartCraftJeiPlugin` por la anotación `@JeiPlugin` y es lo único que carga esas clases.

Versión: `jei_version` en `gradle.properties` (15.59.0.212). Es la última de 1.20.1 que no necesita el mod aparte
`mezz_config`: con 15.62 o más nueva JEI no arranca sin él, y los jugadores tendrían que instalar dos mods. En
desarrollo JEI corre siempre (`runtimeOnly`); el mod publicado no lo incluye. `mods.toml` lo declara como dependencia
opcional de cliente (`[15,)`).

## Qué muestra

- **Recetas vanilla** (mesa de trabajo, hornos, cortapiedras, fogata): salen solas, no hace falta nada.
- **Smartizador** (`SmartizadorCategory`): las 31 cabezas, en el mismo orden que el selector. El bloque Smart arriba,
  el Smartcore abajo (el tooltip explica las cargas) y la cabeza como resultado. El Smartizador es el catalizador. En la
  pantalla del Smartizador, el hueco vacío bajo la ranura de resultado abre esta categoría ("Mostrar recetas").
- **Anillo Smart** (`SmartRitualCategory`): el ritual del portal. Base de 3 × 3 (cabezas Smart en las esquinas, que
  van rotando entre todas las de la etiqueta `smart_heads`, y bloques de smartgorita en la cruz), Smartizador encima y
  clic derecho con un Smartcore inestable. No tiene objeto resultado: un texto dice que construye el anillo.
- **Páginas de información** (pestaña "Información" de JEI), con el texto en `jei.smartcraft.info.<clave>`: menas y
  minerales en bruto (dónde generan), cubetas de Agua Smart y Darkgocum, carne y cuy asado, Malla de Frog, Smartcore,
  Smartcore inestable, Smartizador, y las 16 piezas de armadura de personaje (todavía sin receta, solo en creativo).

## Mantenimiento

- Una receta nueva de JSON vanilla o del Smartizador aparece sola.
- Cuando las armaduras tengan receta, quita su página de `addInfo` y la clave `jei.smartcraft.info.character_armor`.
- Un objeto nuevo que sale del mundo (botín, generación) en vez de una receta: añade `info(...)` en `addInfo` y su
  texto en `en_us.json` y `es_es.json`.

Sin probar en el juego: cómo se ven las categorías y las páginas en el cliente. Las pruebas de servidor cargan con JEI
sin errores.
