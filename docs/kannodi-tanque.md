# Kannodi — Tanque bruiser

Recibe daño, acumula venganza y, cuando está a punto de caer, entra en Euforia.
Habilidad principal (J, conjunto completo): Lactosil (6 tarros de leche teledirigidos que salpican, ralentizan y llueven alrededor si el objetivo ya murió), que evoluciona a Lactoblast MK-IV con la reserva de los Clavos llena; ver `docs/kannodi-lactoblast.md`.

## Base común de armaduras (`item/custom/CharacterArmorProfile.java`)

Todas las armaduras de personaje salen de un perfil compartido. Se forjan desde la armadura de Aweonaso
(netherita +4 por pieza, ver `docs/armadura-aweonaso.md`) y dan +2 de defensa por pieza sobre ella:

| | Netherite | Aweonaso | Base Smartcraft | Kannodi |
|---|---|---|---|---|
| Defensa casco/pecho/piernas/botas | 3/8/6/3 (20) | 7/12/10/7 (36) | 9/14/12/9 (44) | 10/15/13/10 (48) |
| Protección con el set completo | 1× | 1,8× | 2,2× | 2,4× |
| Dureza | 3 | 3 | 3,5 | 5 |
| Resistencia al retroceso (por pieza) | 0,1 | 0,1 | 0,15 | 0,25 (inmune con las 4) |
| Durabilidad (multiplicador) | 37 | 40 | 40 | 50 |
| Encantabilidad | 15 | 15 | 18 | 18 |

Perfiles: CheemsFroger, Franco y Exio usan la base; Kannodi tiene +1 por pieza.
Cada perfil puede añadir atributos extra por pieza (`extra(...)`), que vanilla aplica y quita con el objeto
(UUID fijo por personaje y pieza: nunca se duplican).

## Pasivas (`ability/KannodiPassives.java`, valores en `ability/KannodiBalance.java`)

- **Casco — Euforia.** Al quedar a 2 corazones o menos (un golpe letal lo deja justo en 2) activa EUFORIA 13 s: +50 % de daño de ataque, +30 % de velocidad de ataque, se cura el 100 % del daño real que hace (golpes, proyectiles y clavos), los
  críticos que recibe pierden la mitad de su bonificación (x1,5 → x1,25), no puede morir por daño cubierto,
  crece un 30 % (solo visual) con un rugido, filtro rojo en su pantalla y aura roja con llamas para todos.
  Recarga 180 s (persistente). No cubre `/kill` ni el vacío. Se limpia al terminar, morir, desconectar,
  cambiar de dimensión o quitarse el casco.
- **Pechera — Vitalidad.** +20 de vida máxima (10 corazones), como modificador del propio objeto. Se conserva al
  reconectar (vanilla recorta la vida al cargar; se restaura en el primer tick) y se rellena al reaparecer.
- **Pantalones — Clavos de la Venganza.** Cada golpe de un enemigo carga su daño completo (antes de armadura: cuenta aunque la armadura
  lo absorba todo; una vez por golpe) en una reserva de 100. Llena: indicador dorado «¡LISTO! [N]» y clavos dorados girando. Con la tecla
  (configurable en Controles, por defecto N) cada enemigo a 6 bloques con línea de visión recibe el 60 % de la
  reserva (ignora armadura; Protección sí reduce). Recarga 10 s desde la liberación; la reserva se conserva si
  no la sueltas y se vacía al morir.
- **Botas — Caída nula.** Sin daño de caída desde cualquier altura; suenan el golpe de caída y el bloque.

## Segunda habilidad

`CharacterAbilities.Slot.SECONDARY` existe (registro, recarga propia, activación), pero Kannodi no tiene nada
registrado ahí hasta definir su mecánica.

## Tests

`gametest/KannodiPassivesGameTests.java`: piezas y perfiles, +20 exactos sin duplicar, caída sin daño con
sonido, carga/liberación/60 %/recarga de clavos, Euforia (salva, bonifica, protege, termina, recarga,
`/kill`, quitar el casco) y la ranura secundaria vacía.
