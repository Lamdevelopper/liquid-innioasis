# Liquid Y1 — firmware Liquid Glass para el Innioasis Y1

*Nombre provisional. Borrador del 22 de noviembre de 2026.*

> **Meta:** la personalización de Rockbox, con la navegación y la UX de Apple, y la confiabilidad del Innioasis original.

Un firmware para el Innioasis Y1 que conserva la navegación original del reproductor (la lista a la izquierda y la vista previa a la derecha) y le añade lo que un tema no puede dar: la música que suena como protagonista, Cover Flow, un Centro de control y un material Liquid Glass de verdad. El tema Liquid Glass de este repositorio llega hasta donde llega el firmware de serie; este proyecto empieza justo ahí.

## Por qué hace falta un firmware

El tema ya resolvió el material, la tipografía y los iconos, pero choca con límites que solo el software del aparato puede quitar:

| Lo que queremos | Por qué un tema no puede |
| --- | --- |
| La carátula de lo que suena en Home y como fondo de Now Playing | El tema solo admite dos imágenes fijas (`desktopWallpaper` y `globalWallpaper`) |
| Cover Flow, pantalla de Apps, Centro de control | La disposición de cada pantalla la decide el firmware |
| Iconos junto a cada fila del menú | El firmware no los dibuja; hornearlos en el fondo se desalinea al desplazarse |
| Panel claro u oscuro según lo que hay detrás | El tema elige una sola apariencia |
| Fondo nítido y estable | Better-Y desenfoca el fondo (`WallpaperBlur`) y lo guarda en caché por nombre de archivo |

## Referencias

Dos conceptos de iPod con Liquid Glass. Qué tomamos de cada pantalla:

| Referencia | Qué muestra | Qué tomamos |
| --- | --- | --- |
| Home con aurora (claro) | Panel de vidrio claro, encabezado con nombre y estado, seis opciones con icono, píldora blanca | Estructura del menú, iconos por fila, encabezado dentro del panel |
| Home con «Age of Fluctuation» (claro) | A la derecha, la carátula a sangre con título y artista abajo a la derecha | Vista previa viva: la carátula ocupa todo el lado derecho |
| Home con «Lights Out» (oscuro) | El mismo panel, oscuro, porque la carátula es oscura; selección gris | **Apariencia adaptativa** según el contenido |
| Apps | Lista vertical de apps; la enfocada crece a tarjeta con información en vivo (canción, artista, álbum); las vecinas se reducen | Carrusel de apps con widget en la enfocada |
| Now Playing taupe | Fondo de color plano sacado de la carátula, carátula con sombra, título, artista, álbum, «5 de 7», tiempos, favorito, salida de audio, letras y cola | Pantalla completa de reproducción |
| Centro de control | Botones redondos (Wi-Fi, señal, avión, no molestar), cápsulas de Bluetooth y temporizador, mini reproductor | Centro de control |
| Now Playing «Houdini» (oscuro) | Degradado con el color de la carátula y la carátula difuminada a la derecha; título en negrita, artista en regular, barra fina, mínimo de controles | Variante compacta y oscura de Now Playing |

| Innioasis Y1 real | Lista a la izquierda, ventana de vista previa a la derecha, barra con «Home», Bluetooth y batería; rueda con ↩/⊞ arriba, ⏮ y ⏭ a los lados, ⏯/■ abajo y botón central | La disposición base y **el mapa de botones físicos** |

La mezcla elegida: **el Home de la referencia** (lista de vidrio con iconos y vista previa a la derecha) **más la pantalla de Apps en carrusel**, sobre la disposición y los botones del Innioasis.

En todas: la barra de estado va dentro del vidrio, los textos tienen dos pesos como mucho, y el color sale siempre de la carátula o del fondo, nunca de la interfaz.

## Principios

0. **La UX manda.** Es un Innioasis, no un iPhone: un reproductor de música que se usa con una mano y muchas veces sin mirar. Si un efecto visual cuesta cuadros, latencia o claridad, se quita. Tres ejes, en este orden:
   - **Música práctica, casi a ciegas.** Lo diario se hace por posición, botones, sonido y vibración, no leyendo.
   - **Sincronizar sin dolor.** Música, listas y podcasts llegan desde el navegador del ordenador o del teléfono.
   - **Todo el poder de Rockbox, fácil.** Lo que Rockbox hace bien pero esconde tras menús técnicos, en lenguaje llano y por niveles.
1. **La navegación del Innioasis se queda.** Lista a la izquierda, vista previa a la derecha, rueda para moverse, centro para entrar. Se prefiere a la de Rockbox.
2. **El contenido manda.** La carátula y la música son lo que se ve; la interfaz es una capa de vidrio encima.
3. **Liquid Glass claro y adaptativo.** El contenido se ve nítido a través del material. El vidrio se reconoce por la lente del canto y los brillos con luz vertical. Se vuelve claro u oscuro según lo que tiene detrás, como en el HIG.
4. **Sobrio.** El color sale de la carátula o del fondo; un solo acento para la acción principal.
5. **Respuesta inmediata.** Cada giro de la rueda se ve en el mismo cuadro, y ninguna animación bloquea la siguiente pulsación.

## Pantallas

Medidas a 480 × 360, derivadas de las proporciones de las referencias.

### Barra de estado

- Dentro del panel de vidrio, no como franja aparte.
- **La hora siempre está a la vista.** En Home no hay título: la hora ocupa su lugar a la izquierda. En el resto, el nombre de la pantalla a la izquierda y la hora a la derecha, junto al estado de reproducción y la batería. Formato de 24 o 12 h en Sistema → Fecha y hora.
- Opcional (Pantalla → Barra de estado): «Hora y canción» añade el título de lo que suena donde hay sitio.
- En el Centro de control se amplía con fecha, Wi-Fi y porcentaje de batería.

### Home

- **Panel de vidrio** a la izquierda, de unos 230 px de ancho (≈ 48 % de la pantalla), con el encabezado arriba.
- **Menú principal mixto** (ver abajo). Cada fila lleva un icono monocromo de 16 px a la izquierda, con un paso de 44 px. Las siete filas caben sin desplazarse.
- **Selección:** una lente de vidrio que **salta a la fila nueva en el mismo cuadro**, sin deslizarse: se mueve cientos de veces al día y cualquier animación la haría sentir lenta. Es blanca sobre panel claro y gris sobre panel oscuro.
- **Vista previa viva** a la derecha:
  - en Now Playing y Recientes, la carátula a sangre, con título y artista abajo a la derecha sobre un degradado de atenuación;
  - en el resto, el fondo de pantalla.
- **Apariencia adaptativa:** el panel pasa a claro o a oscuro según la luminancia de la carátula o del fondo que tiene detrás, con una transición suave al cambiar de canción.

### Menú principal

Mezcla de la referencia y del Innioasis con un criterio: **es un reproductor de música con rueda, no un teléfono**. Arriba va lo que se usa a diario con una mano; lo ocasional se agrupa. Es el mismo criterio del iPod Classic, que tenía «Shuffle Songs» y «Now Playing» en el menú principal y lo demás en «Extras».

| # | Fila | De dónde viene | Qué muestra la vista previa | Dentro |
| --- | --- | --- | --- | --- |
| 1 | **Now Playing** | Ambos | La carátula a sangre con título y artista | Now Playing. **Siempre en su sitio:** sin nada sonando se llama «Reanudar» y muestra lo último escuchado; el centro lo reanuda en el punto exacto |
| 2 | **Música** | Innioasis | Mosaico de carátulas recientes | Recientes (primero), Artistas, Álbumes, Canciones, Listas, Géneros y Cover Flow |
| 3 | **Aleatorio** | Innioasis | Carátulas barajándose | Reproduce toda la biblioteca en aleatorio con un solo clic, sin submenú |
| 4 | **Podcasts y libros** | Innioasis | La portada del episodio o libro en curso y lo que queda | «Seguir escuchando» arriba, luego Podcasts y Audiolibros |
| 5 | **Radio FM** | Innioasis | La frecuencia en grande (la última usada) | Sintonizador y emisoras guardadas |
| 6 | **Extras** | Referencia («Apps») | La app enfocada del carrusel | Vídeos, Fotos, E-Book, Juegos, herramientas (calendario, calculadora, cronómetro, metrónomo, afinador), Archivos y Estadísticas |
| 7 | **Ajustes** | Ambos | Dispositivo Bluetooth y batería | **Taller** (lo potente de Rockbox, primero), Sinc web, Bluetooth, Ajustes y Ayuda |

Por qué así:

- **Posiciones fijas.** Ninguna fila aparece, desaparece ni cambia de orden. Con el tiempo, «tres clics hacia abajo y centro» es siempre Aleatorio, aunque el aparato esté en el bolsillo.
- **Siete filas** caben sin desplazarse a 44 px de paso, así que los iconos de fila nunca se desalinean y todo el menú se ve de un vistazo.
- **Recientes** de la referencia vive dentro de Música (primera entrada) y, para lo inmediato, en la fila 1 como «Reanudar». Así cubre su función sin ocupar una fila.
- **Centro de control** deja de ser fila: **en Home, estando en la primera fila, tres muescas seguidas hacia arriba lo hacen bajar**, como deslizar desde arriba en iOS. Con cada muesca asoma un poco y, si se para, vuelve a esconderse; el impulso de subir por el menú no cuenta, así que nunca se abre por pasarse una muesca; también está en Ajustes. Así Bluetooth y el temporizador quedan a un gesto sin gastar un botón. El primer arranque enseña el gesto.
- **Bluetooth** tiene más sentido en el Centro de control (cambiar de auriculares es frecuente), con la configuración completa dentro de Ajustes.
- **Vídeos, Fotos, E-Book, Calendario, Calculadora y Archivos** se agrupan en Extras porque en un reproductor se usan poco y ocupaban media lista.
- **Ayuda** pasa a Ajustes; se consulta una vez.

### Música → Recientes

Primera entrada de Música: álbumes, listas, episodios y emisoras escuchados hace poco. Usa la misma lista con carátula en la vista previa, y el centro reanuda en el punto exacto.

### Extras

- **Carrusel vertical** (la pantalla «Apps» de la referencia): Vídeos, Fotos, E-Book, Juegos, Calendario, Calculadora, Cronómetro, Metrónomo, Afinador, Archivos y Estadísticas.
- La app enfocada crece a **tarjeta de vidrio** con su icono y un widget en vivo: Fotos muestra la última foto; Calendario, el día; E-Book, el libro y la página; Vídeos, el último visto.
- Las vecinas se ven más pequeñas y atenuadas encima y debajo.

### Now Playing

Dos apariencias, que elige el usuario o el firmware según la carátula:

| | **Completa** (referencia taupe) | **Compacta** (referencia Houdini) |
| --- | --- | --- |
| Fondo | Color plano sacado de la carátula | Degradado del color de la carátula con la carátula difuminada a la derecha |
| Carátula | ≈ 140 px, **inclinada en perspectiva con reflejo**, como en el Innioasis | La misma carátula inclinada |
| Texto | Título, artista, álbum y «5 de 7» | Título (negrita) y artista (regular) |
| Progreso | Barra fina con tiempo transcurrido y restante | Barra fina, sin tiempos |
| Acciones | Favorito, quitar de la cola, salida de audio (auriculares Bluetooth), letras, cola | Reproducir/pausa y más (⋯) |

- Los colores se calculan una vez por pista. La legibilidad la asegura una capa de atenuación, con al menos 4.5:1.
- Los títulos largos se desplazan despacio y solo cuando la pantalla está quieta.
- **Letras a pantalla completa:** al activarlas, ocupan la parte superior a 18-21 px y ocultan la carátula y el título. Sobre la carátula pequeña, a 12 px, no se leían.
- El **centro** abre la fila de opciones del Innioasis, que ya funciona bien: **Me gusta, Aleatorio, Letras y Repetir**. La rueda elige (sin tocar el volumen), el centro activa, ↩ cierra, y se cierra sola a los 4 s sin uso. Los estados activos quedan como iconos pequeños junto a la salida de audio.
- El vúmetro analógico vive en el menú ⋯.
- La **pulsación larga del centro** abre el menú ⋯: ver el álbum en Cover Flow, sonido de esta canción, velocidad, repetición A-B, marcador y cola.

### Álbumes: dos vistas

| Vista | Cuándo | Cómo se ve |
| --- | --- | --- |
| **Lista** | Música → Álbumes | La lista amplia original del Innioasis, con la carátula en la vista previa |
| **Cover Flow** | Desde ⋯ en Now Playing, o desde su entrada en Música | Portadas en perspectiva; la rueda las pasa y el centro **gira la portada** para mostrar las canciones por detrás, como en el iPod Classic |

Novedad respecto al iPod Classic: Cover Flow abre ya centrado en el álbum que está sonando.

### Centro de control

- Baja desde arriba con tres muescas hacia arriba en la primera fila de Home (o desde Ajustes), y sube por el mismo borde con ↩. Entre muescas hay 0,7 s de margen; la primera vez se ve un asomo que dice «Sigue girando».
- Una fila de **cuatro botones redondos de vidrio**: **Bloqueo de teclas**, **Linterna**, **Temporizador** (con los minutos) y **Brillo** (con el porcentaje). Activos, se tiñen con el acento.
- Dos **cápsulas**: **Bluetooth** (el dispositivo conectado) y **Sonido** (cambia el preajuste del Taller).
- Sin duplicados: **Aleatorio** ya está en Home y, junto con **Repetir**, **Me gusta** y **Letras**, en las opciones de Now Playing.
- Un **mini reproductor** a todo el ancho, con carátula, título y artista; el centro abre Now Playing.
- Fuera, a propósito: **no molestar** (el Y1 no recibe notificaciones), **modo avión** (casi no se usa), **Wi-Fi** como botón y **Sinc web**, que se usa de vez en cuando y vive en Ajustes. El Wi-Fi solo sirve para Sinc web, que lo enciende al empezar y lo apaga al terminar.
- **Bloqueo de teclas:** la rueda, el centro y ↩ dejan de navegar; ⏯, ⏮, ⏭ y el volumen siguen funcionando, y aparece un candado en la barra de estado. Se desbloquea manteniendo ↩.
- **Linterna:** pantalla en blanco a brillo máximo; cualquier botón la apaga sin hacer nada más.
- La rueda recorre los controles en orden de lectura y el centro los activa.

### Ajustes

**Las filas no llevan subtítulos.** Cada fila es solo icono y nombre; el valor del ajuste seleccionado se muestra grande en la vista previa de la derecha, donde el Innioasis muestra el estado. Si un nombre no cabe, se desplaza despacio en la fila seleccionada, como en el iPod (sin desplazamiento con «Menos movimiento»).

Orden: lo frecuente arriba, lo potente de Rockbox un nivel más abajo, lo que no se deshace al final.

| Sección | Contenido |
| --- | --- |
| **Taller** | Preajustes de sonido (Plano, Más graves, Voz clara, Noche, Natural) y tres subsecciones: **Reproducción** (fundido, sin silencios, fundido al pausar, salto al buscar, al elegir canción, modo fiesta), **Sonido avanzado** (ReplayGain, crossfeed, compresor, balance, canales —estéreo, mono, intercambiar, karaoke—, ancho estéreo, volumen máximo, dither, ecualizador paramétrico) y **Biblioteca** (recopilatorios, ignorar pistas cortas, ignorar artículos al ordenar, extensiones, registro Last.fm, reconstruir biblioteca) |
| **Temas** | Los cuatro Liquid Glass con su fondo en la vista previa y los temas de serie instalados (Minecraft Black, iPod-ish, AppleMusic…), que se leen igual que en el firmware original |
| **Pantalla** | Brillo, autoapagado, tamaño del texto, barra de estado, menos movimiento, vidrio sólido (transparencia reducida) |
| **Rueda y botones** | Sonido de la rueda (tipo, volumen, tono por velocidad, sonar en menús, tope de lista), sensibilidad, aceleración, vibración, bloqueo automático |
| **Bluetooth** | Dispositivo conectado |
| **Sinc web** | QR, dirección y PIN |
| **Energía** | Inactividad, reanudar al encender, pausa sin auriculares, reanudar con auriculares |
| **Sistema** | Fecha y hora, idioma, almacenamiento, exportar e importar ajustes (`.cfg`, como Rockbox), restablecer, **Launcher**, **Firmware de fábrica** |
| **Ayuda** · **Acerca de** | El mapa de botones en una pantalla; versión |

**Lo que no se deshace se confirma manteniendo el centro 2 s.** Restablecer, reconstruir la biblioteca, cambiar de launcher y volver al firmware de fábrica abren una pantalla que explica qué pasa y qué se conserva, con una barra que se llena mientras se mantiene. Un toque corto no confirma (avisa «Mantén 2 s») y ↩ cancela. Así no hacen falta diálogos de «¿Seguro?», que se acaban pulsando sin leer.

Los estados «Off» de los iconos de Ajustes no muestran icono, salvo Shuffle, que se muestra tachado.

### Convivir con Better-Y, el firmware original y Rockbox

Liquid Y1 se construye como **un launcher más**, no como un ROM:

| Capa | Qué es | Qué pasa con Liquid Y1 |
| --- | --- | --- |
| **Better-Y** (o el firmware de serie) | El sistema: Android 4.2 con el launcher del Innioasis | Se queda tal cual; Liquid Y1 se instala encima |
| **Launcher original** | La interfaz de serie del Y1 | Sigue instalado; se vuelve a él desde Sistema → Launcher |
| **Rockbox-Y1** | Otro launcher, con su carpeta `.rockbox` | Sigue instalado; se elige igual |
| **Liquid Y1** | Este proyecto | Se elige desde el ajuste «Launcher» del firmware o desde Sistema → Launcher |

Comparten la tarjeta: `Music`, `Podcasts`, `Audiobooks`, `Playlists` y `Themes` son los mismos para los tres, y cada uno guarda sus ajustes aparte. **Volver atrás es cambiar de launcher, sin flashear.** «Firmware de fábrica» (Innioasis Updater) queda solo para quitarlo todo, y antes guarda un respaldo en la tarjeta.

## Experiencia de uso (manda sobre lo visual)

| Aspecto | Regla |
| --- | --- |
| **Dónde estoy** | El encabezado siempre dice el nombre de la pantalla. Cada nivel entra deslizando desde la derecha y vuelve por la derecha. |
| **Cómo salgo** | **↩ siempre vuelve un nivel** y su pulsación larga (⊞) lleva a Home. Ninguna pantalla atrapa. |
| **Play/pausa** | Funciona en cualquier pantalla, también con el aparato bloqueado. |
| **Rueda** | Una fila por muesca, con clic sonoro y vibración en el mismo cuadro que el movimiento. En listas largas **acelera** al girar rápido y muestra la **letra índice** en grande (A, B, C…), como el iPod. |
| **Latencia** | La selección responde en el mismo cuadro (≤ 28 ms a 36 fps). Las carátulas cargan en segundo plano con un color de relleno; nunca bloquean la rueda. |
| **Reanudar** | Canción, podcast y audiolibro recuerdan la posición exacta, también tras apagar. |
| **Sin mirar** | Las acciones frecuentes no dependen de la vista: Aleatorio a un clic, posiciones fijas en el menú, play/pausa físico. |
| **Bordes que se sienten** | Vibración distinta al llegar arriba o abajo de una lista y al pasar por la primera fila de Home, para contar filas sin mirar. |
| **Menús hablados** (opcional) | Como la voz de Rockbox: al detenerse en una fila se dice su nombre o el de la canción. Ideal con auriculares, caminando o en el transporte. |
| **Cola sin mirar** | Pulsación larga del centro en cualquier canción, álbum o lista: «A continuación» o «Al final», con un tic de confirmación. |
| **Siempre volver a la música** | **⏯ largo desde cualquier pantalla abre Now Playing, y otro ⏯ largo te devuelve exactamente a donde estabas navegando** (ver «Lo que suena, siempre a mano»). |
| **Bolsillo** | Bloqueo de teclas desde el Centro de control: la música sigue respondiendo (⏯, ⏮, ⏭, volumen) y la navegación no. Se desbloquea manteniendo ↩, sin menús. |
| **Legibilidad** | Tamaño de texto normal o grande, contraste mínimo de 4.5:1 y opción de **transparencia reducida** (paneles sólidos), como en el HIG. |
| **Movimiento** | Pocas animaciones, cortas e interrumpibles; ninguna en lo que se repite cientos de veces al día. Opción de **movimiento reducido** con fundidos en lugar de desplazamientos. |
| **Errores** | Sin auriculares o sin batería, un aviso breve en el panel, nunca un diálogo que haya que cerrar. |

Prioridad cuando algo compite: **función → respuesta → legibilidad → belleza**. La refracción en tiempo real, por ejemplo, solo entra si mantiene los 36 fps.

## Lo que suena, siempre a mano

Mientras se navega por la biblioteca, lo más frecuente es querer ver o tocar lo que está sonando y **volver al punto exacto** de la búsqueda. El firmware lo resuelve con un solo botón:

| Momento | Qué pasa |
| --- | --- |
| Navegando (Álbumes, una lista, Ajustes…) | **⏯ largo** abre Now Playing. El firmware guarda la pantalla, la fila y el desplazamiento donde estabas. |
| En Now Playing | **⏯ largo** otra vez te devuelve a esa misma pantalla y fila, como si no te hubieras ido. **↩** vuelve a la pantalla anterior normal. |
| Nada sonando | ⏯ largo abre «Reanudar» con lo último escuchado. |

Además, lo que suena se ve sin salir de donde estás:

- **Barra de estado:** el icono de reproducción se acompaña del título de la canción, que se desplaza despacio solo cuando la pantalla está quieta. Se puede elegir hora o título.
- **Vista previa:** en listas sin carátula propia (Ajustes, Extras), el lado derecho muestra una tarjeta pequeña con la carátula y el título de lo que suena.
- **Home:** Now Playing es siempre la primera fila.

Por qué ⏯ largo y no otro botón: es el botón de la música, está etiquetado con ▶, y su pulsación larga (stop) casi no se usa. Stop queda en el menú ⋯ de Now Playing y en el Centro de control.

## Controles del Y1

El firmware se diseña alrededor de la rueda real del Innioasis: rueda que gira, botón central y cuatro botones en la corona (↩/⊞ arriba, ⏮ izquierda, ⏭ derecha, ⏯/■ abajo), además del volumen y el encendido laterales. **Cada botón hace siempre lo mismo**; solo cambia el detalle según la pantalla.

| Control | Pulsación corta | Pulsación larga | En listas | En Now Playing |
| --- | --- | --- | --- | --- |
| **Rueda** | — | — | Mueve la selección; acelera solo en listas de más de 30 elementos; letra índice | Volumen, con la barra en pantalla |
| **Centro** | Entrar / elegir; con la pantalla apagada, la enciende | Al soltar tras **0,4 s**: menú ⋯ del elemento. **3 s**: apaga la pantalla. **10 s**: apaga el Y1 (ver «Energía con el centro») | Entra en la fila | Abre Me gusta, Aleatorio, Letras y Repetir |
| **↩ / ⊞** | Volver un nivel | Ir a Home | Volver | Volver al menú |
| **⏮ / ⏭** | Canción anterior / siguiente | Retroceder / avanzar dentro de la pista | **Saltar a la letra anterior / siguiente** | Anterior / siguiente; largo, buscar |
| **⏯ / ■** | Play / pausa (en cualquier pantalla) | **Ir a lo que suena y volver** (ida y vuelta) | Play / pausa | Play / pausa; largo, vuelve a donde estabas |
| **Volumen** (lateral) | Volumen en cualquier pantalla | — | — | — |

Reglas que lo hacen usable a ciegas:

- **Play/pausa, ⏮/⏭ y volumen funcionan siempre**, incluso con la pantalla apagada o el aparato bloqueado: se pasa de canción sin encender la pantalla. La rueda no hace nada con la pantalla apagada, para que no cambie nada en el bolsillo.
- **Nada importante depende de una pulsación larga del centro**; ahí solo viven acciones del elemento, nunca la navegación.
- **Ida y vuelta con un solo botón**: ⏯ largo siempre lleva a la música y te devuelve, sin importar en qué pantalla estés.
- **⏮/⏭ en listas saltan de letra**, lo que en una biblioteca grande vale más que cualquier búsqueda.
- La pulsación larga se confirma con una vibración corta a los 400 ms, antes de soltar, para saber que se registró.
- Cada botón sigue las etiquetas impresas en la rueda, así que el gesto se adivina sin leer el manual.

### Energía con el centro

Un solo botón, tres umbrales, con aviso en cada paso para que nunca sea una sorpresa:

| Tiempo mantenido | Aviso mientras se mantiene | Al llegar o al soltar |
| --- | --- | --- |
| 0,4 s | Vibración corta y la lente se aclara | Al soltar: menú ⋯ |
| 1 s | Aparece «Suelta: acciones · Mantén: apagar pantalla» | — |
| **3 s** | — | **Se apaga la pantalla**; la música sigue |
| 3-10 s | Cuenta atrás «Mantén para apagar el Y1 · 7 s» | Si se suelta antes, solo queda la pantalla apagada |
| **10 s** | — | **Se apaga el Y1** (guarda posición y cola antes) |

Con el Y1 apagado, mantener el centro 2 s lo enciende. Con la pantalla apagada, una pulsación corta del centro la enciende, y ⏯, ⏮, ⏭ y el volumen siguen funcionando sin encenderla.

## Taller: el poder de Rockbox, fácil

Rockbox hace casi todo, pero detrás de menús técnicos («Crossfeed: cross delay 180 µs»). El Taller presenta lo mismo **por niveles**: primero el resultado en lenguaje llano, el detalle después y los números solo para quien los busque.

| Nivel | Qué ves | Ejemplo |
| --- | --- | --- |
| **1 · Ajustes rápidos** | Preajustes con nombre de resultado, que se oyen al pasar por encima | «Más graves», «Voz clara», «Noche: sin sustos de volumen», «Auriculares: sonido más natural» |
| **2 · Ajuste fino** | Un control por idea, con vista previa en vivo sobre la canción que suena | «Graves ↔ Agudos», «Ancho estéreo», «Igualar volumen» |
| **3 · Avanzado** | Los parámetros de Rockbox tal cual, con una línea que explica cada uno | Bandas del ecualizador paramétrico, retardo y nivel del crossfeed, umbral y razón del compresor |

| Sección | Funciones de Rockbox | Atajo contextual |
| --- | --- | --- |
| **Sonido** | Ecualizador paramétrico, graves y agudos, crossfeed, compresor, ReplayGain, ancho estéreo | Now Playing → ⋯ → «Sonido de esta canción» |
| **Reproducción** | Velocidad sin cambiar el tono, gapless, fundidos, crossfade, repetición A-B, álbum o carpeta al azar | Now Playing → ⋯ |
| **Biblioteca** | Navegar por carpetas, por año, por puntuación y por más escuchadas; reconstruir la base de datos | Música |
| **Listas** | Crear, ordenar y guardar listas en el aparato; listas inteligentes («las 50 más escuchadas», «nunca escuchadas») | Pulsación larga del centro en una canción |
| **Escuchas** | Registro para Last.fm, estadísticas y «Tu mes en música» | Música → Recientes |
| **Rueda** | Sonido del clic (clásico, suave, madera, ninguno), volumen, tono según la velocidad de giro, sonar o no en menús, aviso al final de las listas, vibración, sensibilidad y aceleración | Ajustes → Sonido de la rueda |
| **Pantalla y energía** | Brillo, tiempo de pantalla, ahorro de batería, transparencia y movimiento reducidos | Centro de control |

Cada cambio se puede deshacer con «Volver a como estaba», y el sonido se guarda por auriculares: cada par Bluetooth recuerda su ajuste.

### Motor de audio (hecho: Ajustes → Sonido)

Hay dos motores, que se cambian sin cortar la canción:

- **Liquid · alta fidelidad** (el predeterminado): decodifica y procesa el sonido él mismo, en 64 bits. En neutro sale **bit a bit**. Al procesar, vuelve a 16 bits con dither TPDF, con o sin modelado de ruido, nunca truncando. Calcula el margen solo y tiene un limitador de seguridad, así que nunca satura. Las fuentes de 88,2 o 96 kHz se diezman con un FIR propio. Encadena las pistas sin huecos.
- **Android · anterior:** `MediaPlayer` con los preajustes del ecualizador del sistema. Es el respaldo si un archivo no abre con Liquid.

Los ajustes del motor Liquid son los de Rockbox, cada uno con una línea que dice qué hace. Se ajustan con la rueda (⏮ ⏭ para pasos finos) y se oyen al momento:

| Grupo | Ajustes |
| --- | --- |
| Ecualizador | Activar, precorte, 10 bandas con frecuencia, ganancia (±24 dB) y Q; estantes en los extremos |
| Graves y agudos | Ganancia y frecuencia de corte de cada uno |
| Estéreo | Balance, canales (estéreo, mono, personalizado, solo izquierdo, solo derecho, karaoke) y ancho estéreo |
| Crossfeed | No, Meier o personalizado (ganancia directa y cruzada, atenuación y corte de agudos) |
| ReplayGain | Pista, álbum o pista en aleatorio; preamplificación y evitar saturación |
| Compresor | Umbral, compensación, razón, rodilla, ataque y liberación |
| Surround Haas | Retardo, balance, banda (F1–F2), solo laterales y mezcla |
| Graves perceptuales y menos fatiga auditiva | Nivel y precorte; débil, moderada o fuerte |
| Salida | Qué hace ahora (bit a bit, 64 → 16 bits…), margen automático, precorte y dither |

**Perfiles de sonido** (plan 019, en el historial del repositorio): la cápsula **Sonido** del Centro de control, o Sonido → Perfil, abre una hoja con 20 perfiles calibrados. Cada uno es un juego completo de ajustes con una referencia publicada: Neutro, Referencia Harman, Natural en auriculares (Chu Moy), Escucha larga (Meier), Voz clara, Noche (ISO 226), Más graves, Auriculares pequeños, Más detalle, Escenario amplio y los nueve preajustes de serie del Y1, en 64 bits.

Al girar, el perfil suena ya; la hoja dibuja su curva real y dice qué hace. También hay **Rock** y **Brain.fm**, calibrados midiendo tu biblioteca, y **Auto**: cada canción con el perfil de su género, considerando la pieza (podcast, Brain.fm, año). Tocar un ajuste a mano lo deja en «Personalizado». Con el motor de Android, la cápsula abre los preajustes del sistema.

## Sincronización web

El Y1 tiene Wi-Fi. Con **Sinc web**, el reproductor sirve una página en la red local y cualquier navegador (ordenador o teléfono) la usa para gestionar la música, sin instalar nada ni cables.

**Cómo se activa**

1. Ajustes → **Sinc web**. El Wi-Fi se enciende solo para esta sesión.
2. La pantalla muestra la dirección (`http://liquid-y1.local` y la IP), un **código QR** y un **PIN de 4 cifras**.
3. Se abre en el navegador, se introduce el PIN y aparece la biblioteca del Y1.
4. Se apaga sola tras 10 minutos sin actividad o al salir de la pantalla.

**Qué se puede hacer desde el navegador**

| Función | Detalle |
| --- | --- |
| **Subir música** | Arrastrar archivos o carpetas. El Y1 compara nombre, tamaño y huella, y **solo sube lo nuevo**. |
| **Carpeta espejo** | Elegir la carpeta de música del ordenador (Chrome o Edge) y sincronizar en un sentido: lo nuevo sube y nada se borra del ordenador. Borrar en el Y1 pide confirmación. |
| **Listas** | Crear y reordenar listas arrastrando canciones; se guardan como `.m3u8`. |
| **Podcasts** | Pegar la dirección RSS de un podcast; el Y1 descarga los episodios nuevos por Wi-Fi. |
| **Letras, carátulas y etiquetas** | Subir `.lrc` y carátulas, y corregir artista, álbum o año en lote. |
| **Temas** | Instalar un tema desde su ZIP, validado antes (nombres planos, `config.json`, imágenes). |
| **Respaldo** | Descargar y restaurar ajustes, listas, marcadores y posiciones de lectura. |
| **Escuchas** | Descargar el registro o enviarlo a Last.fm desde el navegador del ordenador. |
| **Avanzado** | Modo WebDAV para montar el Y1 como unidad de red en Windows o macOS. |

**Límites honestos**

- El Wi-Fi del MT6572 es de 2.4 GHz y rinde unos pocos MB/s. Un álbum en FLAC tarda minutos; la primera carga grande es mejor por USB. Sinc web brilla en lo incremental: el disco nuevo de la semana, una lista, los podcasts.
- Mientras sincroniza, la pantalla se mantiene encendida y la batería baja más. Al terminar, el Y1 reescanea solo lo que cambió y avisa: «12 canciones nuevas».
- Solo funciona en la red local, con PIN y por sesión; nunca queda expuesto a internet.

También por USB: al desconectar el cable, el Y1 reescanea solo las carpetas que cambiaron, en segundos y no en minutos.

## Funciones inspiradas en Rockbox

Rockbox lleva años resolviendo bien un reproductor con rueda. Tomamos sus mejores ideas, pero dentro del menú de siete filas y con la interfaz de vidrio, no como una lista de plugins.

### Útiles

| Función | De Rockbox | Dónde vive | Por qué importa |
| --- | --- | --- | --- |
| **Velocidad sin cambiar el tono** (0.75× a 2×) | Pitch screen / timestretch | Podcasts y libros; también en el Centro de control | Es lo más pedido para podcasts y audiolibros |
| **Marcadores** | Bookmarks | ⋯ en Now Playing, en un libro o episodio | Además de «Reanudar» automático, guardar momentos concretos |
| **Letras sincronizadas** (.lrc) | Lyrics en la pantalla de reproducción | Now Playing → opciones → Letras | El firmware de serie ya muestra letras; aquí, con la línea actual resaltada sobre vidrio |
| **Normalización de volumen** | ReplayGain | Ajustes → Audio (por pista o por álbum) | Evita saltos de volumen entre canciones en Aleatorio |
| **Sin silencios y fundido** | Gapless y crossfade | Ajustes → Audio | Discos en vivo y conceptuales sin cortes; fundido opcional |
| **Ecualizador, crossfeed y compresor** | EQ paramétrico, crossfeed, compresor | Ajustes → Audio | El crossfeed hace más natural escuchar discos antiguos en estéreo duro con auriculares |
| **Temporizador de sueño con fundido** | Sleep timer | Centro de control | Se duerme con la música bajando poco a poco, no con un corte |
| **Álbum al azar** | Random folder advance | Aleatorio: pulsación larga elige «álbumes» en vez de canciones | Escuchar discos completos sin decidir cuál |
| **Repetición A-B** | A-B repeat | Now Playing, desde «más» (⋯) | Para aprender una canción o una frase de un idioma |
| **Duración de listas y álbumes** | Playing time | Al pie de cada lista | Saber si un disco cabe en el trayecto |
| **Navegar por carpetas** | Navegador de archivos | Música → Carpetas y Extras → Archivos | Para bibliotecas sin etiquetas |
| **Registro de escuchas** | Last.fm scrobbler (`.scrobbler.log`) | Automático, sin red; se sube desde el ordenador | Historial sin depender de Wi-Fi |
| **Metrónomo, afinador y cronómetro** | Metronome, pitch detector, stopwatch | Extras | Herramientas reales para quien toca un instrumento o corre |

### Momentos de alegría

Pequeños, ganados y siempre desactivables. Ninguno puede costar latencia en la rueda.

| Momento | De Rockbox | Cómo se siente |
| --- | --- | --- |
| **Vúmetro analógico** | VU meter | Desde el menú ⋯ de Now Playing, la carátula se convierte en un vúmetro de agujas en vidrio |
| **Cover Flow con giro** | PictureFlow | La portada gira y muestra las canciones por detrás; la rueda tiene inercia y se asienta con un rebote mínimo |
| **Clic personalizable** | Sonidos de teclas | El tic de la rueda, tan configurable como en Rockbox: tipo, volumen, tono que sube al girar rápido y un tope distinto al final de las listas, siempre en el mismo cuadro que el movimiento |
| **Fundido al pausar y al reanudar** | Fade on stop/pause | La música entra y sale en medio segundo, sin golpes |
| **Batería líquida al cargar** | Battery bench (visual) | Con el cable puesto y la pantalla en reposo, la batería se llena como un vidrio con líquido |
| **Linterna** | Lamp | En el Centro de control: pantalla blanca a brillo máximo. Útil a oscuras |
| **«Buenas noches»** | Sleep timer | Cuando el temporizador termina, la pantalla se atenúa con la música y despide con una línea |
| **Tu mes en música** | Registro de escuchas | El primer día de cada mes, una tarjeta en Recientes con artistas, discos y horas escuchadas |
| **Tope que se siente** | (física de Apple) | Al llegar al final de una lista, una vibración corta distinta; sin rebote visual, para no frenar la rueda |
| **Juegos con la rueda** | Juegos de Rockbox | En Extras: bloques que caen, rompeladrillos, solitario, sudoku y buscaminas, con diseño propio en vidrio |
| **Huevo de pascua** | — | En Ajustes → Acerca de, mantener el centro abre un pequeño juego de rompeladrillos, como homenaje al iPod |

No entran: emuladores de consolas y juegos con marca registrada (problemas de licencia y de ROMs), ni plugins de demostración que no aportan al uso diario.

## Animaciones ligeras

Filtradas con el criterio de Emil Kowalski: **la mejor animación a veces es ninguna**. Cada propuesta pasó cuatro preguntas: frecuencia, propósito, velocidad y si ayuda o estorba. Lo que se repite cientos de veces al día (mover la selección, girar la rueda) no se anima nunca.

Curvas de referencia: salida `cubic-bezier(0.23, 1, 0.32, 1)` y cajón `cubic-bezier(0.32, 0.72, 0, 1)`. Android 4.2 no tiene `PathInterpolator`, así que se implementan como `TimeInterpolator` propio. A 36 fps, 1 cuadro ≈ 28 ms. Solo se animan posición y opacidad, y cualquier pulsación interrumpe la animación en curso.

| # | Momento | Hoy | Propósito | Frecuencia | Movimiento |
| --- | --- | --- | --- | --- | --- |
| 1 | **Ida y vuelta a Now Playing** (⏯ largo) | No existe | Coherencia espacial | Varias veces al día | Now Playing crece desde el indicador de la barra de estado: escala 0.96 → 1 y opacidad 0 → 1, 220 ms, curva de cajón. La vuelta encoge hacia el mismo punto en 180 ms y la lista reaparece ya en su fila, sin recorrerla |
| 2 | **Cambio de canción** | La carátula y el color del fondo saltan | Evitar un cambio brusco | Decenas al día | Fundido cruzado de carátula, fondo y apariencia clara u oscura en 180 ms, curva de salida. Sin desplazamiento: evita saltos bruscos de brillo, como pide el HIG |
| 3 | **Entrar y salir de un nivel** | La pantalla se reemplaza | Coherencia espacial (dónde estoy) | Decenas al día | Casi imperceptible: la pantalla nueva entra 24 px desde la derecha con fundido en 140 ms; al volver, sale 24 px hacia la derecha. Un giro de la rueda durante la transición la completa al instante |
| 4 | **Centro de control** | No existe | Coherencia espacial | Ocasional | Baja desde arriba en 280 ms con curva de cajón, mientras Home se atenúa al 60 %. Sube por el mismo borde en 220 ms |
| 5 | **Pulsación larga** | No hay confirmación visual | Respuesta | Decenas al día | Al mantener, la lente de la fila (o el indicador de ⏯) se aclara de forma lineal durante 400 ms, con una vibración al completarse. Si se suelta antes, vuelve en 160 ms |
| 6 | **Menú ⋯** | No existe | Coherencia espacial | Ocasional | Crece desde la fila que lo abrió: escala 0.96 → 1 y opacidad, origen en la fila, 180 ms, curva de salida |
| 7 | **Momentos raros** (batería líquida al cargar, «Tu mes en música», primer arranque) | — | Alegría | Raro | Aquí sí: el líquido sube con un resorte suave (rebote 0.15, unos 600 ms), y las tarjetas del resumen mensual entran escalonadas cada 60 ms |

**Movimiento reducido:** las animaciones 1, 3, 4 y 6 pasan a un fundido de 120 ms sin escala ni desplazamiento. La 2 se queda (ya es un fundido). La 7 aparece sin rebote.

**Descartadas a propósito**

- **La lente de selección deslizándose entre filas.** Se mueve cientos de veces al día con la rueda; tiene que estar en la fila nueva en el mismo cuadro.
- **Rebote visual al final de una lista.** Misma frecuencia. Basta con la vibración distinta del tope.
- **Icono de Now Playing que late con la música.** Bucle constante en la pantalla que más se mira: distrae, gasta batería y cuadros en el MT6572. La barra de estado ya dice que hay algo sonando.
- **Refracción que sigue a la selección en tiempo real.** Decoración cara sobre la interfaz que se usa para navegar; no ayuda a leer ni a elegir.
- **Fondo con paralaje o movimiento.** Molesta a personas sensibles al movimiento y no aporta función.

**Veredicto.** Esta interfaz necesita poco movimiento, y casi todo es de orientación: saber de dónde viene algo y a dónde vuelve. La de mayor impacto es la 1, la ida y vuelta a Now Playing, porque refuerza con movimiento la función más útil del firmware. Cover Flow mantiene su propia física (inercia y rebote mínimo), porque ahí la rueda lanza las portadas.

## Auditoría final (apple-design)

Revisión del simulador y de este documento con los principios de Apple (respuesta, interrupción, coherencia espacial, materiales, tipografía, accesibilidad y los ocho principios de diseño).

| # | Hallazgo | Principio | Corrección |
| --- | --- | --- | --- |
| 1 | Las letras se veían a 12 px sobre la carátula pequeña | Legibilidad, oficio | Letras a pantalla completa, 18-21 px |
| 2 | La aceleración de la rueda saltaba de 3 en 3 también en listas cortas: seis muescas rápidas en Ajustes caían en otra fila | Previsibilidad (familiaridad) | Solo acelera en listas de más de 30 elementos y si el ajuste está activo |
| 3 | Etiquetas largas cortadas («Apagar pantalla…», «Movimiento red…») | Simplicidad: etiquetas concisas | Etiquetas cortas y desplazamiento de la fila seleccionada, como el iPod |
| 4 | Subtítulos en filas y vistas previas que competían con el nombre | Simplicidad, jerarquía | Filas solo con nombre; el valor, grande en la vista previa |
| 5 | Acciones que no se deshacen sin protección | Agencia y perdón | Mantener el centro 2 s, con explicación de qué se conserva; un toque no confirma |
| 6 | Faltaba la opción de transparencia reducida en la práctica | Accesibilidad (reduced transparency) | «Vidrio sólido»: paneles opacos sin desenfoque |
| 7 | La hora no estaba siempre visible | Dónde estoy, estado | Hora fija en la barra; Home sin título |
| 8 | Volver al firmware original exigía reflashear | Agencia, responsabilidad | Liquid Y1 como launcher; volver es cambiar de launcher |

Lo que ya cumplía y se mantiene:
- La selección salta en el mismo cuadro, sin animación.
- Todas las transiciones se pueden interrumpir y entran y salen por el mismo borde.
- El Centro de control solo se abre con un gesto deliberado (tres muescas) y se anuncia mientras se tira de él.
- La respuesta de pulsación aparece al presionar, no al soltar.
- Los botones de música funcionan con la pantalla apagada o bloqueada.
- Hay contraste mínimo de 4.5:1, movimiento reducido y vidrio sólido.

Pendiente de probar en el aparato, no en el simulador: la sensación real de la rueda y su sonido, la latencia en el MT6572, el tamaño del texto a 250 ppi y los códigos de tecla de las pulsaciones largas.

## Sistema visual

Hereda las decisiones ya probadas en el tema (`liquid_glass.py`):

| Elemento | Valor |
| --- | --- |
| Pantalla | 480 × 360, mdpi (1 dp = 1 px), unos 250 ppi |
| Material | Vidrio claro: desenfoque mínimo, refracción en los 14 px del canto, especular con luz vertical y contraluz abajo |
| Apariencia | Clara u oscura según la luminancia de lo que hay detrás |
| Contraste | Al menos 4.5:1 en cualquier texto, medido en el peor píxel y con la selección encima |
| Radios concéntricos | Selección 21, panel 26, iconos 29 (squircle), botones 31, carátulas 12 |
| Tipografía | Inter LG (Inter con cifras tabulares): Medium para texto y SemiBold solo para títulos de Now Playing |
| Color | Paleta derivada del fondo o de la carátula; colores de sistema de iOS 26 solo para estados |
| Iconos | De fila: glifos monocromos de 16 px. De apps y Ajustes: baldosa de vidrio en el tono del fondo con glifo claro translúcido |
| Movimiento | La selección no se anima. Transiciones cortas, interrumpibles y sin bloquear la rueda (ver «Animaciones ligeras»); rebote solo en Cover Flow, que tiene inercia |

## Compatibilidad

- **Temas:** lee el `config.json` de los temas de serie, incluidos todos los de `Y1_Themes`/`Themes`. Las claves nuevas (paleta, material, apariencia, Cover Flow) van en un bloque propio que los otros firmwares ignoran.
- **Caché:** recarga las imágenes del tema por contenido, no por nombre de archivo.
- **Fondo:** sin desenfoque propio; el material lo pone la interfaz.
- **Biblioteca y datos:** respeta las carpetas `Music`, `Audiobooks`, `Podcasts` y `Playlists` actuales, sin reorganizar nada.

## Plataforma y límites del hardware

- MT6572 con GPU Mali-400 (OpenGL ES 2.0), Android 4.2.2 y compositor a unos 36 fps.
- El color de la carátula y su versión difuminada se calculan una vez por pista (`ScriptIntrinsicBlur`, API 17), no en cada cuadro.
- La refracción en tiempo real con shaders es posible pero cara. Primera versión: imágenes pre-renderizadas, como en el tema. GLES 2.0 solo donde se note.
- La documentación del Y1 advierte que las formas dibujadas bajo escala salen borrosas y que `TransitionDrawable` se atasca: todo se dibuja a 1:1.
- Se instala como **launcher** (APK) sobre Better-Y o el firmware de serie, sin flashear, y convive con el launcher original y con Rockbox-Y1 (ver «Convivir con Better-Y, el firmware original y Rockbox»).

## Fases

| Fase | Incluye | Esfuerzo orientativo |
| --- | --- | --- |
| 0 · Simulador | `firmware/simulador/`: el firmware a 480 × 360 en el navegador, con la rueda y los botones del Y1, para probar la UX antes de tocar el aparato | Hecho |
| 1 · Núcleo de uso | Mapa de botones del Y1, **ida y vuelta a lo que suena (⏯ largo)**, título en la barra de estado, menú de siete filas fijas, rueda con clic, aceleración y saltos de letra, Now Playing compacto, Reanudar, play/pausa y volumen globales, fundido al pausar | 1-2 semanas |
| 2 · Música | Listas con letra índice, Cover Flow, Recientes, Aleatorio y álbum al azar, Podcasts y libros con velocidad y marcadores, letras, ReplayGain, gapless | 2-4 semanas |
| 3 · Sistema y sinc | **Sinc web** (subir música, carpeta espejo, listas, podcasts, temas), Taller niveles 1 y 2, Centro de control con linterna y temporizador con fundido, Bluetooth, Radio FM, registro de escuchas | 1-2 meses |
| 4 · Vidrio y alegría | Taller nivel 3, menús hablados, Extras con herramientas y juegos, apariencia adaptativa, vista previa viva, Now Playing completo con vúmetro, batería líquida, «Tu mes en música», refracción donde no cueste cuadros | Continuo |

El vidrio va al final a propósito: el tema ya da el aspecto, y lo que solo el firmware puede arreglar es el uso.

## Riesgos y decisiones abiertas

- **Base (decidida).** Launcher nuevo sobre Better-Y, en `firmware/android/`: convive con lo que ya funciona y no obliga a flashear. Solar es un ROM completo sin licencia publicada (comprobado de nuevo en noviembre de 2026); con él, la vía limpia es proponerle las funciones, no redistribuir un fork.
- **Selector de launcher:** hay que comprobar en el Y1 si el ajuste «Launcher» del firmware lista launchers de terceros o solo el original y Rockbox. Si no los lista, Liquid Y1 necesita su propio selector al arrancar o una instalación por `adb` que lo deje como pantalla de inicio.
- **Bluetooth, FM y audiolibros** son lo más delicado de replicar sin romper lo que el firmware de serie ya hace bien.
- **Botones:** hay que confirmar en el aparato qué códigos de tecla envían ↩/⊞, ⏯/■ y las pulsaciones largas (la documentación del Y1 cita variantes de rueda tipo A y B).
- **Sinc web:** rendimiento del Wi-Fi, batería y seguridad. Solo red local, PIN por sesión, apagado automático y ningún servicio escuchando cuando está desactivada.
- **Menús hablados:** dependen de la voz del sistema de Android 4.2 en español; si suena mal, se usan clips generados en el ordenador desde Sinc web, como hace Rockbox.
- **Better-Y** falla hoy al arrancar al escribir en `/proc/tpd_keys_enable`; un firmware nuevo no debe depender de ese archivo.
- **Marcas.** Las referencias usan el logo de Apple, «iPod», «App Store» y SF Pro. Si se distribuye, nada de eso: nombre propio, Inter y una tienda que no imite la de Apple.
- **Nombre** definitivo.

## Fuera de alcance

- Tiendas o streaming (Deezer, Soulseek). Sinc web mueve tus archivos; no es un servicio de música.
- Separación de pistas o funciones que dependan de servicios externos.
- Cambiar la distribución física de los botones o el mapa de teclas de la rueda.
