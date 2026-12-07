# Revisión · listas, Cover Flow, Extras y Home (23-11-2026)

Zona: `screens/CoverFlowScreen.java` (001), `screens/ExtrasScreen.java` (015), `screens/ListScreen.java` (010, 006), `screens/HomeScreen.java`. Criterio: skill *apple-design* (resortes estables, velocidad heredada, rebote que vuelve a reposo, «Menos movimiento» solo con opacidad, selección de listas sin animar).

## Comprobado y correcto

- Resortes (Cover Flow ζ 0,85 / 0,30 s; Extras ζ 1,0 / 0,25 s): Euler semiimplícito a 1/240 s (ω·dt ≈ 0,09 y 0,10, muy por debajo del límite de estabilidad 2). El dt por cuadro se recorta a 50 ms (máx. 12 subpasos), así que un cuadro largo no dispara ni explota; con dt pequeño el resto se acumula en `stepDebt`. No hay divisiones, así que no hay NaN.
- Reposo: umbral |Δ| < 0,002 y |v| < 0,01 → se fija en `sel` y se para el bucle.
- Rebote de Extras (6 px, 90 + 160 ms): termina en 0 y pone `bumpDir = 0`; no se lanza con «Menos movimiento».
- Listas vacías: `ListScreen.move` (sel queda 0 → borde), `drawRows` (pista en varias líneas), `drawScroll` solo con más de 7 filas y `Math.max(1, n − ROWS)`; Cover Flow vacío devuelve borde y dibuja «Sin álbumes»; álbum sin pistas al girar: la rueda da borde.
- Un solo elemento: `moveTo` da borde, sin índices fuera de rango. `ExtrasScreen.slot` limita `i` a 3.
- `ArtCache.get(null, …)` devuelve null (Home con álbum desconocido no falla).
- La selección de las listas no anima (salto directo de la lente).

## Arreglado

1. **CoverFlowScreen / ExtrasScreen — `animate(true)` reiniciaba el reloj en cada muesca.** Con la rueda girando más rápido que los cuadros, cada muesca tiraba el tiempo ya transcurrido y el resorte iba a cámara lenta. Ahora solo se reinicia `lastFrame` si el resorte estaba parado (campo `running`).
2. **CoverFlowScreen.onCenter — la velocidad sobrevivía al «llegar al instante».** `pos = sel` sin `vel = 0` hacía que, al girar el álbum en pleno movimiento, la fila saliera disparada de `sel` y volviera. Ahora `vel = 0`.
3. **CoverFlowScreen.moveTo con «Menos movimiento».** Igual: `pos = sel` sin `vel = 0`; si se activaba a mitad de un movimiento, quedaba un resto de desplazamiento. Ahora `vel = 0`.
4. **ListScreen.drawMarquee — la marquesina retomaba a mitad de ciclo.** `marqueeSel` solo se actualizaba si el texto no cabía: al bajar a una fila corta y volver, el texto aparecía ya desplazado (salto). Ahora se actualiza antes de salir, y `onHidden` lo reinicia para que al volver a la lista empiece desde el principio.

Ubicación: `CoverFlowScreen.java` `moveTo` (~l. 89), `onCenter` (~l. 111), `animate`/`running` (~l. 141-150, 170); `ExtrasScreen.java` `animate` (~l. 172-177), `onHidden` (~l. 167), fin de `onDraw` (~l. 239); `ListScreen.java` `onHidden` (~l. 233) y `drawMarquee` (~l. 245-249). `compileDebugJavaWithJavac` pasa. Sin probar en el Y1.

## Pendiente (no tocado: riesgo o fuera de zona)

- `ListScreen.java` ~l. 272-279: cada `onDraw` con marquesina hace un `postInvalidateDelayed`; los dibujos de otro origen (lente que se llena, rueda) añaden invalidaciones que no se cancelan. En las esperas convergen al mismo instante y se fusionan, pero durante el desplazamiento puede haber más redibujos de los necesarios. Mejor: un `Runnable` propio con `removeCallbacks` antes de volver a programarlo.
- `CoverFlowScreen.java` l. 220-226: el atenuado de las carátulas no elegidas al girar (`p.setAlpha(64)`) no afecta a `drawArtPlaceholder`, que pinta con `Look.fill`: los álbumes sin carátula se ven a pleno brillo detrás de la lista. Las líneas 223/225 que guardan y restauran el alfa de `p` no sirven de nada.
- `ArtCache.java` l. 43 (fuera de zona): la clave `a.id + "@" + size + "r" + radius` crea un `String` por llamada; Cover Flow lo llama 11 veces por cuadro (contradice 006).
- `HomeScreen.drawMosaic` l. 132: un `ArrayList` nuevo por cuadro (006); se dibuja poco, impacto bajo.
- `ListScreen.drawMarquee`: si la etiqueta cambia de ancho con la misma fila (Home «Now Playing» ↔ «Reanudar»), el ciclo cambia de longitud y el desplazamiento puede saltar una vez.
- Cover Flow no tiene rebote en los extremos (solo el clic de borde); Extras sí. Coherencia por decidir.

## Arreglado después (23-11-2026, sesión principal)

- `CoverFlowScreen.java`: las carátulas sin portada ahora también se atenúan al girar un álbum (capa con la misma alfa que el bitmap). Compila; falta verlo en el Y1.
- Sigue pendiente: las invalidaciones de la marquesina que se acumulan (`ListScreen`, ~l. 272-279).
