# Optimización de generación del bioma fracturado

La comparación usa Java 17, la misma semilla (`-3358194827771210152`) y las mismas coordenadas. Los tiempos son de planificación de componentes dentro de GameTest, no de FPS ni del tiempo completo de explorar el mundo.

| Trabajo medido | Antes | Después |
| --- | ---: | ---: |
| Planificar 16 islas, 8 recorridos entre chunks | 79,05 ms | 34,72 ms |
| Consultar 96 alturas, 3 recorridos | 2.449,24 ms | 10,20 ms |
| Buscar puentes en 2 celdas, 2 recorridos | 17.896,71 ms | 86,74 ms |

Las huellas de las islas, alturas y puentes coinciden antes y después. Se conservan los sorteos, tamaños, materiales y densidades. Los resultados dependen del hardware, la semilla, los límites de biomas y el contenido de la caché.

## Cambios

- Las alturas interiores omiten el cálculo del relieve original de Minecraft porque su peso en el resultado es cero. En los bordes se conserva la mezcla original.
- Alturas y consultas de bioma se reutilizan en cachés por mundo con límites de tamaño.
- Las descripciones, columnas y planos de las islas se reutilizan entre chunks.
- Islas, puentes y ruinas consultan un índice por chunk en lugar de recorrer todos los bloques del plano.
- Las cachés de puentes y ruinas expulsan entradas antiguas progresivamente en lugar de vaciarse por completo.
- El terreno y la decoración reutilizan posiciones de lectura y evitan cálculos y escrituras redundantes.
- Las cachés por mundo usan claves débiles y no retienen regiones de generación ni chunks.

## Repetir las comprobaciones

Desde PowerShell, con Java 17 disponible para Gradle:

```powershell
.\gradlew.bat '-Dorg.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot' runGameTestServer --offline --init-script scripts/fractured-decoration-tests.init.gradle
```

Para medir la versión actual, añadir `-PworldgenBenchmarkLabel=optimized`. Los resultados quedan en `build/verification/worldgen-optimized.json`; si existe `worldgen-baseline.json`, la prueba compara las huellas automáticamente. No sobrescribir la referencia con la versión optimizada para medir una mejora.

Las pruebas se ejecutan en `build/verification/decoration-world`, separado de las partidas del cliente. Las 12 pruebas pasaron. Incluyen cortes entre chunks positivos y negativos, continuidad de los puentes, conservación del bosque, formas de las islas y su generación natural en chunks nuevos. También se actualizó el reconocimiento de las losas inferiores para que la restauración de luces existentes siga funcionando.
