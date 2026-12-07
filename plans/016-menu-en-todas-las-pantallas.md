# 016 — Menú ⋯ (centro mantenido) en todas las pantallas

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: UX / Familiarity (petición del usuario: «menú desplegable en todas las pantallas»)
- **Estimated scope**: 1 archivo modificado en profundidad + 5 con un método nuevo, ~120 líneas

## Problem

Mantener el centro abre el menú ⋯ (crece desde su fila, 160 ms). Pero **solo** hay menú en filas de álbum/canción, en Now Playing y en Cover Flow. En Home, Ajustes, Música, Extras, Carpetas, Listas, Cronómetro o «Tu música», mantener el centro hace el clic de 400 ms… y no pasa nada:

```java
// firmware/android/app/src/main/java/app/liquidy1/nav/Screen.java:35-36 — actual
    /** Menú ⋯ (centro mantenido). null: no hay menú. */
    public List<MenuItem> menu() { return null; }
```
```java
// firmware/android/app/src/main/java/app/liquidy1/LiquidActivity.java:468-474 — actual
    private void openMenu() {
        Screen s = nav.top();
        List<Screen.MenuItem> items = s.menu();
        if (items == null || items.isEmpty()) return;
        float y = s instanceof ListScreen ? ((ListScreen) s).selectedY() : 160;
        overlay.openMenu(items, y);
    }
```

Un gesto que unas veces hace algo y otras no rompe la confianza (principio de familiaridad y consistencia del HIG).

## Target

El menú ⋯ **siempre** tiene contenido: primero las acciones propias de la pantalla o de la fila (si las hay), después una **separación** (línea de 1 px blanco 15 % con 6 px de margen) y luego unas **acciones globales** fijas, siempre en el mismo orden:

1. «Ir a lo que suena» (`wave`): ida y vuelta (`app.idaYVuelta()`). Si no hay nada que reanudar, «Aleatorio» (`shuffle`, `app.shuffleAll()`).
2. «Centro de control» (`sliders`): `app.cc.open()`.
3. «Bloquear teclas» (`lock`): `app.setLocked(true)`.
4. «Inicio» (`grid`): `app.nav.goHome()`. No aparece en Home.

Acciones propias que se añaden:
- **Home**, fila elegida: Now Playing → «Reanudar desde el principio»; Música → «Cover Flow», «Canciones»; Aleatorio → «Aleatorio de un álbum»; Ajustes → «Brillo» (abre el panel del plan 014 si existe), «Menos movimiento: Sí/No».
- **Listas de Ajustes**, fila de valor: «Restablecer este ajuste» (solo si el ajuste tiene valor por defecto conocido).
- **Carpetas**, fila de carpeta: «Reproducir la carpeta», «Aleatorio en la carpeta».
- **Listas (m3u)**: ya tienen menú; se conserva.
- **Cronómetro**: «Poner a cero», «Vuelta».
- **Pantallas sin nada propio**: solo las globales.

El menú sigue creciendo desde la fila que lo abrió (pantallas de lista) o desde el centro vertical de la pantalla (y = 160) en las demás.

## Repo conventions to follow

- `Screen.MenuItem(label, icon, Runnable)` y `ListScreen.Item.menu(() -> …)`.
- Dibujo del menú: `ui/Overlay.java`, `drawMenu` (filas de 40 px, lente en la elegida).

## Steps

1. `Overlay.java`: admite un separador. `MenuItem` con `label == null` = separador; en `drawMenu` dibuja una línea en vez de una fila (alto 13 px) y en `moveMenu` sáltalo (si la selección cae en un separador, avanza uno más en la misma dirección).
2. `LiquidActivity.openMenu()`:
   ```java
        List<Screen.MenuItem> own = s.menu();
        List<Screen.MenuItem> items = new ArrayList<>();
        if (own != null) items.addAll(own);
        if (!items.isEmpty()) items.add(new Screen.MenuItem(null, null, null));   // separador
        items.addAll(globalMenu(s));
        overlay.openMenu(items, y);
   ```
   y el método `globalMenu(Screen s)` con las acciones globales del Target.
3. Añade `menu()` en `HomeScreen` (según la fila elegida), en `CronometroScreen` y, para filas de carpeta y de ajustes, desde `Screens.folders` y los ayudantes `opt`/`yn` (`.menu(...)` en el `Item`).

## Boundaries

- No cambies las acciones de menú que ya existen (álbum, canción, Now Playing, Cover Flow, listas m3u).
- No cambies cuándo se abre el menú (centro mantenido 400 ms, soltando antes de 3 s).
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Feel check** en el Y1: mantén el centro (~0,5 s y suelta) en Home, Música, Ajustes, una lista de Ajustes, Carpetas, Extras, Cronómetro, Now Playing y Cover Flow:
  - Siempre aparece un menú, que crece desde la fila.
  - Las acciones propias van primero, luego la línea y las globales en el mismo orden en todas partes.
  - La rueda salta la línea separadora.
  - «Inicio» no aparece en Home.
- **Done when**: no hay ninguna pantalla en la que mantener el centro no haga nada.

## Estado 23-11-2026

Hecho (sin probar en el Y1):
- `ui/Overlay.java`: `MenuItem` con `label == null` es un separador (línea de 1 px, blanco 15 %, alto 13 px); `moveMenu` lo salta y el alto del panel lo descuenta.
- `LiquidActivity.openMenu()` ya no vuelve sin nada: acciones propias, separador si las hay, y `globalMenu(s)` con «Ir a lo que suena» (o «Aleatorio» si no hay nada sonando; no aparece en Now Playing), «Centro de control», «Bloquear teclas» e «Inicio» (fuera de Home).
- `HomeScreen`: menú en la fila Música («Cover Flow», «Canciones») y en Ajustes («Brillo», que abre el panel del plan 014, y «Menos movimiento: Sí/No»).
- `CronometroScreen`: «Vuelta» mientras corre, «Poner a cero» parado con tiempo.

- `HomeScreen`: menú en Now Playing/Reanudar («Reanudar desde el principio», solo si hay algo guardado) y en Aleatorio («Aleatorio de un álbum»: un álbum al azar, barajado).
- `Screens`: «Restablecer este ajuste» en `opt` y `yn` (vuelve al valor por defecto; en `opt` también corre su `after`); filas de carpeta con «Reproducir la carpeta» y «Aleatorio en la carpeta» (incluye subcarpetas, en orden de nombre).

Falta: probarlo todo en el Y1.
