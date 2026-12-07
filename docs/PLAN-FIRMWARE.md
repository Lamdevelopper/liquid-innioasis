# Plan de implementación · Liquid Y1

Especificación: `FIRMWARE.md`. Referencia viva: `firmware/simulador/app.js`, cuya pila de pantallas, mapa de botones y umbrales se portan 1:1.

## Arquitectura
- **APK launcher** (`HOME` + `DEFAULT`), `minSdk 17`, Java y vistas nativas, **sin AndroidX**. Carpeta `firmware/android/`.
- Una sola `Activity` con un `FrameLayout` raíz de 480 × 360. Las pantallas son `View` propias, no `Fragment`, para no pagar coste extra en el MT6572.
- Módulos:
  - `input/`: `KeyRouter` traduce los códigos de tecla del Y1 a corto, largo (400 ms) y los umbrales del centro (0,4 s, 3 s y 10 s). Rueda con aceleración en listas de más de 30 y clic configurable con `SoundPool` y `Vibrator`.
  - `nav/`: pila de pantallas, ida y vuelta (`returnStack`), Home fijo de 7 filas.
  - `media/`: un servicio de reproducción con `MediaPlayer` (o el del firmware, si expone `Intent`); cola, repetir, aleatorio, posición persistente y ReplayGain.
  - `library/`: escaneo con `MediaStore` y luego una caché SQLite propia con índice de letras.
  - `ui/glass/`: material Liquid Glass (ver abajo).
  - `settings/`: `SharedPreferences`, exportación `.cfg` y los ajustes nativos de `APRENDIZAJES.md`.
  - `sync/`: Sinc web con NanoHTTPD (servidor local, PIN), solo al activarlo.

## Liquid Glass en el Y1 (36 fps, GLES 2.0)
1. **Precalculado, no en tiempo real.** Al cambiar de fondo o de canción, un hilo de fondo genera con `ScriptIntrinsicBlur` (σ ≈ 1.2) el «vidrio» del panel: lente del canto, especular y atenuación. Es la misma receta que `liquid_glass.py`, portada a Java. Se guarda como `Bitmap` y se dibuja con `drawBitmap`, que es barato.
2. **Píldora, cápsulas y baldosas**: `NinePatch` generado en código (no archivos `.9.png`) o bitmaps al tamaño exacto. Nunca dibujar formas bajo escala (en el Y1 salen borrosas).
3. **Selección**: el estado (negrita, clic, vista previa) cambia en el mismo cuadro; solo la lente se desliza 110 ms y se estira como una gota. Con la rueda rápida, va directa.
4. **Animaciones**: solo `translationX`, `alpha` y `scale` en vistas con `setLayerType(LAYER_TYPE_HARDWARE)` mientras duran. Interpolador propio de curva Bézier (`TimeInterpolator`), porque API 17 no tiene `PathInterpolator`:
   - ida y vuelta: 220 / 180 ms, curva de cajón (0.32, 0.72, 0, 1), escala 0.96 desde el indicador;
   - niveles: 24 px en 140 ms, curva de salida (0.23, 1, 0.32, 1);
   - Centro de control: 280 ms desde arriba con atenuación al 60 %;
   - cambio de canción: fundido de 180 ms;
   - Cover Flow: resorte propio (amortiguación 0.85) con la inercia de la rueda.
   Cualquier tecla cancela la animación y salta al estado final. Con «Menos movimiento», fundidos de 120 ms.
5. **Refracción viva** (opcional, fase 4): un `GLSurfaceView` solo para el Centro de control, si mantiene 36 fps medidos.

## Fases y criterio de hecho
| Fase | Entrega | Hecho cuando |
| --- | --- | --- |
| 0 | Leer los códigos de tecla en el Y1 (`adb shell getevent`) y comprobar el selector Launcher | Tabla de teclas en `APRENDIZAJES.md` |
| 1 | Launcher con Home fijo, listas de Música, Now Playing de serie mejorado, ida y vuelta, botones con la pantalla apagada | Se usa a ciegas un día entero sin fallos |
| 2 | Material vidrio precalculado, temas `config.json` (lee `Themes/`), Cover Flow, letras | 36 fps medidos con `dumpsys gfxinfo` |
| 3 | Taller, Centro de control, energía, cambio de launcher, Sinc web | Volver a Better-Y y a Rockbox sin flashear |
| 4 | Alegría: vúmetro, batería líquida, «Tu mes»; refracción GLES si cabe | Sin perder cuadros ni batería |

## Mejoras futuras (anotadas)

### Siguiente sesión (pedido del 23-11-2026)
0. **Probar en el Y1 la hoja del ecualizador** (instalada solo en el emulador; el Y1 se desconectó): curvas reales de MediaTek y el cambio en vivo.
1. **HECHO y probado en el Y1 (23-11-2026).** La fila dice «1 canción» en singular. **Aleatorio por artista** (fácil): en la pantalla de un artista, primera fila «Aleatorio» con todas sus pistas mezcladas, sin importar el álbum. Reutilizar `Screens.withShuffle` (ya se usa en Listas y Me gusta) en `Screens.artist`.
2. **HECHO y probado en el Y1 (23-11-2026).** El bloqueo se guarda en `Prefs` (`locked`) y sobrevive a reinicios. Bloqueado, no responden la rueda, ⏯, ⏭ ni el volumen, tampoco con la pantalla apagada (sin bloqueo, ⏯ sí funciona con la pantalla apagada). Con la pantalla encendida, ↩ mantenido desbloquea. Con la pantalla apagada por el botón de encendido, ↩ **no llega** (el Y1 duerme): hay que pulsar encendido y después mantener ↩. Bloqueado, el centro 3 s sí apaga la pantalla (sin la barra de apagado ni el apagado a 5 s): la Activity sigue despierta y ↩ mantenido desbloquea a ciegas y enciende la pantalla (probado en el Y1). Para el gym: bloquear y luego centro 3 s. **Bloqueo de teclas real** (medio): hoy `setLocked` solo bloquea dentro de Liquid; con la pantalla apagada ⏮ ⏭ ⏯ siguen funcionando (`LiquidActivity.onRelease` y `media/MediaButtonReceiver`). Con el bloqueo puesto (para el gym), ninguna tecla debe hacer nada hasta desbloquear con ↩ mantenido; tampoco con la pantalla apagada. Guardar el estado en `Prefs` (sobrevive a reinicios), revisar `locked` en `MediaButtonReceiver` y en la ruta de «pantalla apagada», y confirmar en el Y1 que ↩ mantenido llega con la pantalla apagada (dormido de verdad, el Y1 no entrega teclas a la app: puede hacer falta mantener la Activity despierta mientras esté bloqueado, o desbloquear con el botón de encendido).
3. **HECHO 23-11-2026; visto en el Y1 con una portada, sin banda.** RenderScript **sí** funciona en el MT6572. `Backdrop` desenfoca con un margen en espejo y libera las `Allocation` (antes saltaban `rsAssert`). El plan B pasa a ser un desenfoque de caja en Java. Comparar con más portadas al usarlo. **Barra en el difuminado de Now Playing** (picky): en el fondo desenfocado se ve una banda horizontal bajo la barra de estado que en la referencia no existe. Revisar cómo hornea el fondo `library/Backdrop.java` (borde superior del desenfoque o una franja oscura) y dejar el degradado continuo hasta arriba.
4. **Reloj con SF** (ojo con la licencia): SF Pro es de Apple y su licencia solo permite usarla en apps para plataformas de Apple; no se puede incluir en el APK. Alternativas parecidas y libres: **Inter Display** (misma familia que ya usamos, versión de titulares) o los números tabulares de Inter con tracking negativo, que se acercan mucho al reloj de iOS. Decidir con una comparación en el Y1.
5. **HECHO 23-11-2026 (barra probada en el Y1 a los 4,3 s; el apagado real con `su -c reboot -p` no se ha probado).** `KeyRouter.POWER_OFF_MS`, `Overlay.power()` y `LiquidActivity.onCenterLong5s()`. La luz queda al 4 % mientras se ve la barra. **Apagar el aparato con el centro mantenido 5 s** (fácil-medio): hoy el centro solo llega a 3 s (apaga la pantalla) y seguir manteniendo no hace nada. Añadir en `input/KeyRouter.java` un tercer umbral de 5 s (`POWER_OFF_MS = 5000`) que pida confirmación visible: en lugar de texto, una **barra de progreso Liquid Glass** (cápsula de vidrio claro como la del volumen, con el relleno avanzando de los 3 a los 5 s y el filo especular; al soltar, el relleno vuelve atrás desde donde estaba, y al llenarse apaga), con «Mantén para apagar» encima. Debe verse aunque la pantalla se haya apagado a los 3 s (encender la retroiluminación al mínimo mientras se muestra) y apague con root (`su -c reboot -p`, el Y1 tiene SuperSU). Debe funcionar aunque la pantalla ya se haya apagado a los 3 s: mientras se mantenga el centro, la Activity sigue despierta. Guardar la posición de la música antes (`player.save()`). Soltar antes de 5 s no apaga.
6. **Liquid como sistema por defecto** (medio; investigar primero con el Y1 conectado): que al encender el Y1 arranque siempre en Liquid. Hoy depende de que `Inicio` esté fijado como pantalla de inicio («Siempre») y de que `Prefs[inicio]` valga «liquid»; «Ir a serie» lo cambia y Android 4.2 olvida la preferencia de inicio si cambian los launchers (p. ej. al activar Rockbox). Pasos:
   - Comprobar el estado actual: `dumpsys package preferred-activities` y `package-restrictions.xml`, y qué sale tras reiniciar.
   - Opción A (sin riesgo): un `BroadcastReceiver` de `BOOT_COMPLETED` que abra Liquid y restaure `Inicio` como preferido con root (`pm set-home-activity` no existe en 4.2: usar `su -c` para reescribir la preferencia o relanzar el selector).
   - Opción B (más fuerte): «Ir a serie» se vuelve temporal (al reiniciar, siempre Liquid) con un ajuste «Arrancar en: Liquid / el último usado».
   - No desactivar el launcher de serie (`pm disable`): Better-Y lo usa para cambiar a Rockbox y es la vía de rescate.

### Otras
- **La rueda no suena en ningún firmware** (serie, Rockbox ni Liquid); solo Rockbox la hace vibrar (nota del usuario, 23-11-2026). Por investigar:
  - si el Y1 tiene altavoz interno o el clic solo puede salir por los auriculares (Liquid toca el clic con `SoundPool` en `input/WheelClick.java`);
  - por qué Liquid no vibra: `WheelClick` vibra 12 ms solo con Ajustes → Rueda y botones → Vibración activado. Comprobar en el Y1 que `Vibrator` funciona y si 12 ms se notan (Rockbox usa pulsos más largos), y valorar activarlo por defecto como háptica del clic.

## Riesgos
- Que el selector Launcher no admita APK de terceros: instalar con `adb install` y dejarlo como pantalla de inicio.
- El audio del servicio frente al reproductor del firmware: decidir en la fase 1.
- La memoria con carátulas grandes: caché LRU de bitmaps a 300 px.
