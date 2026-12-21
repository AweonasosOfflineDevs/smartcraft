# Perfil de generación completa de chunks

Se midieron peticiones reales hasta `ChunkStatus.FULL`, incluyendo decoración, iluminación y las dependencias vecinas que Minecraft necesita generar. Cada muestra pide un grupo nuevo de 2×2 chunks. No representa exclusivamente el trabajo de cuatro chunks aislados ni mide FPS, red, renderizado del cliente o fluido después de varios ticks.

## Resultado

Java 17, misma máquina y semilla `-3358194827771210152`, mundos de pruebas separados con chunks de destino sin explorar:

| Zona | Referencia, dos ejecuciones | Optimizado, dos ejecuciones |
| --- | ---: | ---: |
| Bosque, X=65536 Z=-65536 | 10,49–10,51 s | 8,04–9,22 s |
| Fracturado, X=65536 Z=-64768 | 18,67–19,12 s | 3,71–3,91 s |

Es una muestra pequeña, con variación por JIT, GC, cachés y planificación de los hilos. No garantiza esos tiempos en todas las zonas o equipos.

## Cuello de botella observado

Java Flight Recorder mostró llamadas a `NoiseBasedChunkGenerator.getBaseHeight` en 418/597 muestras Java del bosque y 1001/1200 del fracturado. Los principales consumidores eran las alturas consultadas al planificar lagos y los límites de bioma recorridos al planificar puentes y ruinas.

Cada consulta nativa reconstruía el grafo de ruido y evaluaba una celda, aunque otras consultas cercanas necesitaban la misma celda. `SmartNoiseHeightSampler` calcula conjuntamente las alturas de las columnas de esa celda y conserva únicamente los enteros resultantes en una caché limitada por mundo. Los evaluadores son locales a cada cálculo y nunca se comparten entre hilos ni se retienen chunks.

Se conserva el procedimiento y el selector de fluidos de Minecraft 1.20.1. Los generadores con acuíferos, vetas de mineral o una subclase personalizada usan la consulta original. No se modificaron luces, fluidos, tamaños, frecuencias ni materiales para obtener la mejora.

La fase etiquetada `LIGHT` puede esperar decoración de chunks vecinos: su tiempo de espera no es una medida exclusiva del coste de iluminación. En estos perfiles, la colocación de bloques y la iluminación no fueron los consumidores dominantes. No hay evidencia que justifique quitar el brillo del agua.

## Conservación del contenido

- Pasaron las 30 pruebas de generación, incluida la comparación exacta de 96 columnas contra el generador original, con coordenadas positivas, negativas y límites de celda.
- La comparación final de chunks completos pasó. En el fracturado coinciden todas las posiciones y estados de bloques, así como la iluminación.
- En el bosque coinciden exactamente todos los bloques ajenos a troncos y hojas, incluidas estructuras y agua. Las cantidades de bloques luminosos y fluidos también coinciden.
- Las primeras comparaciones completas detectaron diferencias en árboles y luz ocluida por su follaje. Una repetición con las consultas originales, sin la optimización, reprodujo esa variación: 355 posiciones distintas, todas de troncos/hojas. Por eso no se afirma que los árboles entre chunks ya fueran deterministas. Sus cinco diseños y reglas de soporte se comprueban por separado; no se cambiaron en esta optimización.

## Artefactos y repetición

Los informes están en `build/verification/chunks-baseline.json`, `chunks-reference.json`, `chunks-optimized.json` y `chunks-optimized-final.json`. Los archivos `.jfr` correspondientes conservan las muestras originales. El perfil inicial de `optimized` falló la comparación estricta del bosque; la ejecución `optimized-final` pasó la comparación corregida después del control sin optimización.

`scripts/profile-worldgen.init.gradle` activa únicamente la prueba de perfil. Para repetir, utilizar una etiqueta nueva y preparar su carpeta `build/verification/chunk-profile-ETIQUETA/world` con una copia del mismo `level.dat` de referencia, sin archivos de región. La prueba rechaza chunks ya explorados y semillas distintas. Las etiquetas que empiezan por `reference` activan las consultas originales; las demás usan el optimizador y se comparan con `chunks-reference.json`.

```powershell
.\gradlew.bat '-Dorg.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot' runGameTestServer --offline --init-script scripts/profile-worldgen.init.gradle -PchunkProfileLabel=ETIQUETA
```

Los mundos de prueba se encuentran dentro de `build/verification`, separados de las partidas del cliente.
