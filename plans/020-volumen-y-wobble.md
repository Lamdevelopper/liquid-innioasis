# Volumen y wobble del selector — experimento descartado

**Estado:** archivado el 06-12-2026. Se restauró la óptica original; este plan queda solo como registro de la prueba.

**Objetivo:** recuperar grosor visual y elasticidad sin revivir el doble contorno ni el destello tardío.

**Arquitectura:** conservar Canvas 2D y los shaders de bitmap del launcher. La lente toma muestras del panel contextual ya compuesto; la luz interior cubre la forma de la cápsula sin añadir otro filo. El fondo del panel mantiene su difusión en reposo y mientras gira la rueda. Sin WebGL, sin port a un backend nuevo, sin efectos sobre texto ni iconos.

**Comparación:** `respaldo-vidrio-optico/` conserva el estado anterior y las capturas. El respaldo usa un segundo muelle para cambiar simultáneamente esmerilado, tamaño y velo. Ese acoplamiento hace que la cápsula se aclare u opaque aun cuando el desplazamiento ya es pequeño; eliminarlo de esta interacción no implica cambiar los demás controles.

- [x] Limitar la deformación de giro al 12 % de estiramiento vertical y al 4 % de compresión horizontal; conservar la velocidad al invertir la rueda y hacer directos los saltos rápidos y el modo Menos movimiento.
- [x] Separar la luz interior de la fuerza de refracción. La luz no depende de la velocidad; la fuerza de refracción aumenta hasta un 15 % por giro. El esmerilado viene del fondo del panel y no se vuelve a calcular al mover la lente.
- [x] Compilar `assembleDebug`. Prueba del muelle con reloj controlado: 0,74 px de sobrepaso en una muesca de 44 px, continuidad de posición y velocidad al invertir y salto inmediato con Menos movimiento. No es una medición del Y1.
- [ ] Comparar capturas a 480 × 360 con el respaldo, aislando luz y profundidad. Grabar pasos, inversión, desplazamiento rápido y activación durante el movimiento en el Y1; medir intervalos de cuadro y comprobar audio antes de extender el material.

**Fuera de esta iteración:** Ambient global, Glass Lab, presets de controles, cambios en el Centro de control y Now Playing. La calibración visual y de rendimiento requiere el Y1; el build no la sustituye.
