# Revisión: capas superpuestas

Archivos: `ui/Overlay.java`, `ui/ControlCenter.java`, `ui/BrightnessSheet.java`, `ui/Anim.java`.
Criterio: skill `apple-design`. El trabajo se cortó a las 7:59, así que la revisión no está completa.

## Arreglado
- `ui/Overlay.java:142` `openMenu`: `menuSel = 0` podía caer en un separador si el menú empezaba con uno. Ahora avanza hasta la primera fila con texto.
- `ui/Overlay.java:158` `moveMenu`: si llegaba una muesca con el menú ya cerrado (`menu == null`, porque `closeMenu` lo anula al instante), saltaba una NullPointerException. Ahora devuelve false.

## Pendiente (no tocado)
- `ui/Overlay.java:161-165` `moveMenu`: salta un solo separador. Con dos separadores seguidos, la selección cae en el segundo. Con un separador al final no hay problema, porque se queda en `menuSel`.
- `ui/Overlay.java:276` `drawVolume`: la cápsula crece desde su esquina (0,94 → 1) solo al entrar (`volumeA.target() == 1f`); al salir solo se funde. La ida y la vuelta no siguen el mismo camino. Además, si se interrumpe la salida, la escala salta de 1 a 0,94·a. Para arreglarlo basta con quitar la condición `target() == 1f`: la escala seguiría siempre a `a`. Lo dejo para quien sea dueño del plan 013.
- `ui/Overlay.java:192` `finishAnimations`: termina el menú y el asomo, pero no el aviso, el volumen ni la pista. Es aceptable, porque no bloquean la entrada.
- `ui/BrightnessSheet.java:129`: el mando salta al valor nuevo y el relleno lo sigue en 80 ms (`fillA`), así que mando y relleno se separan un momento. Es intencionado según el comentario; hay que confirmarlo en el Y1.
- `ui/BrightnessSheet.java:132`: el texto de ayuda es crema al 66 % sobre un panel de opacidad 0,62. Su contraste sobre fondos claros hay que verlo en el Y1.
- `ui/ControlCenter.java` y `ui/Anim.java`: no los revisé por falta de tiempo.
