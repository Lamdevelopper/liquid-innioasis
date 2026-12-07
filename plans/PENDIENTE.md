# Lo que falta · después del 23-11-2026

El orden es el de la meta del proyecto: primero la fiabilidad y después la respuesta. La belleza va al final. Cada paso indica dónde está el detalle.

## 1 · Probar en el Y1 (bloquea todo lo demás)

1. Compilar, instalar y recorrer [PRUEBAS-Y1.md](PRUEBAS-Y1.md) de principio a fin.
2. Apuntar cada fallo en [BUGS.md](BUGS.md), con su número de plan.
3. Medir los fps (plan 006) y escribirlos en `APRENDIZAJES.md`. El objetivo es 36.
4. Confirmar que RenderScript funciona en el MT6572 (`Backdrop`, plan 003). Si no funciona, comprobar que se usa el desenfoque barato.

## 2 · Fiabilidad (alta)

| # | Qué | Dónde | Detalle |
| --- | --- | --- | --- |
| F1 | **Bug: desde Calculadora no se vuelve a Solar** | `Atajo.java`, `Inicio.java`, selector Launcher | [BUGS.md](BUGS.md) · 001 |
| F2 | Revisar `Player`: `restore`, `resume`, `shownPosition`, `lastSaved`, sin música o con la tarjeta sin montar | `media/Player.java` | `revision/entrada-estado.md` |
| F3 | Sacar `folderTracks` del hilo de UI, o ponerle un límite de archivos, para carpetas enormes | `screens/Screens.java` | `revision/entrada-estado.md` |
| F4 | Confirmar si el avance rápido (⏮ ⏭ mantenidos) debe funcionar con el menú o el Centro de control abiertos | `LiquidActivity.onHold` | `revision/entrada-estado.md` |
| F5 | No perder el aviso «N canciones listas» si se pulsa ↩ en la pausa final o la pantalla está apagada | `CargaScreen`, `onLibrary` | plan 008 · Estado |
| F6 | Revisar los menús nuevos de Home, Cronómetro y Carpetas con la biblioteca vacía o aún cargando | `HomeScreen`, `CronometroScreen`, `Screens` | `revision/entrada-estado.md` |

## 3 · Respuesta y movimiento (media)

| # | Qué | Dónde | Detalle |
| --- | --- | --- | --- |
| M1 | Que una interrupción parta del valor visible, no del final | `Nav.finish()` (`anim.end()`) | `revision/now-playing.md` |
| M2 | Mantener la mezcla del fondo si cambia la canción a mitad del fundido (hoy hace `snap(0)`) | `NowPlayingScreen` ~l. 217 | `revision/now-playing.md`, plan 003 |
| M3 | Comprobar en el Y1 las coordenadas de `npOrigin`, y que la vuelta use el origen de la apertura | `LiquidActivity.npOrigin` | `revision/now-playing.md` |
| M4 | Marquesina: un solo `Runnable` con `removeCallbacks` en vez de `postInvalidateDelayed` acumulados | `ListScreen` ~l. 272-279 | `revision/listas.md` |
| M5 | `finishAnimations` también termina el aviso, el volumen y la pista | `Overlay` ~l. 192 | `revision/capas.md` |
| M6 | Decidir si Cover Flow rebota en los extremos como Extras o deja solo el clic | `CoverFlowScreen` | `revision/listas.md` · decisión del usuario |

## 4 · Rendimiento y memoria (media o baja)

| # | Qué | Dónde |
| --- | --- | --- |
| R1 | Evitar un horneado por cuadro cuando `tint` o `panelH` se animan (clave de `drawPanel`) | `Look`, `ListScreen` ~l. 146 |
| R2 | Quitar los objetos que se crean en cada cuadro: la clave String de `ArtCache.get` (11 por cuadro en Cover Flow) y el `ArrayList` de `drawMosaic` | `ArtCache`, `HomeScreen` |
| R3 | Reciclar los bitmaps intermedios de `Backdrop` | `library/Backdrop.java` |
| R4 | Que `CargaScreen` no redibuje a 30 fps con «Menos movimiento» | `CargaScreen` ~l. 87 |
| R5 | Poner un límite a `phShaders` | `ListScreen` ~l. 311 |

## 5 · Visual (baja)

| # | Qué | Dónde |
| --- | --- | --- |
| V1 | Usar los iconos del 017 en el carrusel de Extras (36 y 104 px) | `ExtrasScreen`, `Tiles` |
| V2 | Revisar a mano la hoja de contacto de iconos: los 36 px y un contraste de al menos 3:1 en las cuatro apariencias | `fotos/componentes/iconos-ios/` |
| V3 | Comprobar el contraste de la tarjeta de Extras y de la ayuda del brillo (crema al 66 %) sobre fondos claros | `ExtrasScreen`, `BrightnessSheet` |
| V4 | Revisar cómo quedan los iconos de Ajustes del tema tras el cambio de `color_tile` | `liquid_glass.py`, `dist/` |

## 6 · Limpieza (cuando sobre tiempo)

- Lint: `Locale.ROOT` en los `toLowerCase()` (`DefaultLocale`) y `@SuppressLint` para `BLUETOOTH_CONNECT`. Detalle en `revision/build-lint.md`.
- Quitar `BRIGHTS`, que ya no se usa en `ControlCenter`.
- Pasar a `APRENDIZAJES.md` la lección del campo `app` que tapa el paquete `app.liquidy1`.

## Cómo repartirlo entre agentes

- Los grupos 2, 3 y 4 se pueden hacer en paralelo si cada agente se queda con sus archivos:
  - F2, F3 y F6: Player y Screens.
  - M1, M2 y M3: Nav y NowPlaying.
  - M4 y R5: ListScreen.
  - M5: Overlay.
  - R1 a R4: Look, ArtCache, Backdrop y CargaScreen.
- F1 y todo el punto 1 necesitan el Y1 conectado.
- M6 y V2 esperan una decisión o una revisión tuya.
