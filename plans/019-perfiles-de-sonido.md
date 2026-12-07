# 019 · Perfiles de sonido del motor Liquid

**Estado (25-11-2026):** hecho y probado en el Y1. Al recorrer los 20 perfiles con la rueda mientras suena la música hubo 3 underruns; al cancelar con ↩ se recuperan los ajustes que había.

## Cómo se usan

- **Centro de control → cápsula Sonido** (la misma de antes), o **Ajustes → Sonido → Perfil**. Las dos abren la misma hoja.
- Al girar, cada perfil **suena ya**; el centro lo guarda y ↩ vuelve a lo que había.
- La hoja muestra el nombre, qué hace en una línea, lo que suma además del ecualizador («Crossfeed · Compresor») y la **curva real** de 20 Hz a 20 kHz (los mismos biquads que suenan, ±12 dB).
- Un perfil es un juego completo de ajustes. Si después se toca algo en Sonido, el perfil pasa a «Personalizado», y esa fila aparece primera en la hoja.
- Con el motor de Android, la cápsula abre los preajustes del sistema, como antes.

Código: `audio/Perfiles.java` (valores y curva) y `ui/EqSheet.java` (hoja).

## Los perfiles y de dónde sale cada valor

Ganancias en dB; Q es el de las fórmulas de R. Bristow-Johnson (las de `Biquad`). El margen automático baja el nivel lo justo, así que ningún perfil satura.

| Perfil | Ajustes | Fuente |
| --- | --- | --- |
| **Neutro** | Nada: sale bit a bit | — |
| **Referencia Harman** | Estante de graves 105 Hz, Q 0,7, +5; estante de agudos 2,5 kHz, Q 0,7, −1,4 | Preferencia de Harman sobre campo difuso. RTINGS usa +4,3 dB a 105 Hz; Senselab/SoundGuys, +6,4 dB a 105 Hz y −1,4 dB por encima de 2,5 kHz. Se toma +5 |
| **Natural en auriculares** | Crossfeed personalizado: directo −3,5, cruzado −9,5 (6 dB de diferencia), agudos cruzados −15 desde 700 Hz | Chu Moy según bs2b: 700 Hz y 6 dB. El directo baja para que el centro conserve su nivel en graves: 1/(1 + 10^(−6/20)) = −3,5 dB |
| **Escucha larga** | Crossfeed Meier (directo −2,5, cruzado −12, 650 Hz), menos fatiga débil, estante −1,5 desde 6 kHz | Jan Meier según bs2b: 650 Hz y 9,5 dB |
| **Voz clara** | Estante −9 bajo 120 Hz; −2 en 300 Hz, Q 1; +3 en 2,5 kHz, Q 0,8; −2,5 en 7 kHz, Q 2; mono; compresor −18 dB 4:1, rodilla suave, 5/200 ms, compensación automática; ReplayGain de pista | Guías de voz para podcast: corte de graves a 80-120 Hz, presencia de 2-3 kHz con +2 a 3 dB, sibilancia a 5-8 kHz con −3 a −4 dB como máximo. Moverse entre 3 y 5 dB suele bastar |
| **Noche** | Estante 150 Hz, Q 0,4, +10; campana 2,5 kHz, Q 0,7, −1; estante 12 kHz, Q 0,7, +6; compresor −21 dB 2:1, rodilla suave, 10/400 ms, compensación automática; ReplayGain de pista | **Calculado:** ISO 226:2003 a 60 fonios frente a la referencia de 80, normalizado a 1 kHz y ajustado por mínimos cuadrados con estas tres etapas. Error de 0,18 dB RMS entre 31,5 Hz y 12,5 kHz |
| **Más graves** | Estante 60 Hz, Q 0,7, +6; −1,5 en 250 Hz, Q 1 | Graves profundos sin realzar los 200-300 Hz, donde suena «a barro» |
| **Auriculares pequeños** | Graves perceptuales al 40 %, precorte −3; estante 100 Hz, +3 | Armónicos de los graves: el oído reconstruye el fundamental que un auricular pequeño no reproduce |
| **Más detalle** | −1,5 en 300 Hz, Q 1; estante 10 kHz, Q 0,7, +2,5 | Más «aire» por encima de la zona de sibilancia, sin tocar 5-8 kHz |
| **Escenario amplio** | Canales personalizados al 130 %; Haas 12 ms, solo laterales, mezcla 25 %, 200 Hz – 4 kHz | Efecto de precedencia (Haas) por debajo de ~30 ms: abre la imagen sin oírse como eco |
| **Y1 · Normal, Clásica, Dance, Folk, Heavy metal, Hip hop, Jazz, Pop y Rock** | Cinco campanas en 60, 230, 910, 3600 y 14 000 Hz, Q 0,7, con las ganancias del Y1 | Leídas del ecualizador del propio Y1 (LVM de Android: bandas de dos octavas, ±15 dB). Por ejemplo, Rock es +5, +3, −1, +3, +5. Aquí suenan en 64 bits y con margen automático; «Plana» es Neutro |

Volcado del Y1 (`logcat -s ecualizador`, build de depuración):

```
bandas [60, 230, 910, 3600, 14000] rangos [30000, 120000] [120001, 460000] [460001, 1800000] [1800001, 7000000] [7000001, 1] rango [-1500, 1500]
Normal [300, 0, 0, 0, 300] | Clásica [500, 300, -200, 400, 400] | Dance [600, 0, 200, 400, 100] | Plana [0, 0, 0, 0, 0]
Folk [300, 0, 0, 200, -100] | Heavy metal [400, 100, 900, 300, 0] | Hip hop [500, 300, 0, 100, 300] | Jazz [400, 200, -200, 200, 500]
Pop [-100, 200, 500, 100, -200] | Rock [500, 300, -100, 300, 500]
```

## Perfiles hechos con tu biblioteca (25-11-2026)

Medí 28 canciones de rock (2 por artista) y 4 de Brain.fm, copiadas del Y1, con ffmpeg y numpy: sonoridad BS.1770, PLR, espectro en tercios de octava, estéreo y espectro de modulación.

| Grupo | LUFS | PLR | Espectro (respecto a 1 kHz) |
| --- | --- | --- | --- |
| Rock moderno (The Score, Valley Of Wolves, Zayde Wølf…) | −8,3 | 8,4 dB | +5 dB en 50–63 Hz; ~2 dB menos en 160–250 Hz y en 2–4 kHz que el clásico. Varios MP3 pasan de 0 dBFS al decodificar |
| Rock clásico (Queen, RHCP, GN'R, Floyd, Nirvana…) | −11,4 | 10,7 dB | Más cuerpo en 125–200 Hz |
| Brain.fm | −15,6 | 13,9 dB | Muy oscuro (−20 dB a 10 kHz). **Modulación beta en 0,8–4 kHz:** picos de 11,6–16 Hz y 25,7 Hz, hasta +28 dB sobre el fondo; el rock no tiene nada parecido |

- **Rock:** ajuste por mínimos cuadrados del rock moderno hacia el equilibrio del clásico (error de 2,48 a 1,25 dB RMS), suavizado para no adelgazar el clásico. Queda en −3 dB en 45 Hz, +2 en 200 Hz, +2,5 en 2,5 kHz y +1 en 4 kHz, más un crossfeed muy leve (650 Hz, 13,5 dB). Sin compresor: ya vienen comprimidos.
- **Brain.fm:** nada que mueva la envolvente (sin compresor, y con el margen el limitador no actúa), nada que toque el estéreo ni 0,8–4 kHz. Solo los estantes ISO 226 de escuchar de fondo (70 fonios: 150 Hz, Q 0,4, +5 y 12 kHz, +3), con 0,14 dB de error. Base: Woods et al., 2024, *Communications Biology* ([PMC11499863](https://pmc.ncbi.nlm.nih.gov/articles/PMC11499863)).
- Entre canciones hay 14 dB de diferencia de volumen y **ningún archivo tiene etiquetas ReplayGain**.

## Auto

`Perfiles.paraPista`, llamado por Player en cada cambio de canción (también en gapless), aplica los valores del perfil que corresponda y deja guardado «Auto». Las reglas, en orden:

1. Podcast o audiolibro → Voz clara.
2. Brain.fm (artista, carpeta `Brain.fm` o `deepwork`) → Brain.fm.
3. Clásica, piano, ópera, cámara → Natural en auriculares.
4. Rock, alternative, metal, indie… → Rock; si es anterior a 1970, Natural en auriculares.
5. Hip-hop, rap, reggaetón → Más graves.
6. Electrónica, dance → Referencia Harman.
7. Jazz y blues → Natural en auriculares.
8. Banda sonora → Escenario amplio.
9. Ambient y lo-fi → Escucha larga.
10. Lo demás (pop, latina, soul, folk, sin género) → Referencia Harman; si es anterior a 1970, Natural en auriculares.

La hoja muestra por qué lo eligió («Ahora: Rock · Alternative · 2019»).

Géneros de tu biblioteca: Alternative 213, Pop 155, Rock 131, sin género 65, Classical 33, Jazz 22, Hip-Hop 13, Folk 13, Piano 12, Soundtrack 11 y otros 21 con menos canciones.

## Cuentas de «Noche» (ISO 226:2003)

Compensación (dB) para oír a 60 fonios como a 80, normalizada a 1 kHz: 31,5 Hz +9,4 · 63 Hz +7,6 · 125 Hz +5,5 · 250 Hz +3,2 · 500 Hz +1,2 · 1 kHz 0 · 2 kHz −0,6 · 4 kHz −0,7 · 8 kHz +0,3 · 10 kHz +1,4 · 12,5 kHz +3,2.

A 50 fonios (muy bajo), el mejor ajuste es: estante 120 Hz, Q 0,4, +16; campana 3150 Hz, −1,5; estante 12 kHz, +8. Error: 0,26 dB RMS. Queda como posible perfil «Susurro».

## Fuentes

- [RTINGS: target con estante de 4,3 dB a 105 Hz, Q 0,707](https://www.rtings.com/headphones/tests/changelogs/1-8)
- [SoundGuys: targets de Harman en el B&K 5128](https://www.soundguys.com/harman-research-targets-the-bruel-kjaer-5128-112247)
- [Headphonesty: la curva de Harman sigue siendo la preferida](https://www.headphonesty.com/2024/10/harman-target-curve-alive/)
- [FFmpeg bs2b: presets default, Chu Moy y Jan Meier](https://ayosec.github.io/ffmpeg-filters-docs/6.0/Filters/Audio/bs2b.html)
- [camilladsp-crossfeed: niveles de Chu Moy y Meier en dB](https://github.com/Wang-Yue/camilladsp-crossfeed)
- [Roon: presets de crossfeed](https://kb.roonlabs.com/DSP_Engine:_Crossfeed)
- [RØDE: procesado de voz para podcast](https://rode.com/en/about/news-info/a-guide-to-audio-processing-and-fx-for-podcasting)
- [Cleanvoice: EQ de voz para podcast](https://cleanvoice.ai/blog/podcast-eq/)
- [Wikipedia: curvas isofónicas (ISO 226)](https://en.wikipedia.com/wiki/Equal-loudness_contour)
- [ISO 226 en MATLAB (parámetros αf, Lu y Tf)](https://ch.mathworks.com/matlabcentral/fileexchange/50348-iso-226-2003-normal-equal-loudness-level-contours)

## Pendiente

- Un perfil «Susurro» (50 fonios), con los valores de arriba.
- Perfiles por auriculares: corrección de un modelo concreto (por ejemplo, con mediciones de AutoEQ). Necesita elegir el modelo en Ajustes.
- Probar a oído en el Y1 que «Escenario amplio» no suena a eco con tu música.
