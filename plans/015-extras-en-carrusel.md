# 015 — Extras como carrusel vertical de tarjetas

- **Status**: HECHO (sin probar en Y1)
- **Commit**: sin git (escrito el 22-11-2026)
- **Severity**: MEDIUM
- **Category**: UX / Missed opportunities (petición del usuario: «en Extras un menú así»)
- **Estimated scope**: 1 archivo nuevo + 1 modificado, ~170 líneas
- **Depende de**: 017 (baldosas de icono) para el aspecto final; puede hacerse antes con las baldosas actuales.

## Problem

Extras es hoy una lista igual que las demás:

```java
// firmware/android/app/src/main/java/app/liquidy1/screens/Screens.java — actual
    public static ListScreen extras(final LiquidActivity app) {
        List<Item> it = new ArrayList<>();
        it.add(new Item("Tu música").icon("stats").chev().onSelect(() -> app.nav.push(stats(app))));
        it.add(new Item("Cronómetro").icon("watch").chev().onSelect(() -> app.nav.push(new CronometroScreen(app))));
        it.add(stock(app, "Fotos", "photo", "com.innioasis.y1/com.innioasis.y1.activity.PhotosActivity"));
        it.add(stock(app, "Vídeos", "video", "com.innioasis.y1/com.innioasis.y1.activity.video.VideoListActivity"));
        it.add(stock(app, "E-book", "book", "com.innioasis.y1/com.innioasis.y1_eBook.ui.main.MainActivity"));
        it.add(stock(app, "Calculadora", "calc", "com.innioasis.y1/com.innioasis.y1_calculator.ui.CalculatorActivity"));
        it.add(stock(app, "Calendario", "cal", "com.innioasis.y1/com.innioasis.y1_calendar.ui.CalendarActivity"));
        return new ListScreen(app, "Extras", it);
    }
```

La referencia del usuario es un carrusel vertical: el elemento enfocado es una **tarjeta grande** (baldosa de icono grande + título + dos líneas de información); los vecinos de arriba y abajo son **pequeños** (baldosa pequeña + nombre) y asoman por los bordes. Es el mismo patrón que tenía el simulador (`firmware/simulador/app.js`, pantalla `extras`: tarjetas `small` / `focus` / `small`).

**Ojo, marcas**: la referencia muestra iconos y nombres de Apple (Ajustes, App Store, Música). `FIRMWARE.md` prohíbe usar marcas de Apple: aquí van las baldosas propias de Liquid (plan 017) y nombres propios.

## Target

Pantalla `ExtrasScreen` (no lista), 480 × 360, sobre el fondo del tema atenuado al 30 %, con la barra de estado de las listas (hora, «Extras», batería).

Tres posiciones visibles:
- **Anterior** (arriba): tarjeta pequeña de 300 × 52, radio 26, centrada en x = 240, borde superior y = 44; baldosa de **36 px** + nombre Inter LG Medium 16, crema 66 %.
- **Enfocada** (centro): tarjeta de vidrio claro de **400 × 150**, radio **32**, centrada en x = 240, borde superior **y = 104**; baldosa de **104 px** a la izquierda (x = 64, y = 127); a la derecha (x = 188) título Inter SemiBold **22** (línea base 160), y dos líneas de información Inter LG Medium 14 crema 66 % (líneas base 186 y 208), cada una con un icono de 14 px delante.
- **Siguiente** (abajo): como la anterior, borde superior y = 268.
- Dos más asomando, recortados por los bordes (y = −20 y y = 332), al 40 % de opacidad.

Información por elemento (dos líneas):
- Tu música: «706 canciones» · «Lo que más suena»
- Cronómetro: «00:00,0» o el tiempo en marcha · «Centro: empezar»
- Fotos / Vídeos / E-book / Calculadora / Calendario: «Del firmware de serie» · un dato útil si es barato de obtener (Calendario: la fecha de hoy «Domingo 22»); si no, «Se abre tal cual · ↩ vuelve».

Movimiento:
- La rueda mueve el foco **una posición por muesca**; el carrusel se desliza con un resorte de razón de amortiguación **1,0** y respuesta **0,25 s** (críticamente amortiguado: sin rebote, porque no hay un gesto de inercia como en Cover Flow), desplazando las tarjetas **y** interpolando tamaño (pequeña ↔ enfocada) según su distancia al centro. Hereda la velocidad si llega otra muesca a mitad (mismo integrador que el plan 001: subpasos de 1/240 s, k = ω², c = 2ζω con ω = 2π/0,25).
- En los extremos, «rubber band»: la tarjeta enfocada se desplaza **6 px** hacia fuera y vuelve (90 + 160 ms `Ease.OUT`), con clic de tope.
- Centro: la tarjeta enfocada se hunde a escala **0,97** durante la pulsación (respuesta al pulsar, 100 ms `Ease.OUT`) y al soltar abre el elemento.
- ⏮ ⏭: primero / último.
- «Menos movimiento»: el foco salta sin deslizar; solo fundido de 120 ms del contenido.

## Repo conventions to follow

- Pantallas propias: `screens/CoverFlowScreen.java` (resorte, `onWheel`, `onPrevNext`, `onCenter`, dibujo con `Look`) y `screens/CronometroScreen.java`.
- Vidrio: `Look.drawPanel`; baldosas: si existe el plan 017, `Tiles.draw(c, name, x, y, size)`; si no, `Look.drawPanel` + `Icons.draw` como hoy en `ListScreen.drawTile`.
- Las acciones existentes (`stats(app)`, `new CronometroScreen(app)`, `app.openStock(component, name)`) se reutilizan tal cual.

## Steps

1. Crea `screens/ExtrasScreen.java` con una lista interna de `Entry { String name, icon; Text line1, line2; Runnable open; }` construida con las mismas acciones de `Screens.extras`.
2. Implementa resorte, dibujo y entrada según el Target.
3. `Screens.extras(app)` devuelve `new ExtrasScreen(app)` (cambia el tipo de retorno a `Screen` y ajusta la llamada en `HomeScreen`).

## Boundaries

- No cambies qué abre cada elemento.
- Nada de iconos ni nombres de Apple.
- Sin dependencias nuevas. Si el código no coincide, PARA e informa.

## Verification

- **Mechanical**: en `firmware/android`, `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug` — compila, sin `id="NewApi"`.
- **Captura**: `adb shell am broadcast -a app.liquidy1.CAPTURA`, luego `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`.
- **Feel check** en el Y1:
  - Home → Extras: tarjeta grande en el centro con baldosa, título y dos líneas; vecinas pequeñas arriba y abajo.
  - Gira: las tarjetas se deslizan y cambian de tamaño suavemente, sin rebote; muchas muescas rápidas no se atascan.
  - En el primero o el último, otra muesca: rebote corto con clic de tope.
  - Centro: la tarjeta se hunde un poco y abre el elemento; ↩ vuelve a Extras con el foco donde estaba.
  - «Menos movimiento»: el foco salta.
- **Done when**: Extras se recorre como en la referencia, con identidad propia.

## Estado 23-11-2026

- Hecho: nueva `screens/ExtrasScreen.java` (carrusel vertical: enfocada 400 × 150 radio 32 en y = 104 con baldosa de 104 px, título SemiBold 22 y dos líneas con icono de 14 px; vecinas 300 × 52 radio 26 en y = 44 y 268 con baldosa de 36 px; dos más al 40 % en y = −20 y 332). Resorte ζ = 1, respuesta 0,25 s, subpasos de 1/240 s y velocidad heredada; tamaño, posición y texto interpolados según la distancia al centro. Rebote de 6 px (90 + 160 ms `Ease.OUT`) con clic de tope; hundimiento 0,97 en 100 ms al pulsar el centro y apertura al soltar; ⏮ ⏭ al primero y al último; «Menos movimiento»: salto sin deslizar, sin rebote ni hundimiento, y fundido de 120 ms del contenido.
- `Screens.extras(app)` devuelve `Screen` (`new ExtrasScreen(app)`), con las mismas acciones (`stats`, `CronometroScreen`, `app.openStock`); se quitó el `stock()` de lista, ya sin uso. `HomeScreen` no necesitó cambios (`nav.push` acepta `Screen`).
- `CronometroScreen`: dos accesores estáticos (`shown()`, `isRunning()`) para la línea «00:00,0» de la tarjeta; con el cronómetro en marcha la tarjeta se redibuja cada 100 ms.
- Baldosas: sin el plan 017 (no hay `Tiles`), se dibujan como squircle de vidrio + `Icons.draw`, con `drawRoundRect` propio (sin `Look.drawPanel`, que cachea un bitmap por tamaño y llenaría la caché al interpolar). Calendario muestra la fecha («Domingo 22»).
- Compila (`assembleDebug`). Lint sin repasar del todo: en ese momento fallaba la compilación por un cambio a medias de otro agente.
- Pendiente en el Y1: aspecto (contraste de las vecinas sobre fondos claros: la tarjeta es de vidrio oscuro también con `Look.lightGlass()`), suavidad a 36 fps, rebote y clic en los extremos, hundimiento al pulsar, foco conservado al volver con ↩, y «Menos movimiento».
