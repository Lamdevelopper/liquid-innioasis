# Revisión: Now Playing y navegación

Planes 003, 004, 005 y 012, revisados con el criterio de *apple-design*. La revisión fue corta (unos 10 minutos), así que no cubre todo. Compila (`compileDebugJavaWithJavac`). Nada se ha probado en el Y1.

## Arreglados

- **`nav/Nav.java:52-58` (`pop`)**: Now Playing entraba con `NP_IN` (escala 0,96 desde el origen) pero salía con `POP` (deslizamiento de 24 px) al pulsar ↩ o al llamar a `nav.pop()` desde `LiquidActivity.idaYVuelta` (línea 567, cuando `ret == null`, por ejemplo tras `playAndOpen` o `shuffleAll`). Eso daba caminos distintos de ida y de vuelta. Ahora `pop()` usa `NP_OUT` cuando la pantalla que sale es Now Playing, y vuelve hacia el último `nav.origin(...)`.

## Pendientes (sin tocar)

- **`nav/Nav.java:75-77, 80` (`finish`)**: cualquier tecla o transición nueva llama a `anim.end()`, que salta al estado final en vez de partir del valor visible. Es una decisión documentada («nada bloquea la rueda»), pero ↩ durante `NP_IN` produce un salto: la entrada se completa de golpe y luego empieza `NP_OUT` desde 1. Para que sea interrumpible habría que leer el `alpha` y la escala actuales de `moving` e iniciar la salida desde ese `k`.
- **`screens/NowPlayingScreen.java:217`**: si cambia la canción en mitad del fundido del fondo, `bgPrev = bgNow; bgA.snap(0)` descarta la mezcla visible. La portada anterior, que estaba a medias, pasa a verse entera debajo, y eso es un salto pequeño. Una solución sería no reiniciar el fundido mientras siga en marcha, o componer desde el valor actual.
- **`LiquidActivity.java:552-556` (`npOrigin`)**: el origen depende de coordenadas fijas (172,22 / 348,143 / 348,156 / 438,19 / 440,18). Sin comprobar si coinciden con la fila o el indicador reales en cada pantalla. Además, al volver con `setStack(ret, NP_OUT)` se usa el último pivote, que puede no ser el de la apertura si algo llamó a `origin` en medio.
- **Sin revisar a fondo**: `library/Backdrop.java`, la fila de acciones (004, `NowPlayingScreen.java:87, 128, 159`) frente a `Prefs.reduced()` (solo vi `:275`, que respeta el modo reducido para la traslación), y el uso completo de `Motion` (012).
