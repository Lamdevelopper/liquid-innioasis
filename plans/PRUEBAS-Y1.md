# Pruebas en el Y1 · planes de mejora 001–017

Todo lo de los planes está escrito y compilado, pero **nada se ha probado en el aparato** (23-11-2026). Esta lista junta los «Feel check» de cada plan en un recorrido. Marca cada casilla en el Y1. Si algo falla, apúntalo en el plan con el número.

## Preparar

- [ ] En `firmware/android` (PowerShell): `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat assembleDebug lintDebug`. Compila y no hay `id="NewApi"`.
- [ ] `adb install -r app\build\outputs\apk\debug\app-debug.apk`. El Y1 tiene que estar despierto y con la tarjeta montada en Android.
- [ ] Antes de instalar, guarda una medida del «antes» de los fps si tienes el APK anterior (006).
- [ ] Para ver despacio las transiciones: `adb shell settings put global animator_duration_scale 5`. Al terminar, vuelve a `1`.
- [ ] Captura: `adb shell am broadcast -a app.liquidy1.CAPTURA`, después `adb shell cp /data/data/app.liquidy1/files/captura.png /data/local/tmp/c.png` y `adb pull /data/local/tmp/c.png`.

## 1 · Arranque y carga (008, 007)

- [ ] Fuerza la carga: borra `files/biblioteca.tsv`, ejecuta `force-stop` y vuelve a abrir la app. La barra avanza sin tirones, aparece «… · unos N s» y las portadas entran una a una.
- [ ] Al terminar hay una pausa breve y un fundido a Home con «N canciones listas». ↩ en cualquier momento entra sin esperar.
- [ ] En Home, en la primera fila y sin tocar nada, a los ~1,2 s sale la píldora del Centro de control y se va a los 3 s. Si giras, desaparece al instante.
- [ ] Después de abrir una vez el Centro de control, la pista no vuelve a salir. Sin abrirlo, sale como mucho tres veces.

## 2 · Home (011, 016, 017)

- [ ] Pausa a mitad de una canción y vuelve a Home: «Reanudar» muestra la posición (m:ss) y cabe en pantalla. Al reproducir, desaparece.
- [ ] Mantén el centro en cada fila de Home y suelta: siempre sale un menú que crece desde la fila.
  - [ ] Now Playing: «Reanudar desde el principio».
  - [ ] Música: «Cover Flow» y «Canciones».
  - [ ] Aleatorio: «Aleatorio de un álbum».
  - [ ] Ajustes: «Brillo» y «Menos movimiento: Sí/No».
- [ ] Después de las acciones propias viene una línea y luego las globales, en este orden: «Ir a lo que suena»/«Aleatorio», «Centro de control» y «Bloquear teclas». «Inicio» no aparece en Home. La rueda salta la línea.
- [ ] Iconos (017): a un brazo de distancia, cada uno se reconoce por su color y su forma. A 36 px no hay dientes de sierra. Revisa las cuatro apariencias.

## 3 · Listas, Cover Flow y Extras (001, 010, 015)

- [ ] En Canciones, un título largo se desplaza, se desvanece y reaparece desde el principio. Nunca salta, y los bordes se ven difuminados.
- [ ] Cover Flow: con una muesca, la portada llega y se queda, sin pasarse. Con diez muescas rápidas frena suave. Si das una muesca a mitad de otra, sigue sin frenazo.
- [ ] Extras: la tarjeta grande queda en el centro y las vecinas, pequeñas. En el primero o en el último, una muesca más da un rebote corto con clic. El centro hunde la tarjeta y la abre, y ↩ vuelve con el foco donde estaba.
- [ ] Mantén el centro en Carpetas: «Reproducir la carpeta» y «Aleatorio en la carpeta». En una lista de Ajustes aparece «Restablecer este ajuste».
- [ ] Cronómetro, con el menú ⋯: «Vuelta» mientras corre y «Poner a cero» cuando está parado.

## 4 · Now Playing (003, 004, 005)

- [ ] Desde la fila Now Playing de Home crece desde la portada grande de la derecha. Al elegir una canción en una lista, crece desde la portada de la vista previa.
- [ ] ⏯ mantenido en una lista crece desde el ▶ de arriba a la derecha. Si lo mantienes otra vez, vuelve encogiéndose al mismo punto.
- [ ] Desde la mini tarjeta del Centro de control crece desde su portada.
- [ ] El fondo es la portada desenfocada y oscura, y el texto se lee bien. Con ⏭ el fondo funde en ~180 ms. Con varias ⏭ seguidas, apunta si se ve algún salto (el agente avisó de `snap(0)`).
- [ ] Una canción sin portada muestra un fondo degradado y no da errores. Confirma que RenderScript funciona en el MT6572.
- [ ] El centro sube la fila de acciones (~160 ms). A los 4 s se desvanece (~200 ms). Con centro y ↩ enseguida, la salida parte de donde iba, sin salto.

## 5 · Capas (002, 009, 013, 014)

- [ ] Volumen: la cápsula brota desde arriba a la derecha. En el máximo, una muesca más estira la pista con un clic de tope. A 0 se ve el altavoz tachado. Se lee sobre Home claro y sobre Now Playing oscuro.
- [ ] Brillo (Centro de control → brillo, y Ajustes → Pantalla → Brillo): el panel sube desde abajo y el brillo cambia en vivo. Va de 1 % por muesca en lento a 5 % en rápido. ↩ cancela y el centro guarda.
- [ ] Mantén el centro 3 s: la imagen se oscurece y luego se apaga la luz. Si pulsas el centro enseguida, vuelve sin quedarse a oscuras. ⏮ ⏭ ⏯ siguen funcionando con la pantalla apagada.
- [ ] Activa «Menos movimiento». El Centro de control, el menú ⋯, los avisos, el volumen, el brillo y Extras solo hacen fundido: nada cambia de posición ni de tamaño. Al desactivarlo, todo vuelve a moverse.

## 6 · Rendimiento (006, 012)

- [ ] Al girar 10 s en Canciones aparecen menos `GC_FOR_ALLOC` en `adb logcat` (idealmente 0).
- [ ] `adb shell dumpsys gfxinfo app.liquidy1`: apunta los fps en `APRENDIZAJES.md`. El objetivo son 36.
- [ ] Nada se siente distinto por el 012, porque los valores son los mismos.

## Revisiones automáticas

Los hallazgos de los agentes revisores, tanto los arreglados como los pendientes, están en `plans/revision/`. Léelos antes de probar: lo pendiente es lo primero que hay que mirar.
