# Planes de mejora · Liquid Y1

Auditoría de movimiento y UX del firmware (`firmware/android`) con las guías *apple-design* e *improve-animations*, el HIG de Apple («App icons» y «Design principles», leídos el 22-11-2026) y los mocks de `fotos/firmware/mockups-demo/`. Cada plan es autónomo: lo puede ejecutar cualquiera sin contexto (rutas, código actual, valores exactos, pasos, límites y cómo comprobarlo en el Y1).

Sin git en esta carpeta: los planes llevan fecha en vez de commit.

| # | Plan | Severidad | Estado |
| --- | --- | --- | --- |
| 001 | [Resorte de Cover Flow con amortiguación real 0,85](001-resorte-cover-flow.md) | HIGH | HECHO (sin probar en Y1) |
| 002 | [«Menos movimiento»: solo opacidad](002-menos-movimiento-sin-desplazamientos.md) | MEDIUM | HECHO (sin probar en Y1) |
| 003 | [Now Playing con la portada de fondo y fundido cruzado](003-now-playing-portada-de-fondo.md) | MEDIUM | HECHO (sin probar en Y1) |
| 004 | [Fila de acciones de Now Playing con fundido](004-acciones-now-playing-entran-y-salen.md) | MEDIUM | HECHO (sin probar en Y1) |
| 005 | [Now Playing crece desde lo que lo abrió](005-now-playing-crece-desde-su-origen.md) | MEDIUM | HECHO (sin probar en Y1) |
| 006 | [Sin objetos por cuadro y medir los 36 fps](006-sin-objetos-por-cuadro-y-medir-36-fps.md) | MEDIUM | HECHO (sin probar en Y1) |
| 007 | [Pista de primer uso del Centro de control](007-pista-centro-de-control.md) | MEDIUM | HECHO (sin probar en Y1) |
| 008 | [Pantalla de carga: barra, textos y portadas](008-pantalla-de-carga.md) | LOW + oportunidad | HECHO (sin probar en Y1) |
| 009 | [Fundido visible al apagar la pantalla](009-apagar-pantalla-con-fundido-visible.md) | LOW | HECHO (sin probar en Y1) |
| 010 | [Marquesina sin saltos](010-marquesina-sin-saltos.md) | LOW | HECHO (sin probar en Y1) |
| 011 | [«Reanudar» muestra la posición](011-reanudar-muestra-la-posicion.md) | LOW | HECHO (sin probar en Y1) |
| 012 | [Duraciones con nombre (`Motion`)](012-duraciones-con-nombre.md) | LOW | HECHO (sin probar en Y1) |
| 013 | [Volumen en cápsula de Liquid Glass](013-volumen-liquid-glass.md) | MEDIUM | HECHO (sin probar en Y1) |
| 014 | [Brillo en panel deslizante](014-brillo-en-panel-deslizante.md) | MEDIUM | HECHO (sin probar en Y1) |
| 015 | [Extras como carrusel de tarjetas](015-extras-en-carrusel.md) | MEDIUM | HECHO (sin probar en Y1) |
| 016 | [Menú ⋯ en todas las pantallas](016-menu-en-todas-las-pantallas.md) | MEDIUM | HECHO (sin probar en Y1) |
| 017 | [Iconos con el lenguaje de iOS 26](017-iconos-estilo-ios-26.md) | HIGH | HECHO (sin probar en Y1) |
| 018 | [Motor de audio Liquid y ajustes de sonido de Rockbox](018-motor-de-audio.md) | HIGH | HECHO (probado en Y1; quedan pendientes) |
| 019 | [Perfiles de sonido calibrados, Rock, Brain.fm y Auto](019-perfiles-de-sonido.md) | MEDIUM | HECHO (probado en Y1) |

## Orden recomendado

1. **Arreglos rápidos**: 001 → 002 → 009 → 011.
2. **Medir antes de añadir peso visual**: 006 (deja la línea base de fps en `APRENDIZAJES.md`).
3. **Now Playing**: 003 → 004 → 005 (004 envuelve el pie que cambia 003).
4. **Vidrio y controles**: 013 → 014.
5. **Descubrimiento y carga**: 007 → 008 → 010.
6. **Iconos y Extras**: 017 → 015.
7. **Menú global**: 016 (usa el panel de brillo de 014 si ya existe).
8. **Último**: 012 (renombra duraciones que tocan casi todos los planes).

## Dependencias

- 004 depende de 003 si ambos se hacen (mismo `drawFooter`).
- 015 se ve como debe con 017 (baldosas); funciona sin él con las baldosas actuales.
- 016 enlaza «Brillo» al panel de 014.
- 012 va al final porque toca las mismas líneas que el resto.
- 006 y 003 no se pisan: 006 deja `NowPlayingScreen.drawBackground` para 003.

## Cómo comprobar en el Y1 (común a todos)

- Compilar (PowerShell, en `firmware/android`): `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug`. Lint no debe tener `id="NewApi"` (el Y1 es Android 4.2).
- Instalar: `adb install -r app\build\outputs\apk\debug\app-debug.apk`.
- Captura (las capturas del sistema salen negras en el MT6572): `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`.
- Pulsar sin tocar el aparato (root): `adb shell "sendevent /dev/input/event0 1 <esc> 1; sendevent /dev/input/event0 0 0 0; sendevent /dev/input/event0 1 <esc> 0; sendevent /dev/input/event0 0 0 0"` con 108 rueda abajo, 103 arriba, 232 centro, 158 ↩, 164 ⏯, 105 ⏮, 106 ⏭.
- El Y1 debe estar despierto y con la tarjeta montada en Android (no en modo almacenamiento USB).

Ya están bien y no se tocan: menú ⋯ desde su fila, lente que se llena al mantener, Centro de control que baja y sube por el mismo camino, entradas más rápidas que salidas, interrupción desde el valor visible, y la selección de las listas sin animar (se usa cientos de veces al día).
