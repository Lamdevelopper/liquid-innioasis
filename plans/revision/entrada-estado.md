# Revisión: entrada y estado

Revisión parcial (tiempo muy corto). Solo se cubrió `LiquidActivity.java`
(enrutado de teclas y energía).

## Arreglado

- `LiquidActivity.java:685` `setSleep(true)` cerraba el menú ⋯ pero dejaba
  abiertos el Centro de control y el panel de brillo. Al despertar a ciegas,
  el centro o la rueda iban a esas capas en lugar de a la pantalla. Ahora
  se cierran al apagar.

## Revisado sin problema

- `onWheel` (303): con la pantalla apagada, la rueda se ignora; el orden de
  las capas es brillo → CC → menú → pantalla.
- `onRelease` (450): ⏮ ⏭ ⏯ siguen funcionando con la pantalla apagada; el
  centro corto despierta, salvo cuando la misma pulsación la apagó (`sleptThisPress`).
- `backlightOff` (702) y `idleSleep` (711) comprueban `sleeping`, así que no
  hacen nada si se ejecutan después de despertar.

## Pendiente (sin revisar)

- `onHold` PREV/NEXT (402): el `seeker` corre aunque haya menú o CC
  abiertos, o con la pantalla apagada. Parece intencionado (avance a ciegas);
  confirmar.
- `media/Player.java` (restore, resume, shownPosition, lastSaved),
  `screens/Screens.java` (folderTracks recursivo en el hilo de UI, opción
  «Restablecer», playList), `CronometroScreen.java` y los menús de
  `HomeScreen`: no se llegaron a revisar.
