# 018 · Motor de audio Liquid y ajustes de sonido de Rockbox

**Estado (25-11-2026):** hecho y probado en el Y1. Funcionan la reproducción, el gapless, los saltos, la pausa, el cambio de motor en caliente, el peor caso de CPU y la pantalla Sonido. Lo que falta está al final.

## Qué hay

| Archivo | Qué hace |
| --- | --- |
| `audio/Deck.java` | Interfaz que usa `Player`: abrir, empezar, pausar, saltar, siguiente pista, liberar |
| `audio/MediaDeck.java` | Motor anterior: `MediaPlayer` y el ecualizador de preajustes (`media/Sound.java`) |
| `audio/DspDeck.java` | Una pista del motor Liquid: `MediaExtractor` + `MediaCodec` (o PCM crudo) a 16 bits, salto exacto a la muestra |
| `audio/Motor.java` | Hilo decodificador (cola de ~3 s) e hilo de salida (DSP, dither, `AudioTrack` de 250 ms), gapless y diezmado 2:1 |
| `audio/Dsp.java` | La cadena, por etapas: precorte/ReplayGain → tono → EQ → menos fatiga → PBE → canales/balance → crossfeed → Haas → compresor → volumen → limitador |
| `audio/Biquad.java` | Coeficientes RBJ en `double` y respuesta en dB (margen automático) |
| `audio/Ajustes.java` | Cada ajuste: clave, rango, paso, valor por defecto y explicación |
| `audio/ReplayGain.java` | Etiquetas ReplayGain de FLAC (Vorbis) y MP3 (TXXX de ID3v2) |
| `screens/Sonido.java`, `screens/ValueScreen.java` | Ajustes → Sonido y la pantalla de ajuste con la rueda |

## Medido en el Y1

- **Neutro:** bit a bit, ≈ 1 % de CPU.
- **Peor caso** (14 filtros, PBE, crossfeed, Haas y compresor): 16-20 % de un núcleo, 0 underruns en 70 s, 0 recortes.
- **Gapless:** el cambio de pista ocurre dentro del mismo `AudioTrack`, sin underruns.
- Pasar de canción ≈ 0,1 s. La primera reproducción tras abrir la app tarda ≈ 0,9 s (calentamiento del JIT y del códec).

## Pendiente

1. ~~Traducciones~~ hecho (25-11-2026): Sonido en inglés en `ui/L.java`, incluidas las explicaciones y los decimales («+3,5 dB» → «+3.5 dB»). Revisado en el Y1.
2. **Simulador:** `firmware/simulador/` no tiene el apartado Sonido.
3. **Curva del ecualizador** en la vista previa de Ecualizador y de cada banda: está `Biquad.gainDb`, falta dibujarla.
4. **Sonido por auriculares** (FIRMWARE.md: cada par Bluetooth recuerda su ajuste) y «Volver a como estaba».
5. **Más de 16 bits:** en Android 4.2 el decodificador de FLAC entrega 16 bits. Para que los FLAC de 24 bits lleguen enteros al DSP habría que llevar libFLAC con el NDK.
6. Velocidad y tono (timestretch de Rockbox): fuera de este plan.
