# Optimización del Aweonaso Grove

## Mejora adicional: descarte de celdas antes de calcular alturas

La planificación ahora descarta primero las celdas que no pueden alcanzar el chunk. El límite conservador se deriva de la posición máxima de los lagos, los enlaces de 72 bloques, las curvas, las ramificaciones y las orillas. Así se evita construir sus trazados y muestrear alturas lejanas. No se modifican frecuencias, formas ni materiales.

En la misma muestra de generación completa utilizada en `docs/chunk-generation-profile.md`, el Bosque pasó de 9,22 s en el último pase anterior a 6,78 s. La fase de decoración pasó de 7,10 a 3,65 s; las fases incluyen dependencias de chunks vecinos y sus tiempos varían entre ejecuciones. El fracturado se mantuvo en 3,94 s. Son muestras concretas de 2×2 chunks solicitados más sus dependencias, no tiempos garantizados ni mediciones de FPS.

Pasaron las 31 pruebas de generación y la comprobación del perfil completo. En esta ejecución coinciden incluso las huellas completas de bloques e iluminación con la referencia original en ambos biomas. El informe está en `build/verification/chunks-forest-reach.json`. La comprobación adicional muestrea lagos, ríos, arroyos y orillas de 108 combinaciones de semilla/celda, además de comparar el plano recortado con el recorrido completo.

Los resultados y detalles siguientes documentan la primera optimización del Bosque.

Se conservan los sorteos, frecuencias, materiales y formas del bioma. La optimización reutiliza alturas del generador entre lagos vecinos y descarta cauces que no pueden alcanzar la posición o el chunk evaluado. Las cachés por mundo tienen límites y expulsión progresiva; no conservan regiones de generación ni chunks.

También se reutilizan descripciones de las islas grandes, se comprueba el bioma una vez por columna y se evita recorrer columnas fuera del radio de cada isla. Árboles y cascadas reducen pequeñas asignaciones temporales sin cambiar sus decisiones ni formas.

## Medición

Java 17, misma semilla `-3358194827771210152`, mismas celdas y muestras:

| Cálculo | Antes | Después |
| --- | ---: | ---: |
| Planificar lagos y enlaces en tres celdas vecinas | 690,86 ms | 458,97 ms |
| Evaluar columnas de lagos y cauces | 403,72 ms | 108,97 ms |

Las huellas de los trazados y de las columnas coinciden. Son tiempos de componentes, no una medida del tiempo total de explorar ni de FPS. La mejora real depende de la semilla, el hardware y el contenido de las cachés.

## Validación

Pasaron 24 pruebas: las comprobaciones del fracturado y las del bosque, incluidas las cinco copas de árboles conectadas, lagos sellados, ríos y arroyos continuos, cascadas, cristales fuera de las orillas mojadas e islas grandes con sus ruinas y decoración. También se comparó un plano de agua recortado por límites espaciales contra el recorrido completo de columnas, en un chunk con coordenadas negativas.

Ejecutar con el Java 17 local:

```powershell
.\gradlew.bat '-Dorg.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot' runGameTestServer --offline --init-script scripts/fractured-decoration-tests.init.gradle
```

Añadir `-PforestBenchmarkLabel=optimized` para repetir la medición. Los resultados se guardan en `build/verification/forest-optimized.json` y se comparan con `forest-baseline.json` si existe. El mundo de pruebas está en `build/verification/decoration-world`, separado de las partidas del cliente.
